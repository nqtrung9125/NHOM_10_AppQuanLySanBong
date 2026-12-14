using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using VaoSan.API.DTOs;
using VaoSan.API.Services;

namespace VaoSan.API.Controllers;

[ApiController]
[Route("api/admin/accounts")]
[Authorize(Policy = "QUAN_TRI")]
[ResponseCache(NoStore = true, Location = ResponseCacheLocation.None)]
public sealed class AdminAccountsController(AdminAccountService accounts) : ControllerBase
{
    [HttpGet]
    public async Task<ApiResponse<ReceptionPage<AdminAccountItem>>> List([FromQuery] AdminAccountQuery query,
        CancellationToken ct) =>
        ApiResponse<ReceptionPage<AdminAccountItem>>.Ok("Danh sách tài khoản.", await accounts.List(query, ct));

    [HttpGet("summary")]
    public async Task<ApiResponse<AdminAccountSummary>> Summary(CancellationToken ct) =>
        ApiResponse<AdminAccountSummary>.Ok("Tổng quan tài khoản.", await accounts.Summary(ct));

    [HttpGet("{id}")]
    public async Task<ApiResponse<AdminAccountDetail>> Detail(string id, CancellationToken ct) =>
        ApiResponse<AdminAccountDetail>.Ok("Chi tiết tài khoản.", await accounts.Detail(id, ct));

    [HttpPatch("{id}/status")]
    public async Task<ApiResponse<AdminAccountDetail>> ChangeStatus(string id, AdminAccountStatusRequest request,
        CancellationToken ct)
    {
        var actor = (UserResponse)HttpContext.Items[typeof(UserResponse)]!;
        return ApiResponse<AdminAccountDetail>.Ok("Đã cập nhật trạng thái tài khoản.",
            await accounts.ChangeStatus(actor.MaTaiKhoan, id, request, ct));
    }
}
