using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using VaoSan.API.DTOs;
using VaoSan.API.Services;

namespace VaoSan.API.Controllers;

[ApiController]
[Authorize(Policy = "QUAN_TRI")]
[Route("api/admin/courts")]
[ResponseCache(NoStore = true, Location = ResponseCacheLocation.None)]
public sealed class AdminCourtsController(AdminCourtService courts, CourtOperationsService operations) : ControllerBase
{
    private string Admin => ((UserResponse)HttpContext.Items[typeof(UserResponse)]!).MaTaiKhoan;

    [HttpGet]
    public async Task<ApiResponse<ReceptionList<ReceptionCourt>>> List(CancellationToken ct) =>
        ApiResponse<ReceptionList<ReceptionCourt>>.Ok("Danh mục sân.", await operations.List(null, null, ct));

    [HttpGet("{id}")]
    public async Task<ApiResponse<AdminCourt>> Detail(string id, CancellationToken ct) =>
        ApiResponse<AdminCourt>.Ok("Chi tiết sân.", await courts.Detail(id, ct));

    [HttpPost]
    public async Task<ActionResult<ApiResponse<AdminCourt>>> Create(SaveAdminCourt request, CancellationToken ct)
    {
        var court = await courts.Save(Admin, null, request, ct);
        return CreatedAtAction(nameof(Detail), new { id = court.MaSan }, ApiResponse<AdminCourt>.Ok("Đã thêm sân.", court));
    }

    [HttpPut("{id}")]
    public async Task<ApiResponse<AdminCourt>> Update(string id, SaveAdminCourt request, CancellationToken ct) =>
        ApiResponse<AdminCourt>.Ok("Đã lưu sân.", await courts.Save(Admin, id, request, ct));
}
