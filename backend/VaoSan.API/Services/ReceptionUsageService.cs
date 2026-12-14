using System.Data;
using Microsoft.Data.SqlClient;
using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class ReceptionUsageService(VaoSanDbContext db, ReceptionService reception, ReceptionLookupService lookup)
{
    private const decimal MaxCourtCharge = 999999999999m;

    public async Task<ReceptionBookingDetail> CheckIn(string accountId, string id, CancellationToken ct)
    {
        CheckId(id);
        await using var transaction = await db.Database.BeginTransactionAsync(ct);
        var employee = await reception.ActiveEmployee(accountId, ct);
        await reception.LockCourtAndBooking(id, ct);
        var row = await ReadBooking(id, ct);
        var paid = row.TienCocYeuCau > 0 ? (await lookup.Billing(row.MaDatSan, ct))?.TienCocDaThu ?? 0m : 0m;
        var now = (await reception.SqlNow(ct, roundToStoredSecond: true)).DateTime;
        if (await lookup.CheckInBlocker(row, paid, now, ct) is { } blocker)
            throw Conflict(blocker.Code, blocker.Message);

        await Execute("""
            EXEC dbo.proc_NhanSan @MaDatSan=@MaDatSan, @MaNV=@MaNV
            """, ct, Code("@MaDatSan", id), Code("@MaNV", employee));
        var detail = await lookup.Booking(id, ct);
        await transaction.CommitAsync(ct);
        return detail;
    }

    public async Task<ReceptionExtensionOptions> Options(string accountId, string id, CancellationToken ct)
    {
        CheckId(id);
        await reception.ActiveEmployee(accountId, ct);
        var row = await ReadActive(id, ct);
        var now = (await reception.SqlNow(ct)).DateTime;
        var limit = await ExtensionLimit(row, ct);
        if (limit <= row.KetThucDat || limit <= now)
            return new(row.MaDatSan, row.TenSan, row.KetThucDat, row.TienSanDaChot, [],
                "Lịch đặt còn hiệu lực hoặc giới hạn cùng ngày đã chặn phần gia hạn.");
        List<DateTime> options;
        try
        {
            // Thêm mốc kết thúc bảng giá và mốc lịch kế tiếp để có lựa chọn dưới 15 phút.
            options = await db.Database.SqlQueryRaw<DateTime>("""
                SELECT DISTINCT candidate.KetThuc AS [Value]
                FROM (
                    SELECT DATEADD(minute, CASE WHEN step.Minutes <= DATEDIFF(minute, @KetThucCu, @GioGioiHan)
                                                THEN step.Minutes END, @KetThucCu) AS KetThuc
                    FROM (VALUES (0),(1),(2),(3),(4),(5),(6),(7),(8),(9)) tens(n)
                    CROSS JOIN (VALUES (0),(1),(2),(3),(4),(5),(6),(7),(8),(9)) ones(n)
                    CROSS APPLY (VALUES (15 * (10 * tens.n + ones.n + 1))) step(Minutes)
                    UNION ALL
                    SELECT @GioGioiHan
                    UNION ALL
                    SELECT DATEADD(second, DATEDIFF(second, CAST('00:00:00' AS time(0)), b.GioKetThuc),
                                   CONVERT(datetime2(0), CONVERT(date, @KetThucCu)))
                    FROM dbo.SAN s JOIN dbo.BANG_GIA_SAN b ON b.MaLoaiSan = s.MaLoaiSan
                    WHERE s.MaSan = @MaSan AND b.HieuLucTu <= CONVERT(date, @KetThucCu)
                        AND (b.HieuLucDen IS NULL OR b.HieuLucDen >= CONVERT(date, @KetThucCu))
                ) candidate
                CROSS APPLY dbo.func_TienSan(@MaSan, @KetThucCu, candidate.KetThuc) price
                WHERE candidate.KetThuc > @KetThucCu AND candidate.KetThuc > @BayGio
                    AND candidate.KetThuc <= @GioGioiHan AND price.TienSan > 0
                    AND price.TienSan <= @TienCoTheCong
                """, Code("@MaSan", row.MaSan), DateParam("@KetThucCu", row.KetThucDat),
                DateParam("@BayGio", now), DateParam("@GioGioiHan", limit),
                Money("@TienCoTheCong", MaxCourtCharge - row.TienSanDaChot))
                .OrderBy(end => end).ToListAsync(ct);
        }
        catch (SqlException error) when (error.Number == 8115)
        {
            return new(row.MaDatSan, row.TenSan, row.KetThucDat, row.TienSanDaChot, [],
                "Có mốc vượt giới hạn tiền sân. Hãy chọn giờ kết thúc gần hơn để kiểm tra.");
        }
        return new(row.MaDatSan, row.TenSan, row.KetThucDat, row.TienSanDaChot, options,
            options.Count == 0 ? "Chưa có mốc gợi ý đáp ứng lịch và bảng giá. Có thể kiểm tra một giờ khác cùng ngày." : null);
    }

    public async Task<ReceptionExtensionPreview> Preview(
        string accountId, string id, ReceptionExtensionPreviewRequest request, CancellationToken ct)
    {
        CheckId(id);
        var newEnd = LocalSecond(request.KetThucMoi);
        await reception.ActiveEmployee(accountId, ct);
        var row = await ReadActive(id, ct);
        return await PriceExtension(row, newEnd, ct);
    }

    public async Task<ReceptionBookingDetail> Extend(
        string accountId, string id, ReceptionExtendRequest request, CancellationToken ct)
    {
        CheckId(id);
        var oldEnd = LocalSecond(request.KetThucCu);
        var newEnd = LocalSecond(request.KetThucMoi);
        if (!ValidCharge(request.TienSanHienTai) || !ValidCharge(request.TienGiaHan))
            throw Invalid("Hãy lấy báo giá gia hạn trước khi xác nhận.");

        await using var transaction = await db.Database.BeginTransactionAsync(ct);
        await reception.ActiveEmployee(accountId, ct);
        await reception.LockCourtAndBooking(id, ct);
        var row = await ReadActive(id, ct);
        if (row.KetThucDat != oldEnd || row.TienSanDaChot != request.TienSanHienTai)
            throw Conflict("EXTENSION_QUOTE_CHANGED", "Phiếu đã thay đổi. Hãy tải lại giờ kết thúc và báo giá.");
        var preview = await PriceExtension(row, newEnd, ct);
        if (preview.TienGiaHan != request.TienGiaHan)
            throw Conflict("EXTENSION_QUOTE_CHANGED", "Tiền gia hạn đã thay đổi. Hãy kiểm tra lại báo giá.");

        await Execute("""
            EXEC dbo.proc_GiaHanSan @MaDatSan=@MaDatSan, @KetThucMoi=@KetThucMoi
            """, ct, Code("@MaDatSan", id), DateParam("@KetThucMoi", newEnd));
        var detail = await lookup.Booking(id, ct);
        if (detail.Booking.KetThucDat != newEnd || detail.TienSanDaChot != preview.TienSanSauGiaHan)
        {
            await transaction.RollbackAsync(ct);
            throw Conflict("EXTENSION_QUOTE_CHANGED", "Tiền gia hạn đã thay đổi. Hãy kiểm tra lại báo giá.");
        }

        await transaction.CommitAsync(ct);
        return detail;
    }

    public async Task<ReceptionBookingDetail> CheckOut(string accountId, string id, CancellationToken ct)
    {
        CheckId(id);
        await using var transaction = await db.Database.BeginTransactionAsync(ct);
        await reception.ActiveEmployee(accountId, ct);
        await reception.LockCourtAndBooking(id, ct);
        var row = await ReadBooking(id, ct);
        if (!IsInUse(row))
            throw Conflict("CHECK_OUT_UNAVAILABLE", "Phiếu không còn ở trạng thái đang sử dụng.");

        await Execute("EXEC dbo.proc_TraSan @MaDatSan=@MaDatSan", ct, Code("@MaDatSan", id));
        var detail = await lookup.Booking(id, ct);
        await transaction.CommitAsync(ct);
        return detail;
    }

    private async Task<ReceptionExtensionPreview> PriceExtension(
        ReceptionBookingView row, DateTime end, CancellationToken ct)
    {
        var now = (await reception.SqlNow(ct)).DateTime;
        if (end <= row.KetThucDat || end.Date != row.BatDauDat.Date)
            throw Invalid("Giờ kết thúc mới phải sau giờ kết thúc cũ và trong cùng ngày sử dụng.");
        if (end <= now)
            throw Conflict("EXTENSION_UNAVAILABLE", "Giờ kết thúc mới phải sau thời điểm hiện tại của sân.");

        if (end > await ExtensionLimit(row, ct))
            throw Conflict("EXTENSION_CONFLICT", "Phần gia hạn trùng một lịch đặt hoặc lượt giữ còn hiệu lực.");

        decimal? price;
        try
        {
            price = await db.Database.SqlQueryRaw<decimal?>("""
                SELECT TienSan AS [Value] FROM dbo.func_TienSan(@MaSan, @KetThucCu, @KetThucMoi)
                """, Code("@MaSan", row.MaSan), DateParam("@KetThucCu", row.KetThucDat),
                DateParam("@KetThucMoi", end)).SingleAsync(ct);
        }
        catch (SqlException error) when (error.Number == 8115)
        {
            throw Conflict("EXTENSION_PRICE_LIMIT", "Tiền gia hạn vượt giới hạn lưu của phiếu.");
        }
        if (price is not > 0)
            throw Conflict("EXTENSION_PRICE_UNAVAILABLE", "Chưa có bảng giá đủ cho toàn bộ phần gia hạn.");
        var total = row.TienSanDaChot + price.Value;
        if (total > MaxCourtCharge)
            throw Invalid("Tổng tiền sân sau gia hạn vượt giới hạn lưu của phiếu.");

        return new(row.KetThucDat, end, row.TienSanDaChot, price.Value, total);
    }

    private async Task<DateTime> ExtensionLimit(ReceptionBookingView row, CancellationToken ct)
    {
        var endOfDay = row.KetThucDat.Date.AddHours(23).AddMinutes(59).AddSeconds(59);
        var first = await db.ReceptionBookings.Where(b => b.MaSan == row.MaSan &&
            b.MaDatSan != row.MaDatSan && b.KetThucDat > row.KetThucDat && b.BatDauDat <= endOfDay &&
            (b.TrangThaiHienThi == "CHO_COC" || b.TrangThaiHienThi == "DA_XAC_NHAN" ||
             b.TrangThaiHienThi == "DANG_SU_DUNG" || b.TrangThaiHienThi == "CHO_TAT_TOAN" ||
             b.TrangThaiHienThi == "HOAN_TAT"))
            .MinAsync(b => (DateTime?)b.BatDauDat, ct);
        return first ?? endOfDay;
    }

    private async Task<ReceptionBookingView> ReadActive(string id, CancellationToken ct)
    {
        var row = await ReadBooking(id, ct);
        if (!IsInUse(row))
            throw Conflict("EXTENSION_UNAVAILABLE", "Chỉ gia hạn phiếu đang sử dụng và chưa trả sân.");
        if (!await lookup.CourtReady(row.MaSan, ct))
            throw Conflict("COURT_CLOSED", "Sân hiện không sẵn sàng để gia hạn.");
        return row;
    }

    private async Task<ReceptionBookingView> ReadBooking(string id, CancellationToken ct) =>
        await db.ReceptionBookings.SingleOrDefaultAsync(b => b.MaDatSan == id, ct)
        ?? throw new AuthError(404, "NOT_FOUND", "Không tìm thấy phiếu đặt sân.");

    private async Task Execute(string sql, CancellationToken ct, params object[] parameters)
    {
        try
        {
            await db.Database.ExecuteSqlRawAsync(sql, parameters, ct);
        }
        catch (SqlException error) when (error.Number is 51001 or 51002 or 51106 or 51107 or
            51108 or 51109 or 51110 or 51111 or 51210 or 51304 or 8115)
        {
            throw error.Number switch
            {
                51001 or 51106 => Conflict("COURT_CLOSED", "Sân hiện không sẵn sàng."),
                51002 => Conflict("COURT_UNAVAILABLE", "Khung giờ vừa trùng với một lượt đặt khác. Hãy tải lại lịch."),
                51107 => Conflict("COURT_OCCUPIED", "Sân còn lượt thuê chưa trả."),
                51108 => Conflict("CHECK_IN_UNAVAILABLE", "Phiếu chưa xác nhận, đã nhận sân hoặc đã hết giờ nhận."),
                51109 or 51110 => Conflict("EXTENSION_UNAVAILABLE", "Phiếu hoặc khung giờ đã thay đổi. Hãy tải lại."),
                51111 => Conflict("EXTENSION_PRICE_UNAVAILABLE", "Chưa có bảng giá hợp lệ cho phần gia hạn."),
                51210 => Conflict("CHECK_OUT_UNAVAILABLE", "Phiếu không còn ở trạng thái đang sử dụng."),
                8115 => Conflict("EXTENSION_PRICE_LIMIT", "Tiền sân sau gia hạn vượt giới hạn lưu của phiếu."),
                51304 => new AuthError(403, "EMPLOYEE_INACTIVE", "Lễ tân hiện không có quyền thao tác."),
                _ => throw new InvalidOperationException("Unhandled reception SQL error.", error)
            };
        }
    }

    private static bool IsInUse(ReceptionBookingView row) =>
        row.TrangThaiHienThi == "DANG_SU_DUNG" && row.GioNhanSanThucTe.HasValue && !row.GioTraSanThucTe.HasValue;

    private static bool ValidCharge(decimal? amount) =>
        amount is > 0 and <= MaxCourtCharge && decimal.Truncate(amount.Value) == amount.Value;

    private static DateTime LocalSecond(DateTime? input)
    {
        if (input is not { Kind: DateTimeKind.Unspecified } local || local.Ticks % TimeSpan.TicksPerSecond != 0)
            throw Invalid("Giờ gia hạn phải dùng giờ địa phương của sân, chính xác đến giây.");
        return local;
    }

    private static void CheckId(string id)
    {
        if (string.IsNullOrWhiteSpace(id) || id.Length > 20) throw Invalid("Mã phiếu không hợp lệ.");
    }

    private static SqlParameter Code(string name, string value) =>
        new(name, SqlDbType.VarChar, 20) { Value = value };

    private static SqlParameter DateParam(string name, DateTime value) =>
        new(name, SqlDbType.DateTime2) { Scale = 0, Value = value };

    private static SqlParameter Money(string name, decimal value) =>
        new(name, SqlDbType.Decimal) { Precision = 12, Scale = 0, Value = value };

    private static AuthError Invalid(string message) => new(400, "INVALID_REQUEST", message);
    private static AuthError Conflict(string code, string message) => new(409, code, message);
}
