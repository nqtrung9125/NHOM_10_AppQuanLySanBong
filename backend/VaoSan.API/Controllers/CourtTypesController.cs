using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using VaoSan.API.DTOs;
using VaoSan.API.Services;

namespace VaoSan.API.Controllers;

[ApiController]
[Authorize(Policy = "QUAN_TRI")]
[ResponseCache(NoStore = true, Location = ResponseCacheLocation.None)]
public sealed class CourtTypesController(CourtTypeCatalogService catalog) : ControllerBase
{
    private string Admin => ((UserResponse)HttpContext.Items[typeof(UserResponse)]!).MaTaiKhoan;

    [HttpGet("api/court-types")]
    [AllowAnonymous]
    public async Task<ApiResponse<List<CourtTypeItem>>> Catalog([FromQuery] string? maMon, CancellationToken ct) =>
        ApiResponse<List<CourtTypeItem>>.Ok("Danh mục loại sân.", await catalog.List(maMon, ct));

    [HttpGet("api/admin/court-types")]
    public async Task<ApiResponse<ReceptionPage<CourtTypeItem>>> List([FromQuery] string? q, [FromQuery] string? maMon,
        CancellationToken ct, [FromQuery] int page = 1, [FromQuery] int pageSize = 20) =>
        ApiResponse<ReceptionPage<CourtTypeItem>>.Ok("Danh sách loại sân.", await catalog.AdminList(q, maMon, page, pageSize, ct));

    [HttpGet("api/admin/court-types/{id}")]
    public async Task<ApiResponse<CourtTypeItem>> Detail(string id, CancellationToken ct) =>
        ApiResponse<CourtTypeItem>.Ok("Chi tiết loại sân.", await catalog.Detail(id, ct));

    [HttpGet("api/admin/court-types/{id}/courts")]
    public async Task<ApiResponse<ReceptionPage<CourtTypeCourt>>> Courts(string id, CancellationToken ct,
        [FromQuery] int page = 1, [FromQuery] int pageSize = 20) =>
        ApiResponse<ReceptionPage<CourtTypeCourt>>.Ok("Các sân thuộc loại sân.", await catalog.Courts(id, page, pageSize, ct));

    [HttpGet("api/admin/court-types/{id}/prices")]
    public async Task<ApiResponse<ReceptionPage<CourtTypePrice>>> Prices(string id, CancellationToken ct,
        [FromQuery] int page = 1, [FromQuery] int pageSize = 20) =>
        ApiResponse<ReceptionPage<CourtTypePrice>>.Ok("Các khung giá thuộc loại sân.", await catalog.Prices(id, page, pageSize, ct));

    [HttpPost("api/admin/court-types")]
    public async Task<ActionResult<ApiResponse<CourtTypeItem>>> Create(CreateCourtTypeRequest request, CancellationToken ct)
    {
        var item = await catalog.Save(Admin, null, request.MaMon, request.TenLoaiSan, request.SoNguoiMoiBen, request.KichThuoc, ct);
        return CreatedAtAction(nameof(Detail), new { id = item.MaLoaiSan }, ApiResponse<CourtTypeItem>.Ok("Đã thêm loại sân.", item));
    }

    [HttpPut("api/admin/court-types/{id}")]
    public async Task<ApiResponse<CourtTypeItem>> Update(string id, UpdateCourtTypeRequest request, CancellationToken ct) =>
        ApiResponse<CourtTypeItem>.Ok("Đã cập nhật loại sân.",
            await catalog.Save(Admin, id, null, request.TenLoaiSan, request.SoNguoiMoiBen, request.KichThuoc, ct));
}
