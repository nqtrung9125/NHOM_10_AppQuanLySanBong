using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class StaffShiftService(VaoSanDbContext db, ReceptionService reception)
{
    internal IQueryable<StaffShiftRow> Rows => db.Database.SqlQueryRaw<StaffShiftRow>("""
        SELECT p.MaPhanCa, p.MaNV, p.MaCa, p.NgayLamViec, c.TenCa, c.GioBatDau, c.GioKetThuc,
               p.Quay, p.ThoiDiemCongBo
        FROM dbo.PHAN_CA p JOIN dbo.CA_LAM_VIEC c ON c.MaCa = p.MaCa
        """);

    public async Task<ReceptionShiftSchedule> Schedule(
        string accountId, DateOnly? day, bool todayOnly, CancellationToken ct)
    {
        var employee = await reception.ActiveEmployee(accountId, ct);
        var now = await reception.SqlNow(ct);
        var today = DateOnly.FromDateTime(now.DateTime);
        var from = today;
        var through = today;
        if (!todayOnly)
        {
            var date = day ?? today;
            from = date.AddDays(-(((int)date.DayOfWeek + 6) % 7));
            if (from.DayNumber > DateOnly.MaxValue.DayNumber - 6)
                throw new AuthError(400, "INVALID_REQUEST", "Tuần được chọn nằm ngoài phạm vi ngày hợp lệ.");
            through = from.AddDays(6);
        }

        var rows = await Published(employee, now.DateTime).Where(p => p.NgayLamViec >= from && p.NgayLamViec <= through)
            .OrderBy(p => p.NgayLamViec).ThenBy(p => p.GioBatDau).ThenBy(p => p.MaPhanCa).ToListAsync(ct);
        var ids = rows.Select(p => p.MaPhanCa).ToList();
        var active = await FindCurrent(employee, now, ct);
        var updateAt = await NextDutyBoundary(employee, today, now, active, ct);
        if (active is not null && !ids.Contains(active.MaPhanCa)) ids.Add(active.MaPhanCa);
        var pending = await db.StaffSwapRequests.AsNoTracking()
            .Where(r => r.TrangThai == "CHO_DUYET" &&
                (ids.Contains(r.MaPhanCaHienTai) || (r.MaPhanCaDeXuat != null && ids.Contains(r.MaPhanCaDeXuat))))
            .Select(r => new { r.MaPhanCaHienTai, r.MaPhanCaDeXuat }).ToListAsync(ct);
        var busy = pending.Select(r => r.MaPhanCaHienTai)
            .Concat(pending.Select(r => r.MaPhanCaDeXuat).OfType<string>()).ToHashSet(StringComparer.OrdinalIgnoreCase);
        var days = rows.ToLookup(p => p.NgayLamViec);
        return new(reception.Clock(now), today,
            !todayOnly && from.DayNumber >= 7 ? from.AddDays(-7) : null,
            !todayOnly && from.DayNumber <= DateOnly.MaxValue.DayNumber - 13 ? from.AddDays(7) : null,
            Enumerable.Range(0, through.DayNumber - from.DayNumber + 1).Select(from.AddDays)
                .Select(date => new ReceptionShiftDay(date, days[date].Select(p => ToShift(p, now.Offset,
                    busy.Contains(p.MaPhanCa))).ToList())).ToList(),
            active is null ? null : ToShift(active, now.Offset, busy.Contains(active.MaPhanCa)), updateAt);
    }

    // Tất toán dùng lại phân ca thuộc chính tài khoản, với mốc giờ SQL tại thời điểm thực hiện.
    public async Task<ReceptionCurrentShift> Current(string accountId, CancellationToken ct)
    {
        var employee = await reception.ActiveEmployee(accountId, ct);
        var now = await reception.SqlNow(ct);
        var active = await FindCurrent(employee, now, ct);
        var pending = active is not null && await db.StaffSwapRequests.AnyAsync(r => r.TrangThai == "CHO_DUYET" &&
            (r.MaPhanCaHienTai == active.MaPhanCa || r.MaPhanCaDeXuat == active.MaPhanCa), ct);
        return new(reception.Clock(now), active is null ? null : ToShift(active, now.Offset, pending));
    }

    internal async Task<ReceptionShiftSlot?> CurrentSlot(string employee, bool lockAssignment, CancellationToken ct)
    {
        var now = await reception.SqlNow(ct);
        var active = await FindCurrent(employee, now, ct, lockAssignment);
        return active is null ? null : Slot(active);
    }

    private async Task<StaffShiftRow?> FindCurrent(
        string employee, DateTimeOffset now, CancellationToken ct, bool lockAssignment = false)
    {
        var today = DateOnly.FromDateTime(now.DateTime);
        var time = TimeOnly.FromDateTime(now.DateTime);
        var rows = lockAssignment ? db.Database.SqlQueryRaw<StaffShiftRow>("""
            SELECT p.MaPhanCa, p.MaNV, p.MaCa, p.NgayLamViec, c.TenCa, c.GioBatDau, c.GioKetThuc,
                   p.Quay, p.ThoiDiemCongBo
            FROM dbo.PHAN_CA p WITH (UPDLOCK, HOLDLOCK)
            JOIN dbo.CA_LAM_VIEC c WITH (HOLDLOCK) ON c.MaCa = p.MaCa
            """) : Rows;
        var candidates = await rows.Where(p => p.MaNV == employee && p.ThoiDiemCongBo != null &&
                p.ThoiDiemCongBo <= now.DateTime && db.NhanVien.Any(n =>
                    n.MaNV == p.MaNV && n.TrangThaiLamViec == "DANG_LAM" && db.TaiKhoan.Any(t =>
                        t.MaTaiKhoan == n.MaTaiKhoan && t.TrangThai == AuthService.Active && t.VaiTro == "LE_TAN")))
            .Where(p => p.NgayLamViec == today && p.GioBatDau <= time && time < p.GioKetThuc).Take(2).ToListAsync(ct);
        if (candidates.Count > 1)
            throw new AuthError(409, "SHIFT_CONFLICT", "Có nhiều ca đang trực chồng giờ. Cần đối chiếu lịch đã công bố.");
        return candidates.SingleOrDefault();
    }

    private async Task<long?> NextDutyBoundary(string employee, DateOnly today, DateTimeOffset now,
        StaffShiftRow? active, CancellationToken ct)
    {
        var time = TimeOnly.FromDateTime(now.DateTime);
        var next = active?.GioKetThuc ?? await Published(employee, now.DateTime)
            .Where(p => p.NgayLamViec == today && p.GioBatDau > time)
            .MinAsync(p => (TimeOnly?)p.GioBatDau, ct);
        return next is { } boundary
            ? new DateTimeOffset(today.ToDateTime(boundary), now.Offset).ToUnixTimeMilliseconds()
            : null;
    }

    private IQueryable<StaffShiftRow> Published(string employee, DateTime now) =>
        Rows.Where(p => p.MaNV == employee && p.ThoiDiemCongBo != null && p.ThoiDiemCongBo <= now);

    internal static ReceptionShiftSlot Slot(StaffShiftRow row) =>
        new(row.MaPhanCa, row.NgayLamViec, row.TenCa, row.GioBatDau, row.GioKetThuc, row.Quay);

    private static ReceptionShift ToShift(StaffShiftRow row, TimeSpan offset, bool pending) =>
        new(Slot(row), row.ThoiDiemCongBo!.Value,
            new DateTimeOffset(row.NgayLamViec.ToDateTime(row.GioBatDau), offset).ToUnixTimeMilliseconds(),
            new DateTimeOffset(row.NgayLamViec.ToDateTime(row.GioKetThuc), offset).ToUnixTimeMilliseconds(), pending);
}
