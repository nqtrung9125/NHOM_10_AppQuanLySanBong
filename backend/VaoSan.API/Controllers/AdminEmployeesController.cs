using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using VaoSan.API.DTOs;
using VaoSan.API.Services;

namespace VaoSan.API.Controllers;

[ApiController]
[Route("api/admin/employees")]
[Authorize(Policy = "QUAN_TRI")]
[ResponseCache(NoStore = true, Location = ResponseCacheLocation.None)]
public sealed class AdminEmployeesController(AdminEmployeeService employees) : ControllerBase
{
    private string Admin => ((UserResponse)HttpContext.Items[typeof(UserResponse)]!).MaTaiKhoan;

    [HttpGet]
    public async Task<ApiResponse<ReceptionPage<AdminEmployee>>> List([FromQuery] AdminEmployeeQuery query, CancellationToken ct) =>
        ApiResponse<ReceptionPage<AdminEmployee>>.Ok("Danh sách nhân viên.", await employees.List(query, ct));

    [HttpGet("{id}")]
    public async Task<ApiResponse<AdminEmployee>> Detail(string id, CancellationToken ct) =>
        ApiResponse<AdminEmployee>.Ok("Thông tin nhân viên.", await employees.Detail(id, ct));

    [HttpGet("{id}/role-change-conditions")]
    public async Task<ApiResponse<AdminEmployeeRoleConditions>> Conditions(string id, CancellationToken ct) =>
        ApiResponse<AdminEmployeeRoleConditions>.Ok("Điều kiện phân quyền.", await employees.Conditions(Admin, id, ct));

    [HttpPatch("{id}/role")]
    public async Task<ApiResponse<AdminEmployee>> ChangeRole(string id, AdminEmployeeRoleRequest request, CancellationToken ct) =>
        ApiResponse<AdminEmployee>.Ok("Đã cập nhật vai trò nhân viên.", await employees.ChangeRole(Admin, id, request, ct));
}
