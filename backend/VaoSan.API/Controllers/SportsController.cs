using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using VaoSan.API.DTOs;
using VaoSan.API.Services;

namespace VaoSan.API.Controllers;

[ApiController]
[ResponseCache(NoStore = true, Location = ResponseCacheLocation.None)]
public sealed class SportsController(SportCatalogService catalog) : ControllerBase
{
    private string Admin => ((UserResponse)HttpContext.Items[typeof(UserResponse)]!).MaTaiKhoan;

    [HttpGet("api/sports")]
    [AllowAnonymous]
    public async Task<ApiResponse<List<ReceptionSport>>> Catalog(CancellationToken ct) =>
        ApiResponse<List<ReceptionSport>>.Ok("Danh mục môn thể thao.", await catalog.List(ct));

    [HttpGet("api/admin/sports")]
    [Authorize(Policy = "QUAN_TRI")]
    public async Task<ApiResponse<ReceptionPage<AdminSport>>> List(CancellationToken ct, [FromQuery] string? q,
        [FromQuery] int page = 1, [FromQuery] int pageSize = 20) =>
        ApiResponse<ReceptionPage<AdminSport>>.Ok("Danh sách môn thể thao.", await catalog.AdminList(q, page, pageSize, ct));

    [HttpGet("api/admin/sports/{id}")]
    [Authorize(Policy = "QUAN_TRI")]
    public async Task<ApiResponse<AdminSport>> Detail(string id, CancellationToken ct) =>
        ApiResponse<AdminSport>.Ok("Chi tiết môn thể thao.", await catalog.Detail(id, ct));

    [HttpPost("api/admin/sports")]
    [Authorize(Policy = "QUAN_TRI")]
    public async Task<ActionResult<ApiResponse<AdminSport>>> Create(CreateSportRequest request, CancellationToken ct)
    {
        var sport = await catalog.Save(Admin, request.MaMon, request.TenMon, create: true, ct);
        return CreatedAtAction(nameof(Detail), new { id = sport.MaMon }, ApiResponse<AdminSport>.Ok("Đã thêm môn thể thao.", sport));
    }

    [HttpPut("api/admin/sports/{id}")]
    [Authorize(Policy = "QUAN_TRI")]
    public async Task<ApiResponse<AdminSport>> Rename(string id, RenameSportRequest request, CancellationToken ct) =>
        ApiResponse<AdminSport>.Ok("Đã cập nhật tên môn.", await catalog.Save(Admin, id, request.TenMon, create: false, ct));
}
