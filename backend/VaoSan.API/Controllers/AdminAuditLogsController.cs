using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using VaoSan.API.DTOs;
using VaoSan.API.Services;

namespace VaoSan.API.Controllers;

[ApiController]
[Route("api/admin/audit-logs")]
[Authorize(Policy = "QUAN_TRI")]
[ResponseCache(NoStore = true, Location = ResponseCacheLocation.None)]
public sealed class AdminAuditLogsController(AdminAuditReadService audit) : ControllerBase
{
    [HttpGet]
    public async Task<ApiResponse<ReceptionPage<AdminAuditEntry>>> List([FromQuery] AdminAuditQuery query,
        CancellationToken ct) =>
        ApiResponse<ReceptionPage<AdminAuditEntry>>.Ok("Danh sách nhật ký.", await audit.List(query, ct));

    [HttpGet("actions")]
    public async Task<ApiResponse<AdminAuditFilters>> Actions(CancellationToken ct) =>
        ApiResponse<AdminAuditFilters>.Ok("Bộ lọc nhật ký.", await audit.Filters(ct));

    [HttpGet("{id}")]
    public async Task<ApiResponse<AdminAuditDetail>> Detail(string id, CancellationToken ct) =>
        ApiResponse<AdminAuditDetail>.Ok("Chi tiết nhật ký.", await audit.Detail(id, ct));
}
