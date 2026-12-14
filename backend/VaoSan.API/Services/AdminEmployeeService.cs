using System.Linq.Expressions;
using Microsoft.Data.SqlClient;
using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class AdminEmployeeService(VaoSanDbContext db, StaffShiftService shifts, ReceptionService reception)
{
    private sealed class EmployeeAccount
    {
        public required NhanVien Profile { get; init; }
        public required TaiKhoan Account { get; init; }
    }

    private IQueryable<EmployeeAccount> Employees =>
        from n in db.NhanVien.AsNoTracking()
        join t in db.TaiKhoan.AsNoTracking() on n.MaTaiKhoan equals t.MaTaiKhoan
        select new EmployeeAccount { Profile = n, Account = t };

    private static readonly Expression<Func<EmployeeAccount, AdminEmployee>> ToEmployee = e =>
        new AdminEmployee(e.Profile.MaNV, e.Profile.HoTen, e.Profile.SoDienThoai, e.Profile.Email, e.Profile.ChucVu,
            e.Profile.TrangThaiLamViec, e.Account.MaTaiKhoan, e.Account.TenDangNhap, e.Account.SoDienThoaiDangNhap,
            e.Account.VaiTro, e.Account.TrangThai);

    public Task<ReceptionPage<AdminEmployee>> List(AdminEmployeeQuery query, CancellationToken ct)
    {
        var role = query.VaiTro?.Trim();
        var workStatus = query.TrangThaiLamViec?.Trim();
        if (!string.IsNullOrEmpty(role) && !AuthService.Roles.Contains(role))
            throw Invalid("Vai trò tài khoản không hợp lệ.");
        if (!string.IsNullOrEmpty(workStatus) && workStatus is not ("DANG_LAM" or "NGHI_VIEC"))
            throw Invalid("Trạng thái làm việc không hợp lệ.");

        var employees = Employees;
        if (!string.IsNullOrEmpty(role)) employees = employees.Where(e => e.Account.VaiTro == role);
        if (!string.IsNullOrEmpty(workStatus)) employees = employees.Where(e => e.Profile.TrangThaiLamViec == workStatus);
        var word = ReceptionLookupService.SearchTerm(query.Q);
        if (word.Length != 0)
            employees = employees.Where(e => e.Profile.MaNV.ToUpper().Contains(word) || e.Profile.HoTen.ToUpper().Contains(word)
                || e.Account.MaTaiKhoan.ToUpper().Contains(word) || e.Account.TenDangNhap.ToUpper().Contains(word)
                || (e.Profile.Email != null && e.Profile.Email.ToUpper().Contains(word))
                || (e.Profile.SoDienThoai != null && e.Profile.SoDienThoai.Contains(word))
                || (e.Account.SoDienThoaiDangNhap != null && e.Account.SoDienThoaiDangNhap.Contains(word)));
        return ReceptionLookupService.ReadPage(employees.OrderBy(e => e.Profile.HoTen).ThenBy(e => e.Profile.MaNV)
            .Select(ToEmployee), query.Page, query.PageSize, ct);
    }

    public async Task<AdminEmployee> Detail(string id, CancellationToken ct)
    {
        CheckId(id);
        return await Employees.Where(e => e.Profile.MaNV == id).Select(ToEmployee).SingleOrDefaultAsync(ct)
            ?? throw Missing();
    }

    public async Task<AdminEmployeeRoleConditions> Conditions(string admin, string id, CancellationToken ct)
    {
        var employee = await Detail(id, ct);
        var reason = Ineligibility(admin, employee);
        var nextRole = reason != null ? null : employee.VaiTro == "LE_TAN" ? "QUAN_LY" : "LE_TAN";

        var now = (await reception.SqlNow(ct)).DateTime;
        var today = DateOnly.FromDateTime(now);
        var time = TimeOnly.FromDateTime(now);
        var assigned = shifts.Rows.Where(p => p.MaNV == employee.MaNV);
        var published = assigned.Where(p => p.ThoiDiemCongBo != null && p.ThoiDiemCongBo <= now);
        var current = await published.CountAsync(p => p.NgayLamViec == today && p.GioBatDau <= time && time < p.GioKetThuc, ct);
        var upcoming = await published.CountAsync(p => p.NgayLamViec > today ||
            (p.NgayLamViec == today && p.GioBatDau > time), ct);
        var pending = await db.StaffSwapRequests.CountAsync(r => r.TrangThai == "CHO_DUYET" &&
            (r.MaNVGui == employee.MaNV || r.MaNVDeXuatLucGui == employee.MaNV ||
             (r.MaNVGui == null && r.MaNVDeXuatLucGui == null &&
              assigned.Any(p => p.MaPhanCa == r.MaPhanCaHienTai || p.MaPhanCa == r.MaPhanCaDeXuat))), ct);
        return new(employee, nextRole, reason, current, upcoming, pending);
    }

    public async Task<AdminEmployee> ChangeRole(string admin, string id, AdminEmployeeRoleRequest request, CancellationToken ct)
    {
        CheckId(id);
        if ((request.VaiTroHienTai, request.VaiTroMoi) is not (("LE_TAN", "QUAN_LY") or ("QUAN_LY", "LE_TAN")))
            throw Invalid("Chỉ được chuyển đổi giữa vai trò lễ tân và quản lý.");

        try
        {
            await using var transaction = await db.Database.BeginTransactionAsync(ct);
            await db.Database.ExecuteSqlInterpolatedAsync($"""
                DECLARE @Admin varchar(20) = {admin}, @Employee varchar(20) = {id},
                    @Expected varchar(16) = {request.VaiTroHienTai}, @Next varchar(16) = {request.VaiTroMoi},
                    @Target varchar(20), @Role varchar(16), @WorkStatus varchar(16), @Version bigint;
                IF NOT EXISTS (
                    SELECT 1 FROM dbo.TAI_KHOAN WITH (HOLDLOCK)
                    WHERE MaTaiKhoan = @Admin AND VaiTro = 'QUAN_TRI' AND TrangThai = 'HOAT_DONG'
                )
                    THROW 51310, N'Cần quyền quản trị viên.', 1;

                SELECT @Target = t.MaTaiKhoan, @Role = t.VaiTro,
                    @WorkStatus = n.TrangThaiLamViec, @Version = t.PhienBaoMat
                FROM dbo.NHAN_VIEN n WITH (UPDLOCK, HOLDLOCK)
                JOIN dbo.TAI_KHOAN t WITH (UPDLOCK, HOLDLOCK) ON t.MaTaiKhoan = n.MaTaiKhoan
                WHERE n.MaNV = @Employee;

                IF @Target IS NULL THROW 51544, N'Không tìm thấy nhân viên có tài khoản liên kết.', 1;
                IF @Target = @Admin OR @Role NOT IN ('LE_TAN', 'QUAN_LY')
                    THROW 51545, N'Chỉ được đổi vai trò của nhân viên lễ tân hoặc quản lý khác.', 1;
                IF @WorkStatus <> 'DANG_LAM' OR @Role <> @Expected
                    THROW 51546, N'Vai trò hoặc trạng thái làm việc đã thay đổi. Hãy tải lại chi tiết.', 1;

                EXEC dbo.proc_PhanVaiTroNhanVien @MaQuanTri = @Admin, @MaNV = @Employee, @VaiTroMoi = @Next;
                IF NOT EXISTS (
                    SELECT 1 FROM dbo.TAI_KHOAN
                    WHERE MaTaiKhoan = @Target AND VaiTro = @Next AND PhienBaoMat > @Version
                )
                    THROW 51547, N'Cơ sở dữ liệu chưa bật thu hồi phiên khi đổi vai trò.', 1;
                """, ct);
            var updated = await Detail(id, ct);
            await transaction.CommitAsync(ct);
            return updated;
        }
        catch (SqlException e) when (e.Number == 51544)
        {
            throw Missing();
        }
        catch (SqlException e) when (e.Number is 51310 or 51545)
        {
            throw new AuthError(403, "FORBIDDEN", e.Message);
        }
        catch (SqlException e) when (e.Number is 51315 or 51546)
        {
            throw new AuthError(409, "EMPLOYEE_ROLE_CONFLICT", e.Message);
        }
        catch (SqlException e) when (e.Number == 51547)
        {
            throw new AuthError(503, "ROLE_REVOCATION_UNAVAILABLE", e.Message);
        }
    }

    private static string? Ineligibility(string admin, AdminEmployee employee)
    {
        if (string.Equals(admin, employee.MaTaiKhoan, StringComparison.OrdinalIgnoreCase))
            return "Không được thay đổi vai trò của chính mình.";
        if (employee.VaiTro is not ("LE_TAN" or "QUAN_LY"))
            return "Chỉ được chuyển đổi vai trò của lễ tân hoặc quản lý.";
        return employee.TrangThaiLamViec == "DANG_LAM" ? null : "Nhân viên phải đang làm việc.";
    }

    private static void CheckId(string id)
    {
        if (string.IsNullOrWhiteSpace(id) || id.Length > 20 || id != id.Trim() || id.Any(char.IsControl))
            throw Invalid("Mã nhân viên không hợp lệ.");
    }

    private static AuthError Invalid(string message) => new(400, "INVALID_REQUEST", message);
    private static AuthError Missing() => new(404, "EMPLOYEE_NOT_FOUND", "Không tìm thấy nhân viên có tài khoản liên kết.");
}
