using System.Data;
using Microsoft.Data.SqlClient;
using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class ReceptionHoldService(VaoSanDbContext db, ReceptionService reception)
{
    public async Task<ReceptionHoldQuote> Quote(string accountId, ReceptionQuoteRequest request, CancellationToken ct)
    {
        var (customer, court, start, end) = Slot(request);
        await reception.ActiveEmployee(accountId, ct);
        if (!await db.KhachHang.AsNoTracking().AnyAsync(c => c.MaKH == customer, ct))
            throw new AuthError(404, "CUSTOMER_NOT_FOUND", "Không tìm thấy khách hàng.");
        return await QuoteSlot(court, start, end, ct);
    }

    internal async Task<ReceptionHoldQuote> QuoteSlot(string court, DateTime start, DateTime end, CancellationToken ct)
    {
        var now = await reception.SqlNow(ct);
        if (start <= now.DateTime) throw Invalid("Giờ bắt đầu phải sau giờ hiện tại của sân.");

        var available = await db.Database.SqlQueryRaw<ReceptionHoldQuoteRow>("""
            SELECT s.MaSan, s.TenSan, s.TenMon, s.TienSan AS TienSanDaChot,
                   CONVERT(decimal(12,0), ROUND(s.TienSan * 0.30, 0)) AS TienCocYeuCau
            FROM dbo.func_TimSanTrong(NULL, @BatDau, @KetThuc) s
            WHERE s.MaSan = @MaSan
            """, Code("@MaSan", court), DateParam("@BatDau", start), DateParam("@KetThuc", end))
            .SingleOrDefaultAsync(ct);
        if (available is null)
        {
            var operational = await db.ReceptionCourts.AnyAsync(
                c => c.MaSan == court && c.TrangThaiVanHanh == "SAN_SANG", ct);
            if (!operational) throw Conflict("COURT_CLOSED", "Sân hiện không nhận đặt lịch.");
            var price = await db.Database.SqlQueryRaw<decimal?>("""
                SELECT TienSan AS [Value] FROM dbo.func_TienSan(@MaSan, @BatDau, @KetThuc)
                """, Code("@MaSan", court), DateParam("@BatDau", start), DateParam("@KetThuc", end))
                .SingleOrDefaultAsync(ct);
            if (price is null or <= 0) throw Conflict("PRICE_UNAVAILABLE", "Khung giờ chưa có đủ bảng giá.");
            throw Conflict("COURT_UNAVAILABLE", "Sân không còn trống hoặc khung giờ đã bắt đầu.");
        }
        if (available.TienSanDaChot is not { } amount || available.TienCocYeuCau is not > 0)
            throw Conflict("PRICE_UNAVAILABLE", "Khung giờ chưa có mức giá và tiền cọc hợp lệ.");
        return new(available.MaSan, available.TenSan, available.TenMon, amount, available.TienCocYeuCau.Value);
    }

    public async Task<ReceptionHoldStatus> Hold(string accountId, ReceptionHoldRequest request, CancellationToken ct)
    {
        var (customer, court, start, end) = Slot(request.Slot);
        if (!ValidMoney(request.TienSanDaChot) || !ValidMoney(request.TienCocYeuCau))
            throw Invalid("Cần báo giá hợp lệ trước khi giữ sân.");

        await using var transaction = await db.Database.BeginTransactionAsync(ct);
        var employee = await reception.ActiveEmployee(accountId, ct);
        var bookingId = new SqlParameter("@MaDatSan", SqlDbType.VarChar, 20) { Direction = ParameterDirection.Output };
        await Execute("""
            EXEC dbo.proc_DatSan @MaKH=@MaKH, @MaSan=@MaSan, @BatDau=@BatDau, @KetThuc=@KetThuc,
                @MaDatSan=@MaDatSan OUTPUT, @MaNVLap=@MaNVLap
            """, ct, Code("@MaKH", customer), Code("@MaSan", court), DateParam("@BatDau", start),
            DateParam("@KetThuc", end), bookingId, Code("@MaNVLap", employee));
        if (bookingId.Value is not string id || string.IsNullOrEmpty(id))
            throw new InvalidOperationException("proc_DatSan did not return a booking ID.");

        var status = await Status(id, ct);
        if (status.TienSanDaChot != request.TienSanDaChot || status.TienCocYeuCau != request.TienCocYeuCau)
        {
            await transaction.RollbackAsync(ct);
            throw Conflict("QUOTE_CHANGED", "Giá đã thay đổi. Vui lòng kiểm tra giá lại trước khi giữ sân.");
        }
        if (status.TrangThai != "CHO_COC" || status.HanGiuCho is not { } deadline || deadline <= status.Clock.ServerNow)
        {
            await transaction.RollbackAsync(ct);
            throw Conflict("HOLD_UNAVAILABLE", "Đã đến giờ chơi. Vui lòng chọn khung giờ khác.");
        }

        await transaction.CommitAsync(ct);
        return status;
    }

    public async Task<ReceptionHoldStatus> Deposit(
        string accountId, string id, ReceptionDepositRequest request, CancellationToken ct)
    {
        CheckId(id);
        var reference = request.MaThamChieu?.Trim();
        if (!ValidMoney(request.SoTien) || reference is null || reference.Length is < 1 or > 80 ||
            reference.Any(c => c is < ' ' or > '~') ||
            request.PhuongThuc is not ("TIEN_MAT" or "NGAN_HANG" or "VI_DIEN_TU"))
            throw Invalid("Số tiền, phương thức hoặc mã biên nhận không hợp lệ.");

        await using var transaction = await db.Database.BeginTransactionAsync(ct);
        await reception.ActiveEmployee(accountId, ct);
        var current = await Status(id, ct);
        if (current.GiaoDichCoc is { } receipt)
        {
            if (receipt.SoTien != request.SoTien || receipt.PhuongThuc != request.PhuongThuc ||
                !string.Equals(receipt.MaThamChieu, reference, StringComparison.OrdinalIgnoreCase))
                throw Conflict("DEPOSIT_ALREADY_PAID", "Phiếu đã có biên nhận cọc. Hãy đối chiếu giao dịch hiện có.");
            await transaction.CommitAsync(ct);
            return current;
        }

        if (request.PhuongThuc != "TIEN_MAT")
            throw Conflict("PAYMENT_NOT_VERIFIED", "Chưa có giao dịch điện tử thành công để đối chiếu.");
        if (!request.DaNhanTienMat)
            throw Invalid("Hãy xác nhận đã nhận đủ tiền mặt.");
        if (current.TienCocYeuCau != request.SoTien)
            throw Invalid("Số tiền nhận phải đúng bằng tiền cọc yêu cầu.");

        // Thủ tục khóa sân, phiếu và hóa đơn, rồi kiểm tra lại hạn, số tiền và lần gửi lại.
        await Execute("""
            EXEC dbo.proc_XacNhanCoc @MaDatSan=@MaDatSan, @SoTien=@SoTien,
                @PhuongThuc=@PhuongThuc, @MaThamChieu=@MaThamChieu
            """, ct, Code("@MaDatSan", id), Money("@SoTien", request.SoTien),
            Code("@PhuongThuc", request.PhuongThuc, 12), Code("@MaThamChieu", reference, 80));
        var status = await Status(id, ct);
        if (status.GiaoDichCoc is null)
            throw new InvalidOperationException("proc_XacNhanCoc did not return a recorded deposit.");

        await transaction.CommitAsync(ct);
        return status;
    }

    public async Task<ReceptionHoldStatus> Cancel(
        string accountId, string id, ReceptionCancelRequest request, CancellationToken ct)
    {
        CheckId(id);
        var reason = request.LyDo?.Trim();
        if (reason is null || reason.Length is < 1 or > 250)
            throw Invalid("Lý do hủy phải có từ 1 đến 250 ký tự.");

        await using var transaction = await db.Database.BeginTransactionAsync(ct);
        await reception.ActiveEmployee(accountId, ct);
        await Execute("""
            DECLARE @MaSan varchar(20), @TrangThai varchar(16);
            SELECT @MaSan = MaSan FROM dbo.PHIEU_DAT_SAN WHERE MaDatSan = @MaDatSan;
            IF @MaSan IS NULL THROW 51401, N'Không tìm thấy phiếu đặt sân.', 1;
            SELECT @MaSan = MaSan FROM dbo.SAN WITH (UPDLOCK,HOLDLOCK) WHERE MaSan = @MaSan;
            SELECT @TrangThai = TrangThai FROM dbo.PHIEU_DAT_SAN WITH (UPDLOCK,HOLDLOCK) WHERE MaDatSan = @MaDatSan;
            IF @TrangThai = 'DA_XAC_NHAN' AND @DaXacNhanHuyPhieuDaCoc = 0
                THROW 51402, N'Phiếu đã được xác nhận cọc. Cần xác nhận lại trước khi hủy.', 1;
            IF @TrangThai <> 'DA_HUY'
                EXEC dbo.proc_HuyDatSan @MaDatSan=@MaDatSan, @LyDo=@LyDo
            """, ct, Code("@MaDatSan", id), new SqlParameter("@LyDo", SqlDbType.NVarChar, 250) { Value = reason },
            new SqlParameter("@DaXacNhanHuyPhieuDaCoc", SqlDbType.Bit) { Value = request.DaXacNhanHuyPhieuDaCoc });
        var status = await Status(id, ct);
        await transaction.CommitAsync(ct);
        return status;
    }

    public async Task<ReceptionHoldStatus> Status(string id, CancellationToken ct)
    {
        CheckId(id);
        var now = await reception.SqlNow(ct);
        var row = await db.Database.SqlQueryRaw<ReceptionHoldRow>("""
            SELECT p.MaDatSan, h.MaHoaDon, p.TrangThaiHienThi AS TrangThai, p.HoTen, p.TenSan,
                   p.BatDauDat, p.KetThucDat, p.HanGiuCho, p.ThoiDiemHuy, p.TienSanDaChot, p.TienCocYeuCau,
                   CONVERT(bit, CASE WHEN s.TrangThaiVanHanh = 'SAN_SANG' THEN 1 ELSE 0 END) AS SanSanSang,
                   t.MaThanhToan, t.SoTien, t.PhuongThuc, t.MaThamChieu, t.ThoiDiem, t.ThoiDiemHoanTat
            FROM dbo.v_LichDatSan p
            JOIN dbo.SAN s ON s.MaSan = p.MaSan
            LEFT JOIN dbo.HOA_DON h ON h.MaDatSan = p.MaDatSan
            LEFT JOIN dbo.THANH_TOAN t ON t.MaHoaDon = h.MaHoaDon AND t.LoaiThanhToan = 'DAT_COC'
                AND t.TrangThai = 'THANH_CONG'
            WHERE p.MaDatSan = @MaDatSan
            """, Code("@MaDatSan", id)).SingleOrDefaultAsync(ct)
            ?? throw new AuthError(404, "NOT_FOUND", "Không tìm thấy phiếu đặt sân.");
        var invoice = row.MaHoaDon ?? throw Conflict("INVOICE_MISSING", "Phiếu chưa có hóa đơn liên kết.");
        var payment = row.MaThanhToan is { } tx && row.SoTien is { } amount && row.PhuongThuc is { } method &&
            row.ThoiDiem is { } created
            ? new ReceptionPayment(tx, "DAT_COC", method, "THANH_CONG", amount,
                created, row.ThoiDiemHoanTat, row.MaThamChieu, null)
            : null;
        var held = row.TrangThai == "CHO_COC" && row.HanGiuCho > now.DateTime && row.BatDauDat > now.DateTime;
        var canCancel = held || (row.TrangThai == "DA_XAC_NHAN" && row.BatDauDat > now.DateTime);
        var refund = row.TrangThai == "DA_HUY" && payment is not null && row.ThoiDiemHuy is { } cancelled
            && row.BatDauDat - cancelled >= TimeSpan.FromHours(12);
        return new(reception.Clock(now), row.MaDatSan, invoice, row.TrangThai, row.HoTen, row.TenSan,
            At(row.BatDauDat, now.Offset), At(row.KetThucDat, now.Offset),
            row.HanGiuCho is { } deadline ? At(deadline, now.Offset) : null, row.TienSanDaChot, row.TienCocYeuCau,
            held && payment is null && row.SanSanSang && row.TienCocYeuCau > 0, canCancel, refund, payment);
    }

    private async Task Execute(string sql, CancellationToken ct, params object[] parameters)
    {
        try
        {
            await db.Database.ExecuteSqlRawAsync(sql, parameters, ct);
        }
        catch (SqlException e) when (e.Number is 51001 or 51002 or 51101 or 51102 or 51103 or 51104 or
            51105 or 51212 or 51302 or 51304 or 51401 or 51402 or 2601 or 2627)
        {
            throw e.Number switch
            {
                51001 or 51101 => Conflict("COURT_CLOSED", "Sân hiện không nhận đặt lịch."),
                51002 => Conflict("COURT_UNAVAILABLE", "Sân vừa được giữ hoặc đặt trong khung giờ này."),
                51102 => Invalid("Giờ bắt đầu phải sau giờ hiện tại của sân."),
                51103 => Conflict("PRICE_UNAVAILABLE", "Khung giờ không hợp lệ hoặc chưa có giá."),
                51104 => Conflict("HOLD_UNAVAILABLE", "Phiếu đã hết hạn giữ hoặc đã được xử lý. Hãy tải lại."),
                51105 => Invalid("Số tiền nhận phải đúng bằng tiền cọc yêu cầu."),
                51212 => Conflict("CANCEL_UNAVAILABLE", "Phiếu không còn đủ điều kiện hủy."),
                51302 => new AuthError(404, "CUSTOMER_NOT_FOUND", "Không tìm thấy khách hàng."),
                51304 => new AuthError(403, "EMPLOYEE_INACTIVE", "Lễ tân hiện không có quyền thao tác."),
                51401 => new AuthError(404, "NOT_FOUND", "Không tìm thấy phiếu đặt sân."),
                51402 => Conflict("PAID_CANCEL_CONFIRMATION_REQUIRED", "Phiếu đã xác nhận cọc. Hãy tải lại và xác nhận hủy riêng."),
                _ => Conflict("DUPLICATE_RECORD", "Mã phiếu hoặc mã biên nhận đã được sử dụng. Hãy đối chiếu trước khi thử lại.")
            };
        }
    }

    private static (string Customer, string Court, DateTime Start, DateTime End) Slot(ReceptionQuoteRequest? input)
    {
        if (input?.MaKH is not { Length: > 0 and <= 20 } customer ||
            input.MaSan is not { Length: > 0 and <= 20 } court ||
            string.IsNullOrWhiteSpace(customer) || string.IsNullOrWhiteSpace(court) ||
            input.Ngay is not { } day || input.GioBatDau is not { } start || input.GioKetThuc is not { } end ||
            start >= end || start.Ticks % TimeSpan.TicksPerSecond != 0 || end.Ticks % TimeSpan.TicksPerSecond != 0)
            throw Invalid("Chọn khách, sân, ngày và khung giờ hợp lệ trong cùng ngày.");
        return (customer, court, day.ToDateTime(start), day.ToDateTime(end));
    }

    private static void CheckId(string id)
    {
        if (string.IsNullOrWhiteSpace(id) || id.Length > 20) throw Invalid("Mã phiếu không hợp lệ.");
    }

    internal static bool ValidMoney(decimal value) =>
        value is > 0 and <= 999999999999m && decimal.Truncate(value) == value;

    private static SqlParameter Code(string name, string value, int size = 20) =>
        new(name, SqlDbType.VarChar, size) { Value = value };

    private static SqlParameter DateParam(string name, DateTime value) =>
        new(name, SqlDbType.DateTime2) { Scale = 0, Value = value };

    private static SqlParameter Money(string name, decimal value) =>
        new(name, SqlDbType.Decimal) { Precision = 12, Scale = 0, Value = value };

    private static long At(DateTime local, TimeSpan offset) => new DateTimeOffset(local, offset).ToUnixTimeMilliseconds();
    private static AuthError Invalid(string message) => new(400, "INVALID_REQUEST", message);
    private static AuthError Conflict(string code, string message) => new(409, code, message);
}
