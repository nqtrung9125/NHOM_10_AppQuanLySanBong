using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;

namespace VaoSan.API.Services;

internal static class AdminAuditLog
{
    internal static Task<int> Append(VaoSanDbContext db, string actor, string action, string target, string note,
        CancellationToken ct) => db.Database.ExecuteSqlInterpolatedAsync($"""
            INSERT dbo.NHAT_KY_HE_THONG (MaTaiKhoan, HanhDong, DoiTuong, NoiDung)
            VALUES ({actor}, {action}, {target}, {note})
            """, ct);
}
