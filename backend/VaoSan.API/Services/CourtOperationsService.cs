using System.Data;
using Microsoft.Data.SqlClient;
using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class CourtOperationsService(VaoSanDbContext db, ReceptionService reception, AuthService auth)
{
    public async Task<ReceptionList<ReceptionCourt>> List(DateTime? start, DateTime? end, CancellationToken ct)
    {
        if (start is null && end is null) return await reception.CourtStatus(ct);
        var now = await reception.SqlNow(ct);
        if (start is not { } from || end is not { } to || from <= now.DateTime || from >= to || from.Date != to.Date ||
            from.Kind != DateTimeKind.Unspecified || to.Kind != DateTimeKind.Unspecified ||
            from.Ticks % TimeSpan.TicksPerSecond != 0 || to.Ticks % TimeSpan.TicksPerSecond != 0)
            throw Invalid("Chọn giờ tương lai trong cùng ngày, theo giờ địa phương của sân.");

        var courts = await reception.CourtStatus(now, null, ct);
        var available = await db.Database.SqlQuery<string>($"""
            SELECT MaSan AS [Value] FROM dbo.func_TimSanTrong(NULL, {from}, {to})
            """).ToListAsync(ct);
        var ids = available.ToHashSet(StringComparer.OrdinalIgnoreCase);
        return new(courts.Clock, courts.Items.Where(c => c.TrangThaiVanHanh == "SAN_SANG" && ids.Contains(c.MaSan)).ToList());
    }

    public async Task<ReceptionCourtDetail> Detail(UserResponse actor, string id, DateOnly? day, int page, int pageSize,
        CancellationToken ct)
    {
        CheckId(id);
        if (actor.VaiTro == "QUAN_LY") await auth.RequireActiveManager(actor.MaTaiKhoan, ct);
        if (actor.VaiTro == "QUAN_TRI") await RequireActiveAdmin(actor.MaTaiKhoan, ct);
        var now = await reception.SqlNow(ct, roundToStoredSecond: true);
        var current = now.DateTime;
        var date = day ?? DateOnly.FromDateTime(current);
        if (date == DateOnly.MaxValue) throw Invalid("Ngày xem lịch không hợp lệ.");
        var start = date.ToDateTime(TimeOnly.MinValue);
        var end = start.AddDays(1);

        var courts = await reception.CourtStatus(now, id, ct);
        var court = courts.Items.SingleOrDefault() ?? throw Missing();
        var bookings = db.ReceptionBookings.Where(b => b.MaSan == court.MaSan);
        // Cùng điều kiện với proc_DoiTrangThaiSan, kể cả lượt đã quá giờ mà chưa trả.
        var blockers = bookings.Where(b =>
            (b.GioNhanSanThucTe != null && b.GioTraSanThucTe == null) ||
            (b.KetThucDat > current &&
                (b.TrangThai == "DA_XAC_NHAN" || b.TrangThai == "DANG_SU_DUNG" || b.TrangThai == "CHO_TAT_TOAN" ||
                    (b.TrangThai == "CHO_COC" && b.HanGiuCho > current))));
        var blockerPage = await ReceptionLookupService.ReadPage(blockers
            .OrderByDescending(b => b.GioNhanSanThucTe != null && b.GioTraSanThucTe == null)
            .ThenBy(b => b.BatDauDat).ThenBy(b => b.MaDatSan), page, pageSize, ct);
        var canClose = page == 1 ? blockerPage.Items.Count == 0 : !await blockers.AnyAsync(ct);
        var schedule = await bookings.Where(b => b.BatDauDat < end && b.KetThucDat > start)
            .OrderBy(b => b.BatDauDat).ThenBy(b => b.MaDatSan).ToListAsync(ct);

        return new(courts.Clock, court, date, canClose,
            new(blockerPage.Items.Select(b => ReceptionService.ToBooking(b, now.Offset)).ToList(), page, pageSize, blockerPage.HasMore),
            schedule.Select(b => ReceptionService.ToBooking(b, now.Offset)).ToList());
    }

    public async Task<ReceptionCourt> Change(UserResponse actor, string id, ChangeCourtStatusRequest request,
        CancellationToken ct)
    {
        CheckId(id);
        if (request.TrangThaiHienTai is not ("SAN_SANG" or "BAO_TRI" or "TAM_DONG") ||
            request.TrangThaiMoi is not ("SAN_SANG" or "BAO_TRI" or "TAM_DONG"))
            throw Invalid("Trạng thái vận hành không hợp lệ.");
        if (request.TrangThaiMoi == request.TrangThaiHienTai)
            throw Invalid("Chọn trạng thái khác trạng thái hiện tại.");
        var reason = request.LyDo?.Trim();
        if (reason is null || reason.Length is < 1 or > 250)
            throw Invalid("Nhập lý do từ 1 đến 250 ký tự.");

        await using var transaction = await db.Database.BeginTransactionAsync(ct);
        try
        {
            var account = actor.MaTaiKhoan;
            switch (actor.VaiTro)
            {
                case "LE_TAN":
                    await reception.ActiveEmployee(account, ct);
                    break;
                case "QUAN_LY":
                    await auth.RequireActiveManager(account, ct);
                    break;
                case "QUAN_TRI":
                    await RequireActiveAdmin(account, ct);
                    break;
                default:
                    throw new AuthError(403, "COURT_STATUS_FORBIDDEN", "Tài khoản hiện không có quyền đổi trạng thái sân.");
            }
            var current = await db.Database.SqlQuery<string>($"""
                SELECT TrangThaiVanHanh AS [Value] FROM dbo.SAN WITH (UPDLOCK,HOLDLOCK)
                WHERE MaSan = CONVERT(varchar(20), {id})
                """).SingleOrDefaultAsync(ct) ?? throw Missing();
            if (current != request.TrangThaiHienTai)
                throw new AuthError(409, "COURT_STATUS_CHANGED", "Trạng thái sân đã thay đổi. Hãy kiểm tra lại trước khi xác nhận.");

            await db.Database.ExecuteSqlRawAsync("""
                EXEC dbo.proc_DoiTrangThaiSan @MaSan=@MaSan, @TrangThaiMoi=@TrangThaiMoi,
                    @MaTaiKhoan=@MaTaiKhoan, @LyDo=@LyDo
                """, new object[]
                {
                    new SqlParameter("@MaSan", SqlDbType.VarChar, 20) { Value = id },
                    new SqlParameter("@TrangThaiMoi", SqlDbType.VarChar, 12) { Value = request.TrangThaiMoi },
                    new SqlParameter("@MaTaiKhoan", SqlDbType.VarChar, 20) { Value = account },
                    new SqlParameter("@LyDo", SqlDbType.NVarChar, 250) { Value = reason }
                }, ct);
            var courts = await reception.CourtStatus(await reception.SqlNow(ct), id, ct);
            var changed = courts.Items.Single();
            await transaction.CommitAsync(ct);
            return changed;
        }
        catch (SqlException e) when (e.Number is 51115 or 51116 or 1205)
        {
            throw e.Number switch
            {
                51115 => new AuthError(403, "COURT_STATUS_FORBIDDEN", "Tài khoản hiện không có quyền đổi trạng thái sân."),
                51116 => new AuthError(409, "COURT_HAS_BOOKINGS",
                    "Sân còn lịch hiệu lực hoặc khách chưa trả sân. Hãy xem danh sách phiếu đang chặn."),
                _ => new AuthError(409, "COURT_STATUS_CHANGED", "Dữ liệu sân đang thay đổi. Hãy tải lại rồi kiểm tra lại.")
            };
        }
    }

    private async Task RequireActiveAdmin(string account, CancellationToken ct)
    {
        if (!await db.TaiKhoan.AnyAsync(t => t.MaTaiKhoan == account && t.VaiTro == "QUAN_TRI"
            && t.TrangThai == AuthService.Active, ct))
            throw new AuthError(403, "COURT_STATUS_FORBIDDEN", "Tài khoản quản trị cần đang hoạt động.");
    }

    private static void CheckId(string id)
    {
        if (string.IsNullOrWhiteSpace(id) || id.Length > 20) throw Invalid("Mã sân không hợp lệ.");
    }

    private static AuthError Missing() => new(404, "COURT_NOT_FOUND", "Không tìm thấy sân.");
    private static AuthError Invalid(string message) => new(400, "INVALID_REQUEST", message);
}
