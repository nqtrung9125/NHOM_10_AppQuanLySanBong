using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using VaoSan.API.DTOs;
using VaoSan.API.Services;

namespace VaoSan.API.Controllers;

[ApiController]
[Route("api/auth")]
[RequestSizeLimit(8192)]
[ResponseCache(NoStore = true, Location = ResponseCacheLocation.None)]
public sealed class AuthController(AuthService auth, IAuthorizationService roles) : ControllerBase
{
    [HttpPost("register")]
    public async Task<ActionResult<ApiResponse<RegistrationResponse>>> Register(RegisterRequest request, CancellationToken ct) =>
        StatusCode(201, ApiResponse<RegistrationResponse>.Ok("Đăng ký thành công.",
            await auth.Register(request, Ip, ct)));

    [HttpPost("login")]
    public async Task<ApiResponse<LoginResponse>> Login(LoginRequest request, CancellationToken ct) =>
        ApiResponse<LoginResponse>.Ok("Đăng nhập thành công.", await auth.Login(request, Ip, ct));

    [Authorize]
    [HttpGet("me")]
    public ApiResponse<UserResponse> Me() =>
        ApiResponse<UserResponse>.Ok("Thông tin tài khoản.", (UserResponse)HttpContext.Items[typeof(UserResponse)]!);

    [Authorize]
    [HttpPost("change-password")]
    public async Task<ApiResponse<bool>> ChangePassword(ChangePasswordRequest request, CancellationToken ct)
    {
        var user = (UserResponse)HttpContext.Items[typeof(UserResponse)]!;
        await auth.ChangePassword(user.MaTaiKhoan, user.VaiTro, User.FindFirst(JwtService.PasswordVersionClaim)!.Value,
            request, ct);
        return ApiResponse<bool>.Ok("Đã đổi mật khẩu. Vui lòng đăng nhập lại.", true);
    }

    [Authorize]
    [HttpGet("access/{vaiTro}")]
    public async Task<ApiResponse<object?>> Access(string vaiTro)
    {
        if (!AuthService.Roles.Contains(vaiTro) || !(await roles.AuthorizeAsync(User, null, vaiTro)).Succeeded)
            throw new AuthError(403, "FORBIDDEN", "Tài khoản không có quyền truy cập.");
        return ApiResponse<object?>.Ok("Tài khoản có quyền truy cập.", null);
    }

    private string Ip => HttpContext.Connection.RemoteIpAddress?.MapToIPv6().ToString() ?? "unknown";
}
