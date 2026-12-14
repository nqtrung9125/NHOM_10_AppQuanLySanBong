using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class ManagementDashboardService(VaoSanDbContext db, ReceptionService reception, CashFlowReportService reports)
{
    internal async Task<ManagementDashboard> Dashboard(DateOnly? date, CancellationToken ct)
    {
        var now = (await reception.SqlNow(ct)).DateTime;
        var today = DateOnly.FromDateTime(now);
        var day = date ?? today;
        var schedule = await ReadSchedule(day, now, ct);
        var cashFlow = await reports.Day(day, ct);
        var live = day == today ? await ReadLiveTotals(schedule.Courts, now, ct) : null;
        return new(day, today, schedule.BookingCount, cashFlow, live, schedule.Occupancy);
    }

    internal async Task<ManagementOccupancy> Occupancy(DateOnly? date, CancellationToken ct)
    {
        var now = (await reception.SqlNow(ct)).DateTime;
        var schedule = await ReadSchedule(date ?? DateOnly.FromDateTime(now), now, ct);
        return schedule.Occupancy;
    }

    private async Task<DaySchedule> ReadSchedule(DateOnly day, DateTime now, CancellationToken ct)
    {
        if (day == DateOnly.MaxValue)
            throw new AuthError(400, "INVALID_REQUEST", "Ngày xem tổng quan không hợp lệ.");

        var start = day.ToDateTime(TimeOnly.MinValue);
        var bookings = await reception.ScheduleBookings(start, start.AddDays(1))
            .Where(b => b.TrangThai == "DA_XAC_NHAN" || b.TrangThai == "DANG_SU_DUNG" ||
                        b.TrangThai == "CHO_TAT_TOAN" || b.TrangThai == "HOAN_TAT" ||
                        (b.TrangThai == "CHO_COC" && b.HanGiuCho > now))
            .Select(b => new { b.MaSan, b.BatDauDat, b.KetThucDat })
            .ToListAsync(ct);
        var bookedByCourt = bookings.ToLookup(b => b.MaSan,
            b => new TimeRange(b.BatDauDat.TimeOfDay, b.KetThucDat.TimeOfDay), StringComparer.OrdinalIgnoreCase);

        var courts = await reception.CourtDirectory()
            .Select(c => new Court(c.MaSan, c.TenSan, c.MaLoaiSan, c.TrangThaiVanHanh))
            .ToListAsync(ct);

        // Cùng cách chọn loại ngày với func_TienSan. Khung giá ngày lễ thay cho khung thường của loại sân.
        var regularDay = day.DayOfWeek is DayOfWeek.Saturday or DayOfWeek.Sunday ? "CUOI_TUAN" : "THUONG";
        var pricing = await db.BangGiaSans
            .Where(p => p.HieuLucTu <= day && (p.HieuLucDen == null || p.HieuLucDen >= day) &&
                        (p.LoaiNgay == regularDay || p.LoaiNgay == "LE"))
            .Select(p => new { p.MaLoaiSan, p.LoaiNgay, p.GioBatDau, p.GioKetThuc })
            .ToListAsync(ct);
        var hoursByType = pricing.GroupBy(p => p.MaLoaiSan, StringComparer.OrdinalIgnoreCase)
            .ToDictionary(g => g.Key, g =>
            {
                var dayType = g.Any(p => p.LoaiNgay == "LE") ? "LE" : regularDay;
                return Merge(g.Where(p => p.LoaiNgay == dayType)
                    .Select(p => new TimeRange(p.GioBatDau, p.GioKetThuc)));
            }, StringComparer.OrdinalIgnoreCase);

        var isToday = day == DateOnly.FromDateTime(now);
        var occupancy = courts.Select(court =>
        {
            if (isToday && court.Status != "SAN_SANG")
                return new ManagementCourtOccupancy(court.Id, court.Name, 0, 0, null);
            if (!hoursByType.TryGetValue(court.Type, out var hours) || hours.Count == 0)
                return new ManagementCourtOccupancy(court.Id, court.Name, null, null, null);

            var capacity = hours.Sum(h => Seconds(h.End - h.Start));
            var reserved = Merge(bookedByCourt[court.Id]);
            var occupied = hours.Sum(h => reserved.Sum(b => IntersectionSeconds(h, b)));
            return new ManagementCourtOccupancy(court.Id, court.Name, occupied, capacity, Percentage(occupied, capacity));
        }).ToList();
        var overall = occupancy.All(c => c.GiayKhaiThac.HasValue)
            ? Percentage(occupancy.Sum(c => c.GiayDaDat ?? 0), occupancy.Sum(c => c.GiayKhaiThac ?? 0))
            : null;
        return new(new(day, overall, occupancy), bookings.Count, courts);
    }

    private async Task<ManagementLiveTotals> ReadLiveTotals(List<Court> courts, DateTime now, CancellationToken ct)
    {
        var current = await db.ReceptionBookings
            .Where(b => (b.TrangThai == "DANG_SU_DUNG" && b.GioTraSanThucTe == null) ||
                        (b.BatDauDat <= now && b.KetThucDat > now &&
                         (b.TrangThai == "DA_XAC_NHAN" || b.TrangThai == "CHO_TAT_TOAN" || b.TrangThai == "HOAN_TAT" ||
                          (b.TrangThai == "CHO_COC" && b.HanGiuCho > now))))
            .Select(b => new { b.MaSan, Active = b.TrangThai == "DANG_SU_DUNG" && b.GioTraSanThucTe == null })
            .Distinct().ToListAsync(ct);
        var active = current.Where(b => b.Active).Select(b => b.MaSan).ToHashSet(StringComparer.OrdinalIgnoreCase);
        var scheduled = current.Select(b => b.MaSan).ToHashSet(StringComparer.OrdinalIgnoreCase);
        var queues = await db.Database.SqlQuery<LiveQueues>($"""
            SELECT (SELECT COUNT(*) FROM dbo.PHIEU_DAT_SAN WHERE TrangThai = 'CHO_COC' AND HanGiuCho > {now}) AS ChoCoc,
                   (SELECT COUNT(*) FROM dbo.v_YeuCauHoanCoc WHERE TrangThai IN ('CHO_XU_LY', 'DA_DUYET')) AS ChoHoanCoc,
                   (SELECT COUNT(*) FROM dbo.v_TinPassSanDangMo) AS TinPassDangMo
            """).SingleAsync(ct);

        return new(courts.Count, active.Count,
            courts.Count(c => c.Status == "SAN_SANG" && !scheduled.Contains(c.Id)),
            courts.Count(c => c.Status == "SAN_SANG" && scheduled.Contains(c.Id) && !active.Contains(c.Id)),
            courts.Count(c => c.Status == "BAO_TRI"), courts.Count(c => c.Status == "TAM_DONG"),
            queues.ChoCoc, queues.ChoHoanCoc, queues.TinPassDangMo);
    }

    private static List<TimeRange> Merge(IEnumerable<TimeRange> ranges)
    {
        var merged = new List<TimeRange>();
        foreach (var range in ranges.OrderBy(r => r.Start))
        {
            if (merged.Count == 0 || range.Start > merged[^1].End)
                merged.Add(range);
            else if (range.End > merged[^1].End)
                merged[^1] = merged[^1] with { End = range.End };
        }
        return merged;
    }

    private static long IntersectionSeconds(TimeRange left, TimeRange right)
    {
        var start = left.Start > right.Start ? left.Start : right.Start;
        var end = left.End < right.End ? left.End : right.End;
        return Math.Max(0, Seconds(end - start));
    }

    private static long Seconds(TimeSpan span) => span.Ticks / TimeSpan.TicksPerSecond;
    private static decimal? Percentage(long occupied, long capacity) =>
        capacity > 0 ? Math.Round(100m * occupied / capacity, 1) : null;

    private sealed record DaySchedule(ManagementOccupancy Occupancy, int BookingCount, List<Court> Courts);
    private sealed record Court(string Id, string Name, string Type, string Status);
    private sealed record TimeRange(TimeSpan Start, TimeSpan End);
    private sealed record LiveQueues(int ChoCoc, int ChoHoanCoc, int TinPassDangMo);
}
