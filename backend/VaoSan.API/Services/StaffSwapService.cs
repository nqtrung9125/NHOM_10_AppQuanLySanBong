using System.Data;
using Microsoft.Data.SqlClient;
using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class StaffSwapService(VaoSanDbContext db, ReceptionService reception, StaffShiftService shifts)
{
    public async Task<ReceptionSwapOptions> Options(string accountId, string id, int page, int pageSize, CancellationToken ct)
    {
        CheckId(id);
        var employee = await reception.ActiveEmployee(accountId, ct);
        var now = (await reception.SqlNow(ct)).DateTime;
        var source = await Source(employee, id, now, ct);
        var options = await ReceptionLookupService.ReadPage(Eligible(source.MaPhanCa, employee)
            .OrderBy(s => s.NgayLamViec).ThenBy(s => s.GioBatDau).ThenBy(s => s.MaPhanCa)
            .Select(s => new ReceptionShiftSlot(s.MaPhanCa, s.NgayLamViec, s.TenCa, s.GioBatDau, s.GioKetThuc, s.Quay)),
            page, pageSize, ct);
        return new(StaffShiftService.Slot(source), options);
    }

    public async Task<ReceptionSwapDetail> Create(string accountId, ReceptionSwapRequest request, CancellationToken ct)
    {
        var sourceId = CheckId(request.MaPhanCaHienTai);
        var targetId = CheckId(request.MaPhanCaDeXuat);
        if (string.Equals(sourceId, targetId, StringComparison.OrdinalIgnoreCase))
            throw Invalid("Chọn hai phân ca khác nhau.");
        var reason = request.LyDo?.Trim();
        if (reason is null || reason.Length is < 1 or > 250)
            throw Invalid("Lý do phải có từ 1 đến 250 ký tự.");

        await using var transaction = await db.Database.BeginTransactionAsync(IsolationLevel.Serializable, ct);
        var employee = await reception.ActiveEmployee(accountId, ct);
        var now = (await reception.SqlNow(ct)).DateTime;
        var source = await Source(employee, sourceId, now, ct);
        var target = await Eligible(source.MaPhanCa, employee).SingleOrDefaultAsync(p => p.MaPhanCa == targetId, ct)
            ?? throw Conflict("SWAP_TARGET_UNAVAILABLE", "Ca đề xuất không còn phù hợp. Hãy tải lại các ca có thể đổi.");
        var submittedAt = (await reception.SqlNow(ct)).DateTime;
        var requestRow = new StaffSwapRequest
        {
            MaPhanCaHienTai = source.MaPhanCa, MaPhanCaDeXuat = target.MaPhanCa,
            MaNVGui = employee, MaNVDeXuatLucGui = target.MaNV, LyDo = reason, ThoiDiemGui = submittedAt
        };
        db.StaffSwapRequests.Add(requestRow);
        try
        {
            await db.SaveChangesAsync(ct);
            var checkedAt = (await reception.SqlNow(ct)).DateTime;
            if (source.NgayLamViec.ToDateTime(source.GioBatDau) <= checkedAt ||
                target.NgayLamViec.ToDateTime(target.GioBatDau) <= checkedAt)
                throw Conflict("SWAP_SHIFT_STARTED", "Một trong hai ca đã bắt đầu trong lúc gửi. Hãy tải lại lịch.");
            await transaction.CommitAsync(ct);
        }
        catch (DbUpdateException ex) when (ex.InnerException is SqlException { Number: 2601 or 2627 })
        {
            throw Conflict("SWAP_PENDING", "Ca đã có yêu cầu chờ duyệt. Hãy tải lại lịch.");
        }
        return new(requestRow.MaYeuCau, StaffShiftService.Slot(source), StaffShiftService.Slot(target),
            requestRow.LyDo, requestRow.ThoiDiemGui, requestRow.TrangThai, null);
    }

    public async Task<ReceptionPage<ReceptionSwapDetail>> Mine(string accountId, int page, int pageSize, CancellationToken ct)
    {
        var employee = await reception.ActiveEmployee(accountId, ct);
        return await ReceptionLookupService.ReadPage(History(employee), page, pageSize, ct);
    }

    public async Task<ReceptionSwapDetail> Detail(string accountId, string id, CancellationToken ct)
    {
        CheckId(id);
        var employee = await reception.ActiveEmployee(accountId, ct);
        return await History(employee, id).SingleOrDefaultAsync(ct)
            ?? throw new AuthError(404, "NOT_FOUND", "Không tìm thấy yêu cầu đổi ca của bạn.");
    }

    private IQueryable<ReceptionSwapDetail> History(string employee, string? id = null) =>
        from r in db.StaffSwapRequests.AsNoTracking()
        where r.MaNVGui == employee && (id == null || r.MaYeuCau == id)
        join a in shifts.Rows on r.MaPhanCaHienTai equals a.MaPhanCa
        join b in shifts.Rows on r.MaPhanCaDeXuat equals b.MaPhanCa
        orderby r.ThoiDiemGui descending, r.MaYeuCau
        select new ReceptionSwapDetail(r.MaYeuCau,
            new ReceptionShiftSlot(a.MaPhanCa, a.NgayLamViec, a.TenCa, a.GioBatDau, a.GioKetThuc, a.Quay),
            new ReceptionShiftSlot(b.MaPhanCa, b.NgayLamViec, b.TenCa, b.GioBatDau, b.GioKetThuc, b.Quay),
            r.LyDo, r.ThoiDiemGui, r.TrangThai,
            db.NhanVien.Where(n => n.MaNV == r.MaNVDuyet).Select(n => n.HoTen).FirstOrDefault());

    private async Task<StaffShiftRow> Source(string employee, string id, DateTime now, CancellationToken ct)
    {
        var row = await shifts.Rows.SingleOrDefaultAsync(p => p.MaNV == employee && p.MaPhanCa == id &&
            p.ThoiDiemCongBo != null && p.ThoiDiemCongBo <= now, ct)
            ?? throw new AuthError(404, "NOT_FOUND", "Không tìm thấy phân ca đã công bố của bạn.");
        if (row.NgayLamViec.ToDateTime(row.GioBatDau) <= now)
            throw Conflict("SWAP_SOURCE_UNAVAILABLE", "Chỉ đề nghị đổi ca đã công bố và chưa bắt đầu.");
        if (await db.StaffSwapRequests.AnyAsync(r => r.TrangThai == "CHO_DUYET" &&
            (r.MaPhanCaHienTai == row.MaPhanCa || r.MaPhanCaDeXuat == row.MaPhanCa), ct))
            throw Conflict("SWAP_PENDING", "Ca đã tham gia một yêu cầu chờ duyệt.");
        return row;
    }

    private IQueryable<StaffShiftRow> Eligible(string source, string employee) => db.Database.SqlQuery<StaffShiftRow>($"""
        SELECT b.MaPhanCa, b.MaNV, b.MaCa, b.NgayLamViec, cb.TenCa, cb.GioBatDau, cb.GioKetThuc,
               b.Quay, b.ThoiDiemCongBo
        FROM dbo.PHAN_CA a JOIN dbo.CA_LAM_VIEC ca ON ca.MaCa = a.MaCa
        CROSS JOIN dbo.PHAN_CA b
        JOIN dbo.CA_LAM_VIEC cb ON cb.MaCa = b.MaCa
        JOIN dbo.NHAN_VIEN n ON n.MaNV = b.MaNV
        JOIN dbo.TAI_KHOAN t ON t.MaTaiKhoan = n.MaTaiKhoan
        CROSS APPLY (SELECT SYSDATETIME() AS Luc) clock
        WHERE a.MaPhanCa = CONVERT(varchar(20), {source}) AND a.MaNV = CONVERT(varchar(20), {employee})
          AND b.MaPhanCa <> a.MaPhanCa AND b.MaNV <> a.MaNV
          AND n.TrangThaiLamViec = 'DANG_LAM' AND t.TrangThai = 'HOAT_DONG' AND t.VaiTro = 'LE_TAN'
          AND a.ThoiDiemCongBo <= clock.Luc AND b.ThoiDiemCongBo <= clock.Luc
          AND (a.NgayLamViec > CONVERT(date, clock.Luc)
               OR (a.NgayLamViec = CONVERT(date, clock.Luc) AND ca.GioBatDau > CONVERT(time(7), clock.Luc)))
          AND (b.NgayLamViec > CONVERT(date, clock.Luc)
               OR (b.NgayLamViec = CONVERT(date, clock.Luc) AND cb.GioBatDau > CONVERT(time(7), clock.Luc)))
          AND NOT EXISTS (
              SELECT 1 FROM dbo.YEU_CAU_DOI_CA r WHERE r.TrangThai = 'CHO_DUYET'
                AND (r.MaPhanCaHienTai IN (a.MaPhanCa, b.MaPhanCa)
                  OR r.MaPhanCaDeXuat IN (a.MaPhanCa, b.MaPhanCa))
          )
          AND NOT EXISTS (
              SELECT 1 FROM dbo.PHAN_CA p JOIN dbo.CA_LAM_VIEC c ON c.MaCa = p.MaCa
              WHERE p.MaPhanCa NOT IN (a.MaPhanCa, b.MaPhanCa) AND (
                  (p.MaNV = a.MaNV AND p.NgayLamViec = b.NgayLamViec
                   AND c.GioBatDau < cb.GioKetThuc AND cb.GioBatDau < c.GioKetThuc)
                  OR (p.MaNV = b.MaNV AND p.NgayLamViec = a.NgayLamViec
                      AND c.GioBatDau < ca.GioKetThuc AND ca.GioBatDau < c.GioKetThuc)
              )
          )
        """);

    private static string CheckId(string? id) =>
        !string.IsNullOrWhiteSpace(id) && id.Length <= 20 ? id : throw Invalid("Mã phân ca hoặc yêu cầu không hợp lệ.");

    private static AuthError Invalid(string message) => new(400, "INVALID_REQUEST", message);
    private static AuthError Conflict(string code, string message) => new(409, code, message);
}
