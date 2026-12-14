using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class ReceptionLookupService(VaoSanDbContext db, ReceptionService reception)
{
    public async Task<ReceptionPage<ReceptionBookingMatch>> Bookings(
        string? keyword, DateOnly? day, string? status, string? customerId, int page, int pageSize, CancellationToken ct)
    {
        var term = SearchTerm(keyword);
        if (!ReceptionService.IsBookingStatus(status))
            throw Invalid("Trạng thái phiếu không hợp lệ.");
        if (customerId is not null) CheckId(customerId);
        var query = MatchKeyword(db.ReceptionBookings, term, PhoneTerm(keyword));
        if (day is { } date)
        {
            if (date == DateOnly.MaxValue) throw Invalid("Ngày lập phiếu không hợp lệ.");
            var start = date.ToDateTime(TimeOnly.MinValue);
            var end = start.AddDays(1);
            query = query.Where(b => b.NgayLap >= start && b.NgayLap < end);
        }
        if (status is not null) query = query.Where(b => b.TrangThaiHienThi == status);
        if (customerId is not null) query = query.Where(b => b.MaKH == customerId);

        var ordered = query.OrderByDescending(b => term != "" && b.MaDatSan.ToUpper() == term)
            .ThenByDescending(b => b.NgayLap).ThenBy(b => b.MaDatSan);
        return await ReadPage(ordered.Select(b => new ReceptionBookingMatch(b.MaDatSan, b.MaSan, b.TenSan,
            b.TenMon, b.HoTen, b.SoDienThoai, b.NgayLap, b.BatDauDat, b.KetThucDat, b.TrangThaiHienThi)),
            page, pageSize, ct);
    }

    internal async Task<ManagementBookingList> ManagementBookings(
        ManagementBookingQuery request, bool schedule, CancellationToken ct)
    {
        var term = SearchTerm(request.Q);
        if (!ReceptionService.IsBookingStatus(request.TrangThai))
            throw Invalid("Trạng thái phiếu không hợp lệ.");
        if (request.MaMon is not null) CheckId(request.MaMon);
        if (request.MaSan is not null) CheckId(request.MaSan);
        var day = request.Ngay;
        if (schedule && day is null) day = DateOnly.FromDateTime((await reception.SqlNow(ct)).DateTime);
        if (day == DateOnly.MaxValue) throw Invalid("Ngày sử dụng sân không hợp lệ.");

        IQueryable<ReceptionBookingView> query = db.ReceptionBookings;
        if (day is { } date)
        {
            var start = date.ToDateTime(TimeOnly.MinValue);
            query = reception.ScheduleBookings(start, start.AddDays(1));
        }
        query = MatchKeyword(query, term, PhoneTerm(request.Q));
        if (request.TrangThai is { } status) query = query.Where(b => b.TrangThaiHienThi == status);
        if (request.MaMon is { } sport) query = query.Where(b => b.MaMon == sport);
        if (request.MaSan is { } court) query = query.Where(b => b.MaSan == court);
        var openPass = OpenPassBookingIds();
        if (request.DangPass is { } passing) query = query.Where(b => openPass.Contains(b.MaDatSan) == passing);

        var ordered = schedule
            ? query.OrderBy(b => b.BatDauDat).ThenBy(b => b.TenSan).ThenBy(b => b.MaDatSan)
            : query.OrderByDescending(b => term != "" && b.MaDatSan.ToUpper() == term)
                .ThenByDescending(b => b.NgayLap).ThenBy(b => b.MaDatSan);
        var result = await ReadPage(ordered.Select(b => new ManagementBookingMatch(
            new(b.MaDatSan, b.MaSan, b.TenSan, b.TenMon, b.HoTen, b.SoDienThoai,
                b.NgayLap, b.BatDauDat, b.KetThucDat, b.TrangThaiHienThi),
            openPass.Contains(b.MaDatSan))), request.Page, request.PageSize, ct);
        return new(day, result);
    }

    internal async Task<ManagementBookingDetail> ManagementBooking(string id, CancellationToken ct)
    {
        CheckId(id);
        var openPass = OpenPassBookingIds();
        var data = await (from booking in db.ReceptionBookings
                          join court in db.ReceptionCourts on booking.MaSan equals court.MaSan
                          join type in db.LoaiSans on court.MaLoaiSan equals type.MaLoaiSan
                          where booking.MaDatSan == id
                          select new { Booking = booking, type.MaLoaiSan, type.TenLoaiSan, DangPass = openPass.Contains(booking.MaDatSan) })
            .SingleOrDefaultAsync(ct) ?? throw Missing("Không tìm thấy phiếu đặt sân.");
        var row = data.Booking;
        var staff = await BookingStaff(row, ct);
        var invoice = await Billing(row.MaDatSan, ct);
        var history = await db.Database.SqlQuery<ManagementPassEvent>($"""
            SELECT t.MaTinPass, t.TrangThai, t.MaKHDang, khDang.HoTen AS TenNguoiDang,
                   t.MaKHNhan, khNhan.HoTen AS TenNguoiNhan, t.GiaPass, t.ThoiDiemDang, t.ThoiDiemDong
            FROM dbo.TIN_PASS_SAN t
            JOIN dbo.KHACH_HANG khDang ON khDang.MaKH = t.MaKHDang
            LEFT JOIN dbo.KHACH_HANG khNhan ON khNhan.MaKH = t.MaKHNhan
            WHERE t.MaDatSan = CONVERT(varchar(20), {row.MaDatSan})
            """).OrderByDescending(t => t.ThoiDiemDang).ThenBy(t => t.MaTinPass).ToListAsync(ct);

        return new(ToMatch(row), new(row.MaKH, row.HoTen, row.SoDienThoai),
            row.MaMon, data.MaLoaiSan, data.TenLoaiSan, row.HanGiuCho, row.GioNhanSanThucTe, row.GioTraSanThucTe,
            staff.CreatedBy, staff.ReceivedBy, row.ThoiDiemHuy, row.LyDoHuy,
            row.TienSanDaChot, row.TienCocYeuCau, invoice?.TienCocDaThu ?? 0m,
            invoice?.TienDaTatToan ?? 0m, invoice?.TienCocDaHoan ?? 0m, Outstanding(row, invoice),
            invoice is null ? null : ToInvoice(invoice), data.DangPass, history);
    }

    private IQueryable<string> OpenPassBookingIds() => db.Database.SqlQueryRaw<string>(
        "SELECT MaDatSan AS [Value] FROM dbo.v_TinPassSanDangMo");

    private static IQueryable<ReceptionBookingView> MatchKeyword(
        IQueryable<ReceptionBookingView> query, string term, string phone) =>
        term.Length == 0 ? query : query.Where(b => b.MaDatSan.ToUpper().Contains(term) ||
            b.HoTen.ToUpper().Contains(term) || b.TenSan.ToUpper().Contains(term) ||
            (phone != "" && b.SoDienThoai.Contains(phone)));

    public async Task<ReceptionBookingDetail> Booking(string id, CancellationToken ct)
    {
        CheckId(id);
        var now = await reception.SqlNow(ct, roundToStoredSecond: true);
        var row = await db.ReceptionBookings.SingleOrDefaultAsync(b => b.MaDatSan == id, ct)
            ?? throw Missing("Không tìm thấy phiếu đặt sân.");
        var staff = await BookingStaff(row, ct);
        var invoice = await Billing(row.MaDatSan, ct);
        var checkInBlocker = row.TrangThaiHienThi == "DA_XAC_NHAN"
            ? await CheckInBlocker(row, invoice?.TienCocDaThu ?? 0m, now.DateTime, ct)
            : null;
        return new ReceptionBookingDetail(
            ToMatch(row),
            new(row.MaKH, row.HoTen, row.SoDienThoai), row.NguonDat, row.HanGiuCho,
            row.GioNhanSanThucTe, row.GioTraSanThucTe, staff.CreatedBy, staff.ReceivedBy,
            row.TienSanDaChot, row.TienCocYeuCau, invoice?.TienCocDaThu ?? 0m,
            invoice?.TienDaTatToan ?? 0m, invoice?.TienCocDaHoan ?? 0m, Outstanding(row, invoice),
            invoice is null ? null : ToInvoice(invoice),
            await Actions(row, invoice, now.DateTime, checkInBlocker is null, ct),
            reception.Clock(now), checkInBlocker?.Message);
    }

    private async Task<(ReceptionEmployee? CreatedBy, ReceptionEmployee? ReceivedBy)> BookingStaff(
        ReceptionBookingView row, CancellationToken ct)
    {
        var staff = await db.NhanVien.AsNoTracking()
            .Where(n => n.MaNV == row.MaNVLap || n.MaNV == row.MaNVNhanSan)
            .Select(n => new ReceptionEmployee(n.MaNV, n.HoTen)).ToListAsync(ct);
        ReceptionEmployee? Find(string? id) => staff.FirstOrDefault(n => n.MaNV == id) ??
            staff.FirstOrDefault(n => string.Equals(n.MaNV, id, StringComparison.OrdinalIgnoreCase));
        return (Find(row.MaNVLap), Find(row.MaNVNhanSan));
    }

    private static ReceptionBookingMatch ToMatch(ReceptionBookingView row) =>
        new(row.MaDatSan, row.MaSan, row.TenSan, row.TenMon, row.HoTen, row.SoDienThoai,
            row.NgayLap, row.BatDauDat, row.KetThucDat, row.TrangThaiHienThi);

    private static decimal Outstanding(ReceptionBookingView row, ReceptionInvoiceRow? invoice) =>
        row.TrangThaiHienThi is "DA_HUY" or "HET_HAN" or "HOAN_TAT"
            ? 0m : Remaining(invoice?.TongTien ?? row.TienSanDaChot,
                invoice?.TienCocDaThu ?? 0m, invoice?.TienDaTatToan ?? 0m);

    internal static decimal Remaining(decimal total, decimal deposit, decimal settlement) =>
        Math.Max(0m, total - deposit - settlement);

    public Task<ReceptionPage<ReceptionCustomer>> Customers(string? keyword, int page, int pageSize, CancellationToken ct)
    {
        var term = SearchTerm(keyword);
        var phone = PhoneTerm(keyword);
        var query = db.KhachHang.AsNoTracking();
        if (term.Length > 0)
            query = query.Where(c => c.MaKH.ToUpper().Contains(term) || c.HoTen.ToUpper().Contains(term) ||
                (phone != "" && c.SoDienThoai.Contains(phone)));
        return ReadPage(query.OrderBy(c => c.HoTen).ThenBy(c => c.MaKH)
            .Select(c => new ReceptionCustomer(c.MaKH, c.HoTen, c.SoDienThoai)), page, pageSize, ct);
    }

    public async Task<ReceptionCustomer> Customer(string id, CancellationToken ct)
    {
        CheckId(id);
        return await db.KhachHang.AsNoTracking().Where(c => c.MaKH == id)
            .Select(c => new ReceptionCustomer(c.MaKH, c.HoTen, c.SoDienThoai)).SingleOrDefaultAsync(ct)
            ?? throw Missing("Không tìm thấy khách hàng.");
    }

    public async Task<ReceptionPage<ReceptionPayment>> Payments(string id, int page, int pageSize, CancellationToken ct)
    {
        CheckId(id);
        if (!await db.ReceptionBookings.AnyAsync(b => b.MaDatSan == id, ct))
            throw Missing("Không tìm thấy phiếu đặt sân.");
        return await ReadPaymentPage(PaymentRows().Where(t => t.MaDatSan == id), page, pageSize, ct);
    }

    internal IQueryable<ReceptionPaymentRow> PaymentRows() => db.Database.SqlQueryRaw<ReceptionPaymentRow>("""
            SELECT t.MaThanhToan, t.LoaiThanhToan, t.PhuongThuc, t.TrangThai, t.SoTien,
                   t.ThoiDiem, t.ThoiDiemHoanTat, t.MaThamChieu, t.MaThanhToanGoc, t.MaHoaDon, h.MaDatSan
            FROM dbo.HOA_DON h JOIN dbo.THANH_TOAN t ON t.MaHoaDon = h.MaHoaDon
            """);

    internal static Task<ReceptionPage<ReceptionPayment>> ReadPaymentPage(
        IQueryable<ReceptionPaymentRow> query, int page, int pageSize, CancellationToken ct) =>
        ReadPage(query.OrderByDescending(t => t.ThoiDiem).ThenBy(t => t.MaThanhToan)
            .Select(t => new ReceptionPayment(t.MaThanhToan, t.LoaiThanhToan, t.PhuongThuc, t.TrangThai,
                t.SoTien, t.ThoiDiem, t.ThoiDiemHoanTat, t.MaThamChieu, t.MaThanhToanGoc)), page, pageSize, ct);

    public async Task<ReceptionInvoice> Invoice(string id, CancellationToken ct)
    {
        CheckId(id);
        var row = await Billing(id, ct) ?? throw Missing("Không tìm thấy hóa đơn của phiếu.");
        return ToInvoice(row);
    }

    internal Task<ReceptionInvoiceRow?> Billing(string id, CancellationToken ct) =>
        BillingRows().SingleOrDefaultAsync(h => h.MaDatSan == id, ct);

    internal IQueryable<ReceptionInvoiceRow> BillingRows() =>
        db.Database.SqlQueryRaw<ReceptionInvoiceRow>("""
            SELECT h.MaHoaDon, h.MaDatSan, h.MaNVLap, h.TrangThai, h.NgayLap, h.NgayPhatHanh,
                   CASE h.TrangThai WHEN 'DA_LAP' THEN h.TienSan WHEN 'NHAP' THEN a.TienSan END AS TienSan,
                   CASE h.TrangThai WHEN 'DA_LAP' THEN h.TienDichVu WHEN 'NHAP' THEN a.TienDichVu END AS TienDichVu,
                   CASE h.TrangThai WHEN 'DA_LAP' THEN h.TienSanPham WHEN 'NHAP' THEN a.TienSanPham END AS TienSanPham,
                   CASE h.TrangThai WHEN 'DA_LAP' THEN h.TongTien WHEN 'NHAP' THEN a.TongTien END AS TongTien,
                   COALESCE(t.TienCocDaThu, 0) AS TienCocDaThu,
                   COALESCE(t.TienDaTatToan, 0) AS TienDaTatToan,
                   COALESCE(t.TienCocDaHoan, 0) AS TienCocDaHoan
            FROM dbo.HOA_DON h
            OUTER APPLY (
                SELECT f.TienSan, f.TienDichVu, f.TienSanPham, f.TongTien
                FROM dbo.func_TinhCacKhoanTienHoaDon(h.MaHoaDon) f
                WHERE h.TrangThai = 'NHAP'
            ) a
            OUTER APPLY (
                SELECT SUM(CASE WHEN LoaiThanhToan = 'DAT_COC' THEN SoTien ELSE 0 END) AS TienCocDaThu,
                       SUM(CASE WHEN LoaiThanhToan = 'TAT_TOAN' THEN SoTien ELSE 0 END) AS TienDaTatToan,
                       SUM(CASE WHEN LoaiThanhToan = 'HOAN_COC' THEN SoTien ELSE 0 END) AS TienCocDaHoan
                FROM dbo.THANH_TOAN
                WHERE MaHoaDon = h.MaHoaDon AND TrangThai = 'THANH_CONG'
            ) t
            """);

    internal async Task<(string Code, string Message)?> CheckInBlocker(
        ReceptionBookingView row, decimal paidDeposit, DateTime now, CancellationToken ct)
    {
        if (row.TrangThaiHienThi != "DA_XAC_NHAN" || row.GioNhanSanThucTe.HasValue)
            return ("CHECK_IN_UNAVAILABLE", "Chỉ giao sân cho phiếu đã xác nhận và chưa nhận sân.");
        if (now < row.BatDauDat)
            return ("CHECK_IN_UNAVAILABLE", "Chưa đến giờ nhận sân.");
        if (now >= row.KetThucDat)
            return ("CHECK_IN_UNAVAILABLE", "Phiếu đã hết khung giờ nhận sân.");
        if (paidDeposit < row.TienCocYeuCau)
            return ("DEPOSIT_REQUIRED", "Phiếu chưa có giao dịch cọc thành công đủ số tiền yêu cầu.");
        if (!await CourtReady(row.MaSan, ct))
            return ("COURT_CLOSED", "Sân hiện không sẵn sàng.");
        if (await db.ReceptionBookings.AnyAsync(b => b.MaSan == row.MaSan &&
            b.GioNhanSanThucTe != null && b.GioTraSanThucTe == null, ct))
            return ("COURT_OCCUPIED", "Sân còn lượt thuê chưa trả.");
        return null;
    }

    private async Task<List<string>> Actions(ReceptionBookingView row, ReceptionInvoiceRow? invoice,
        DateTime now, bool canCheckIn, CancellationToken ct)
    {
        var draft = invoice?.TrangThai == "NHAP";
        switch (row.TrangThaiHienThi)
        {
            case "CHO_COC" when row.HanGiuCho > now && row.BatDauDat > now:
                var canCollect = draft && row.TienCocYeuCau > 0 && await CourtReady(row.MaSan, ct);
                return canCollect ? ["XAC_NHAN_COC", "HUY_GIU_SAN"] : ["HUY_GIU_SAN"];
            case "DA_XAC_NHAN" when canCheckIn:
                return ["NHAN_SAN"];
            case "DANG_SU_DUNG" when row.GioNhanSanThucTe.HasValue && !row.GioTraSanThucTe.HasValue:
                var actions = new List<string>();
                if (await CourtReady(row.MaSan, ct)) actions.Add("GIA_HAN");
                if (draft) actions.AddRange(["GHI_DICH_VU", "GHI_SAN_PHAM"]);
                actions.Add("TRA_SAN");
                return actions;
            case "CHO_TAT_TOAN" when draft && row.GioNhanSanThucTe.HasValue && row.GioTraSanThucTe.HasValue:
                return ["TAT_TOAN"];
            default:
                return [];
        }
    }

    internal Task<bool> CourtReady(string id, CancellationToken ct) =>
        db.ReceptionCourts.AnyAsync(c => c.MaSan == id && c.TrangThaiVanHanh == "SAN_SANG", ct);

    private static ReceptionInvoice ToInvoice(ReceptionInvoiceRow row) =>
        new(row.MaHoaDon, row.TrangThai, row.NgayLap, row.NgayPhatHanh,
            row.TienSan, row.TienDichVu, row.TienSanPham, row.TongTien);

    internal static async Task<ReceptionPage<T>> ReadPage<T>(
        IQueryable<T> query, int page, int pageSize, CancellationToken ct)
    {
        if (page < 1 || pageSize is < 1 or > 50 || (long)(page - 1) * pageSize > int.MaxValue)
            throw Invalid("Tham số phân trang không hợp lệ.");
        var items = await query.Skip((page - 1) * pageSize).Take(pageSize + 1).ToListAsync(ct);
        var hasMore = items.Count > pageSize;
        if (hasMore) items.RemoveAt(pageSize);
        return new(items, page, pageSize, hasMore);
    }

    internal static string SearchTerm(string? keyword)
    {
        var term = keyword?.Trim() ?? "";
        if (term.Length > 100) throw Invalid("Từ khóa dài tối đa 100 ký tự.");
        return term.ToUpperInvariant();
    }

    internal static string PhoneTerm(string? keyword) =>
        keyword is not null && keyword.All(c => char.IsWhiteSpace(c) || char.IsAsciiDigit(c) || c is '+' or '-' or '.' or '(' or ')')
            ? new string(keyword.Where(char.IsAsciiDigit).ToArray()) : "";

    private static void CheckId(string id)
    {
        if (string.IsNullOrWhiteSpace(id) || id.Length > 20) throw Invalid("Mã tra cứu không hợp lệ.");
    }

    private static AuthError Invalid(string message) => new(400, "INVALID_REQUEST", message);
    private static AuthError Missing(string message) => new(404, "NOT_FOUND", message);
}
