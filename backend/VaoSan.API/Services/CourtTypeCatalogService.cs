using System.Data;
using Microsoft.Data.SqlClient;
using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class CourtTypeCatalogService(VaoSanDbContext db)
{
    public Task<List<CourtTypeItem>> List(string? sport, CancellationToken ct) =>
        Rows(Filter(null, sport)).ToListAsync(ct);

    public Task<ReceptionPage<CourtTypeItem>> AdminList(string? keyword, string? sport, int page, int size, CancellationToken ct) =>
        ReceptionLookupService.ReadPage(Rows(Filter(keyword, sport)), page, size, ct);

    public async Task<CourtTypeItem> Detail(string id, CancellationToken ct)
    {
        var code = Code(id);
        return await Rows(db.LoaiSans.AsNoTracking().Where(t => t.MaLoaiSan == code)).SingleOrDefaultAsync(ct)
            ?? throw Missing();
    }

    public async Task<ReceptionPage<CourtTypeCourt>> Courts(string id, int page, int size, CancellationToken ct)
    {
        var code = await ExistingCode(id, ct);
        return await ReceptionLookupService.ReadPage(db.Sans.AsNoTracking().Where(s => s.MaLoaiSan == code)
            .OrderBy(s => s.TenSan).ThenBy(s => s.MaSan)
            .Select(s => new CourtTypeCourt(s.MaSan, s.TenSan, s.TrangThaiVanHanh)), page, size, ct);
    }

    public async Task<ReceptionPage<CourtTypePrice>> Prices(string id, int page, int size, CancellationToken ct)
    {
        var code = await ExistingCode(id, ct);
        return await ReceptionLookupService.ReadPage(db.BangGiaSans.AsNoTracking().Where(g => g.MaLoaiSan == code)
            .OrderByDescending(g => g.HieuLucTu).ThenBy(g => g.LoaiNgay).ThenBy(g => g.GioBatDau).ThenBy(g => g.MaGia)
            .Select(g => new CourtTypePrice(g.MaGia, g.LoaiNgay, g.GioBatDau, g.GioKetThuc, g.DonGiaGio,
                g.HieuLucTu, g.HieuLucDen)), page, size, ct);
    }

    public async Task<CourtTypeItem> Save(string admin, string? id, string? sport, string? name, int playersPerSide,
        string? dimensions, CancellationToken ct)
    {
        var code = id is null ? null : Code(id);
        var sportCode = id is null ? Code(sport) : null;
        var title = name?.Trim();
        var size = dimensions?.Trim();
        if (string.IsNullOrEmpty(title) || title.Length > 40 || title.Any(char.IsControl))
            throw Invalid("Tên loại sân phải có từ 1 đến 40 ký tự hợp lệ.");
        if (playersPerSide is < 1 or > 255)
            throw Invalid("Số người mỗi bên phải từ 1 đến 255.");
        if (size is { Length: > 50 } || size?.Any(char.IsControl) == true)
            throw Invalid("Kích thước tối đa 50 ký tự hợp lệ.");

        var savedId = Output("@SavedType", SqlDbType.VarChar, 20);
        var audit = Output("@AuditNote", SqlDbType.NVarChar, 700);
        try
        {
            await using var transaction = await db.Database.BeginTransactionAsync(ct);
            await db.Database.ExecuteSqlInterpolatedAsync($"""
                DECLARE @Admin varchar(20) = {admin}, @Id varchar(20) = {code}, @Sport varchar(20) = {sportCode},
                    @Title nvarchar(40) = {title}, @Players tinyint = {playersPerSide},
                    @Size nvarchar(50) = NULLIF({size}, N''), @OldTitle nvarchar(40), @OldPlayers tinyint,
                    @OldSize nvarchar(50), @Note nvarchar(700);
                IF NOT EXISTS (SELECT 1 FROM dbo.TAI_KHOAN WITH (HOLDLOCK)
                    WHERE MaTaiKhoan = @Admin AND VaiTro = 'QUAN_TRI' AND TrangThai = 'HOAT_DONG')
                    THROW 51310, N'Cần quyền quản trị viên.', 1;

                IF @Id IS NOT NULL
                BEGIN
                    SELECT @Sport = MaMon, @OldTitle = TenLoaiSan, @OldPlayers = SoNguoi, @OldSize = KichThuoc
                    FROM dbo.LOAI_SAN WITH (UPDLOCK, HOLDLOCK) WHERE MaLoaiSan = @Id;
                    IF @OldPlayers IS NULL THROW 51552, N'Không tìm thấy loại sân.', 1;
                    IF @Players < @OldPlayers AND
                        (SELECT COUNT(*) FROM sys.triggers WHERE is_disabled = 0 AND object_id IN
                          (OBJECT_ID(N'dbo.trigger_LoaiSan_BaoVeSucChua'), OBJECT_ID(N'dbo.trigger_DeXuatCapKeo_SucChua'))) <> 2
                        THROW 51556, N'Cơ sở dữ liệu chưa bật kiểm tra an toàn khi giảm sức chứa.', 1;
                END
                ELSE IF NOT EXISTS (SELECT 1 FROM dbo.MON_THE_THAO WITH (HOLDLOCK)
                    WHERE MaMon = @Sport AND MaMon = CONVERT(nvarchar(20), {sportCode}))
                    THROW 51553, N'Môn thể thao không tồn tại.', 1;

                IF EXISTS (SELECT 1 FROM dbo.LOAI_SAN WHERE MaMon = @Sport AND TenLoaiSan = @Title
                    AND (@Id IS NULL OR MaLoaiSan <> @Id))
                    THROW 51557, N'Tên loại sân đã được dùng trong môn này.', 1;

                IF @Id IS NULL OR CONVERT(varbinary(80), @Title) <> CONVERT(varbinary(80), @OldTitle)
                    OR @OldPlayers <> @Players OR ISNULL(CONVERT(varbinary(100), @Size), 0x) <>
                        ISNULL(CONVERT(varbinary(100), @OldSize), 0x)
                BEGIN
                    EXEC dbo.proc_LuuLoaiSan @MaQuanTri = @Admin, @MaLoaiSan = @Id OUTPUT, @MaMon = @Sport,
                        @TenLoaiSan = @Title, @SoNguoi = @Players, @KichThuoc = @Size;
                    SET @Note = CASE WHEN @OldPlayers IS NULL THEN N'' ELSE
                        CONCAT(N'Trước: ', @OldTitle, N', ', @OldPlayers, N' người mỗi bên, ', COALESCE(@OldSize, N'—'), N'. ') END
                        + CONCAT(N'Sau: ', @Title, N', ', @Players, N' người mỗi bên, ', COALESCE(@Size, N'—'), N'.');
                END;
                SET {audit} = @Note;
                SET {savedId} = @Id;
                """, ct);

            var result = await Detail(savedId.Value as string ?? throw Missing(), ct);
            if (audit.Value is string note)
                await AdminAuditLog.Append(db, admin, id is null ? "THEM_LOAI_SAN" : "SUA_LOAI_SAN",
                    $"LOAI_SAN:{result.MaLoaiSan}", note, ct);
            await transaction.CommitAsync(ct);
            return result;
        }
        catch (SqlException e) when (e.Number == 51310)
        {
            throw new AuthError(403, "FORBIDDEN", e.Message);
        }
        catch (SqlException e) when (e.Number == 51552)
        {
            throw Missing();
        }
        catch (SqlException e) when (e.Number == 51553)
        {
            throw new AuthError(404, "SPORT_NOT_FOUND", e.Message);
        }
        catch (SqlException e) when (e.Number is 51554 or 51555)
        {
            throw new AuthError(409, "COURT_TYPE_CAPACITY_CONFLICT", e.Message);
        }
        catch (SqlException e) when (e.Number == 51556)
        {
            throw new AuthError(503, "COURT_TYPE_GUARD_UNAVAILABLE", e.Message);
        }
        catch (SqlException e) when (e.Number is 51557 or 2601 or 2627)
        {
            throw new AuthError(409, "COURT_TYPE_NAME_EXISTS", "Tên loại sân đã được dùng trong môn này.");
        }
    }

    private IQueryable<LoaiSanRow> Filter(string? keyword, string? sport)
    {
        var types = db.LoaiSans.AsNoTracking();
        if (!string.IsNullOrWhiteSpace(sport))
        {
            var code = Code(sport);
            types = types.Where(t => t.MaMon == code);
        }
        var term = ReceptionLookupService.SearchTerm(keyword);
        return term.Length == 0 ? types : types.Where(t => t.MaLoaiSan.ToUpper().Contains(term)
            || t.TenLoaiSan.ToUpper().Contains(term));
    }

    private IQueryable<CourtTypeItem> Rows(IQueryable<LoaiSanRow> types) =>
        from t in types
        join m in db.MonTheThaos.AsNoTracking() on t.MaMon equals m.MaMon
        orderby m.TenMon, t.TenLoaiSan, t.MaLoaiSan
        select new CourtTypeItem(t.MaLoaiSan, t.MaMon, m.TenMon, t.TenLoaiSan, t.SoNguoi, t.KichThuoc,
            db.Sans.Count(s => s.MaLoaiSan == t.MaLoaiSan), db.BangGiaSans.Count(g => g.MaLoaiSan == t.MaLoaiSan));

    private async Task<string> ExistingCode(string id, CancellationToken ct)
    {
        var code = Code(id);
        return await db.LoaiSans.Where(t => t.MaLoaiSan == code).Select(t => t.MaLoaiSan).SingleOrDefaultAsync(ct)
            ?? throw Missing();
    }

    private static SqlParameter Output(string name, SqlDbType type, int size) =>
        new(name, type, size) { Direction = ParameterDirection.Output };

    private static string Code(string? raw)
    {
        var code = raw?.Trim();
        if (string.IsNullOrEmpty(code) || code.Length > 20 || code.Any(char.IsControl))
            throw Invalid("Mã danh mục phải có từ 1 đến 20 ký tự hợp lệ.");
        return code;
    }

    private static AuthError Invalid(string message) => new(400, "INVALID_REQUEST", message);
    private static AuthError Missing() => new(404, "COURT_TYPE_NOT_FOUND", "Không tìm thấy loại sân.");
}
