using Microsoft.Data.SqlClient;
using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class ReceptionService(VaoSanDbContext db, IConfiguration config)
{
    private readonly int endingSoonMinutes = Math.Clamp(config.GetValue("Reception:EndingSoonMinutes", 15), 1, 1440);
    private readonly int upcomingMinutes = Math.Clamp(config.GetValue("Reception:UpcomingMinutes", 60), 1, 1440);

    public async Task<ReceptionDashboard> Dashboard(CancellationToken ct)
    {
        var now = await SqlNow(ct);
        var upcomingEnd = now.DateTime.AddMinutes(upcomingMinutes);
        var bookings = await db.ReceptionBookings.Where(b =>
            (b.GioNhanSanThucTe != null && b.GioTraSanThucTe == null) ||
            (b.BatDauDat <= now.DateTime && b.KetThucDat > now.DateTime) ||
            (b.TrangThaiHienThi == "DA_XAC_NHAN" && b.BatDauDat <= upcomingEnd && b.KetThucDat > now.DateTime))
            .ToListAsync(ct);

        var active = bookings.Where(b => b.GioNhanSanThucTe.HasValue && !b.GioTraSanThucTe.HasValue)
            .OrderBy(b => b.KetThucDat).ThenBy(b => b.MaDatSan).ToList();
        var upcoming = bookings.Where(b => b.TrangThaiHienThi == "DA_XAC_NHAN" && !b.GioNhanSanThucTe.HasValue &&
                !b.GioTraSanThucTe.HasValue && b.BatDauDat <= upcomingEnd && b.KetThucDat > now.DateTime)
            .OrderBy(b => b.BatDauDat).ThenBy(b => b.MaDatSan).ToList();
        var courts = await ReadCourts(active, bookings, now.DateTime, ct);

        var activeCourts = active.GroupBy(b => b.MaSan, StringComparer.OrdinalIgnoreCase)
            .Select(group => group.Min(b => b.KetThucDat)).ToList();
        var totals = new ReceptionTotals(
            courts.Count,
            activeCourts.Count,
            courts.Count(c => c.TrangThaiSuDung == "TRONG"),
            activeCourts.Count(end => end > now.DateTime && end <= now.DateTime.AddMinutes(endingSoonMinutes)),
            activeCourts.Count(end => end <= now.DateTime),
            upcoming.Count(b => b.BatDauDat > now.DateTime),
            courts.Count(c => c.TrangThaiVanHanh is "BAO_TRI" or "TAM_DONG"));
        return new ReceptionDashboard(Clock(now), totals, courts,
            active.Select(b => ToBooking(b, now.Offset)).ToList(),
            upcoming.Select(b => ToBooking(b, now.Offset)).ToList());
    }

    public async Task<ReceptionList<ReceptionBooking>> ActiveBookings(CancellationToken ct)
    {
        var now = await SqlNow(ct);
        var rows = await db.ReceptionBookings
            .Where(b => b.GioNhanSanThucTe != null && b.GioTraSanThucTe == null)
            .OrderBy(b => b.KetThucDat).ThenBy(b => b.MaDatSan).ToListAsync(ct);
        return new(Clock(now), rows.Select(b => ToBooking(b, now.Offset)).ToList());
    }

    public async Task<ReceptionList<ReceptionBooking>> UpcomingBookings(CancellationToken ct)
    {
        var now = await SqlNow(ct);
        var end = now.DateTime.AddMinutes(upcomingMinutes);
        var rows = await db.ReceptionBookings.Where(b => b.TrangThaiHienThi == "DA_XAC_NHAN" &&
                b.GioNhanSanThucTe == null && b.GioTraSanThucTe == null &&
                b.BatDauDat <= end && b.KetThucDat > now.DateTime)
            .OrderBy(b => b.BatDauDat).ThenBy(b => b.MaDatSan).ToListAsync(ct);
        return new(Clock(now), rows.Select(b => ToBooking(b, now.Offset)).ToList());
    }

    public async Task<ReceptionSchedule> Schedule(DateOnly? day, string? sport, string? status, CancellationToken ct)
    {
        var now = await SqlNow(ct);
        var date = day ?? DateOnly.FromDateTime(now.DateTime);
        if (date == DateOnly.MaxValue || sport is { Length: > 20 } || !IsBookingStatus(status))
            throw new AuthError(400, "INVALID_REQUEST", "Ngày, môn hoặc trạng thái phiếu không hợp lệ.");

        var start = date.ToDateTime(TimeOnly.MinValue);
        var end = start.AddDays(1);
        var query = ScheduleBookings(start, end);
        if (sport is not null) query = query.Where(b => b.MaMon == sport);
        if (status is not null) query = query.Where(b => b.TrangThaiHienThi == status);
        var rows = await query.OrderBy(b => b.BatDauDat).ThenBy(b => b.TenSan)
            .ThenBy(b => b.MaDatSan).ToListAsync(ct);
        var sports = await db.ReceptionCourts.Select(c => new { c.MaMon, c.TenMon })
            .Distinct().OrderBy(s => s.TenMon).ThenBy(s => s.MaMon)
            .Select(s => new ReceptionSport(s.MaMon, s.TenMon)).ToListAsync(ct);
        return new(Clock(now), date, sports, rows.Select(b => ToBooking(b, now.Offset)).ToList());
    }

    internal IQueryable<ReceptionBookingView> ScheduleBookings(DateTime start, DateTime end) =>
        db.ReceptionBookings.Where(b => b.BatDauDat >= start && b.BatDauDat < end);

    internal IOrderedQueryable<ReceptionCourtView> CourtDirectory(string? courtId = null)
    {
        var query = db.ReceptionCourts.AsQueryable();
        if (courtId is not null) query = query.Where(c => c.MaSan == courtId);
        return query.OrderBy(c => c.TenMon).ThenBy(c => c.TenSan);
    }

    public async Task<ReceptionList<ReceptionCourt>> CourtStatus(CancellationToken ct) =>
        await CourtStatus(await SqlNow(ct), null, ct);

    internal async Task<ReceptionList<ReceptionCourt>> CourtStatus(DateTimeOffset now, string? courtId, CancellationToken ct)
    {
        var query = db.ReceptionBookings.Where(b =>
            (b.GioNhanSanThucTe != null && b.GioTraSanThucTe == null) ||
            (b.BatDauDat <= now.DateTime && b.KetThucDat > now.DateTime));
        if (courtId is not null) query = query.Where(b => b.MaSan == courtId);
        var current = await query.ToListAsync(ct);
        return new(Clock(now), await ReadCourts(
            current.Where(b => b.GioNhanSanThucTe.HasValue && !b.GioTraSanThucTe.HasValue),
            current, now.DateTime, ct, courtId));
    }

    private async Task<List<ReceptionCourt>> ReadCourts(IEnumerable<ReceptionBookingView> active,
        IEnumerable<ReceptionBookingView> bookings, DateTime now, CancellationToken ct, string? courtId = null)
    {
        var occupied = active.Select(b => b.MaSan).ToHashSet(StringComparer.OrdinalIgnoreCase);
        var reserved = bookings.Where(b => b.BatDauDat <= now && b.KetThucDat > now &&
                (b.TrangThaiHienThi is "DA_XAC_NHAN" or "DANG_SU_DUNG" or "CHO_TAT_TOAN" or "HOAN_TAT" ||
                    (b.TrangThaiHienThi == "CHO_COC" && b.HanGiuCho > now)))
            .Select(b => b.MaSan).ToHashSet(StringComparer.OrdinalIgnoreCase);
        var courts = await CourtDirectory(courtId).ToListAsync(ct);

        return courts.Select(c =>
        {
            var schedule = occupied.Contains(c.MaSan) ? "DANG_SU_DUNG" : reserved.Contains(c.MaSan) ? "CO_LICH" : "TRONG";
            var usage = c.TrangThaiVanHanh != "SAN_SANG" && schedule != "DANG_SU_DUNG" ? "KHONG_KHA_DUNG" : schedule;
            return new ReceptionCourt(c.MaSan, c.TenSan, c.MaMon, c.TenMon, c.TrangThaiVanHanh, usage, schedule, c.MaLoaiSan, c.TenLoaiSan, c.SoNguoi);
        }).ToList();
    }

    internal static bool IsBookingStatus(string? status) =>
        status is null or "CHO_COC" or "DA_XAC_NHAN" or "DANG_SU_DUNG" or "CHO_TAT_TOAN" or
            "HOAN_TAT" or "DA_HUY" or "HET_HAN";

    internal async Task<string> ActiveEmployee(string accountId, CancellationToken ct) =>
        await db.Database.SqlQuery<string>($"""
            SELECT n.MaNV AS [Value]
            FROM dbo.NHAN_VIEN n WITH (HOLDLOCK)
            JOIN dbo.TAI_KHOAN t WITH (HOLDLOCK) ON t.MaTaiKhoan = n.MaTaiKhoan
            WHERE t.MaTaiKhoan = CONVERT(varchar(20), {accountId}) AND t.VaiTro = 'LE_TAN'
                AND t.TrangThai = 'HOAT_DONG' AND n.TrangThaiLamViec = 'DANG_LAM'
            """).SingleOrDefaultAsync(ct)
        ?? throw new AuthError(403, "EMPLOYEE_INACTIVE", "Tài khoản lễ tân hiện không có hồ sơ nhân viên đang làm việc.");

    internal async Task<DateTimeOffset> SqlNow(CancellationToken ct, bool roundToStoredSecond = false)
    {
        var sql = roundToStoredSecond
            ? "SELECT CONVERT(datetimeoffset(0), SYSDATETIMEOFFSET()) AS [Value]"
            : "SELECT SYSDATETIMEOFFSET() AS [Value]";
        var now = await db.Database.SqlQueryRaw<DateTimeOffset>(sql).SingleAsync(ct);
        // Các khung giờ BC4 dùng datetime2(0) theo giờ địa phương của SQL Server.
        return now.AddTicks(-(now.Ticks % TimeSpan.TicksPerSecond));
    }

    internal ReceptionClock Clock(DateTimeOffset now) =>
        new(now.ToUnixTimeMilliseconds(), (int)now.Offset.TotalMinutes, endingSoonMinutes, upcomingMinutes);

    internal async Task LockCourtAndBooking(string id, CancellationToken ct)
    {
        try
        {
            await db.Database.ExecuteSqlInterpolatedAsync($"""
                DECLARE @BookingId varchar(20) = {id}, @MaSan varchar(20);
                SELECT @MaSan = MaSan FROM dbo.PHIEU_DAT_SAN WHERE MaDatSan = @BookingId;
                IF @MaSan IS NULL THROW 51401, N'Không tìm thấy phiếu đặt sân.', 1;
                SELECT @MaSan = MaSan FROM dbo.SAN WITH (UPDLOCK, HOLDLOCK) WHERE MaSan = @MaSan;
                SELECT @MaSan = MaSan FROM dbo.PHIEU_DAT_SAN WITH (UPDLOCK, HOLDLOCK) WHERE MaDatSan = @BookingId;
                """, ct);
        }
        catch (SqlException e) when (e.Number == 51401)
        {
            throw new AuthError(404, "NOT_FOUND", "Không tìm thấy phiếu đặt sân.");
        }
    }

    internal static ReceptionBooking ToBooking(ReceptionBookingView b, TimeSpan offset) =>
        new(b.MaDatSan, b.MaSan, b.TenSan, b.MaMon, b.TenMon, b.HoTen, b.TrangThaiHienThi,
            At(b.BatDauDat, offset), At(b.KetThucDat, offset),
            b.HanGiuCho is { } hold ? At(hold, offset) : null,
            b.GioNhanSanThucTe is { } received ? At(received, offset) : null,
            b.GioTraSanThucTe is { } returned ? At(returned, offset) : null);

    private static long At(DateTime value, TimeSpan offset) =>
        new DateTimeOffset(value, offset).ToUnixTimeMilliseconds();
}
