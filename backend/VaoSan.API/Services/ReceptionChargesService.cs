using Microsoft.Data.SqlClient;
using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class ReceptionChargesService(VaoSanDbContext db, ReceptionService reception)
{
    private const decimal MaxInvoiceTotal = 999999999999m;
    internal enum ChargeKind { Service, Product }
    internal enum ChargeChange { Add, Set, Remove }

    public async Task<ReceptionPage<ReceptionServiceItem>> Services(
        string accountId, string? keyword, int page, int pageSize, CancellationToken ct)
    {
        await reception.ActiveEmployee(accountId, ct);
        var term = ReceptionLookupService.SearchTerm(keyword);
        var query = db.Database.SqlQueryRaw<ReceptionServiceRow>("""
            SELECT MaDV, TenDV, DonViTinh, DonGiaHienTai FROM dbo.DICH_VU
            """);
        if (term.Length > 0)
            query = query.Where(s => s.MaDV.ToUpper().Contains(term) || s.TenDV.ToUpper().Contains(term));
        return await ReceptionLookupService.ReadPage(query.OrderBy(s => s.TenDV).ThenBy(s => s.MaDV)
            .Select(s => new ReceptionServiceItem(s.MaDV, s.TenDV, s.DonViTinh, s.DonGiaHienTai)), page, pageSize, ct);
    }

    public async Task<ReceptionProductCatalog> Products(
        string accountId, string? keyword, string? group, int page, int pageSize, CancellationToken ct)
    {
        await reception.ActiveEmployee(accountId, ct);
        var term = ReceptionLookupService.SearchTerm(keyword);
        if (group is not null) CheckId(group);
        var query = db.Database.SqlQueryRaw<ReceptionProductRow>("""
            SELECT p.MaSP, p.TenSP, p.MaDV, d.TenDV, p.DonViTinh, p.DonGiaHienTai, p.SoLuongTon
            FROM dbo.SAN_PHAM p JOIN dbo.DICH_VU d ON d.MaDV = p.MaDV
            """);
        var groupQuery = query.Select(p => new { p.MaDV, p.TenDV }).Distinct();
        if (term.Length > 0)
            query = query.Where(p => p.MaSP.ToUpper().Contains(term) || p.TenSP.ToUpper().Contains(term));
        if (group is not null) query = query.Where(p => p.MaDV == group);

        var items = await ReceptionLookupService.ReadPage(query.OrderBy(p => p.TenSP).ThenBy(p => p.MaSP)
            .Select(p => new ReceptionProductItem(p.MaSP, p.TenSP, p.MaDV, p.TenDV, p.DonViTinh,
                p.DonGiaHienTai, p.SoLuongTon)), page, pageSize, ct);
        var groups = await groupQuery.OrderBy(g => g.TenDV).ThenBy(g => g.MaDV)
            .Select(g => new ReceptionProductGroup(g.MaDV, g.TenDV)).ToListAsync(ct);
        return new(items, groups);
    }

    public async Task<ReceptionCharges> Charges(string accountId, string id, CancellationToken ct)
    {
        CheckId(id);
        await reception.ActiveEmployee(accountId, ct);
        await using var transaction = await db.Database.BeginTransactionAsync(ct);
        var context = await ReadContext(id, ct);
        var result = await ReadCharges(context, ct);
        await transaction.CommitAsync(ct);
        return result;
    }

    internal async Task<ReceptionCharges> Change(string accountId, string id, string? item, ChargeKind kind,
        ChargeChange change, int quantity, int? expected, CancellationToken ct)
    {
        CheckId(id);
        CheckId(item);
        if (change != ChargeChange.Remove && (quantity is < 1 or > short.MaxValue))
            throw Invalid("Số lượng phải từ 1 đến 32767.");
        if (expected is { } given && (given < (change == ChargeChange.Add ? 0 : 1) || given > short.MaxValue))
            throw Invalid("Số lượng đối chiếu không hợp lệ.");

        await using var transaction = await db.Database.BeginTransactionAsync(ct);
        await reception.ActiveEmployee(accountId, ct);
        var context = await ReadContext(id, ct);
        if (!context.CanEdit)
            throw Locked();

        var code = item!;
        var oldQuantity = await Quantity(context, code, kind, ct);
        if (expected is { } previous && oldQuantity != previous)
            throw Conflict("CHARGE_CHANGED", "Dòng đã thay đổi. Hãy tải lại chi phí trước khi sửa.");
        if (oldQuantity == 0 && change != ChargeChange.Add)
            throw Missing("Không tìm thấy dòng chi phí.");

        var target = change switch
        {
            ChargeChange.Add => oldQuantity + quantity,
            ChargeChange.Set => quantity,
            _ => 0
        };
        if (target > short.MaxValue) throw Invalid("Tổng số lượng của một dòng không được vượt 32767.");

        if (kind == ChargeKind.Product)
            await CheckStock(code, target - oldQuantity, ct);
        else if (change == ChargeChange.Add)
            await CheckService(code, ct);

        if (target != oldQuantity)
            await WriteLine(context, code, kind, change, (short)quantity, ct);

        var result = await ReadCharges(context, ct);
        // Cho phép giảm hoặc xóa để sửa hóa đơn nháp cũ đã vượt giới hạn từ trước.
        if (target > oldQuantity && result.TongChiPhi > MaxInvoiceTotal)
            throw Conflict("INVOICE_TOTAL_LIMIT", "Tổng chi phí vượt giới hạn của hóa đơn.");
        await transaction.CommitAsync(ct);
        return result;
    }

    private sealed record ChargeContext(ReceptionChargeBookingRow Booking, ReceptionChargeInvoiceRow Invoice)
    {
        public bool CanEdit => Invoice.TrangThai == "NHAP" && Booking.TrangThai == "DANG_SU_DUNG" &&
            Booking.GioNhanSanThucTe.HasValue && !Booking.GioTraSanThucTe.HasValue;
    }

    private async Task<ChargeContext> ReadContext(string id, CancellationToken ct)
    {
        // Khóa phiếu trước hóa đơn, cùng thứ tự với tất toán và các thao tác vòng đời phiếu.
        var booking = await db.Database.SqlQuery<ReceptionChargeBookingRow>($"""
            SELECT MaDatSan, TrangThai, GioNhanSanThucTe, GioTraSanThucTe
            FROM dbo.PHIEU_DAT_SAN WITH (UPDLOCK, HOLDLOCK)
            WHERE MaDatSan = CONVERT(varchar(20), {id})
            """).SingleOrDefaultAsync(ct) ?? throw Missing("Không tìm thấy phiếu đặt sân.");
        var invoice = await db.Database.SqlQuery<ReceptionChargeInvoiceRow>($"""
            SELECT MaHoaDon, TrangThai FROM dbo.HOA_DON WITH (UPDLOCK, HOLDLOCK)
            WHERE MaDatSan = CONVERT(varchar(20), {booking.MaDatSan})
            """).SingleOrDefaultAsync(ct) ?? throw Missing("Phiếu chưa có hóa đơn liên kết.");
        return new(booking, invoice);
    }

    private async Task<ReceptionCharges> ReadCharges(ChargeContext context, CancellationToken ct)
    {
        var booking = context.Booking;
        var invoice = context.Invoice;
        var totals = await db.Database.SqlQuery<ReceptionChargeTotalsRow>($"""
            SELECT TienSan, TienDichVu, TienSanPham, TongTien AS TongChiPhi
            FROM dbo.func_TinhCacKhoanTienHoaDon(CONVERT(varchar(20), {invoice.MaHoaDon}))
            """).SingleAsync(ct);
        var lines = await Lines(booking.MaDatSan, invoice.MaHoaDon, ct);
        return new(booking.MaDatSan, invoice.MaHoaDon, booking.TrangThai, invoice.TrangThai, context.CanEdit, lines,
            totals.TienSan, totals.TienDichVu, totals.TienSanPham, totals.TienDichVu + totals.TienSanPham, totals.TongChiPhi);
    }

    internal Task<List<ReceptionChargeLine>> Lines(string bookingId, string invoiceId, CancellationToken ct) =>
        db.Database.SqlQuery<ReceptionChargeLineRow>($"""
            SELECT 'DICH_VU' AS Loai, c.MaDV AS MaMatHang, d.TenDV AS TenMatHang, d.DonViTinh,
                   CONVERT(int, c.SoLuong) AS SoLuong, c.DonGiaApDung,
                   CONVERT(decimal(18,0), c.SoLuong) * c.DonGiaApDung AS ThanhTien,
                   CONVERT(int, NULL) AS SoLuongTon
            FROM dbo.CHI_TIET_DICH_VU c JOIN dbo.DICH_VU d ON d.MaDV = c.MaDV
            WHERE c.MaDatSan = CONVERT(varchar(20), {bookingId})
            UNION ALL
            SELECT 'SAN_PHAM', c.MaSP, p.TenSP, p.DonViTinh, CONVERT(int, c.SoLuong),
                   c.DonGiaApDung, CONVERT(decimal(18,0), c.SoLuong) * c.DonGiaApDung, p.SoLuongTon
            FROM dbo.CHI_TIET_SAN_PHAM c JOIN dbo.SAN_PHAM p ON p.MaSP = c.MaSP
            WHERE c.MaHoaDon = CONVERT(varchar(20), {invoiceId})
            """).OrderBy(c => c.Loai).ThenBy(c => c.TenMatHang).ThenBy(c => c.MaMatHang)
            .Select(c => new ReceptionChargeLine(c.Loai, c.MaMatHang, c.TenMatHang, c.DonViTinh, c.SoLuong,
                c.DonGiaApDung, c.ThanhTien, c.SoLuongTon)).ToListAsync(ct);

    private Task<int> Quantity(ChargeContext context, string item, ChargeKind kind, CancellationToken ct) =>
        (kind == ChargeKind.Service
            ? db.Database.SqlQuery<int>($"""
                SELECT CONVERT(int, SoLuong) AS [Value] FROM dbo.CHI_TIET_DICH_VU
                WHERE MaDatSan = CONVERT(varchar(20), {context.Booking.MaDatSan}) AND MaDV = CONVERT(varchar(20), {item})
                """)
            : db.Database.SqlQuery<int>($"""
                SELECT CONVERT(int, SoLuong) AS [Value] FROM dbo.CHI_TIET_SAN_PHAM
                WHERE MaHoaDon = CONVERT(varchar(20), {context.Invoice.MaHoaDon}) AND MaSP = CONVERT(varchar(20), {item})
                """)).SingleOrDefaultAsync(ct);

    private async Task CheckService(string id, CancellationToken ct)
    {
        var price = await db.Database.SqlQuery<decimal?>($"""
            SELECT DonGiaHienTai AS [Value] FROM dbo.DICH_VU WITH (HOLDLOCK)
            WHERE MaDV = CONVERT(varchar(20), {id})
            """).SingleOrDefaultAsync(ct) ?? throw Missing("Không tìm thấy dịch vụ.");
        if (price == 0) throw Invalid("Nhóm dịch vụ có giá 0. Hãy chọn một sản phẩm cụ thể.");
    }

    private async Task CheckStock(string id, int delta, CancellationToken ct)
    {
        // Giữ khóa sản phẩm đến khi trigger áp dụng phần chênh lệch.
        var stock = await db.Database.SqlQuery<int?>($"""
            SELECT SoLuongTon AS [Value] FROM dbo.SAN_PHAM WITH (UPDLOCK, HOLDLOCK)
            WHERE MaSP = CONVERT(varchar(20), {id})
            """).SingleOrDefaultAsync(ct) ?? throw Missing("Không tìm thấy sản phẩm.");
        if (delta > stock)
            throw Conflict("STOCK_UNAVAILABLE", $"Tồn kho hiện còn {stock}. Không đủ để tăng số lượng.");
        if ((long)stock - delta > int.MaxValue)
            throw Conflict("STOCK_LIMIT", "Số lượng hoàn vào kho vượt giới hạn lưu tồn kho.");
    }

    private async Task WriteLine(ChargeContext context, string item, ChargeKind kind,
        ChargeChange change, short quantity, CancellationToken ct)
    {
        var bookingId = context.Booking.MaDatSan;
        var invoiceId = context.Invoice.MaHoaDon;
        FormattableString sql = (kind, change) switch
        {
            (ChargeKind.Service, ChargeChange.Add) =>
                $"EXEC dbo.proc_ThemDichVu @MaDatSan={bookingId}, @MaDV={item}, @SoLuong={quantity}",
            (ChargeKind.Product, ChargeChange.Add) =>
                $"EXEC dbo.proc_ThemSanPham @MaHoaDon={invoiceId}, @MaSP={item}, @SoLuong={quantity}",
            (ChargeKind.Service, ChargeChange.Set) => $"""
                UPDATE dbo.CHI_TIET_DICH_VU SET SoLuong = {quantity}
                WHERE MaDatSan = CONVERT(varchar(20), {bookingId}) AND MaDV = CONVERT(varchar(20), {item})
                """,
            (ChargeKind.Product, ChargeChange.Set) => $"""
                UPDATE dbo.CHI_TIET_SAN_PHAM SET SoLuong = {quantity}
                WHERE MaHoaDon = CONVERT(varchar(20), {invoiceId}) AND MaSP = CONVERT(varchar(20), {item})
                """,
            (ChargeKind.Service, ChargeChange.Remove) => $"""
                DELETE FROM dbo.CHI_TIET_DICH_VU
                WHERE MaDatSan = CONVERT(varchar(20), {bookingId}) AND MaDV = CONVERT(varchar(20), {item})
                """,
            (ChargeKind.Product, ChargeChange.Remove) => $"""
                DELETE FROM dbo.CHI_TIET_SAN_PHAM
                WHERE MaHoaDon = CONVERT(varchar(20), {invoiceId}) AND MaSP = CONVERT(varchar(20), {item})
                """,
            _ => throw new ArgumentOutOfRangeException(nameof(change))
        };
        try
        {
            await db.Database.ExecuteSqlInterpolatedAsync(sql, ct);
        }
        catch (SqlException error) when (error.Number is 51008 or 51204 or 51207 or 51208 or 51209 ||
            (error.Number == 547 && kind == ChargeKind.Product))
        {
            throw error.Number switch
            {
                51008 or 51204 => Locked(),
                51207 => Invalid("Số lượng phải lớn hơn 0."),
                51208 => Missing("Không tìm thấy sản phẩm."),
                51209 => Conflict("SERVICE_UNAVAILABLE", "Dịch vụ hiện không thể thêm trực tiếp."),
                _ => Conflict("STOCK_UNAVAILABLE", "Tồn kho không đủ để cập nhật sản phẩm. Hãy tải lại.")
            };
        }
    }

    private static void CheckId(string? id)
    {
        if (string.IsNullOrWhiteSpace(id) || id.Length > 20) throw Invalid("Mã tra cứu không hợp lệ.");
    }

    private static AuthError Invalid(string message) => new(400, "INVALID_REQUEST", message);
    private static AuthError Missing(string message) => new(404, "NOT_FOUND", message);
    private static AuthError Conflict(string code, string message) => new(409, code, message);
    private static AuthError Locked() =>
        Conflict("CHARGES_LOCKED", "Chỉ được sửa chi phí trên hóa đơn nháp của phiếu đang sử dụng.");
}
