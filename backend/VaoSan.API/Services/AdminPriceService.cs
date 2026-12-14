using System.Data;
using Microsoft.Data.SqlClient;
using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class AdminPriceService(VaoSanDbContext db, ReceptionService reception)
{
    public async Task<ReceptionPage<AdminPrice>> List(string? keyword, string? sport, string? type, string? dayType,
        string? status, DateOnly? date, int page, int size, CancellationToken ct)
    {
        var today = await Today(ct);
        var rows = db.BangGiaSans.AsNoTracking();
        if (!string.IsNullOrWhiteSpace(sport))
            rows = rows.Where(p => db.LoaiSans.Any(t => t.MaLoaiSan == p.MaLoaiSan && t.MaMon == sport));
        if (!string.IsNullOrWhiteSpace(type)) rows = rows.Where(p => p.MaLoaiSan == type);
        if (!string.IsNullOrWhiteSpace(dayType))
        {
            CheckDayType(dayType);
            rows = rows.Where(p => p.LoaiNgay == dayType);
        }
        if (date is { } day)
            rows = rows.Where(p => p.HieuLucTu <= day && (p.HieuLucDen == null || p.HieuLucDen >= day));
        rows = status switch
        {
            null or "" => rows,
            "SAP_AP_DUNG" => rows.Where(p => p.HieuLucTu > today),
            "DANG_AP_DUNG" => rows.Where(p => p.HieuLucTu <= today && (p.HieuLucDen == null || p.HieuLucDen >= today)),
            "HET_HIEU_LUC" => rows.Where(p => p.HieuLucDen < today),
            _ => throw Invalid("Trạng thái hiệu lực không hợp lệ.")
        };
        var term = ReceptionLookupService.SearchTerm(keyword);
        if (term.Length != 0)
            rows = rows.Where(p => p.MaGia.ToUpper().Contains(term) || db.LoaiSans.Any(t =>
                t.MaLoaiSan == p.MaLoaiSan && (t.MaLoaiSan.ToUpper().Contains(term) || t.TenLoaiSan.ToUpper().Contains(term))));
        return await ReceptionLookupService.ReadPage(Project(rows, today), page, size, ct);
    }

    public async Task<AdminPrice> Detail(string id, CancellationToken ct) =>
        await Detail(id, await Today(ct), ct);

    private async Task<AdminPrice> Detail(string id, DateOnly today, CancellationToken ct)
    {
        var code = Code(id);
        return await Project(db.BangGiaSans.AsNoTracking().Where(p => p.MaGia == code), today).SingleOrDefaultAsync(ct)
            ?? throw new AuthError(404, "PRICE_NOT_FOUND", "Không tìm thấy khung giá.");
    }

    public Task<AdminPrice> Save(string admin, string? id, SaveAdminPrice rate, CancellationToken ct) =>
        Mutate(async today =>
        {
            Validate(rate);
            if (rate.HieuLucTu < today)
                throw Invalid("Ngày bắt đầu hiệu lực phải từ hôm nay.");
            var old = id is null ? null : await LockedDetail(id, today, ct);
            if (old != null && (old.HieuLucTu <= today || rate.HieuLucTu <= today))
                throw Conflict("Chỉ sửa trực tiếp giá tương lai và giữ ngày áp dụng trong tương lai.");
            if (old != null && AsRate(old) == rate) return old;
            var result = await Write(admin, old?.MaGia, rate, today, ct);
            await Log(admin, old is null ? "THEM_KHUNG_GIA" : "SUA_KHUNG_GIA", result.MaGia,
                old is null ? Describe(result) : $"{Describe(old)} → {Describe(result)}", ct);
            return result;
        }, ct);

    public Task<AdminPrice> End(string admin, string id, DateOnly end, CancellationToken ct) =>
        Mutate(async today =>
        {
            var old = await LockedDetail(id, today, ct);
            CheckCutoff(old, end, today);
            var result = await Write(admin, old.MaGia, AsRate(old) with { HieuLucDen = end }, today, ct);
            await Log(admin, "KET_THUC_KHUNG_GIA", old.MaGia, $"{Describe(old)} → {Describe(result)}", ct);
            return result;
        }, ct);

    public Task<AdminPrice> Replace(string admin, ReplaceAdminPrice request, CancellationToken ct) =>
        Mutate(async today =>
        {
            var old = await LockedDetail(request.MaGia, today, ct);
            if (request.HieuLucTu <= today || request.HieuLucTu <= old.HieuLucTu)
                throw Invalid("Chọn ngày thay giá sau hôm nay và sau ngày bắt đầu của giá cũ.");
            var end = request.HieuLucTu.AddDays(-1);
            CheckCutoff(old, end, today);
            var rate = AsRate(old) with { HieuLucTu = request.HieuLucTu, DonGiaGio = request.DonGiaGio };
            Validate(rate);
            var closed = await Write(admin, old.MaGia, AsRate(old) with { HieuLucDen = end }, today, ct);
            var result = await Write(admin, null, rate, today, ct);
            await Log(admin, "THAY_KHUNG_GIA", old.MaGia,
                $"{Describe(old)} → {Describe(closed)}. Mã mới {result.MaGia}: {Describe(result)}", ct);
            return result;
        }, ct);

    public async Task<AdminPriceQuote> Preview(AdminPricePreview request, CancellationToken ct)
    {
        var court = Code(request.MaSan);
        CheckTimes(request.GioBatDau, request.GioKetThuc);
        if (request.Ngay.Year < 1900) throw Invalid("Ngày xem trước không hợp lệ.");
        var start = request.Ngay.ToDateTime(request.GioBatDau);
        var end = request.Ngay.ToDateTime(request.GioKetThuc);
        try
        {
            var price = await db.Database.SqlQuery<decimal?>($"""
                SELECT TienSan AS [Value] FROM dbo.func_TienSan({court}, {start}, {end})
                """).SingleOrDefaultAsync(ct);
            return price is > 0 ? new(court, price.Value)
                : throw new AuthError(409, "PRICE_UNAVAILABLE", "Không có giá hợp lệ cho toàn bộ khung giờ hoặc sân không tồn tại.");
        }
        catch (SqlException e) when (e.Number == 8115)
        {
            throw Invalid("Tiền thuê vượt giới hạn lưu trữ.");
        }
    }

    private async Task<AdminPrice> Mutate(Func<DateOnly, Task<AdminPrice>> write, CancellationToken ct)
    {
        try
        {
            await using var tx = await db.Database.BeginTransactionAsync(ct);
            await db.Database.ExecuteSqlRawAsync("""
                DECLARE @Result int;
                EXEC @Result = sys.sp_getapplock @Resource = 'VaoSan:AdminPrice', @LockMode = 'Exclusive',
                    @LockOwner = 'Transaction', @LockTimeout = 10000;
                IF @Result < 0 THROW 51560, N'Bảng giá đang được cập nhật. Vui lòng thử lại.', 1;
                """, ct);
            var result = await write(await Today(ct));
            await tx.CommitAsync(ct);
            return result;
        }
        catch (SqlException e) when (e.Number == 51005)
        {
            throw new AuthError(409, "PRICE_OVERLAP", "Khung giờ và khoảng hiệu lực chồng lấn với giá cùng loại sân và loại ngày.");
        }
        catch (SqlException e) when (e.Number is 1205 or 51560)
        {
            throw Conflict("Bảng giá đang thay đổi. Vui lòng tải lại và thử lại.");
        }
        catch (SqlException e) when (e.Number == 51310)
        {
            throw new AuthError(403, "FORBIDDEN", e.Message);
        }
        catch (SqlException e) when (e.Number == 51313)
        {
            throw new AuthError(404, "PRICE_NOT_FOUND", e.Message);
        }
    }

    private async Task<AdminPrice> Write(string admin, string? id, SaveAdminPrice rate, DateOnly today, CancellationToken ct)
    {
        var type = Code(rate.MaLoaiSan);
        var output = new SqlParameter("@RateId", SqlDbType.VarChar, 20) { Direction = ParameterDirection.Output };
        await db.Database.ExecuteSqlInterpolatedAsync($"""
            DECLARE @Id varchar(20) = {id};
            IF NOT EXISTS (SELECT 1 FROM dbo.LOAI_SAN WITH (HOLDLOCK) WHERE MaLoaiSan = {type})
                THROW 51313, N'Không tìm thấy loại sân.', 1;
            EXEC dbo.proc_LuuBangGia @MaQuanTri = {admin}, @MaGia = @Id OUTPUT, @MaLoaiSan = {type},
                @LoaiNgay = {rate.LoaiNgay}, @GioBatDau = {rate.GioBatDau.ToTimeSpan()},
                @GioKetThuc = {rate.GioKetThuc.ToTimeSpan()}, @DonGiaGio = {rate.DonGiaGio},
                @HieuLucTu = {rate.HieuLucTu}, @HieuLucDen = {rate.HieuLucDen};
            SET {output} = @Id;
            """, ct);
        return await Detail((string)output.Value, today, ct);
    }

    private IQueryable<AdminPrice> Project(IQueryable<BangGiaSanRow> rows, DateOnly today) =>
        from p in rows
        join t in db.LoaiSans on p.MaLoaiSan equals t.MaLoaiSan
        join m in db.MonTheThaos on t.MaMon equals m.MaMon
        orderby p.HieuLucTu descending, t.TenLoaiSan, p.LoaiNgay, p.GioBatDau, p.MaGia
        select new AdminPrice(p.MaGia, p.MaLoaiSan, t.MaMon, t.TenLoaiSan, m.TenMon, p.LoaiNgay,
            p.GioBatDau, p.GioKetThuc, p.DonGiaGio, p.HieuLucTu, p.HieuLucDen,
            p.HieuLucTu > today ? "SAP_AP_DUNG" : p.HieuLucDen < today ? "HET_HIEU_LUC" : "DANG_AP_DUNG", today);

    private async Task<AdminPrice> LockedDetail(string id, DateOnly today, CancellationToken ct)
    {
        var code = Code(id);
        var locked = await db.Database.SqlQuery<string>($"""
            SELECT MaGia AS [Value] FROM dbo.BANG_GIA_SAN WITH (UPDLOCK, HOLDLOCK)
            WHERE MaGia = CONVERT(varchar(20), {code})
            """).SingleOrDefaultAsync(ct);
        return await Detail(locked ?? code, today, ct);
    }

    private async Task<DateOnly> Today(CancellationToken ct) =>
        DateOnly.FromDateTime((await reception.SqlNow(ct)).DateTime);

    private static SaveAdminPrice AsRate(AdminPrice p) => new(p.MaLoaiSan, p.LoaiNgay, TimeOnly.FromTimeSpan(p.GioBatDau),
        TimeOnly.FromTimeSpan(p.GioKetThuc), p.DonGiaGio, p.HieuLucTu, p.HieuLucDen);

    private Task<int> Log(string admin, string action, string id, string note, CancellationToken ct) =>
        AdminAuditLog.Append(db, admin, action, $"BANG_GIA_SAN:{id}", note, ct);

    private static string Describe(AdminPrice p) =>
        $"{p.MaLoaiSan}/{p.LoaiNgay} {p.GioBatDau}–{p.GioKetThuc}, {p.DonGiaGio} đ/giờ, {p.HieuLucTu:yyyy-MM-dd} → {p.HieuLucDen?.ToString("yyyy-MM-dd") ?? "vô hạn"}";

    private static void Validate(SaveAdminPrice rate)
    {
        CheckDayType(rate.LoaiNgay);
        CheckTimes(rate.GioBatDau, rate.GioKetThuc);
        if (rate.DonGiaGio is <= 0 or > 999999999999m || decimal.Truncate(rate.DonGiaGio) != rate.DonGiaGio)
            throw Invalid("Đơn giá phải là số nguyên dương tối đa 12 chữ số.");
        if (rate.HieuLucTu.Year < 1900 || rate.HieuLucDen < rate.HieuLucTu ||
            (rate.LoaiNgay == "LE" && rate.HieuLucDen != rate.HieuLucTu))
            throw Invalid("Kiểm tra khoảng hiệu lực. Giá ngày lễ chỉ áp dụng đúng một ngày.");
    }

    private static void CheckCutoff(AdminPrice old, DateOnly end, DateOnly today)
    {
        if (end < today || end < old.HieuLucTu || old.HieuLucDen <= end || old.LoaiNgay == "LE")
            throw Conflict("Chỉ có thể rút ngắn hiệu lực giá thường hoặc cuối tuần từ hôm nay, trong khoảng hiệu lực hiện có.");
    }

    private static void CheckTimes(TimeOnly start, TimeOnly end)
    {
        if (start >= end || start.Ticks % TimeSpan.TicksPerSecond != 0 || end.Ticks % TimeSpan.TicksPerSecond != 0)
            throw Invalid("Giờ bắt đầu phải trước giờ kết thúc trong cùng ngày, đến độ chính xác giây.");
    }

    private static void CheckDayType(string? value)
    {
        if (value is not ("THUONG" or "CUOI_TUAN" or "LE")) throw Invalid("Loại ngày không hợp lệ.");
    }

    private static string Code(string? value) =>
        !string.IsNullOrWhiteSpace(value) && value.Length <= 20 ? value.Trim() : throw Invalid("Mã không hợp lệ.");

    private static AuthError Invalid(string message) => new(400, "INVALID_REQUEST", message);
    private static AuthError Conflict(string message) => new(409, "PRICE_CONFLICT", message);
}
