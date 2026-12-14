using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using VaoSan.API.DTOs;
using VaoSan.API.Services;

namespace VaoSan.API.Controllers;

[ApiController]
[Authorize(Policy = "QUAN_TRI")]
[Route("api/admin/prices")]
[ResponseCache(NoStore = true, Location = ResponseCacheLocation.None)]
public sealed class AdminPricesController(AdminPriceService prices) : ControllerBase
{
    private string Admin => ((UserResponse)HttpContext.Items[typeof(UserResponse)]!).MaTaiKhoan;

    [HttpGet]
    public async Task<ApiResponse<ReceptionPage<AdminPrice>>> List(CancellationToken ct, [FromQuery] string? q,
        [FromQuery] string? maMon, [FromQuery] string? maLoaiSan, [FromQuery] string? loaiNgay, [FromQuery] string? trangThai,
        [FromQuery] DateOnly? ngay, [FromQuery] int page = 1, [FromQuery] int pageSize = 20) =>
        ApiResponse<ReceptionPage<AdminPrice>>.Ok("Danh sách khung giá.",
            await prices.List(q, maMon, maLoaiSan, loaiNgay, trangThai, ngay, page, pageSize, ct));

    [HttpGet("{id}")]
    public async Task<ApiResponse<AdminPrice>> Detail(string id, CancellationToken ct) =>
        ApiResponse<AdminPrice>.Ok("Chi tiết khung giá.", await prices.Detail(id, ct));

    [HttpPost]
    public async Task<ApiResponse<AdminPrice>> Create(SaveAdminPrice request, CancellationToken ct) =>
        ApiResponse<AdminPrice>.Ok("Đã thêm khung giá.", await prices.Save(Admin, null, request, ct));

    [HttpPut("{id}")]
    public async Task<ApiResponse<AdminPrice>> Update(string id, SaveAdminPrice request, CancellationToken ct) =>
        ApiResponse<AdminPrice>.Ok("Đã sửa khung giá.", await prices.Save(Admin, id, request, ct));

    [HttpPost("{id}/end-effective-rate")]
    public async Task<ApiResponse<AdminPrice>> End(string id, EndAdminPrice request, CancellationToken ct) =>
        ApiResponse<AdminPrice>.Ok("Đã cập nhật ngày kết thúc.", await prices.End(Admin, id, request.HieuLucDen, ct));

    [HttpPost("replace-effective-rate")]
    public async Task<ApiResponse<AdminPrice>> Replace(ReplaceAdminPrice request, CancellationToken ct) =>
        ApiResponse<AdminPrice>.Ok("Đã thay thế khung giá.", await prices.Replace(Admin, request, ct));

    [HttpPost("preview")]
    public async Task<ApiResponse<AdminPriceQuote>> Preview(AdminPricePreview request, CancellationToken ct) =>
        ApiResponse<AdminPriceQuote>.Ok("Giá thuê theo cấu hình SQL.", await prices.Preview(request, ct));
}
