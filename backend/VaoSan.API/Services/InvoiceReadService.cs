using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class InvoiceReadService(VaoSanDbContext db, ReceptionChargesService charges, ReceptionLookupService lookup)
{
    private IQueryable<IssuedInvoiceRow> Issued(string? ownerAccountId)
    {
        var query = db.Database.SqlQueryRaw<IssuedInvoiceRow>("""
            SELECT v.MaHoaDon, v.MaDatSan, k.MaTaiKhoan, p.HoTen, p.TenSan,
                   p.BatDauDat, p.KetThucDat, v.NgayPhatHanh, v.TienSan, v.TienDichVu,
                   v.TienSanPham, v.TongTien, v.TienCocCanTru AS TienCocDaThu,
                   v.SoTienTatToan AS TienTatToan, t.PhuongThuc, t.MaThamChieu, t.MaThanhToan
            FROM dbo.v_HoaDon v
            JOIN dbo.v_LichDatSan p ON p.MaDatSan = v.MaDatSan
            JOIN dbo.KHACH_HANG k ON k.MaKH = p.MaKH
            JOIN dbo.THANH_TOAN t ON t.MaHoaDon = v.MaHoaDon AND t.LoaiThanhToan = 'TAT_TOAN'
                AND t.TrangThai = 'THANH_CONG'
            """);
        return ownerAccountId is null ? query : query.Where(i => i.MaTaiKhoan == ownerAccountId);
    }

    public Task<ReceptionPage<IssuedInvoiceSummary>> List(
        string? ownerAccountId, string? keyword, int page, int pageSize, CancellationToken ct)
    {
        var term = ReceptionLookupService.SearchTerm(keyword);
        var query = Issued(ownerAccountId);
        if (term.Length != 0)
            query = query.Where(i => i.MaHoaDon.ToUpper().Contains(term) || i.MaDatSan.ToUpper().Contains(term) ||
                i.HoTen.ToUpper().Contains(term) || i.TenSan.ToUpper().Contains(term));
        return ReceptionLookupService.ReadPage(query.OrderByDescending(i => i.NgayPhatHanh).ThenBy(i => i.MaHoaDon)
            .Select(i => new IssuedInvoiceSummary(i.MaHoaDon, i.MaDatSan, i.HoTen, i.TenSan, i.BatDauDat,
                i.KetThucDat, i.NgayPhatHanh, i.TongTien, i.TienCocDaThu, i.TienTatToan)), page, pageSize, ct);
    }

    public async Task<IssuedInvoiceDetail> Detail(string id, string? ownerAccountId, CancellationToken ct)
    {
        var row = await Find(id, ownerAccountId, ct);
        var lines = await Lines(row.MaDatSan, row.MaHoaDon, ct);
        return new(new(row.MaHoaDon, row.MaDatSan, row.HoTen, row.TenSan, row.BatDauDat, row.KetThucDat,
                row.NgayPhatHanh, row.TongTien, row.TienCocDaThu, row.TienTatToan),
            row.TienSan, row.TienDichVu, row.TienSanPham, row.PhuongThuc, row.MaThamChieu, row.MaThanhToan, lines);
    }

    public async Task<ReceptionPage<ReceptionPayment>> Payments(string id, int page, int pageSize, CancellationToken ct)
    {
        var row = await Find(id, null, ct);
        return await lookup.Payments(row.MaDatSan, page, pageSize, ct);
    }

    internal async Task<ManagementBookingInvoice> BookingInvoice(string id, CancellationToken ct)
    {
        var invoice = await lookup.Invoice(id, ct);
        return new(invoice, await Lines(id, invoice.MaHoaDon, ct));
    }

    internal Task<ReceptionPage<ManagementInvoiceSummary>> ManagementList(ManagementInvoiceQuery request,
        CancellationToken ct)
    {
        if (request.TrangThai is not (null or "NHAP" or "DA_LAP" or "DA_HUY"))
            throw Invalid("Trạng thái hóa đơn không hợp lệ.");
        if (request.TuNgay > request.DenNgay || request.DenNgay == DateOnly.MaxValue)
            throw Invalid("Khoảng ngày lập hóa đơn không hợp lệ.");
        if (request.MaSan is not null) CheckId(request.MaSan, "Mã sân không hợp lệ.");
        if (request.MaMon is not null) CheckId(request.MaMon, "Mã môn không hợp lệ.");

        var query = ManagementRows();
        if (request.TrangThai is { } state) query = query.Where(r => r.Bill.TrangThai == state);
        if (request.MaSan is { } court) query = query.Where(r => r.Booking.MaSan == court);
        if (request.MaMon is { } sport) query = query.Where(r => r.Booking.MaMon == sport);
        if (request.TuNgay is { } from)
        {
            var start = from.ToDateTime(TimeOnly.MinValue);
            query = query.Where(r => r.Bill.NgayLap >= start);
        }
        if (request.DenNgay is { } through)
        {
            var end = through.AddDays(1).ToDateTime(TimeOnly.MinValue);
            query = query.Where(r => r.Bill.NgayLap < end);
        }
        var term = ReceptionLookupService.SearchTerm(request.Q);
        var phone = ReceptionLookupService.PhoneTerm(request.Q);
        if (term.Length > 0)
            query = query.Where(r => r.Bill.MaHoaDon.ToUpper().Contains(term) ||
                r.Booking.MaDatSan.ToUpper().Contains(term) || r.Booking.HoTen.ToUpper().Contains(term) ||
                r.Booking.TenSan.ToUpper().Contains(term) || (phone != "" && r.Booking.SoDienThoai.Contains(phone)));

        return ReceptionLookupService.ReadPage(query.OrderByDescending(r => r.Bill.NgayPhatHanh ?? r.Bill.NgayLap)
            .ThenBy(r => r.Bill.MaHoaDon)
            .Select(r => new ManagementInvoiceSummary(r.Bill.MaHoaDon, r.Booking.MaDatSan, r.Booking.HoTen,
                r.Booking.MaSan, r.Booking.TenSan, r.Booking.TenMon, r.Bill.NgayLap, r.Bill.NgayPhatHanh,
                r.Bill.TrangThai, r.Bill.TongTien, r.Bill.MaNVLap, r.TenNVLap)),
            request.Page, request.PageSize, ct);
    }

    internal async Task<ManagementInvoiceDetail> ManagementDetail(string id, CancellationToken ct)
    {
        CheckId(id);
        var row = await ManagementRows().SingleOrDefaultAsync(r => r.Bill.MaHoaDon == id, ct)
            ?? throw Missing();
        var bill = row.Bill;
        var booking = row.Booking;
        var canHaveBalance = bill.TrangThai == "NHAP" &&
            booking.TrangThaiHienThi is "CHO_COC" or "DA_XAC_NHAN" or "DANG_SU_DUNG" or "CHO_TAT_TOAN";
        var due = canHaveBalance && bill.TongTien is { } total
            ? ReceptionLookupService.Remaining(total, bill.TienCocDaThu, bill.TienDaTatToan)
            : (decimal?)null;

        return new(new(bill.MaHoaDon, booking.MaDatSan, booking.HoTen, booking.MaSan, booking.TenSan, booking.TenMon,
                bill.NgayLap, bill.NgayPhatHanh, bill.TrangThai, bill.TongTien, bill.MaNVLap, row.TenNVLap),
            new(booking.MaKH, booking.HoTen, booking.SoDienThoai), booking.BatDauDat, booking.KetThucDat,
            booking.TrangThaiHienThi, bill.TienSan ?? booking.TienSanDaChot, bill.TienDichVu, bill.TienSanPham,
            bill.TienCocDaThu, bill.TienDaTatToan, bill.TienCocDaHoan, due);
    }

    internal async Task<List<InvoiceLine>> ManagementCharges(string id, CancellationToken ct)
    {
        var invoice = await FindInvoiceKeys(id, ct);
        return await Lines(invoice.MaDatSan, invoice.MaHoaDon, ct);
    }

    internal async Task<ReceptionPage<ReceptionPayment>> ManagementInvoicePayments(string id, int page, int pageSize,
        CancellationToken ct)
    {
        var invoice = await FindInvoiceKeys(id, ct);
        return await ReceptionLookupService.ReadPaymentPage(lookup.PaymentRows().Where(t => t.MaHoaDon == invoice.MaHoaDon),
            page, pageSize, ct);
    }

    internal Task<ReceptionPage<ManagementPayment>> ManagementPayments(ManagementPaymentQuery request, CancellationToken ct)
    {
        if (request.TrangThai is not (null or "CHO_XU_LY" or "DA_DUYET" or "THANH_CONG" or "TU_CHOI" or "THAT_BAI") ||
            request.LoaiThanhToan is not (null or "DAT_COC" or "TAT_TOAN" or "HOAN_COC"))
            throw Invalid("Loại hoặc trạng thái giao dịch không hợp lệ.");

        var query = lookup.PaymentRows();
        if (request.TrangThai is { } status) query = query.Where(t => t.TrangThai == status);
        if (request.LoaiThanhToan is { } kind) query = query.Where(t => t.LoaiThanhToan == kind);
        var term = ReceptionLookupService.SearchTerm(request.Q);
        if (term.Length > 0)
            query = query.Where(t => t.MaThanhToan.ToUpper().Contains(term) ||
                t.MaHoaDon.ToUpper().Contains(term) || t.MaDatSan.ToUpper().Contains(term) ||
                (t.MaThamChieu != null && t.MaThamChieu.ToUpper().Contains(term)));

        return ReceptionLookupService.ReadPage(query.OrderByDescending(t => t.ThoiDiem).ThenBy(t => t.MaThanhToan)
            .Select(t => new ManagementPayment(t.MaHoaDon, t.MaDatSan,
                new ReceptionPayment(t.MaThanhToan, t.LoaiThanhToan, t.PhuongThuc, t.TrangThai, t.SoTien,
                    t.ThoiDiem, t.ThoiDiemHoanTat, t.MaThamChieu, t.MaThanhToanGoc))),
            request.Page, request.PageSize, ct);
    }

    private IQueryable<ManagementInvoiceRow> ManagementRows() =>
        from bill in lookup.BillingRows()
        join booking in db.ReceptionBookings on bill.MaDatSan equals booking.MaDatSan
        join employee in db.NhanVien on bill.MaNVLap equals employee.MaNV into employees
        from employee in employees.DefaultIfEmpty()
        select new ManagementInvoiceRow
        {
            Bill = bill,
            Booking = booking,
            TenNVLap = employee == null ? null : employee.HoTen
        };

    private async Task<InvoiceKeys> FindInvoiceKeys(string id, CancellationToken ct)
    {
        CheckId(id);
        return await db.Database.SqlQuery<InvoiceKeys>($"""
            SELECT MaHoaDon, MaDatSan FROM dbo.HOA_DON WHERE MaHoaDon = CONVERT(varchar(20), {id})
            """).SingleOrDefaultAsync(ct) ?? throw Missing();
    }

    internal async Task<List<InvoiceLine>> Lines(string bookingId, string invoiceId, CancellationToken ct) =>
        (await charges.Lines(bookingId, invoiceId, ct)).Select(c =>
            new InvoiceLine(c.Loai, c.MaMatHang, c.TenMatHang, c.DonViTinh, c.SoLuong, c.DonGiaApDung, c.ThanhTien)).ToList();

    internal Task<IssuedInvoiceRow?> Existing(string id, CancellationToken ct) =>
        Issued(null).SingleOrDefaultAsync(i => i.MaHoaDon == id, ct);

    private async Task<IssuedInvoiceRow> Find(string id, string? ownerAccountId, CancellationToken ct)
    {
        CheckId(id);
        return await Issued(ownerAccountId).SingleOrDefaultAsync(i => i.MaHoaDon == id, ct) ??
            throw new AuthError(404, "INVOICE_NOT_FOUND", "Không tìm thấy hóa đơn đã phát hành.");
    }

    private static void CheckId(string id, string message = "Mã hóa đơn không hợp lệ.")
    {
        if (string.IsNullOrWhiteSpace(id) || id.Length > 20) throw Invalid(message);
    }

    private static AuthError Invalid(string message) => new(400, "INVALID_REQUEST", message);
    private static AuthError Missing() => new(404, "INVOICE_NOT_FOUND", "Không tìm thấy hóa đơn.");

    private sealed class ManagementInvoiceRow
    {
        public ReceptionInvoiceRow Bill { get; init; } = null!;
        public ReceptionBookingView Booking { get; init; } = null!;
        public string? TenNVLap { get; init; }
    }

    private sealed record InvoiceKeys(string MaHoaDon, string MaDatSan);
}
