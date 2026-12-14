using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using VaoSan.API.DTOs;
using VaoSan.API.Services;

namespace VaoSan.API.Controllers;

[ApiController]
[Authorize(Policy = "QUAN_LY")]
[Route("api/management/reports/cash-flow")]
[ResponseCache(NoStore = true, Location = ResponseCacheLocation.None)]
public sealed class ManagementCashFlowController(CashFlowReportService reports, AuthService auth) : ControllerBase
{
    [HttpGet]
    public Task<ApiResponse<CashFlowReport>> Report([FromQuery] CashFlowReportQuery query, CancellationToken ct) =>
        Read("Báo cáo thu chi.", () => reports.Report(query, ct), ct);

    [HttpGet("summary")]
    public Task<ApiResponse<CashFlowSummary>> Summary([FromQuery] CashFlowReportQuery query, CancellationToken ct) =>
        Read("Tổng hợp thu chi.", () => reports.Summary(query, ct), ct);

    [HttpGet("timeline")]
    public Task<ApiResponse<IReadOnlyList<CashFlowPoint>>> Timeline([FromQuery] CashFlowReportQuery query, CancellationToken ct) =>
        Read("Thu chi theo thời gian.", () => reports.Timeline(query, ct), ct);

    [HttpGet("by-sport")]
    public Task<ApiResponse<IReadOnlyList<CashFlowGroup>>> BySport([FromQuery] CashFlowReportQuery query, CancellationToken ct) =>
        Read("Thu chi theo môn.", () => reports.BySport(query, ct), ct);

    [HttpGet("by-court")]
    public Task<ApiResponse<IReadOnlyList<CashFlowGroup>>> ByCourt([FromQuery] CashFlowReportQuery query, CancellationToken ct) =>
        Read("Thu chi theo sân.", () => reports.ByCourt(query, ct), ct);

    private async Task<ApiResponse<T>> Read<T>(string message, Func<Task<T>> read, CancellationToken ct)
    {
        var account = ((UserResponse)HttpContext.Items[typeof(UserResponse)]!).MaTaiKhoan;
        await auth.RequireActiveManager(account, ct);
        return ApiResponse<T>.Ok(message, await read());
    }
}
