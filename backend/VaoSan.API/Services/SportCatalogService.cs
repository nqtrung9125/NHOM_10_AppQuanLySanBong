using System.Data;
using Microsoft.Data.SqlClient;
using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class SportCatalogService(VaoSanDbContext db)
{
    public Task<List<ReceptionSport>> List(CancellationToken ct) =>
        db.MonTheThaos.AsNoTracking().OrderBy(m => m.TenMon).ThenBy(m => m.MaMon)
            .Select(m => new ReceptionSport(m.MaMon, m.TenMon)).ToListAsync(ct);

    public Task<ReceptionPage<AdminSport>> AdminList(string? keyword, int page, int pageSize, CancellationToken ct)
    {
        var word = ReceptionLookupService.SearchTerm(keyword);
        var sports = db.MonTheThaos.AsNoTracking();
        if (word.Length > 0)
            sports = sports.Where(m => m.MaMon.ToUpper().Contains(word) || m.TenMon.ToUpper().Contains(word));
        return ReceptionLookupService.ReadPage(WithCounts(sports.OrderBy(m => m.TenMon).ThenBy(m => m.MaMon)), page, pageSize, ct);
    }

    public async Task<AdminSport> Detail(string id, CancellationToken ct)
    {
        var code = Code(id);
        return await WithCounts(db.MonTheThaos.AsNoTracking().Where(m => m.MaMon == code)).SingleOrDefaultAsync(ct)
            ?? throw MissingSport();
    }

    public async Task<AdminSport> Save(string admin, string id, string name, bool create, CancellationToken ct)
    {
        var code = Code(id);
        var title = name?.Trim();
        if (string.IsNullOrEmpty(title) || title.Length > 60 || title.Any(char.IsControl))
            throw Invalid("Tên môn phải có từ 1 đến 60 ký tự hợp lệ.");

        var previous = new SqlParameter("@PreviousSportName", SqlDbType.NVarChar, 60) { Direction = ParameterDirection.Output };

        try
        {
            await using var transaction = await db.Database.BeginTransactionAsync(ct);
            await db.Database.ExecuteSqlInterpolatedAsync($"""
                DECLARE @Admin varchar(20) = {admin}, @Code varchar(20) = {code},
                    @Name nvarchar(60) = {title}, @Create bit = {create}, @Old nvarchar(60);
                IF CONVERT(varbinary(40), CONVERT(nvarchar(20), @Code)) <> CONVERT(varbinary(40), CONVERT(nvarchar(20), {code}))
                    THROW 51548, N'Mã môn không lưu được theo kiểu varchar(20) của SQL Server.', 1;
                IF NOT EXISTS (
                    SELECT 1 FROM dbo.TAI_KHOAN WITH (HOLDLOCK)
                    WHERE MaTaiKhoan = @Admin AND VaiTro = 'QUAN_TRI' AND TrangThai = 'HOAT_DONG'
                )
                    THROW 51310, N'Cần quyền quản trị viên.', 1;
                SELECT @Old = TenMon FROM dbo.MON_THE_THAO WITH (UPDLOCK, HOLDLOCK) WHERE MaMon = @Code;
                IF @Create = 1 AND @Old IS NOT NULL
                    THROW 51549, N'Mã môn thể thao đã được sử dụng.', 1;
                IF @Create = 0 AND @Old IS NULL
                    THROW 51550, N'Không tìm thấy môn thể thao.', 1;
                IF EXISTS (SELECT 1 FROM dbo.MON_THE_THAO WHERE TenMon = @Name AND MaMon <> @Code)
                    THROW 51551, N'Tên môn thể thao đã được sử dụng.', 1;
                IF @Create = 1 OR CONVERT(varbinary(120), @Old) <> CONVERT(varbinary(120), @Name)
                    EXEC dbo.proc_LuuMonTheThao @MaQuanTri = @Admin, @MaMon = @Code, @TenMon = @Name;
                SET {previous} = @Old;
                """, ct);
            var result = await Detail(code, ct);
            var old = previous.Value as string;
            if (create || !string.Equals(old, result.TenMon, StringComparison.Ordinal))
                await AdminAuditLog.Append(db, admin, create ? "THEM_MON_THE_THAO" : "DOI_TEN_MON_THE_THAO",
                    $"MON_THE_THAO:{result.MaMon}", create ? result.TenMon : $"{old} → {result.TenMon}", ct);
            await transaction.CommitAsync(ct);
            return result;
        }
        catch (SqlException e) when (e.Number == 51548)
        {
            throw Invalid(e.Message);
        }
        catch (SqlException e) when (e.Number == 51310)
        {
            throw new AuthError(403, "FORBIDDEN", e.Message);
        }
        catch (SqlException e) when (e.Number == 51549)
        {
            throw new AuthError(409, "SPORT_CODE_EXISTS", e.Message);
        }
        catch (SqlException e) when (e.Number == 51550)
        {
            throw MissingSport();
        }
        catch (SqlException e) when (e.Number is 51551 or 2601 or 2627)
        {
            throw new AuthError(409, "SPORT_NAME_EXISTS", "Tên môn thể thao đã được sử dụng.");
        }
    }

    private IQueryable<AdminSport> WithCounts(IQueryable<MonTheThaoRow> sports) =>
        sports.Select(m => new AdminSport(m.MaMon, m.TenMon,
            db.LoaiSans.Count(l => l.MaMon == m.MaMon),
            (from s in db.Sans
             join l in db.LoaiSans on s.MaLoaiSan equals l.MaLoaiSan
             where l.MaMon == m.MaMon
             select s.MaSan).Count()));

    private static string Code(string? value)
    {
        var code = value?.Trim();
        if (string.IsNullOrEmpty(code) || code.Length > 20 || code.Any(char.IsControl))
            throw Invalid("Mã môn phải có từ 1 đến 20 ký tự hợp lệ.");
        return code;
    }

    private static AuthError MissingSport() => new(404, "SPORT_NOT_FOUND", "Không tìm thấy môn thể thao.");
    private static AuthError Invalid(string message) => new(400, "INVALID_REQUEST", message);
}
