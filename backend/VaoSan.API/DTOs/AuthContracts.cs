using System.Text.Json.Serialization;

namespace VaoSan.API.DTOs;

public sealed record RegisterRequest(
    string? HoTen, string? SoDienThoai, string? Email, string? MatKhau, string? XacNhanMatKhau);
public sealed record LoginRequest(string? SoDienThoai, string? MatKhau);
[JsonUnmappedMemberHandling(JsonUnmappedMemberHandling.Disallow)]
public sealed record ChangePasswordRequest(string? MatKhauCu, string? MatKhauMoi, string? XacNhanMatKhau);
public sealed record VerifyOtpRequest(string? ChallengeId, string? Otp);
public sealed record ChallengeRequest(string? ChallengeId);
public sealed record ChallengeResponse(string ChallengeId, int ExpiresIn, int ResendAfter);
public sealed record RegistrationResponse(string MaTaiKhoan, string MaKH);
public sealed record UserResponse(string MaTaiKhoan, string HoTen, string? SoDienThoai, string VaiTro,
    string TrangThai, string? Email, string? MaHoSo, string? TrangThaiVNeID);
public sealed record LoginResponse(string AccessToken, string TokenType, int ExpiresIn, UserResponse User);

public sealed record ApiResponse<T>(bool Success, string Message, T? Data = default, string? Code = null)
{
    public static ApiResponse<T> Ok(string message, T data) => new(true, message, data);
}

public sealed class AuthError(int status, string code, string message, int? retryAfter = null) : Exception(message)
{
    public int Status { get; } = status;
    public string Code { get; } = code;
    public int? RetryAfter { get; } = retryAfter;
}
