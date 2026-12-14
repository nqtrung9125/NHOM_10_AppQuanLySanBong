using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using VaoSan.API.DTOs;
using VaoSan.API.Services;

namespace VaoSan.API.Controllers;

[ApiController]
[Route("api/employees/me")]
[Authorize(Roles = "LE_TAN,QUAN_LY,QUAN_TRI")]
[ResponseCache(NoStore = true, Location = ResponseCacheLocation.None)]
public sealed class EmployeeProfileController(EmployeeProfileService profiles) : ControllerBase
{
    [HttpGet]
    public async Task<ApiResponse<EmployeeProfile>> Get(CancellationToken ct) =>
        ApiResponse<EmployeeProfile>.Ok("Thông tin nhân viên.", await profiles.Get(Account, ct));

    [HttpPut]
    public async Task<ApiResponse<EmployeeProfile>> Update(EmployeeContactRequest request, CancellationToken ct) =>
        ApiResponse<EmployeeProfile>.Ok("Đã cập nhật thông tin liên hệ.", await profiles.Update(Account, request, ct));

    private UserResponse Account => (UserResponse)HttpContext.Items[typeof(UserResponse)]!;
}
