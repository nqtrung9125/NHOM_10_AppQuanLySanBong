using System.Data;
using System.Security.Cryptography;
using System.Text;
using Microsoft.Data.SqlClient;
using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class ReceptionSettlementService(VaoSanDbContext db, ReceptionService reception,
    StaffShiftService shifts, ReceptionLookupService lookup, InvoiceReadService invoices)
{
    private const decimal MaxMoney = 999999999999m;
    private const string ZeroReferencePrefix = "LT07-ZERO-";

    public async Task<ReceptionInvoiceDraft> Draft(string accountId, string id, CancellationToken ct)
    {
        CheckId(id);
        await using var transaction = await db.Database.BeginTransactionAsync(ct);
        var employee = await reception.ActiveEmployee(accountId, ct);
        await reception.LockCourtAndBooking(id, ct);
        var booking = await Booking(id, ct);
        var bill = await LockedBill(booking.MaDatSan, ct);
        if (bill.TrangThai == "DA_LAP") throw Issued();
        var amounts = DraftAmounts(bill);
        var shift = await shifts.CurrentSlot(employee, lockAssignment: false, ct);
        var lines = await invoices.Lines(booking.MaDatSan, bill.MaHoaDon, ct);
        var allowed = Eligible(booking) && shift is not null && amounts.Due >= 0 &&
            amounts.Total <= MaxMoney && !await HasSettlement(bill.MaHoaDon, ct);
        await transaction.CommitAsync(ct);
        return new(bill.MaHoaDon, booking.MaDatSan, booking.HoTen, booking.TenSan, booking.BatDauDat,
            booking.KetThucDat, booking.TrangThaiHienThi, amounts.Court, amounts.Services, amounts.Products,
            amounts.Total, amounts.Deposit, amounts.Due, shift, allowed, lines);
    }

    public async Task<IssuedInvoiceDetail> Settle(
        string accountId, string id, ReceptionSettleRequest request, CancellationToken ct)
    {
        CheckId(id);
        if (!ValidMoney(request.TienSan) || !ValidMoney(request.TienDichVu) || !ValidMoney(request.TienSanPham) ||
            !ValidMoney(request.TienCocDaThu) || !ValidMoney(request.SoTienNhan) ||
            request.PhuongThuc is not ("TIEN_MAT" or "NGAN_HANG" or "VI_DIEN_TU"))
            throw Invalid("Số tiền hoặc phương thức tất toán không hợp lệ.");

        await using var transaction = await db.Database.BeginTransactionAsync(ct);
        var employee = await reception.ActiveEmployee(accountId, ct);
        await reception.LockCourtAndBooking(id, ct);
        var booking = await Booking(id, ct);
        var bill = await LockedBill(booking.MaDatSan, ct);
        var amount = request.SoTienNhan!.Value;
        var method = request.PhuongThuc;
        var coveredByDeposit = amount == 0 && method == "TIEN_MAT";
        var reference = coveredByDeposit
            ? ZeroReferencePrefix + Convert.ToHexString(SHA256.HashData(Encoding.UTF8.GetBytes(booking.MaDatSan)))
            : request.MaThamChieu?.Trim();
        if (reference is null || reference.Length is < 1 or > 80 || reference.Any(c => c is < ' ' or > '~'))
            throw Invalid("Mã biên nhận phải có từ 1 đến 80 ký tự ASCII.");

        var existing = await invoices.Existing(bill.MaHoaDon, ct);
        if (existing is not null)
        {
            if (existing.PhuongThuc != method || existing.TienTatToan != amount ||
                !string.Equals(existing.MaThamChieu, reference, StringComparison.OrdinalIgnoreCase) ||
                !Matches(request, existing.TienSan, existing.TienDichVu, existing.TienSanPham, existing.TienCocDaThu))
                throw Issued();
            var issued = await invoices.Detail(existing.MaHoaDon, null, ct);
            await transaction.CommitAsync(ct);
            return issued;
        }

        if (bill.TrangThai == "DA_LAP" || await HasSettlement(bill.MaHoaDon, ct)) throw Issued();
        if (!Eligible(booking))
            throw Conflict("SETTLEMENT_UNAVAILABLE", "Chỉ tất toán phiếu đã ghi nhận trả sân và đang chờ tất toán.");
        var draft = DraftAmounts(bill);
        if (draft.Due < 0 || draft.Total > MaxMoney)
            throw Conflict("SETTLEMENT_AMOUNT_INVALID", "Chi phí hoặc cọc đã thu vượt phạm vi tất toán. Cần đối chiếu hóa đơn.");
        if (!Matches(request, draft.Court, draft.Services, draft.Products, draft.Deposit) || amount != draft.Due)
            throw Conflict("INVOICE_CHANGED", "Chi phí hoặc tiền cọc đã thay đổi. Hãy tải lại và xác nhận số tiền mới.");

        if (method != "TIEN_MAT")
            throw Conflict("PAYMENT_NOT_VERIFIED", "Chưa có tất toán điện tử đã xác nhận để đối chiếu.");
        if (!coveredByDeposit && reference.StartsWith(ZeroReferencePrefix, StringComparison.OrdinalIgnoreCase))
            throw Invalid("Mã biên nhận này dành cho hóa đơn đã được bù đủ bằng tiền cọc.");
        if (amount > 0 && !request.DaNhanTienMat)
            throw Invalid("Hãy xác nhận đã nhận đủ tiền mặt.");

        var shift = await shifts.CurrentSlot(employee, lockAssignment: true, ct)
            ?? throw Conflict("SHIFT_REQUIRED", "Cần phân ca đã công bố đang trực của chính lễ tân.");
        var invoiceId = await Issue(booking.MaDatSan, shift.MaPhanCa, draft.Due, method, reference, ct);
        if (!string.Equals(invoiceId, bill.MaHoaDon, StringComparison.OrdinalIgnoreCase))
            throw new InvalidOperationException("proc_TatToan returned an unexpected invoice.");
        var result = await invoices.Detail(invoiceId, null, ct);
        await transaction.CommitAsync(ct);
        return result;
    }

    private async Task<string> Issue(string id, string shift, decimal due, string method, string reference,
        CancellationToken ct)
    {
        var invoice = new SqlParameter("@MaHoaDon", SqlDbType.VarChar, 20) { Direction = ParameterDirection.Output };
        try
        {
            await db.Database.ExecuteSqlRawAsync("""
                EXEC dbo.proc_TatToan @MaDatSan=@MaDatSan, @MaPhanCa=@MaPhanCa, @SoTienNhan=@SoTienNhan,
                    @PhuongThuc=@PhuongThuc, @MaThamChieu=@MaThamChieu, @MaHoaDon=@MaHoaDon OUTPUT
                """, new object[] {
                    Code("@MaDatSan", id), Code("@MaPhanCa", shift),
                    new SqlParameter("@SoTienNhan", SqlDbType.Decimal) { Precision = 12, Scale = 0, Value = due },
                    Code("@PhuongThuc", method, 12), Code("@MaThamChieu", reference, 80), invoice
                }, ct);
        }
        catch (SqlException e) when (e.Number is 51112 or 51113 or 51114 or 51203 or 51205 or 51206 or 2601 or 2627)
        {
            throw e.Number switch
            {
                51112 => Conflict("SHIFT_REQUIRED", "Ca trực đã thay đổi hoặc đã kết thúc."),
                51113 or 51206 => Conflict("SETTLEMENT_UNAVAILABLE", "Phiếu hoặc hóa đơn không còn đủ điều kiện tất toán."),
                51114 or 51203 or 51205 => Conflict("INVOICE_CHANGED", "Chi phí đã thay đổi. Hãy tải lại và xác nhận lại."),
                _ => Conflict("SETTLEMENT_REFERENCE_USED", "Mã biên nhận đã được sử dụng. Hãy đối chiếu hóa đơn.")
            };
        }
        return invoice.Value as string ?? throw new InvalidOperationException("proc_TatToan did not return an invoice ID.");
    }

    private async Task<ReceptionBillingSnapshot> LockedBill(string bookingId, CancellationToken ct)
    {
        var id = await db.Database.SqlQuery<string>($"""
            SELECT MaHoaDon AS [Value] FROM dbo.HOA_DON WITH (UPDLOCK, HOLDLOCK)
            WHERE MaDatSan = CONVERT(varchar(20), {bookingId})
            """).SingleOrDefaultAsync(ct)
            ?? throw new AuthError(404, "INVOICE_NOT_FOUND", "Phiếu chưa có hóa đơn liên kết.");
        var bill = await lookup.Billing(bookingId, ct)
            ?? throw new AuthError(404, "INVOICE_NOT_FOUND", "Không tìm thấy hóa đơn.");
        return new(id, bill);
    }

    private sealed record ReceptionBillingSnapshot(string MaHoaDon, ReceptionInvoiceRow Row)
    {
        public string TrangThai => Row.TrangThai;
    }

    private sealed record Amounts(decimal Court, decimal Services, decimal Products, decimal Total, decimal Deposit)
    {
        public decimal Due => Total - Deposit;
    }

    private static Amounts DraftAmounts(ReceptionBillingSnapshot bill)
    {
        if (bill.TrangThai != "NHAP" || bill.Row.TienSan is not { } court || bill.Row.TienDichVu is not { } services ||
            bill.Row.TienSanPham is not { } products || bill.Row.TongTien is not { } total)
            throw Conflict("INVOICE_NOT_DRAFT", "Hóa đơn hiện không còn ở trạng thái nháp.");
        return new(court, services, products, total, bill.Row.TienCocDaThu);
    }

    private Task<bool> HasSettlement(string invoiceId, CancellationToken ct) =>
        db.Database.SqlQuery<bool>($"""
            SELECT CONVERT(bit, CASE WHEN EXISTS (
                SELECT 1 FROM dbo.THANH_TOAN WHERE MaHoaDon = CONVERT(varchar(20), {invoiceId})
                    AND LoaiThanhToan = 'TAT_TOAN' AND TrangThai = 'THANH_CONG'
            ) THEN 1 ELSE 0 END) AS [Value]
            """).SingleAsync(ct);

    private async Task<ReceptionBookingView> Booking(string id, CancellationToken ct) =>
        await db.ReceptionBookings.SingleOrDefaultAsync(b => b.MaDatSan == id, ct) ??
            throw new AuthError(404, "NOT_FOUND", "Không tìm thấy phiếu đặt sân.");

    private static bool Eligible(ReceptionBookingView booking) =>
        booking.TrangThaiHienThi == "CHO_TAT_TOAN" &&
        booking.GioNhanSanThucTe.HasValue && booking.GioTraSanThucTe.HasValue;

    private static bool Matches(ReceptionSettleRequest request, decimal court, decimal services, decimal products, decimal deposit) =>
        request.TienSan == court && request.TienDichVu == services && request.TienSanPham == products &&
        request.TienCocDaThu == deposit;

    private static bool ValidMoney(decimal? value) => value is >= 0 and <= MaxMoney && decimal.Truncate(value.Value) == value;

    private static void CheckId(string id)
    {
        if (string.IsNullOrWhiteSpace(id) || id.Length > 20) throw Invalid("Mã phiếu không hợp lệ.");
    }

    private static SqlParameter Code(string name, string value, int length = 20) =>
        new(name, SqlDbType.VarChar, length) { Value = value };

    private static AuthError Invalid(string message) => new(400, "INVALID_REQUEST", message);
    private static AuthError Conflict(string code, string message) => new(409, code, message);
    private static AuthError Issued() => Conflict("INVOICE_ALREADY_ISSUED", "Phiếu đã tất toán. Hãy xem hóa đơn đã phát hành.");
}
