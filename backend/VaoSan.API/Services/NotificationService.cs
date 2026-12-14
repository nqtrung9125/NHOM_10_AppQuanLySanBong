using Microsoft.Data.SqlClient;
using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class NotificationService(VaoSanDbContext db)
{
    internal Task<int> Publish(string account, string eventType, string objectId, string message, CancellationToken ct) =>
        db.Database.ExecuteSqlInterpolatedAsync($"""
            DECLARE @account varchar(20) = {account}, @type varchar(24) = {eventType}, @id varchar(20) = {objectId};
            INSERT dbo.THONG_BAO (MaTaiKhoanNhan, LoaiSuKien, MaDoiTuong, NoiDung)
            SELECT @account, @type, @id, {message}
            WHERE NOT EXISTS (SELECT 1 FROM dbo.THONG_BAO WITH (UPDLOCK, HOLDLOCK)
                WHERE MaTaiKhoanNhan = @account AND LoaiSuKien = @type AND MaDoiTuong = @id)
            """, ct);

    private IQueryable<NotificationRow> ForAccount(string account) =>
        db.Notifications.AsNoTracking().Where(n => n.MaTaiKhoanNhan == account);

    public Task<ReceptionPage<NotificationItem>> List(string account, bool unread, int page, int size, CancellationToken ct)
    {
        var query = ForAccount(account);
        if (unread) query = query.Where(n => n.ThoiDiemDoc == null);
        var refunds = db.Database.SqlQueryRaw<string>("""
            SELECT MaThanhToan AS [Value] FROM dbo.THANH_TOAN WHERE LoaiThanhToan = 'HOAN_COC'
            """);
        return ReceptionLookupService.ReadPage(query.OrderByDescending(n => n.ThoiDiemGui).ThenByDescending(n => n.MaThongBao)
            .Select(n => new NotificationItem(n.MaThongBao, n.NoiDung, n.ThoiDiemGui, n.ThoiDiemDoc, n.LoaiSuKien,
                (n.LoaiSuKien == "YEU_CAU_HOAN_COC" && !refunds.Any(p => p == n.MaDoiTuong))
                || (n.LoaiSuKien == "YEU_CAU_DOI_CA" && !db.StaffSwapRequests.Any(r => r.MaYeuCau == n.MaDoiTuong))
                    ? null : n.MaDoiTuong)), page, size, ct);
    }

    public Task<int> UnreadCount(string account, CancellationToken ct) =>
        ForAccount(account).CountAsync(n => n.ThoiDiemDoc == null, ct);

    public async Task Read(string account, string id, CancellationToken ct)
    {
        if (string.IsNullOrWhiteSpace(id) || id.Length > 20)
            throw new AuthError(400, "INVALID_REQUEST", "Mã thông báo không hợp lệ.");
        try
        {
            await db.Database.ExecuteSqlInterpolatedAsync($"""
                EXEC dbo.proc_DocThongBao @MaTaiKhoan={account}, @MaThongBao={id}
                """, ct);
        }
        catch (SqlException e) when (e.Number == 51309)
        {
            throw new AuthError(404, "NOTIFICATION_NOT_FOUND", "Không tìm thấy thông báo.");
        }
    }

    public Task<int> ReadAll(string account, CancellationToken ct) => db.Database.ExecuteSqlInterpolatedAsync($"""
        DECLARE @now datetime2(0) = SYSDATETIME();
        UPDATE dbo.THONG_BAO SET ThoiDiemDoc = CASE WHEN ThoiDiemGui > @now THEN ThoiDiemGui ELSE @now END
        WHERE MaTaiKhoanNhan = CONVERT(varchar(20), {account}) AND ThoiDiemDoc IS NULL
        """, ct);
}
