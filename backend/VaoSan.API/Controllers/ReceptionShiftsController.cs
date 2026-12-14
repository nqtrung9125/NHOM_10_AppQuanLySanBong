using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using VaoSan.API.DTOs;
using VaoSan.API.Services;

namespace VaoSan.API.Controllers;

[ApiController]
[Route("api/reception")]
[Authorize(Policy = "LE_TAN")]
[ResponseCache(NoStore = true, Location = ResponseCacheLocation.None)]
public sealed class ReceptionShiftsController(StaffShiftService shifts, StaffSwapService swaps) : ControllerBase
{
    [HttpGet("shifts/my")]
    public async Task<ApiResponse<ReceptionShiftSchedule>> MyShifts([FromQuery] DateOnly? ngay, CancellationToken ct) =>
        ApiResponse<ReceptionShiftSchedule>.Ok("Lịch làm việc trong tuần.", await shifts.Schedule(AccountId, ngay, false, ct));

    [HttpGet("shifts/today")]
    public async Task<ApiResponse<ReceptionShiftSchedule>> Today(CancellationToken ct) =>
        ApiResponse<ReceptionShiftSchedule>.Ok("Lịch làm việc hôm nay.", await shifts.Schedule(AccountId, null, true, ct));

    [HttpGet("shifts/current")]
    public async Task<ApiResponse<ReceptionCurrentShift>> Current(CancellationToken ct) =>
        ApiResponse<ReceptionCurrentShift>.Ok("Ca đang trực.", await shifts.Current(AccountId, ct));

    [HttpGet("shifts/{id}/swap-options")]
    public async Task<ApiResponse<ReceptionSwapOptions>> Options(
        string id, CancellationToken ct, [FromQuery] int page = 1, [FromQuery] int pageSize = 20) =>
        ApiResponse<ReceptionSwapOptions>.Ok("Các phân ca có thể đề xuất đổi.",
            await swaps.Options(AccountId, id, page, pageSize, ct));

    [HttpPost("shift-swap-requests")]
    public async Task<ActionResult<ApiResponse<ReceptionSwapDetail>>> Create(ReceptionSwapRequest request, CancellationToken ct)
    {
        var result = await swaps.Create(AccountId, request, ct);
        return CreatedAtAction(nameof(Detail), new { id = result.MaYeuCau },
            ApiResponse<ReceptionSwapDetail>.Ok("Đã gửi yêu cầu đổi ca.", result));
    }

    [HttpGet("shift-swap-requests/my")]
    public async Task<ApiResponse<ReceptionPage<ReceptionSwapDetail>>> Mine(
        CancellationToken ct, [FromQuery] int page = 1, [FromQuery] int pageSize = 20) =>
        ApiResponse<ReceptionPage<ReceptionSwapDetail>>.Ok("Yêu cầu đổi ca của bạn.",
            await swaps.Mine(AccountId, page, pageSize, ct));

    [HttpGet("shift-swap-requests/{id}")]
    public async Task<ApiResponse<ReceptionSwapDetail>> Detail(string id, CancellationToken ct) =>
        ApiResponse<ReceptionSwapDetail>.Ok("Chi tiết yêu cầu đổi ca.", await swaps.Detail(AccountId, id, ct));

    private string AccountId => ((UserResponse)HttpContext.Items[typeof(UserResponse)]!).MaTaiKhoan;
}
