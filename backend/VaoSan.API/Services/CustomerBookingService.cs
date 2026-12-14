using System.Data;
using Microsoft.Data.SqlClient;
using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Storage;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class CustomerBookingService(VaoSanDbContext db, ReceptionHoldService receptionHold)
{
    private async Task<string> CustomerId(string accountId, CancellationToken ct)
    {
        var customer = await db.KhachHang.AsNoTracking()
            .Where(k => k.MaTaiKhoan == accountId)
            .Select(k => k.MaKH)
            .SingleOrDefaultAsync(ct);
        if (customer is null) throw new AuthError(404, "CUSTOMER_NOT_FOUND", "Không tìm thấy hồ sơ khách hàng.");
        return customer;
    }

    public async Task<ReceptionHoldQuote> Quote(string accountId, CustomerQuoteRequest request, CancellationToken ct)
    {
        await CustomerId(accountId, ct);
        var (court, start, end) = Slot(request);
        return await receptionHold.QuoteSlot(court, start, end, ct);
    }

    public async Task<CustomerBookingItem> Hold(string accountId, CustomerHoldRequest request, CancellationToken ct)
    {
        var customerId = await CustomerId(accountId, ct);
        if (request.Slot is null) throw Invalid("Thông tin khung giờ không được để trống.");
        var (court, start, end) = Slot(request.Slot);
        if (!ReceptionHoldService.ValidMoney(request.TienSanDaChot) || !ReceptionHoldService.ValidMoney(request.TienCocYeuCau))
            throw Invalid("Cần báo giá hợp lệ trước khi giữ sân.");

        CustomerBookingItem booking;
        await using var transaction = await db.Database.BeginTransactionAsync(ct);
        try
        {
            await using var command = db.Database.GetDbConnection().CreateCommand();
            command.Transaction = transaction.GetDbTransaction();
            command.CommandText = "EXEC dbo.proc_DatSan @MaKH=@MaKH, @MaSan=@MaSan, @BatDau=@BatDau, @KetThuc=@KetThuc, @MaDatSan=@MaDatSan OUTPUT";
            command.Parameters.Add(new SqlParameter("@MaKH", SqlDbType.VarChar, 20) { Value = customerId });
            command.Parameters.Add(new SqlParameter("@MaSan", SqlDbType.VarChar, 20) { Value = court });
            command.Parameters.Add(new SqlParameter("@BatDau", SqlDbType.DateTime2) { Value = start });
            command.Parameters.Add(new SqlParameter("@KetThuc", SqlDbType.DateTime2) { Value = end });
            var outParam = new SqlParameter("@MaDatSan", SqlDbType.VarChar, 20) { Direction = ParameterDirection.Output };
            command.Parameters.Add(outParam);

            if (command.Connection?.State != ConnectionState.Open)
                await db.Database.OpenConnectionAsync(ct);

            await command.ExecuteNonQueryAsync(ct);
            if (outParam.Value is not string id || string.IsNullOrEmpty(id))
                throw Conflict("BOOKING_FAILED", "Không thể khởi tạo phiếu đặt sân.");

            booking = await GetBookingDetailInternal(customerId, id, ct)
                ?? throw Conflict("BOOKING_FAILED", "Không thể khởi tạo phiếu đặt sân.");
            if (booking.TienSan != request.TienSanDaChot || booking.TienCocYeuCau != request.TienCocYeuCau)
                throw Conflict("QUOTE_CHANGED", "Giá đã thay đổi. Vui lòng kiểm tra giá lại trước khi giữ sân.");
            await transaction.CommitAsync(ct);
        }
        catch (SqlException ex)
        {
            throw ex.Number switch
            {
                51101 => Conflict("COURT_CLOSED", ex.Message),
                51102 => Invalid(ex.Message),
                51302 or 51303 => Conflict("ACCOUNT_ERROR", ex.Message),
                _ => Conflict("SQL_ERROR", string.IsNullOrWhiteSpace(ex.Message) ? "Không thể giữ sân." : ex.Message)
            };
        }

        await NotifyCustomer(accountId,
            $"Bạn đã giữ chỗ {booking.TenSan} ({booking.BatDau:HH:mm} – {booking.KetThuc:HH:mm} {booking.BatDau:dd/MM}). Vui lòng thanh toán cọc {booking.TienCocYeuCau:N0}đ trong 15 phút.",
            "DAT_SAN", booking.MaDatSan, ct);

        return booking;
    }

    public async Task<CustomerBookingItem> Deposit(
        string accountId, string bookingId, CustomerDepositRequest request, CancellationToken ct)
    {
        var customerId = await CustomerId(accountId, ct);
        var booking = await GetBookingDetailInternal(customerId, bookingId, ct);
        if (booking is null || booking.PassRole == "DA_CHUYEN_NHUONG")
            throw new AuthError(404, "BOOKING_NOT_FOUND", "Không tìm thấy phiếu đặt sân.");

        if (request.SoTien <= 0 || request.SoTien != booking.TienCocYeuCau)
            throw Invalid("Số tiền cọc không chính xác.");

        var method = string.IsNullOrWhiteSpace(request.PhuongThuc) ? "NGAN_HANG" : request.PhuongThuc.Trim();
        if (method is not ("NGAN_HANG" or "VI_DIEN_TU"))
            throw Invalid("Phương thức thanh toán cọc không hợp lệ.");
        var reference = string.IsNullOrWhiteSpace(request.MaThamChieu)
            ? $"DEP_{bookingId}_{DateTime.UtcNow.Ticks}"
            : request.MaThamChieu;

        try
        {
            await using var command = db.Database.GetDbConnection().CreateCommand();
            command.CommandText = "EXEC dbo.proc_XacNhanCoc @MaDatSan=@MaDatSan, @SoTien=@SoTien, @PhuongThuc=@PhuongThuc, @MaThamChieu=@MaThamChieu";
            command.Parameters.Add(new SqlParameter("@MaDatSan", SqlDbType.VarChar, 20) { Value = bookingId });
            command.Parameters.Add(new SqlParameter("@SoTien", SqlDbType.Decimal) { Precision = 12, Scale = 0, Value = request.SoTien });
            command.Parameters.Add(new SqlParameter("@PhuongThuc", SqlDbType.VarChar, 12) { Value = method });
            command.Parameters.Add(new SqlParameter("@MaThamChieu", SqlDbType.VarChar, 80) { Value = reference });

            if (command.Connection?.State != ConnectionState.Open)
                await db.Database.OpenConnectionAsync(ct);

            await command.ExecuteNonQueryAsync(ct);
        }
        catch (SqlException ex)
        {
            throw ex.Number switch
            {
                51104 => Conflict("HOLD_EXPIRED", ex.Message),
                51105 => Invalid(ex.Message),
                _ => Conflict("SQL_ERROR", string.IsNullOrWhiteSpace(ex.Message) ? "Không thể xác nhận cọc." : ex.Message)
            };
        }

        var updated = await GetBookingDetailInternal(customerId, bookingId, ct);
        if (updated is null) throw Conflict("DEPOSIT_FAILED", "Không thể cập nhật phiếu đặt.");

        await NotifyCustomer(accountId,
            $"Bạn đã thanh toán cọc {request.SoTien:N0}đ cho booking {bookingId}. Xuất trình mã đặt sân khi nhận sân.",
            "DAT_COC_THANH_CONG", bookingId, ct);

        return updated;
    }

    public async Task<CustomerBookingItem> CancelBooking(
        string accountId, string bookingId, CustomerCancelRequest request, CancellationToken ct)
    {
        var customerId = await CustomerId(accountId, ct);
        if (string.IsNullOrWhiteSpace(bookingId) || bookingId.Length > 20) throw Invalid("Mã phiếu không hợp lệ.");
        var reason = string.IsNullOrWhiteSpace(request.LyDo) ? "Khách hủy lịch cá nhân" : request.LyDo.Trim();
        if (reason.Length > 250) throw Invalid("Lý do hủy dài tối đa 250 ký tự.");

        await using var transaction = await db.Database.BeginTransactionAsync(ct);
        var owned = await db.Database.SqlQuery<string>($"""
            SELECT MaDatSan AS [Value] FROM dbo.PHIEU_DAT_SAN WITH (UPDLOCK, HOLDLOCK)
            WHERE MaDatSan = CONVERT(varchar(20), {bookingId}) AND MaKH = CONVERT(varchar(20), {customerId})
            """).SingleOrDefaultAsync(ct);
        if (owned is null) throw new AuthError(404, "BOOKING_NOT_FOUND", "Không tìm thấy phiếu đặt sân.");
        try
        {
            await db.Database.ExecuteSqlInterpolatedAsync($"""
                EXEC dbo.proc_HuyDatSan @MaDatSan={owned}, @LyDo={reason}
                """, ct);
            var paidDeposit = await db.Database.SqlQuery<decimal?>($"""
                SELECT t.SoTien AS [Value]
                FROM dbo.PHIEU_DAT_SAN p
                JOIN dbo.HOA_DON h ON h.MaDatSan = p.MaDatSan
                JOIN dbo.THANH_TOAN t ON t.MaHoaDon = h.MaHoaDon
                WHERE p.MaDatSan = CONVERT(varchar(20), {owned})
                  AND p.ThoiDiemHuy <= DATEADD(hour, -12, p.BatDauDat)
                  AND t.LoaiThanhToan = 'DAT_COC' AND t.TrangThai = 'THANH_CONG'
                """).SingleOrDefaultAsync(ct);
            if (paidDeposit is > 0)
            {
                var bankName = request.TenNganHang?.Trim() ?? "";
                var accountNumber = request.SoTaiKhoan?.Trim() ?? "";
                var accountHolder = request.TenChuTaiKhoan?.Trim() ?? "";
                if (!ManagementRefundService.HasBankDetails(bankName, accountNumber, accountHolder))
                    throw new AuthError(400, "REFUND_BANK_REQUIRED", "Nhập ngân hàng, số tài khoản và tên chủ tài khoản nhận hoàn cọc.");
                await db.Database.ExecuteSqlInterpolatedAsync($"""
                    DECLARE @MaThanhToan varchar(20);
                    EXEC dbo.proc_YeuCauHoanCoc @MaDatSan={owned}, @SoTien={paidDeposit.Value}, @LyDo={reason},
                        @TenNganHang={bankName}, @SoTaiKhoan={accountNumber}, @TenChuTaiKhoan={accountHolder},
                        @MaThanhToan=@MaThanhToan OUTPUT;
                    """, ct);
            }
        }
        catch (SqlException ex) when (ex.Number is 51006 or 51120 or 51211 or 51212 or 51301)
        {
            throw ex.Number switch
            {
                51211 or 51212 => Invalid(ex.Message),
                _ => Conflict("REFUND_UNAVAILABLE", "Phiếu hoặc khoản cọc đã thay đổi. Hãy tải lại và kiểm tra trước khi hủy.")
            };
        }
        var updated = await GetBookingDetailInternal(customerId, bookingId, ct);
        if (updated is null) throw Conflict("CANCEL_FAILED", "Không thể lấy lại thông tin phiếu đã hủy.");
        await transaction.CommitAsync(ct);

        await NotifyCustomer(accountId,
            $"Booking {bookingId} ({updated.TenSan}) đã được hủy. Lý do: {reason}.",
            "HUY_DAT_SAN", bookingId, ct);

        return updated;
    }

    public async Task<CustomerBookingItem> RescheduleBooking(
        string accountId, CustomerRescheduleRequest request, CancellationToken ct)
    {
        var customerId = await CustomerId(accountId, ct);
        if (string.IsNullOrWhiteSpace(request.MaDatSan)) throw Invalid("Mã phiếu đặt không hợp lệ.");
        if (request.NgayMoi is not { } day || request.GioBatDauMoi is not { } start || request.GioKetThucMoi is not { } end || start >= end)
            throw Invalid("Chọn ngày và khung giờ mới hợp lệ.");

        var startDateTime = day.ToDateTime(start);
        var endDateTime = day.ToDateTime(end);

        try
        {
            await using var command = db.Database.GetDbConnection().CreateCommand();
            command.CommandText = "EXEC dbo.proc_DoiLichDatSan @MaDatSan=@MaDatSan, @MaKH=@MaKH, @BatDauMoi=@BatDauMoi, @KetThucMoi=@KetThucMoi";
            command.Parameters.Add(new SqlParameter("@MaDatSan", SqlDbType.VarChar, 20) { Value = request.MaDatSan });
            command.Parameters.Add(new SqlParameter("@MaKH", SqlDbType.VarChar, 20) { Value = customerId });
            command.Parameters.Add(new SqlParameter("@BatDauMoi", SqlDbType.DateTime2) { Value = startDateTime });
            command.Parameters.Add(new SqlParameter("@KetThucMoi", SqlDbType.DateTime2) { Value = endDateTime });

            if (command.Connection?.State != ConnectionState.Open)
                await db.Database.OpenConnectionAsync(ct);

            await command.ExecuteNonQueryAsync(ct);
        }
        catch (SqlException ex)
        {
            throw ex.Number switch
            {
                51305 or 51306 => Invalid(ex.Message),
                _ => Conflict("SQL_ERROR", string.IsNullOrWhiteSpace(ex.Message) ? "Không thể dời lịch đặt." : ex.Message)
            };
        }

        var updated = await GetBookingDetailInternal(customerId, request.MaDatSan, ct);
        if (updated is null) throw Conflict("RESCHEDULE_FAILED", "Không thể lấy lại thông tin phiếu đã dời lịch.");

        await NotifyCustomer(accountId,
            $"Booking {updated.MaDatSan} ({updated.TenSan}) đã được dời sang {updated.BatDau:HH:mm} – {updated.KetThuc:HH:mm} ngày {updated.BatDau:dd/MM/yyyy}.",
            "DOI_LICH", updated.MaDatSan, ct);

        return updated;
    }

    public async Task<List<CustomerPassItem>> GetPassMarket(CancellationToken ct)
    {
        var rows = await db.Database.SqlQueryRaw<CustomerPassRow>("""
            SELECT p.MaTinPass, p.MaDatSan, p.MaKHDang, p.GiaPass, p.ThoiDiemDang,
                   p.MaSan, p.TenSan, m.MaMon, m.TenMon, p.BatDauDat AS BatDau, p.KetThucDat AS KetThuc,
                   p.TienSanDaChot AS TienSan, p.TienCocYeuCau
            FROM dbo.v_TinPassSanDangMo p
            JOIN dbo.LOAI_SAN l ON l.MaLoaiSan = p.MaLoaiSan
            JOIN dbo.MON_THE_THAO m ON m.MaMon = l.MaMon
            ORDER BY ThoiDiemDang DESC
            """)
            .ToListAsync(ct);

        return rows.Select(r => new CustomerPassItem(
            r.MaTinPass, r.MaDatSan, r.MaKHDang, r.GiaPass, r.ThoiDiemDang,
            r.MaSan, r.TenSan, r.MaMon, r.TenMon, r.BatDau, r.KetThuc, r.TienSan, r.TienCocYeuCau
        )).ToList();
    }

    public async Task<CustomerPassItem> PostPass(string accountId, CustomerPostPassRequest request, CancellationToken ct)
    {
        var customerId = await CustomerId(accountId, ct);
        if (string.IsNullOrWhiteSpace(request.MaDatSan)) throw Invalid("Mã phiếu đặt không hợp lệ.");
        if (request.GiaPass <= 0) throw Invalid("Giá pass phải lớn hơn 0.");

        string? passId;
        try
        {
            await using var command = db.Database.GetDbConnection().CreateCommand();
            command.CommandText = "EXEC dbo.proc_DangPassSan @MaDatSan=@MaDatSan, @MaKH=@MaKH, @GiaPass=@GiaPass, @MaTinPass=@MaTinPass OUTPUT";
            command.Parameters.Add(new SqlParameter("@MaDatSan", SqlDbType.VarChar, 20) { Value = request.MaDatSan });
            command.Parameters.Add(new SqlParameter("@MaKH", SqlDbType.VarChar, 20) { Value = customerId });
            command.Parameters.Add(new SqlParameter("@GiaPass", SqlDbType.Decimal) { Precision = 12, Scale = 0, Value = request.GiaPass });
            var outParam = new SqlParameter("@MaTinPass", SqlDbType.VarChar, 20) { Direction = ParameterDirection.Output };
            command.Parameters.Add(outParam);

            if (command.Connection?.State != ConnectionState.Open)
                await db.Database.OpenConnectionAsync(ct);

            await command.ExecuteNonQueryAsync(ct);
            passId = outParam.Value as string;
        }
        catch (SqlException ex)
        {
            throw ex.Number switch
            {
                51401 or 51402 or 51403 or 51404 => Invalid(ex.Message),
                _ => Conflict("SQL_ERROR", string.IsNullOrWhiteSpace(ex.Message) ? "Không thể đăng tin pass." : ex.Message)
            };
        }

        if (string.IsNullOrEmpty(passId)) throw Conflict("PASS_FAILED", "Không thể tạo tin pass.");

        var item = await db.Database.SqlQueryRaw<CustomerPassRow>("""
            SELECT p.MaTinPass, p.MaDatSan, p.MaKHDang, p.GiaPass, p.ThoiDiemDang,
                   p.MaSan, p.TenSan, m.MaMon, m.TenMon, p.BatDauDat AS BatDau, p.KetThucDat AS KetThuc,
                   p.TienSanDaChot AS TienSan, p.TienCocYeuCau
            FROM dbo.v_TinPassSanDangMo p
            JOIN dbo.LOAI_SAN l ON l.MaLoaiSan = p.MaLoaiSan
            JOIN dbo.MON_THE_THAO m ON m.MaMon = l.MaMon
            WHERE MaTinPass = @MaTinPass
            """, Code("@MaTinPass", passId))
            .FirstOrDefaultAsync(ct);

        if (item is null) throw Conflict("PASS_FAILED", "Tin pass đã được tạo.");

        await NotifyCustomer(accountId,
            $"Bạn đã đăng tin pass {item.TenSan} ({item.BatDau:HH:mm} – {item.KetThuc:HH:mm} {item.BatDau:dd/MM}) với giá {item.GiaPass:N0}đ.",
            "PASS_SAN_THANH_CONG", item.MaDatSan, ct);

        return new CustomerPassItem(
            item.MaTinPass, item.MaDatSan, item.MaKHDang, item.GiaPass, item.ThoiDiemDang,
            item.MaSan, item.TenSan, item.MaMon, item.TenMon, item.BatDau, item.KetThuc, item.TienSan, item.TienCocYeuCau
        );
    }

    public async Task<bool> WithdrawPass(string accountId, string passId, CancellationToken ct)
    {
        var customerId = await CustomerId(accountId, ct);
        try
        {
            await using var command = db.Database.GetDbConnection().CreateCommand();
            command.CommandText = "EXEC dbo.proc_RutTinPassSan @MaTinPass=@MaTinPass, @MaKH=@MaKH";
            command.Parameters.Add(new SqlParameter("@MaTinPass", SqlDbType.VarChar, 20) { Value = passId });
            command.Parameters.Add(new SqlParameter("@MaKH", SqlDbType.VarChar, 20) { Value = customerId });

            if (command.Connection?.State != ConnectionState.Open)
                await db.Database.OpenConnectionAsync(ct);

            await command.ExecuteNonQueryAsync(ct);
            return true;
        }
        catch (SqlException ex)
        {
            throw ex.Number switch
            {
                51405 or 51406 => Invalid(ex.Message),
                _ => Conflict("SQL_ERROR", string.IsNullOrWhiteSpace(ex.Message) ? "Không thể rút tin pass." : ex.Message)
            };
        }
    }

    public async Task<CustomerBookingItem> AcceptPass(string accountId, string passId, CancellationToken ct)
    {
        var customerId = await CustomerId(accountId, ct);
        string? bookingId;
        try
        {
            await using var command = db.Database.GetDbConnection().CreateCommand();
            command.CommandText = "EXEC dbo.proc_NhanPassSan @MaTinPass=@MaTinPass, @MaKHNhan=@MaKHNhan, @MaDatSan=@MaDatSan OUTPUT";
            command.Parameters.Add(new SqlParameter("@MaTinPass", SqlDbType.VarChar, 20) { Value = passId });
            command.Parameters.Add(new SqlParameter("@MaKHNhan", SqlDbType.VarChar, 20) { Value = customerId });
            var outParam = new SqlParameter("@MaDatSan", SqlDbType.VarChar, 20) { Direction = ParameterDirection.Output };
            command.Parameters.Add(outParam);

            if (command.Connection?.State != ConnectionState.Open)
                await db.Database.OpenConnectionAsync(ct);

            await command.ExecuteNonQueryAsync(ct);
            bookingId = outParam.Value as string;
        }
        catch (SqlException ex)
        {
            throw ex.Number switch
            {
                51407 or 51408 => Invalid(ex.Message),
                _ => Conflict("SQL_ERROR", string.IsNullOrWhiteSpace(ex.Message) ? "Không thể nhận pass sân." : ex.Message)
            };
        }

        if (string.IsNullOrEmpty(bookingId)) throw Conflict("ACCEPT_PASS_FAILED", "Không thể nhận phiếu pass.");

        var booking = await GetBookingDetailInternal(customerId, bookingId, ct);
        if (booking is null) throw Conflict("ACCEPT_PASS_FAILED", "Không thể lấy thông tin phiếu vừa nhận.");

        await NotifyCustomer(accountId,
            $"Bạn đã nhận chuyển nhượng {booking.TenSan} ({booking.BatDau:HH:mm} – {booking.KetThuc:HH:mm} {booking.BatDau:dd/MM}). Mã phiếu: {booking.MaDatSan}.",
            "PASS_SAN_THANH_CONG", booking.MaDatSan, ct);

        return booking;
    }

    public async Task<List<CustomerBookingItem>> MyBookings(string accountId, CancellationToken ct)
    {
        var customerId = await CustomerId(accountId, ct);
        var rows = await db.Database.SqlQueryRaw<ReceptionScheduleRow>("""
            SELECT p.MaDatSan, p.MaSan, s.TenSan, m.MaMon, m.TenMon, p.BatDauDat, p.KetThucDat,
                   p.TienSanDaChot, p.TienCocYeuCau, p.TrangThaiHienThi, p.NgayLap, p.HanGiuCho,
                   tp.MaTinPass, tp.GiaPass, tp.TrangThaiPass, tp.MaKHDang, tp.MaKHNhan,
                   khDang.HoTen AS TenNguoiDang, khNhan.HoTen AS TenNguoiNhan,
                   COALESCE(coc.SoTien, 0) AS TienCocDaTra, SYSDATETIME() AS BayGio,
                   hoan.TrangThai AS TrangThaiHoanCoc, hoan.SoTien AS TienHoanCoc
            FROM dbo.v_LichDatSan p
            JOIN dbo.SAN s ON s.MaSan = p.MaSan
            JOIN dbo.LOAI_SAN l ON l.MaLoaiSan = s.MaLoaiSan
            JOIN dbo.MON_THE_THAO m ON m.MaMon = l.MaMon
            OUTER APPLY (
                SELECT TOP 1 t.MaTinPass, t.GiaPass, t.TrangThai AS TrangThaiPass, t.MaKHDang, t.MaKHNhan
                FROM dbo.TIN_PASS_SAN t
                WHERE t.MaDatSan = p.MaDatSan AND (p.MaKH = @MaKH OR (t.MaKHDang = @MaKH AND t.TrangThai = 'DA_NHAN'))
                ORDER BY t.ThoiDiemDang DESC, t.MaTinPass DESC
            ) tp
            OUTER APPLY (
                SELECT SUM(t.SoTien) AS SoTien
                FROM dbo.HOA_DON h JOIN dbo.THANH_TOAN t ON t.MaHoaDon = h.MaHoaDon
                WHERE h.MaDatSan = p.MaDatSan AND t.LoaiThanhToan = 'DAT_COC' AND t.TrangThai = 'THANH_CONG'
            ) coc
            OUTER APPLY (
                SELECT TOP (1) t.TrangThai, t.SoTien
                FROM dbo.HOA_DON h JOIN dbo.THANH_TOAN t ON t.MaHoaDon = h.MaHoaDon
                WHERE h.MaDatSan = p.MaDatSan AND t.LoaiThanhToan = 'HOAN_COC' AND p.MaKH = @MaKH
                ORDER BY t.ThoiDiem DESC, t.MaThanhToan DESC
            ) hoan
            LEFT JOIN dbo.KHACH_HANG khDang ON khDang.MaKH = tp.MaKHDang
            LEFT JOIN dbo.KHACH_HANG khNhan ON khNhan.MaKH = tp.MaKHNhan
            WHERE p.MaKH = @MaKH OR tp.MaKHDang = @MaKH
            ORDER BY p.NgayLap DESC
            """, Code("@MaKH", customerId))
            .ToListAsync(ct);

        return rows.Select(r => MapBookingItem(r, customerId)).ToList();
    }

    public async Task<CustomerBookingItem> GetBookingDetail(string accountId, string bookingId, CancellationToken ct)
    {
        var customerId = await CustomerId(accountId, ct);
        var booking = await GetBookingDetailInternal(customerId, bookingId, ct);
        if (booking is null) throw new AuthError(404, "BOOKING_NOT_FOUND", "Không tìm thấy phiếu đặt sân.");
        return booking;
    }

    private async Task<CustomerBookingItem?> GetBookingDetailInternal(string customerId, string bookingId, CancellationToken ct)
    {
        var item = await db.Database.SqlQueryRaw<ReceptionScheduleRow>("""
            SELECT p.MaDatSan, p.MaSan, s.TenSan, m.MaMon, m.TenMon, p.BatDauDat, p.KetThucDat,
                   p.TienSanDaChot, p.TienCocYeuCau, p.TrangThaiHienThi, p.NgayLap, p.HanGiuCho,
                   tp.MaTinPass, tp.GiaPass, tp.TrangThaiPass, tp.MaKHDang, tp.MaKHNhan,
                   khDang.HoTen AS TenNguoiDang, khNhan.HoTen AS TenNguoiNhan,
                   COALESCE(coc.SoTien, 0) AS TienCocDaTra, SYSDATETIME() AS BayGio,
                   hoan.TrangThai AS TrangThaiHoanCoc, hoan.SoTien AS TienHoanCoc
            FROM dbo.v_LichDatSan p
            JOIN dbo.SAN s ON s.MaSan = p.MaSan
            JOIN dbo.LOAI_SAN l ON l.MaLoaiSan = s.MaLoaiSan
            JOIN dbo.MON_THE_THAO m ON m.MaMon = l.MaMon
            OUTER APPLY (
                SELECT TOP 1 t.MaTinPass, t.GiaPass, t.TrangThai AS TrangThaiPass, t.MaKHDang, t.MaKHNhan
                FROM dbo.TIN_PASS_SAN t
                WHERE t.MaDatSan = p.MaDatSan AND (p.MaKH = @MaKH OR (t.MaKHDang = @MaKH AND t.TrangThai = 'DA_NHAN'))
                ORDER BY t.ThoiDiemDang DESC, t.MaTinPass DESC
            ) tp
            OUTER APPLY (
                SELECT SUM(t.SoTien) AS SoTien
                FROM dbo.HOA_DON h JOIN dbo.THANH_TOAN t ON t.MaHoaDon = h.MaHoaDon
                WHERE h.MaDatSan = p.MaDatSan AND t.LoaiThanhToan = 'DAT_COC' AND t.TrangThai = 'THANH_CONG'
            ) coc
            OUTER APPLY (
                SELECT TOP (1) t.TrangThai, t.SoTien
                FROM dbo.HOA_DON h JOIN dbo.THANH_TOAN t ON t.MaHoaDon = h.MaHoaDon
                WHERE h.MaDatSan = p.MaDatSan AND t.LoaiThanhToan = 'HOAN_COC' AND p.MaKH = @MaKH
                ORDER BY t.ThoiDiem DESC, t.MaThanhToan DESC
            ) hoan
            LEFT JOIN dbo.KHACH_HANG khDang ON khDang.MaKH = tp.MaKHDang
            LEFT JOIN dbo.KHACH_HANG khNhan ON khNhan.MaKH = tp.MaKHNhan
            WHERE p.MaDatSan = @MaDatSan AND (p.MaKH = @MaKH OR tp.MaKHDang = @MaKH)
            """, Code("@MaDatSan", bookingId), Code("@MaKH", customerId))
            .FirstOrDefaultAsync(ct);

        return item is null ? null : MapBookingItem(item, customerId);
    }

    private static CustomerBookingItem MapBookingItem(ReceptionScheduleRow item, string customerId)
    {
        var (passRole, counterparty) = item.TrangThaiPass switch
        {
            "DANG_MO" when item.BatDauDat > item.BayGio => ("DANG_PASS", (string?)null),
            "DANG_MO" => ("PASS_HET_HAN", (string?)null),
            "DA_NHAN" when item.MaKHDang == customerId => ("DA_CHUYEN_NHUONG", item.TenNguoiNhan),
            "DA_NHAN" => ("NHAN_CHUYEN_NHUONG", item.TenNguoiDang),
            "HET_HIEU_LUC" => ("PASS_HET_HAN", (string?)null),
            _ => ((string?)null, (string?)null)
        };

        var effectiveState = passRole switch
        {
            "DANG_PASS" => "DANG_PASS",
            "DA_CHUYEN_NHUONG" => "DA_CHUYEN_NHUONG",
            _ => item.TrangThaiHienThi
        };

        return new CustomerBookingItem(
            item.MaDatSan, item.MaSan, item.TenSan, item.MaMon, item.TenMon, item.BatDauDat, item.KetThucDat,
            item.TienSanDaChot, item.TienCocYeuCau, item.TienCocDaTra, effectiveState, item.NgayLap, item.HanGiuCho,
            item.BatDauDat > item.BayGio && effectiveState is ("CHO_COC" or "DA_XAC_NHAN" or "DANG_PASS"),
            item.MaTinPass, item.GiaPass, passRole, counterparty, item.TrangThaiHoanCoc, item.TienHoanCoc
        );
    }

    private static (string Court, DateTime Start, DateTime End) Slot(CustomerQuoteRequest? input)
    {
        if (input?.MaSan is not { Length: > 0 and <= 20 } court ||
            string.IsNullOrWhiteSpace(court) ||
            input.Ngay is not { } day || input.GioBatDau is not { } start || input.GioKetThuc is not { } end ||
            start >= end || start.Ticks % TimeSpan.TicksPerSecond != 0 || end.Ticks % TimeSpan.TicksPerSecond != 0)
            throw Invalid("Chọn sân, ngày và khung giờ hợp lệ trong cùng ngày.");
        return (court, day.ToDateTime(start), day.ToDateTime(end));
    }

    private static SqlParameter Code(string name, string value, int size = 20) =>
        new(name, SqlDbType.VarChar, size) { Value = value };

    private static AuthError Invalid(string message) => new(400, "INVALID_REQUEST", message);
    private static AuthError Conflict(string code, string message) => new(409, code, message);

    private async Task NotifyCustomer(
        string accountId, string noiDung, string loaiSuKien, string? maDoiTuong, CancellationToken ct)
    {
        try
        {
            db.Notifications.Add(new NotificationRow
            {
                MaThongBao = "TB_" + Guid.NewGuid().ToString("N")[..12].ToUpperInvariant(),
                MaTaiKhoanNhan = accountId,
                NoiDung = noiDung.Length > 500 ? noiDung[..500] : noiDung,
                ThoiDiemGui = DateTime.Now,
                ThoiDiemDoc = null,
                LoaiSuKien = loaiSuKien,
                MaDoiTuong = maDoiTuong
            });
            await db.SaveChangesAsync(ct);
        }
        catch
        {
            // Không làm gián đoạn luồng chính nếu trùng UX_ThongBao_SuKien
        }
    }
}

internal sealed class ReceptionScheduleRow
{
    public string MaDatSan { get; set; } = "";
    public string MaSan { get; set; } = "";
    public string TenSan { get; set; } = "";
    public string MaMon { get; set; } = "";
    public string TenMon { get; set; } = "";
    public DateTime BatDauDat { get; set; }
    public DateTime KetThucDat { get; set; }
    public decimal TienSanDaChot { get; set; }
    public decimal TienCocYeuCau { get; set; }
    public string TrangThaiHienThi { get; set; } = "";
    public DateTime NgayLap { get; set; }
    public DateTime? HanGiuCho { get; set; }
    public string? MaTinPass { get; set; }
    public decimal? GiaPass { get; set; }
    public string? TrangThaiPass { get; set; }
    public string? MaKHDang { get; set; }
    public string? MaKHNhan { get; set; }
    public string? TenNguoiDang { get; set; }
    public string? TenNguoiNhan { get; set; }
    public DateTime BayGio { get; set; }
    public decimal TienCocDaTra { get; set; }
    public string? TrangThaiHoanCoc { get; set; }
    public decimal? TienHoanCoc { get; set; }
}

internal sealed class CustomerPassRow
{
    public string MaTinPass { get; set; } = "";
    public string MaDatSan { get; set; } = "";
    public string MaKHDang { get; set; } = "";
    public decimal GiaPass { get; set; }
    public DateTime ThoiDiemDang { get; set; }
    public string MaSan { get; set; } = "";
    public string TenSan { get; set; } = "";
    public string MaMon { get; set; } = "";
    public string TenMon { get; set; } = "";
    public DateTime BatDau { get; set; }
    public DateTime KetThuc { get; set; }
    public decimal TienSan { get; set; }
    public decimal TienCocYeuCau { get; set; }
}
