using Microsoft.Data.SqlClient;
using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class ManagementRefundService(VaoSanDbContext db, AuthService auth, NotificationService notifications)
{
    internal async Task<ReceptionPage<ManagementRefundItem>> List(ManagementRefundQuery request, CancellationToken ct)
    {
        if (request.TrangThai is not (null or "CHO_XU_LY" or "DA_DUYET" or "TU_CHOI" or "THANH_CONG"))
            throw Invalid("Trạng thái yêu cầu hoàn cọc không hợp lệ.");
        if (request.TuNgay > request.DenNgay || request.DenNgay == DateOnly.MaxValue)
            throw Invalid("Khoảng ngày gửi yêu cầu không hợp lệ.");

        var query = Rows();
        if (request.TrangThai is { } status) query = query.Where(r => r.TrangThai == status);
        if (request.TuNgay is { } from)
        {
            var start = from.ToDateTime(TimeOnly.MinValue);
            query = query.Where(r => r.ThoiDiem >= start);
        }
        if (request.DenNgay is { } to)
        {
            var end = to.AddDays(1).ToDateTime(TimeOnly.MinValue);
            query = query.Where(r => r.ThoiDiem < end);
        }
        var term = ReceptionLookupService.SearchTerm(request.Q);
        if (term.Length > 0)
            query = query.Where(r => r.MaDatSan.ToUpper().Contains(term) || r.HoTen.ToUpper().Contains(term) ||
                r.MaThanhToan.ToUpper().Contains(term));
        var page = await ReceptionLookupService.ReadPage(query.OrderByDescending(r => r.ThoiDiem)
            .ThenBy(r => r.MaThanhToan), request.Page, request.PageSize, ct);
        return new(page.Items.Select(ToItem).ToList(), page.Page, page.PageSize, page.HasMore);
    }

    internal async Task<ManagementRefundDetail> Detail(string id, CancellationToken ct)
    {
        CheckId(id);
        return ToDetail(await Find(id, ct));
    }

    internal async Task<ManagementRefundDetail> Decide(string account, string id, bool approve, decimal? amount,
        CancellationToken ct)
    {
        CheckId(id);
        await using var transaction = await db.Database.BeginTransactionAsync(ct);
        var employee = await auth.RequireActiveManager(account, ct);
        await LockBookingAndInvoice(id, ct);
        var row = await Find(id, ct);
        if (row.TrangThai != "CHO_XU_LY") throw Changed();
        var approved = amount ?? row.SoTien;
        if (approve)
        {
            if (!ValidMoney(approved) || approved > row.SoTien)
                throw Invalid("Số tiền duyệt phải là số nguyên dương và không vượt số tiền đề nghị.");
            EnsurePayable(row, approved);
        }

        try
        {
            await db.Database.ExecuteSqlInterpolatedAsync($"""
                EXEC dbo.proc_DuyetHoanCoc @MaThanhToan={row.MaThanhToan}, @MaNV={employee},
                    @DongY={approve}, @SoTienDuyet={approved}
                """, ct);
        }
        catch (SqlException e) when (e.Number is 51006 or 51121 or 51122 or 51123)
        {
            throw e.Number switch
            {
                51121 => new AuthError(403, "EMPLOYEE_INACTIVE", "Quản lý hiện không có quyền duyệt hoàn cọc."),
                51122 => Changed(),
                51123 => Invalid("Số tiền duyệt không hợp lệ."),
                _ => Conflict("Khoản hoàn không còn đáp ứng điều kiện hoặc số dư cọc đã thay đổi.")
            };
        }

        await Notify(row, approve ? "HOAN_COC_DA_DUYET" : "HOAN_COC_TU_CHOI", approve
            ? $"Yêu cầu hoàn cọc {row.MaThanhToan} của phiếu {row.MaDatSan} đã được duyệt {Money(approved)} đ và đang chờ chuyển tiền."
            : $"Yêu cầu hoàn cọc {row.MaThanhToan} của phiếu {row.MaDatSan} đã bị từ chối.", ct);
        var result = ToDetail(await Find(row.MaThanhToan, ct));
        await transaction.CommitAsync(ct);
        return result;
    }

    internal async Task<ManagementRefundDetail> Confirm(string account, string id, ConfirmRefundRequest request,
        CancellationToken ct)
    {
        CheckId(id);
        var reference = request.MaThamChieu?.Trim();
        if (!request.DaHoanTien || !ValidMoney(request.SoTien) || reference is null ||
            reference.Length is < 1 or > 80 || reference.Any(c => c is < ' ' or > '~'))
            throw Invalid("Cần xác nhận đã chuyển tiền, số tiền hợp lệ và mã tham chiếu từ 1 đến 80 ký tự ASCII.");

        await using var transaction = await db.Database.BeginTransactionAsync(ct);
        await auth.RequireActiveManager(account, ct);
        await LockBookingAndInvoice(id, ct);
        var row = await Find(id, ct);
        if (row.TrangThai == "THANH_CONG" && row.SoTien == request.SoTien &&
            string.Equals(row.MaThamChieu, reference, StringComparison.Ordinal))
        {
            await transaction.CommitAsync(ct);
            return ToDetail(row);
        }
        if (row.TrangThai != "DA_DUYET") throw Changed();
        if (row.SoTien != request.SoTien) throw Conflict("Số tiền chuyển phải khớp số tiền được duyệt.");
        EnsurePayable(row, request.SoTien);

        try
        {
            await db.Database.ExecuteSqlInterpolatedAsync($"""
                EXEC dbo.proc_XacNhanHoanCoc @MaThanhToan={row.MaThanhToan}, @MaThamChieu={reference}
                """, ct);
        }
        catch (SqlException e) when (e.Number is 51006 or 51124 or 2601 or 2627)
        {
            throw e.Number switch
            {
                51124 => Changed(),
                2601 or 2627 => new AuthError(409, "REFUND_REFERENCE_USED", "Mã tham chiếu đã được sử dụng."),
                _ => Conflict("Khoản hoàn không còn đáp ứng điều kiện hoặc số dư cọc đã thay đổi.")
            };
        }

        await db.Database.ExecuteSqlInterpolatedAsync($"""
            INSERT dbo.NHAT_KY_HE_THONG (MaTaiKhoan, HanhDong, DoiTuong, NoiDung)
            VALUES ({account}, 'XAC_NHAN_HOAN_COC', CONCAT('THANH_TOAN:', {row.MaThanhToan}),
                CONCAT(N'Đã xác nhận hoàn ', {row.SoTien}, N' đ.'));
            """, ct);
        await Notify(row, "HOAN_COC_THANH_CONG",
            $"Đã xác nhận hoàn {Money(row.SoTien)} đ cho phiếu {row.MaDatSan}. Mã tham chiếu {reference}.", ct);
        var result = ToDetail(await Find(row.MaThanhToan, ct));
        await transaction.CommitAsync(ct);
        return result;
    }

    private Task<int> LockBookingAndInvoice(string id, CancellationToken ct) => db.Database.ExecuteSqlInterpolatedAsync($"""
        DECLARE @bill varchar(20), @booking varchar(20), @id varchar(20) = {id};
        SELECT @bill = MaHoaDon FROM dbo.THANH_TOAN WHERE MaThanhToan = @id AND LoaiThanhToan = 'HOAN_COC';
        SELECT @booking = MaDatSan FROM dbo.HOA_DON WHERE MaHoaDon = @bill;
        SELECT @booking = MaDatSan FROM dbo.PHIEU_DAT_SAN WITH (UPDLOCK, HOLDLOCK) WHERE MaDatSan = @booking;
        SELECT @bill = MaHoaDon FROM dbo.HOA_DON WITH (UPDLOCK, HOLDLOCK) WHERE MaHoaDon = @bill;
        SELECT @id = MaThanhToan FROM dbo.THANH_TOAN WITH (UPDLOCK, HOLDLOCK)
        WHERE MaThanhToan = @id AND LoaiThanhToan = 'HOAN_COC';
        """, ct);

    private async Task Notify(RefundRow row, string type, string message, CancellationToken ct)
    {
        if (row.MaTaiKhoanNhan is { } account)
            await notifications.Publish(account, type, row.MaThanhToan, message, ct);
    }

    private async Task<RefundRow> Find(string id, CancellationToken ct) =>
        await Rows().SingleOrDefaultAsync(r => r.MaThanhToan == id, ct)
        ?? throw new AuthError(404, "REFUND_NOT_FOUND", "Không tìm thấy yêu cầu hoàn cọc.");

    private IQueryable<RefundRow> Rows() => db.Database.SqlQueryRaw<RefundRow>("""
        SELECT r.MaThanhToan, r.MaDatSan, t.MaHoaDon, k.HoTen, s.TenSan, r.BatDauDat,
               p.KetThucDat, r.ThoiDiemHuy, p.LyDoHuy, r.ThoiDiem, r.TrangThai, r.SoTien,
               r.MaNVDuyet, n.HoTen AS TenNVDuyet, r.LyDo, t.MaThanhToanGoc,
               t.TenNganHang, t.SoTaiKhoan, t.TenChuTaiKhoan, t.MaThamChieu, r.ThoiDiemHoanTat,
               k.MaTaiKhoan AS MaTaiKhoanNhan, COALESCE(g.SoTien, 0) AS TienCocDaThu,
               COALESCE(used.SoTien, 0) AS TongHoanKhac, audit.SoTienGoc,
               CONVERT(bit, CASE WHEN g.MaThanhToan IS NOT NULL AND p.TrangThai = 'DA_HUY'
                   AND p.ThoiDiemHuy <= DATEADD(hour, -12, p.BatDauDat) THEN 1 ELSE 0 END) AS DuDieuKien
        FROM dbo.v_YeuCauHoanCoc r
        JOIN dbo.THANH_TOAN t ON t.MaThanhToan = r.MaThanhToan
        JOIN dbo.PHIEU_DAT_SAN p ON p.MaDatSan = r.MaDatSan
        JOIN dbo.SAN s ON s.MaSan = p.MaSan
        JOIN dbo.KHACH_HANG k ON k.MaKH = r.MaKH
        LEFT JOIN dbo.NHAN_VIEN n ON n.MaNV = r.MaNVDuyet
        LEFT JOIN dbo.THANH_TOAN g ON g.MaThanhToan = t.MaThanhToanGoc AND g.MaHoaDon = t.MaHoaDon
             AND g.LoaiThanhToan = 'DAT_COC' AND g.TrangThai = 'THANH_CONG'
        OUTER APPLY (
            SELECT SUM(x.SoTien) AS SoTien
            FROM dbo.THANH_TOAN x
            WHERE x.MaThanhToanGoc = g.MaThanhToan AND x.MaThanhToan <> t.MaThanhToan
              AND x.LoaiThanhToan = 'HOAN_COC' AND x.TrangThai IN ('CHO_XU_LY','DA_DUYET','THANH_CONG')
        ) used
        OUTER APPLY (
            SELECT CASE WHEN COUNT_BIG(*) = 1 THEN MAX(amount.SoTien) END AS SoTienGoc
            FROM dbo.NHAT_KY_HE_THONG log
            CROSS APPLY (VALUES (CHARINDEX(N'; duyệt ', log.NoiDung))) marker(Pos)
            CROSS APPLY (VALUES (TRY_CONVERT(decimal(12,0), SUBSTRING(log.NoiDung, 9,
                CASE WHEN marker.Pos > 9 THEN marker.Pos - 9 ELSE 0 END)))) amount(SoTien)
            WHERE r.TrangThai IN ('DA_DUYET','THANH_CONG') AND log.HanhDong = 'DUYET_HOAN_COC'
              AND log.DoiTuong = CONCAT('THANH_TOAN:', t.MaThanhToan)
              AND amount.SoTien >= r.SoTien
              AND log.NoiDung = CONCAT(N'Đề nghị ', amount.SoTien, N'; duyệt ', r.SoTien)
        ) audit
        """);

    private static ManagementRefundItem ToItem(RefundRow r) =>
        new(r.MaThanhToan, r.MaDatSan, r.MaHoaDon, r.HoTen, r.TenSan, r.BatDauDat, r.KetThucDat,
            r.ThoiDiemHuy, r.LyDoHuy, r.ThoiDiem, r.TienCocDaThu,
            r.TrangThai is "CHO_XU_LY" or "TU_CHOI" ? r.SoTien : r.SoTienGoc >= r.SoTien ? r.SoTienGoc : null,
            r.TrangThai is "DA_DUYET" or "THANH_CONG" ? r.SoTien : null,
            r.TrangThai, r.MaNVDuyet, r.TenNVDuyet);

    private static ManagementRefundDetail ToDetail(RefundRow r) =>
        new(ToItem(r), r.MaThanhToanGoc, r.LyDo, r.TenNganHang, r.SoTaiKhoan, r.TenChuTaiKhoan,
            Available(r), r.DuDieuKien, HasBankDetails(r.TenNganHang, r.SoTaiKhoan, r.TenChuTaiKhoan),
            r.MaThamChieu, r.ThoiDiemHoanTat);

    internal static bool HasBankDetails(string bank, string number, string holder) =>
        !string.IsNullOrWhiteSpace(bank) && bank.Length <= 60 && !bank.Any(char.IsControl) &&
        !bank.Equals("Ngân hàng demo", StringComparison.OrdinalIgnoreCase) &&
        !bank.Equals("Ngân hàng mẫu", StringComparison.OrdinalIgnoreCase) &&
        number.Length is > 0 and <= 30 && number.All(char.IsAsciiDigit) && number.Any(c => c != '0') &&
        !string.IsNullOrWhiteSpace(holder) && holder.Length <= 80 && !holder.Any(char.IsControl);

    private static decimal Available(RefundRow row) =>
        row.DuDieuKien ? Math.Max(0m, row.TienCocDaThu - row.TongHoanKhac) : 0m;

    private static void EnsurePayable(RefundRow row, decimal amount)
    {
        if (!row.DuDieuKien || amount > Available(row))
            throw Conflict("Phiếu phải hủy ít nhất 12 giờ trước khi chơi và khoản hoàn phải nằm trong số dư cọc hợp lệ.");
        if (!HasBankDetails(row.TenNganHang, row.SoTaiKhoan, row.TenChuTaiKhoan))
            throw Conflict("Yêu cầu thiếu thông tin tài khoản nhận tiền hợp lệ.");
    }

    private static bool ValidMoney(decimal amount) => amount is > 0 and <= 999999999999m && decimal.Truncate(amount) == amount;
    private static string Money(decimal amount) => amount.ToString("N0", System.Globalization.CultureInfo.GetCultureInfo("vi-VN"));
    private static void CheckId(string id)
    {
        if (string.IsNullOrWhiteSpace(id) || id.Length > 20) throw Invalid("Mã yêu cầu không hợp lệ.");
    }

    private static AuthError Invalid(string message) => new(400, "INVALID_REQUEST", message);
    private static AuthError Conflict(string message) => new(409, "REFUND_NOT_PAYABLE", message);
    private static AuthError Changed() => new(409, "REFUND_STATE_CHANGED", "Yêu cầu đã đổi trạng thái. Hãy tải lại để đối chiếu.");

    private sealed class RefundRow
    {
        public string MaThanhToan { get; set; } = "";
        public string MaDatSan { get; set; } = "";
        public string MaHoaDon { get; set; } = "";
        public string HoTen { get; set; } = "";
        public string TenSan { get; set; } = "";
        public DateTime BatDauDat { get; set; }
        public DateTime KetThucDat { get; set; }
        public DateTime? ThoiDiemHuy { get; set; }
        public string? LyDoHuy { get; set; }
        public DateTime ThoiDiem { get; set; }
        public string TrangThai { get; set; } = "";
        public decimal SoTien { get; set; }
        public string? MaNVDuyet { get; set; }
        public string? TenNVDuyet { get; set; }
        public string LyDo { get; set; } = "";
        public string MaThanhToanGoc { get; set; } = "";
        public string TenNganHang { get; set; } = "";
        public string SoTaiKhoan { get; set; } = "";
        public string TenChuTaiKhoan { get; set; } = "";
        public string? MaThamChieu { get; set; }
        public DateTime? ThoiDiemHoanTat { get; set; }
        public string? MaTaiKhoanNhan { get; set; }
        public decimal TienCocDaThu { get; set; }
        public decimal TongHoanKhac { get; set; }
        public decimal? SoTienGoc { get; set; }
        public bool DuDieuKien { get; set; }
    }
}
