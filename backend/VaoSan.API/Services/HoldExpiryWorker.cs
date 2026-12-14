using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;

namespace VaoSan.API.Services;

public sealed class HoldExpiryWorker(IServiceScopeFactory scopes, ILogger<HoldExpiryWorker> log) : BackgroundService
{
    protected override async Task ExecuteAsync(CancellationToken stoppingToken)
    {
        using var timer = new PeriodicTimer(TimeSpan.FromMinutes(1));
        do
        {
            await Execute("""
                DECLARE @SoPhieu int;
                EXEC dbo.proc_GiaiPhongGiuCho @SoPhieu=@SoPhieu OUTPUT
                """, "giải phóng giữ sân hết hạn", stoppingToken);
            await Execute("EXEC dbo.proc_ThongBaoCapKeoHetGio", "ghi thông báo cáp kèo hết giờ", stoppingToken);
        } while (await timer.WaitForNextTickAsync(stoppingToken));
    }

    private async Task Execute(string sql, string operation, CancellationToken ct)
    {
        try
        {
            await using var scope = scopes.CreateAsyncScope();
            var db = scope.ServiceProvider.GetRequiredService<VaoSanDbContext>();
            await db.Database.ExecuteSqlRawAsync(sql, ct);
        }
        catch (Exception error) when (error is not OperationCanceledException || !ct.IsCancellationRequested)
        {
            log.LogWarning("Chưa thể {Operation} ({ErrorType}).", operation, error.GetType().Name);
        }
    }
}
