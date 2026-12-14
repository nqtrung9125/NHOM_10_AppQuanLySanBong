using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using VaoSan.API.DTOs;
using VaoSan.API.Services;

namespace VaoSan.API.Controllers;

[ApiController]
[Authorize(Policy = "QUAN_LY")]
[Route("api/management")]
[ResponseCache(NoStore = true, Location = ResponseCacheLocation.None)]
public sealed class ManagementStaffController(ManagementStaffService staff, AuthService auth) : ControllerBase
{
    private string Account => ((UserResponse)HttpContext.Items[typeof(UserResponse)]!).MaTaiKhoan;

    [HttpGet("shifts")]
    public Task<ApiResponse<ManagementWeek>> Week([FromQuery] DateOnly? ngay, CancellationToken ct) =>
        Read("Lịch làm việc.", () => staff.Week(ngay, ct), ct);

    [HttpGet("shifts/options")]
    public Task<ApiResponse<ManagementShiftOptions>> Options(CancellationToken ct) =>
        Read("Danh mục phân ca.", () => staff.Options(ct), ct);

    [HttpPost("shifts")]
    public async Task<ApiResponse<bool>> Assign(ManagementAssignShift request, CancellationToken ct)
    {
        await staff.Assign(Account, null, request, ct);
        return ApiResponse<bool>.Ok("Đã tạo phân ca nháp.", true);
    }

    [HttpPut("shifts/{id}")]
    public async Task<ApiResponse<bool>> EditDraft(string id, ManagementAssignShift request, CancellationToken ct)
    {
        await staff.Assign(Account, id, request, ct);
        return ApiResponse<bool>.Ok("Đã cập nhật phân ca nháp.", true);
    }

    [HttpPost("shifts/publish")]
    public async Task<ApiResponse<bool>> Publish(ManagementPublishWeek request, CancellationToken ct)
    {
        await staff.Publish(Account, request.Ngay, ct);
        return ApiResponse<bool>.Ok("Đã công bố lịch tuần.", true);
    }

    [HttpGet("shift-swap-requests")]
    public Task<ApiResponse<ReceptionPage<ManagementSwap>>> Swaps([FromQuery] string? trangThai, CancellationToken ct,
        [FromQuery] int page = 1, [FromQuery] int pageSize = 20) =>
        Read("Danh sách yêu cầu đổi ca.", () => staff.Swaps(trangThai, page, pageSize, ct), ct);

    [HttpGet("shift-swap-requests/{id}")]
    public Task<ApiResponse<ManagementSwap>> Swap(string id, CancellationToken ct) =>
        Read("Chi tiết yêu cầu đổi ca.", () => staff.Swap(id, ct), ct);

    [HttpPost("shift-swap-requests/{id}/decision")]
    public async Task<ApiResponse<bool>> Decide(string id, ManagementSwapDecision request, CancellationToken ct)
    {
        await staff.Decide(Account, id, request.DongY, ct);
        return ApiResponse<bool>.Ok("Đã xử lý yêu cầu đổi ca.", true);
    }

    private async Task<ApiResponse<T>> Read<T>(string message, Func<Task<T>> action, CancellationToken ct)
    {
        await auth.RequireActiveManager(Account, ct);
        return ApiResponse<T>.Ok(message, await action());
    }
}
