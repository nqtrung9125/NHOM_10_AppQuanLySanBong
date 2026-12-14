using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using VaoSan.API.DTOs;
using VaoSan.API.Services;

namespace VaoSan.API.Controllers;

[ApiController]
[Route("api/admin/dashboard")]
[Authorize(Policy = "QUAN_TRI")]
[ResponseCache(NoStore = true, Location = ResponseCacheLocation.None)]
public sealed class AdminDashboardController(AdminDashboardService dashboard) : ControllerBase
{
    [HttpGet]
    public async Task<ApiResponse<AdminDashboard>> Get(CancellationToken ct) =>
        ApiResponse<AdminDashboard>.Ok("Tổng quan hệ thống.", await dashboard.Get(ct));
}
