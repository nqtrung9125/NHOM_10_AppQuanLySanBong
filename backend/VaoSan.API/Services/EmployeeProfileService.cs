using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class EmployeeProfileService(VaoSanDbContext db, StaffShiftService shifts)
{
    private IQueryable<TaiKhoan> Account(UserResponse account) =>
        db.TaiKhoan.Where(user => user.MaTaiKhoan == account.MaTaiKhoan && user.TrangThai == AuthService.Active
            && user.VaiTro == account.VaiTro && (user.VaiTro == "LE_TAN" || user.VaiTro == "QUAN_LY" || user.VaiTro == "QUAN_TRI"));

    public async Task<EmployeeProfile> Get(UserResponse account, CancellationToken ct)
    {
        var query = from e in db.NhanVien
                    join user in Account(account) on e.MaTaiKhoan equals user.MaTaiKhoan
                    select new EmployeeProfile(e.MaNV, e.HoTen, e.SoDienThoai, e.Email,
                        e.DiaChi, user.VaiTro, e.ChucVu, e.NgayVaoLam, e.TrangThaiLamViec, null);
        var data = await query.SingleOrDefaultAsync(ct)
            ?? throw Missing();
        return data.VaiTro == "LE_TAN" && data.TrangThaiLamViec == "DANG_LAM"
            ? data with { CaDangTruc = await shifts.CurrentSlot(data.MaNV, lockAssignment: false, ct) }
            : data;
    }

    public async Task<EmployeeProfile> Update(UserResponse account, EmployeeContactRequest request, CancellationToken ct)
    {
        var email = AuthService.NormalizeEmail(request.Email);
        var address = request.DiaChi?.Trim();
        if (address is { Length: > 250 } || address?.Any(char.IsControl) == true)
            throw new AuthError(400, "INVALID_ADDRESS", "Địa chỉ tối đa 250 ký tự và không chứa ký tự điều khiển.");
        if (address == "") address = null;

        await using var transaction = await db.Database.BeginTransactionAsync(ct);
        var users = Account(account);
        var changed = await db.NhanVien.Where(e => users.Any(user => user.MaTaiKhoan == e.MaTaiKhoan))
            .ExecuteUpdateAsync(e => e.SetProperty(n => n.Email, email).SetProperty(n => n.DiaChi, address), ct);
        if (changed != 1) throw Missing();
        var data = await Get(account, ct);
        await transaction.CommitAsync(ct);
        return data;
    }

    private static AuthError Missing() => new(404, "EMPLOYEE_NOT_FOUND", "Không tìm thấy hồ sơ nhân viên của tài khoản.");
}
