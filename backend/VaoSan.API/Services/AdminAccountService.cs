using Microsoft.Data.SqlClient;
using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class AdminAccountService(VaoSanDbContext db)
{
    public Task<ReceptionPage<AdminAccountItem>> List(AdminAccountQuery query, CancellationToken ct)
    {
        var role = query.VaiTro?.Trim();
        var status = query.TrangThai?.Trim();
        if (role is { Length: > 0 } && !AuthService.Roles.Contains(role))
            throw Invalid("Vai trò tài khoản không hợp lệ.");
        if (status is { Length: > 0 } && status is not ("CHO_DUYET" or "HOAT_DONG" or "TU_CHOI" or "KHOA"))
            throw Invalid("Trạng thái tài khoản không hợp lệ.");

        var word = ReceptionLookupService.SearchTerm(query.Q);
        var accounts = db.TaiKhoan.AsNoTracking();
        if (!string.IsNullOrEmpty(role)) accounts = accounts.Where(a => a.VaiTro == role);
        if (!string.IsNullOrEmpty(status)) accounts = accounts.Where(a => a.TrangThai == status);
        if (word.Length != 0)
            accounts = accounts.Where(a => a.MaTaiKhoan.ToUpper().Contains(word) || a.TenDangNhap.ToUpper().Contains(word)
                || (a.SoDienThoaiDangNhap != null && a.SoDienThoaiDangNhap.Contains(word))
                || (a.KhachHang != null && (a.KhachHang.HoTen.ToUpper().Contains(word) || a.KhachHang.SoDienThoai.Contains(word)))
                || (a.NhanVien != null && (a.NhanVien.HoTen.ToUpper().Contains(word)
                    || (a.NhanVien.SoDienThoai != null && a.NhanVien.SoDienThoai.Contains(word)))));

        var items = accounts.OrderBy(a => a.MaTaiKhoan)
            .Select(a => new AdminAccountItem(a.MaTaiKhoan,
                a.KhachHang != null && (a.VaiTro == AuthService.Customer || a.NhanVien == null) ? a.KhachHang.HoTen : a.NhanVien == null ? null : a.NhanVien.HoTen,
                a.TenDangNhap, a.SoDienThoaiDangNhap,
                a.KhachHang != null && (a.VaiTro == AuthService.Customer || a.NhanVien == null) ? a.KhachHang.Email : a.NhanVien == null ? null : a.NhanVien.Email,
                a.VaiTro, a.TrangThai));
        return ReceptionLookupService.ReadPage(items, query.Page, query.PageSize, ct);
    }

    public async Task<AdminAccountSummary> Summary(CancellationToken ct)
    {
        var counts = await db.TaiKhoan.AsNoTracking().GroupBy(a => a.TrangThai)
            .Select(group => new { Status = group.Key, Count = group.Count() }).ToDictionaryAsync(x => x.Status, x => x.Count, ct);
        return new(counts.Values.Sum(), counts.GetValueOrDefault("CHO_DUYET"), counts.GetValueOrDefault("HOAT_DONG"),
            counts.GetValueOrDefault("TU_CHOI"), counts.GetValueOrDefault("KHOA"));
    }

    public async Task<AdminAccountDetail> Detail(string id, CancellationToken ct)
    {
        CheckId(id);
        var detail = await db.TaiKhoan.AsNoTracking().Where(a => a.MaTaiKhoan == id)
            .Select(a => new AdminAccountDetail(
                new AdminAccountItem(a.MaTaiKhoan,
                    a.KhachHang != null && (a.VaiTro == AuthService.Customer || a.NhanVien == null) ? a.KhachHang.HoTen : a.NhanVien == null ? null : a.NhanVien.HoTen,
                    a.TenDangNhap, a.SoDienThoaiDangNhap,
                    a.KhachHang != null && (a.VaiTro == AuthService.Customer || a.NhanVien == null) ? a.KhachHang.Email : a.NhanVien == null ? null : a.NhanVien.Email,
                    a.VaiTro, a.TrangThai),
                a.KhachHang == null ? null : new AdminCustomerProfile(a.KhachHang.MaKH, a.KhachHang.HoTen,
                    a.KhachHang.SoDienThoai, a.KhachHang.Email, a.KhachHang.DiaChi, a.KhachHang.TrangThaiVNeID),
                a.NhanVien == null ? null : new AdminEmployeeProfile(a.NhanVien.MaNV, a.NhanVien.HoTen,
                    a.NhanVien.SoDienThoai, a.NhanVien.Email, a.NhanVien.DiaChi, a.NhanVien.ChucVu,
                    a.NhanVien.NgayVaoLam, a.NhanVien.TrangThaiLamViec))).SingleOrDefaultAsync(ct);
        return detail ?? throw Missing();
    }

    public async Task<AdminAccountDetail> ChangeStatus(string admin, string id, AdminAccountStatusRequest request,
        CancellationToken ct)
    {
        CheckId(id);
        if ((request.TrangThaiHienTai, request.TrangThaiMoi) is not
            (("CHO_DUYET", "HOAT_DONG" or "TU_CHOI") or ("HOAT_DONG", "KHOA") or ("KHOA", "HOAT_DONG")))
            throw Invalid("Chuyển trạng thái tài khoản không hợp lệ.");

        try
        {
            await using var transaction = await db.Database.BeginTransactionAsync(ct);
            await db.Database.ExecuteSqlInterpolatedAsync($"""
                DECLARE @Admin varchar(20) = {admin}, @Target varchar(20) = {id},
                    @Expected varchar(12) = {request.TrangThaiHienTai}, @Next varchar(12) = {request.TrangThaiMoi},
                    @Role varchar(16), @Status varchar(12);
                IF NOT EXISTS (
                    SELECT 1 FROM dbo.TAI_KHOAN WITH (HOLDLOCK)
                    WHERE MaTaiKhoan = @Admin AND VaiTro = 'QUAN_TRI' AND TrangThai = 'HOAT_DONG'
                )
                    THROW 51310, N'Cần quyền quản trị viên.', 1;
                SELECT @Role = VaiTro, @Status = TrangThai FROM dbo.TAI_KHOAN WITH (UPDLOCK, HOLDLOCK)
                WHERE MaTaiKhoan = @Target;
                IF @Role IS NULL THROW 51541, N'Không tìm thấy tài khoản.', 1;
                IF @Target = @Admin OR @Role = 'QUAN_TRI'
                    THROW 51542, N'Không được đổi trạng thái tài khoản quản trị viên.', 1;
                IF @Status <> @Expected
                    THROW 51311, N'Trạng thái tài khoản đã thay đổi. Hãy tải lại chi tiết.', 1;
                EXEC dbo.proc_DoiTrangThaiTaiKhoan @MaQuanTri = @Admin, @MaTaiKhoan = @Target, @TrangThaiMoi = @Next;
                """, ct);
            var detail = await Detail(id, ct);
            await transaction.CommitAsync(ct);
            return detail;
        }
        catch (SqlException e) when (e.Number == 51541)
        {
            throw Missing();
        }
        catch (SqlException e) when (e.Number is 51310 or 51542)
        {
            throw new AuthError(403, "FORBIDDEN", e.Message);
        }
        catch (SqlException e) when (e.Number == 51311)
        {
            throw new AuthError(409, "ACCOUNT_STATUS_CONFLICT", e.Message);
        }
    }

    private static void CheckId(string id)
    {
        if (string.IsNullOrWhiteSpace(id) || id.Length > 20 || id != id.Trim() || id.Any(char.IsControl))
            throw Invalid("Mã tài khoản không hợp lệ.");
    }

    private static AuthError Missing() => new(404, "ACCOUNT_NOT_FOUND", "Không tìm thấy tài khoản.");
    private static AuthError Invalid(string message) => new(400, "INVALID_REQUEST", message);
}
