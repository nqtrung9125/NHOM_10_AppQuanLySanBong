using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using VaoSan.API.DTOs;
using VaoSan.API.Services;

namespace VaoSan.API.Controllers;

[ApiController]
[ResponseCache(NoStore = true, Location = ResponseCacheLocation.None)]
public sealed class CourtOperationsController(CourtOperationsService courts) : ControllerBase
{
    [HttpGet("api/courts")]
    [Authorize(Roles = "KHACH,LE_TAN,QUAN_LY,QUAN_TRI")]
    public async Task<ApiResponse<ReceptionList<ReceptionCourt>>> List(CancellationToken ct,
        [FromQuery] DateTime? batDau, [FromQuery] DateTime? ketThuc) =>
        ApiResponse<ReceptionList<ReceptionCourt>>.Ok("Tình trạng sân.", await courts.List(batDau, ketThuc, ct));

    [HttpGet("api/reception/courts/{id}")]
    [Authorize(Policy = "COURT_OPERATIONS")]
    public async Task<ApiResponse<ReceptionCourtDetail>> Detail(string id, CancellationToken ct,
        [FromQuery] DateOnly? ngay, [FromQuery] int page = 1, [FromQuery] int pageSize = 20) =>
        ApiResponse<ReceptionCourtDetail>.Ok("Tình trạng và lịch đặt sân.",
            await courts.Detail(Actor, id, ngay, page, pageSize, ct));

    [HttpPatch("api/reception/courts/{id}/operational-status")]
    [Authorize(Policy = "COURT_OPERATIONS")]
    public async Task<ApiResponse<ReceptionCourt>> Change(string id, ChangeCourtStatusRequest request, CancellationToken ct) =>
        ApiResponse<ReceptionCourt>.Ok("Đã đổi trạng thái vận hành sân.", await courts.Change(Actor, id, request, ct));

    private UserResponse Actor => (UserResponse)HttpContext.Items[typeof(UserResponse)]!;
}
