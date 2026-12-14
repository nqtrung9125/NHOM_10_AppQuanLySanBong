using System.Data;
using Microsoft.Data.SqlClient;
using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class AdminCourtService(VaoSanDbContext db)
{
    public async Task<AdminCourt> Detail(string id, CancellationToken ct)
    {
        var code = Code(id);
        var item = await (from s in db.Sans.AsNoTracking()
                          join t in db.LoaiSans.AsNoTracking() on s.MaLoaiSan equals t.MaLoaiSan
                          where s.MaSan == code
                          select new AdminCourt(s.MaSan, s.MaLoaiSan, t.MaMon, s.TenSan, s.DiaChi, s.MoTa,
                              s.TrangThaiVanHanh, db.ReceptionBookings.Any(p => p.MaSan == s.MaSan)))
            .SingleOrDefaultAsync(ct);
        return item ?? throw Missing();
    }

    public async Task<AdminCourt> Save(string actor, string? id, SaveAdminCourt request, CancellationToken ct)
    {
        var code = id is null ? null : Code(id);
        var sport = Code(request.MaMon);
        var type = Code(request.MaLoaiSan);
        var name = Field(request.TenSan, 40) ?? throw Invalid("Nhập tên sân.");
        var address = Field(request.DiaChi, 250);
        var description = Field(request.MoTa, 500);
        var output = new SqlParameter("@SavedCourt", SqlDbType.VarChar, 20) { Direction = ParameterDirection.Output };

        try
        {
            await using var tx = await db.Database.BeginTransactionAsync(ct);
            if (code != null)
            {
                var locked = await db.Database.SqlQuery<string>($"""
                    SELECT MaSan AS [Value] FROM dbo.SAN WITH (UPDLOCK,HOLDLOCK)
                    WHERE MaSan = CONVERT(varchar(20), {code})
                    """).SingleOrDefaultAsync(ct) ?? throw Missing();
                code = locked;
            }
            var old = code is null ? null : await Detail(code, ct);
            await db.Database.ExecuteSqlInterpolatedAsync($"""
                DECLARE @Id varchar(20) = {code}, @Admin varchar(20) = {actor};
                IF NOT EXISTS (SELECT 1 FROM dbo.LOAI_SAN WITH (HOLDLOCK)
                    WHERE MaLoaiSan = {type} AND MaMon = {sport})
                    THROW 51558, N'Loại sân không thuộc môn đã chọn hoặc không tồn tại.', 1;
                IF EXISTS (SELECT 1 FROM dbo.SAN WHERE TenSan = {name} AND (@Id IS NULL OR MaSan <> @Id))
                    THROW 51559, N'Tên sân đã được sử dụng.', 1;
                EXEC dbo.proc_LuuSan @MaQuanTri = @Admin, @MaSan = @Id OUTPUT, @MaLoaiSan = {type},
                    @TenSan = {name}, @DiaChi = {address}, @MoTa = {description};
                SET {output} = @Id;
                """, ct);
            var updated = await Detail(output.Value as string ?? throw Missing(), ct);
            if (old is null || old.TenSan != updated.TenSan || old.MaLoaiSan != updated.MaLoaiSan ||
                old.DiaChi != updated.DiaChi || old.MoTa != updated.MoTa)
                await AdminAuditLog.Append(db, actor, old is null ? "THEM_SAN" : "SUA_SAN", $"SAN:{updated.MaSan}",
                    $"Tên sân: {old?.TenSan ?? "—"} → {updated.TenSan}. Loại sân: {old?.MaLoaiSan ?? "—"} → {updated.MaLoaiSan}. " +
                    $"Địa chỉ: {old?.DiaChi ?? "—"} → {updated.DiaChi ?? "—"}. Mô tả {(old?.MoTa == updated.MoTa ? "giữ nguyên" : "đã cập nhật")}.",
                    ct);
            await tx.CommitAsync(ct);
            return updated;
        }
        catch (SqlException e) when (e.Number == 51310)
        {
            throw new AuthError(403, "FORBIDDEN", e.Message);
        }
        catch (SqlException e) when (e.Number == 51312)
        {
            throw new AuthError(409, "COURT_HAS_HISTORY", e.Message);
        }
        catch (SqlException e) when (e.Number == 51558)
        {
            throw Invalid(e.Message);
        }
        catch (SqlException e) when (e.Number is 51559 or 2601 or 2627)
        {
            throw new AuthError(409, "COURT_NAME_EXISTS", "Tên sân đã được sử dụng.");
        }
    }

    private static string Code(string? input) =>
        Field(input, 20) ?? throw Invalid("Mã sân, môn hoặc loại sân không hợp lệ.");

    private static string? Field(string? input, int limit)
    {
        var value = input?.Trim();
        if (string.IsNullOrEmpty(value)) return null;
        if (value.Length > limit) throw Invalid($"Trường dữ liệu tối đa {limit} ký tự.");
        return value;
    }

    private static AuthError Missing() => new(404, "COURT_NOT_FOUND", "Không tìm thấy sân.");
    private static AuthError Invalid(string message) => new(400, "INVALID_REQUEST", message);
}
