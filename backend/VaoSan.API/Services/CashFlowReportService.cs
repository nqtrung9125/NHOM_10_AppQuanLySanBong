using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class CashFlowReportService(VaoSanDbContext db, ReceptionService reception)
{
    private const int MaxDays = 366;

    internal async Task<ManagementCashFlow> Day(DateOnly date, CancellationToken ct) =>
        Sum(await Rows(new(date, date, "day"), null, null, byCourt: false, ct));

    internal async Task<CashFlowReport> Report(CashFlowReportQuery query, CancellationToken ct)
    {
        var period = await Period(query, ct);
        // Báo cáo có chi tiết sân. Dùng chung các nhóm ngày × sân cho cả tổng, biểu đồ và bảng.
        var rows = await Rows(period, query.SportId, query.CourtId, byCourt: true, ct);
        return new(ToSummary(period, rows), ToTimeline(period, rows),
            await SportGroups(query, rows, ct), await CourtGroups(query, rows, ct));
    }

    internal async Task<CashFlowSummary> Summary(CashFlowReportQuery query, CancellationToken ct)
    {
        var period = await Period(query, ct);
        return ToSummary(period, await Rows(period, query.SportId, query.CourtId, byCourt: false, ct));
    }

    internal async Task<IReadOnlyList<CashFlowPoint>> Timeline(CashFlowReportQuery query, CancellationToken ct)
    {
        var period = await Period(query, ct);
        return ToTimeline(period, await Rows(period, query.SportId, query.CourtId, byCourt: false, ct));
    }

    internal async Task<IReadOnlyList<CashFlowGroup>> BySport(CashFlowReportQuery query, CancellationToken ct)
    {
        var period = await Period(query, ct);
        return await SportGroups(query, await Rows(period, query.SportId, query.CourtId, byCourt: false, ct), ct);
    }

    internal async Task<IReadOnlyList<CashFlowGroup>> ByCourt(CashFlowReportQuery query, CancellationToken ct)
    {
        var period = await Period(query, ct);
        return await CourtGroups(query, await Rows(period, query.SportId, query.CourtId, byCourt: true, ct), ct);
    }

    private async Task<CashFlowPeriod> Period(CashFlowReportQuery query, CancellationToken ct)
    {
        if (query.SportId is { } sport && (sport.Length > 20 || string.IsNullOrWhiteSpace(sport)) ||
            query.CourtId is { } court && (court.Length > 20 || string.IsNullOrWhiteSpace(court)))
            throw Invalid("Mã môn hoặc sân không hợp lệ.");
        var group = query.GroupBy ?? "day";
        if (group is not ("day" or "week" or "month"))
            throw Invalid("Chọn nhóm theo ngày, tuần hoặc tháng.");

        var preset = query.Period ?? (query.FromDate != null || query.ToDate != null ? "custom" : "today");
        DateOnly from;
        DateOnly to;
        if (preset == "custom")
        {
            if (query.FromDate is not { } start || query.ToDate is not { } end)
                throw Invalid("Nhập ngày bắt đầu và ngày kết thúc.");
            from = start;
            to = end;
        }
        else
        {
            if (preset is not ("today" or "week" or "month") || query.FromDate != null || query.ToDate != null)
                throw Invalid("Chọn một kỳ có sẵn hoặc một khoảng ngày tùy chọn.");
            var today = DateOnly.FromDateTime((await reception.SqlNow(ct)).DateTime);
            (from, to) = preset switch
            {
                "week" => (Monday(today), Monday(today).AddDays(6)),
                "month" => (new DateOnly(today.Year, today.Month, 1),
                    new DateOnly(today.Year, today.Month, DateTime.DaysInMonth(today.Year, today.Month))),
                _ => (today, today)
            };
        }
        if (from > to || to == DateOnly.MaxValue || to.DayNumber - from.DayNumber >= MaxDays)
            throw Invalid("Khoảng báo cáo phải theo thứ tự ngày và tối đa 366 ngày.");
        return new(from, to, group);
    }

    private Task<List<CashRow>> Rows(CashFlowPeriod period, string? sport, string? court, bool byCourt, CancellationToken ct)
    {
        if (!byCourt && court is null)
        {
            var daily = db.Database.SqlQuery<CashRow>($"""
                SELECT Ngay, MaMon, CAST(NULL AS varchar(20)) AS MaSan, ThuCoc, ThuTatToan, ChiHoanCoc
                FROM dbo.v_ThuChiTheoNgay
                WHERE Ngay >= {period.FromDate} AND Ngay <= {period.ToDate}
                """);
            if (sport is not null) daily = daily.Where(r => r.MaMon == sport);
            return daily.ToListAsync(ct);
        }

        var start = period.FromDate.ToDateTime(TimeOnly.MinValue);
        var end = period.ToDate.AddDays(1).ToDateTime(TimeOnly.MinValue);
        return db.Database.SqlQuery<CashRow>($"""
            SELECT CONVERT(date, t.ThoiDiemHoanTat) AS Ngay, l.MaMon, s.MaSan,
                   SUM(CASE WHEN t.LoaiThanhToan = 'DAT_COC' THEN t.SoTien ELSE 0 END) AS ThuCoc,
                   SUM(CASE WHEN t.LoaiThanhToan = 'TAT_TOAN' THEN t.SoTien ELSE 0 END) AS ThuTatToan,
                   SUM(CASE WHEN t.LoaiThanhToan = 'HOAN_COC' THEN t.SoTien ELSE 0 END) AS ChiHoanCoc
            FROM dbo.THANH_TOAN t
            JOIN dbo.HOA_DON h ON h.MaHoaDon = t.MaHoaDon
            JOIN dbo.PHIEU_DAT_SAN p ON p.MaDatSan = h.MaDatSan
            JOIN dbo.SAN s ON s.MaSan = p.MaSan
            JOIN dbo.LOAI_SAN l ON l.MaLoaiSan = s.MaLoaiSan
            WHERE t.TrangThai = 'THANH_CONG' AND t.ThoiDiemHoanTat >= {start} AND t.ThoiDiemHoanTat < {end}
              AND ({sport} IS NULL OR l.MaMon = CONVERT(varchar(20), {sport}))
              AND ({court} IS NULL OR s.MaSan = CONVERT(varchar(20), {court}))
            GROUP BY CONVERT(date, t.ThoiDiemHoanTat), l.MaMon, s.MaSan
            """).ToListAsync(ct);
    }

    private async Task<IReadOnlyList<CashFlowGroup>> SportGroups(CashFlowReportQuery query, List<CashRow> rows,
        CancellationToken ct)
    {
        var sports = db.MonTheThaos.AsNoTracking();
        if (query.SportId is { } sport) sports = sports.Where(m => m.MaMon == sport);
        if (query.CourtId is { } court)
            sports = sports.Where(m => db.ReceptionCourts.Any(c => c.MaSan == court && c.MaMon == m.MaMon));
        var catalog = await sports.Select(m => new { m.MaMon, m.TenMon }).ToListAsync(ct);
        var amounts = rows.ToLookup(r => r.MaMon, StringComparer.OrdinalIgnoreCase);
        return OrderGroups(catalog.Select(m => new CashFlowGroup(m.MaMon, m.TenMon, Sum(amounts[m.MaMon]))));
    }

    private async Task<IReadOnlyList<CashFlowGroup>> CourtGroups(CashFlowReportQuery query, List<CashRow> rows,
        CancellationToken ct)
    {
        var courts = db.ReceptionCourts.AsQueryable();
        if (query.SportId is { } sport) courts = courts.Where(c => c.MaMon == sport);
        if (query.CourtId is { } court) courts = courts.Where(c => c.MaSan == court);
        var catalog = await courts.Select(c => new { c.MaSan, c.TenSan }).ToListAsync(ct);
        var amounts = rows.ToLookup(r => r.MaSan, StringComparer.OrdinalIgnoreCase);
        return OrderGroups(catalog.Select(c => new CashFlowGroup(c.MaSan, c.TenSan, Sum(amounts[c.MaSan]))));
    }

    private static List<CashFlowGroup> OrderGroups(IEnumerable<CashFlowGroup> groups) =>
        groups.OrderByDescending(g => g.ThuChi.ThuRong).ThenBy(g => g.Ten).ThenBy(g => g.Ma).ToList();

    private static CashFlowSummary ToSummary(CashFlowPeriod period, List<CashRow> rows) =>
        new(period, rows.Count > 0, Sum(rows));

    private static List<CashFlowPoint> ToTimeline(CashFlowPeriod period, List<CashRow> rows)
    {
        var groups = rows.ToLookup(r => Bucket(r.Ngay, period.GroupBy));
        var points = new List<CashFlowPoint>();
        for (var start = period.FromDate; start <= period.ToDate;)
        {
            var bucket = Bucket(start, period.GroupBy);
            var days = period.GroupBy switch
            {
                "week" => 7,
                "month" => DateTime.DaysInMonth(bucket.Year, bucket.Month),
                _ => 1
            };
            var end = DateOnly.FromDayNumber(Math.Min(bucket.DayNumber + days - 1, period.ToDate.DayNumber));
            points.Add(new(start, end, Sum(groups[bucket])));
            start = end.AddDays(1);
        }
        return points;
    }

    private static DateOnly Bucket(DateOnly day, string group) => group switch
    {
        "week" => Monday(day),
        "month" => new(day.Year, day.Month, 1),
        _ => day
    };

    private static DateOnly Monday(DateOnly day) => day.AddDays(-(((int)day.DayOfWeek + 6) % 7));

    private static ManagementCashFlow Sum(IEnumerable<CashRow> rows)
    {
        decimal deposit = 0, settlement = 0, refund = 0;
        foreach (var row in rows)
        {
            deposit += row.ThuCoc;
            settlement += row.ThuTatToan;
            refund += row.ChiHoanCoc;
        }
        var gross = deposit + settlement;
        return new(deposit, settlement, refund, gross - refund, gross);
    }

    private static AuthError Invalid(string message) => new(400, "INVALID_REQUEST", message);

    private sealed class CashRow
    {
        public DateOnly Ngay { get; set; }
        public string MaMon { get; set; } = null!;
        public string? MaSan { get; set; }
        public decimal ThuCoc { get; set; }
        public decimal ThuTatToan { get; set; }
        public decimal ChiHoanCoc { get; set; }
    }
}
