using Microsoft.Data.SqlClient;
using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class ManagementStaffService(VaoSanDbContext db, AuthService auth, ReceptionService reception,
    StaffShiftService shifts)
{
    private static readonly DateOnly FirstWeek = new(1900, 1, 1);

    public async Task<ManagementWeek> Week(DateOnly? day, CancellationToken ct)
    {
        var today = DateOnly.FromDateTime((await reception.SqlNow(ct)).DateTime);
        var (from, through) = WeekBounds(day ?? today);
        var rows = await (from p in shifts.Rows
                          join n in db.NhanVien.AsNoTracking() on p.MaNV equals n.MaNV
                          where p.NgayLamViec >= @from && p.NgayLamViec <= through
                          orderby p.NgayLamViec, p.GioBatDau, p.Quay, p.MaPhanCa
                          select new ManagementShift(p.MaPhanCa, p.MaNV, p.MaCa, n.HoTen, p.NgayLamViec,
                              p.TenCa, p.GioBatDau, p.GioKetThuc, p.Quay, p.ThoiDiemCongBo)).ToListAsync(ct);
        return new(today, from, through, from > FirstWeek ? from.AddDays(-7) : null,
            from.DayNumber <= DateOnly.MaxValue.DayNumber - 13 ? from.AddDays(7) : null,
            Enumerable.Range(0, 7).Select(from.AddDays).ToList(), rows);
    }

    public async Task<ManagementShiftOptions> Options(CancellationToken ct)
    {
        var definitions = await db.Database.SqlQueryRaw<ManagementShiftDefinition>("""
            SELECT MaCa, TenCa, GioBatDau, GioKetThuc FROM dbo.CA_LAM_VIEC
            """).OrderBy(c => c.GioBatDau).ThenBy(c => c.TenCa).ToListAsync(ct);
        var employees = await (from n in db.NhanVien.AsNoTracking()
                               join t in db.TaiKhoan.AsNoTracking() on n.MaTaiKhoan equals t.MaTaiKhoan
                               where n.TrangThaiLamViec == "DANG_LAM" && t.TrangThai == AuthService.Active && t.VaiTro == "LE_TAN"
                               orderby n.HoTen, n.MaNV
                               select new ManagementReceptionist(n.MaNV, n.HoTen)).ToListAsync(ct);
        return new(definitions, employees);
    }

    public async Task Assign(string account, string? assignment, ManagementAssignShift request, CancellationToken ct)
    {
        WeekBounds(request.NgayLamViec);
        CheckId(request.MaNV);
        CheckId(request.MaCa);
        if (request.Quay is not ("A" or "B"))
            throw Invalid("Chỉ có thể phân ca tại quầy A hoặc B.");
        if (assignment is not null) CheckId(assignment);

        try
        {
            await using var tx = await db.Database.BeginTransactionAsync(ct);
            await auth.RequireActiveManager(account, ct);
            await db.Database.ExecuteSqlInterpolatedAsync($"""
                DECLARE @Ngay date = {request.NgayLamViec}, @Luc datetime2(7) = SYSDATETIME(),
                    @NV varchar(20) = {request.MaNV}, @Ca varchar(20) = {request.MaCa},
                    @Quay char(1) = {request.Quay}, @PhanCa varchar(20) = {assignment};
                IF NOT EXISTS (
                    SELECT 1 FROM dbo.NHAN_VIEN n WITH (HOLDLOCK)
                    JOIN dbo.TAI_KHOAN t WITH (HOLDLOCK) ON t.MaTaiKhoan = n.MaTaiKhoan
                    WHERE n.MaNV = @NV AND n.TrangThaiLamViec = 'DANG_LAM'
                      AND t.VaiTro = 'LE_TAN' AND t.TrangThai = 'HOAT_DONG'
                )
                    THROW 51531, N'Nhân viên lễ tân không còn đủ điều kiện phân ca.', 1;
                IF NOT EXISTS (
                    SELECT 1 FROM dbo.CA_LAM_VIEC WITH (HOLDLOCK) WHERE MaCa = @Ca AND
                        (@Ngay > CONVERT(date, @Luc) OR
                         (@Ngay = CONVERT(date, @Luc) AND GioBatDau > CONVERT(time(7), @Luc)))
                )
                    THROW 51532, N'Chỉ phân công ca hợp lệ chưa bắt đầu.', 1;

                IF @PhanCa IS NULL
                    INSERT dbo.PHAN_CA (MaNV, MaCa, Quay, NgayLamViec) VALUES (@NV, @Ca, @Quay, @Ngay);
                ELSE
                BEGIN
                    UPDATE p SET MaNV = @NV, MaCa = @Ca, Quay = @Quay, NgayLamViec = @Ngay
                    FROM dbo.PHAN_CA p
                    JOIN dbo.CA_LAM_VIEC c WITH (HOLDLOCK) ON c.MaCa = p.MaCa
                    WHERE p.MaPhanCa = @PhanCa AND p.ThoiDiemCongBo IS NULL AND
                        (p.NgayLamViec > CONVERT(date, @Luc) OR
                         (p.NgayLamViec = CONVERT(date, @Luc) AND c.GioBatDau > CONVERT(time(7), @Luc)));
                    IF @@ROWCOUNT <> 1
                        THROW 51533, N'Phân ca nháp đã công bố, đã bắt đầu hoặc không tồn tại.', 1;
                END
                """, ct);
            await tx.CommitAsync(ct);
        }
        catch (SqlException e) when (e.Number is 51531 or 51532 or 51533 or 51004)
        {
            throw Conflict(e.Message);
        }
        catch (SqlException e) when (e.Number is 2601 or 2627)
        {
            throw Conflict("Nhân viên hoặc quầy đã được phân công vào ca này.");
        }
    }

    public async Task Publish(string account, DateOnly day, CancellationToken ct)
    {
        WeekBounds(day);
        try
        {
            await using var tx = await db.Database.BeginTransactionAsync(ct);
            await auth.RequireActiveManager(account, ct);
            await db.Database.ExecuteSqlInterpolatedAsync($"""
                EXEC dbo.proc_CongBoLichTuan @NgayTrongTuan = {day}, @MaTaiKhoan = {account}
                """, ct);
            await tx.CommitAsync(ct);
        }
        catch (SqlException e) when (e.Number is 51119 or 51004)
        {
            throw Conflict(e.Message);
        }
        catch (SqlException e) when (e.Number == 51118)
        {
            throw new AuthError(403, "FORBIDDEN", e.Message);
        }
    }

    public async Task<ReceptionPage<ManagementSwap>> Swaps(string? status, int page, int pageSize, CancellationToken ct)
    {
        if (status is not (null or "CHO_DUYET" or "DA_DUYET" or "TU_CHOI"))
            throw Invalid("Trạng thái yêu cầu đổi ca không hợp lệ.");
        var now = (await reception.SqlNow(ct)).DateTime;
        return await ReceptionLookupService.ReadPage(SwapRows(null, status, now), page, pageSize, ct);
    }

    public async Task<ManagementSwap> Swap(string id, CancellationToken ct)
    {
        CheckId(id);
        var now = (await reception.SqlNow(ct)).DateTime;
        return await SwapRows(id, null, now).SingleOrDefaultAsync(ct)
            ?? throw new AuthError(404, "NOT_FOUND", "Không tìm thấy yêu cầu đổi ca.");
    }

    public async Task Decide(string account, string id, bool? approve, CancellationToken ct)
    {
        CheckId(id);
        var decision = approve ?? throw Invalid("Cần chọn duyệt hoặc từ chối yêu cầu.");
        try
        {
            await using var tx = await db.Database.BeginTransactionAsync(ct);
            var manager = await auth.RequireActiveManager(account, ct);
            await db.Database.ExecuteSqlInterpolatedAsync($"""
                DECLARE @Id varchar(20) = {id}, @DongY bit = {decision};
                IF NOT EXISTS (SELECT 1 FROM dbo.YEU_CAU_DOI_CA WITH (UPDLOCK, HOLDLOCK) WHERE MaYeuCau = @Id)
                    THROW 51534, N'Không tìm thấy yêu cầu đổi ca.', 1;
                IF @DongY = 1 AND EXISTS (
                    SELECT 1 FROM dbo.YEU_CAU_DOI_CA WHERE MaYeuCau = @Id AND TrangThai = 'CHO_DUYET'
                      AND (MaNVGui IS NULL OR MaNVDeXuatLucGui IS NULL OR MaNVGui = MaNVDeXuatLucGui OR MaPhanCaDeXuat IS NULL)
                )
                    THROW 51535, N'Yêu cầu thiếu thông tin người giữ hai phân ca tại lúc gửi.', 1;
                EXEC dbo.proc_DuyetDoiCa @MaYeuCau = @Id, @MaNVDuyet = {manager}, @DongY = @DongY;
                """, ct);
            await tx.CommitAsync(ct);
        }
        catch (SqlException e) when (e.Number == 51534)
        {
            throw new AuthError(404, "NOT_FOUND", e.Message);
        }
        catch (SqlException e) when (e.Number == 51213)
        {
            throw new AuthError(403, "FORBIDDEN", e.Message);
        }
        catch (SqlException e) when (e.Number is 51004 or 51214 or 51215 or 51217 or 51535)
        {
            throw Conflict(e.Message);
        }
        catch (SqlException e) when (e.Number is 2601 or 2627)
        {
            throw Conflict("Hoán đổi làm trùng lịch phân ca.");
        }
    }

    private IQueryable<ManagementSwap> SwapRows(string? id, string? status, DateTime now)
    {
        var day = DateOnly.FromDateTime(now);
        var time = TimeOnly.FromDateTime(now);
        return from r in db.StaffSwapRequests.AsNoTracking()
               where (id == null || r.MaYeuCau == id) && (status == null || r.TrangThai == status)
               join a in shifts.Rows on r.MaPhanCaHienTai equals a.MaPhanCa
               join proposed in shifts.Rows on r.MaPhanCaDeXuat equals proposed.MaPhanCa into proposals
               from b in proposals.DefaultIfEmpty()
               orderby r.ThoiDiemGui descending, r.MaYeuCau
               select new ManagementSwap(r.MaYeuCau,
                   new ReceptionShiftSlot(a.MaPhanCa, a.NgayLamViec, a.TenCa, a.GioBatDau, a.GioKetThuc, a.Quay),
                   b.MaPhanCa == null ? null : new ReceptionShiftSlot(b.MaPhanCa, b.NgayLamViec, b.TenCa, b.GioBatDau, b.GioKetThuc, b.Quay),
                   db.NhanVien.Where(n => n.MaNV == r.MaNVGui).Select(n => n.HoTen).FirstOrDefault(),
                   db.NhanVien.Where(n => n.MaNV == r.MaNVDeXuatLucGui).Select(n => n.HoTen).FirstOrDefault(),
                   db.NhanVien.Where(n => n.MaNV == r.MaNVDuyet).Select(n => n.HoTen).FirstOrDefault(),
                   r.LyDo, r.ThoiDiemGui, r.TrangThai,
                   r.TrangThai == "CHO_DUYET" && r.MaNVGui != null && r.MaNVDeXuatLucGui != null &&
                       r.MaNVGui != r.MaNVDeXuatLucGui && r.MaNVGui == a.MaNV && r.MaNVDeXuatLucGui == b.MaNV &&
                       a.ThoiDiemCongBo <= now && b.ThoiDiemCongBo <= now &&
                       (a.NgayLamViec > day || a.NgayLamViec == day && a.GioBatDau > time) &&
                       (b.NgayLamViec > day || b.NgayLamViec == day && b.GioBatDau > time));
    }

    private static (DateOnly From, DateOnly Through) WeekBounds(DateOnly day)
    {
        if (day < FirstWeek) throw Invalid("Ngày chọn nằm ngoài phạm vi lịch.");
        var from = day.AddDays(-(((int)day.DayOfWeek + 6) % 7));
        if (from.DayNumber > DateOnly.MaxValue.DayNumber - 6) throw Invalid("Tuần chọn nằm ngoài phạm vi lịch.");
        return (from, from.AddDays(6));
    }

    private static void CheckId(string? id)
    {
        if (string.IsNullOrWhiteSpace(id) || id.Length > 20 || id.Any(char.IsControl))
            throw Invalid("Mã phân ca, nhân viên hoặc yêu cầu không hợp lệ.");
    }

    private static AuthError Invalid(string message) => new(400, "INVALID_REQUEST", message);
    private static AuthError Conflict(string message) => new(409, "SHIFT_CONFLICT", message);
}
