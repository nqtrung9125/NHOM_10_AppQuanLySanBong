using System.IdentityModel.Tokens.Jwt;
using System.Security.Claims;
using System.Security.Cryptography;
using System.Text;
using Microsoft.IdentityModel.Tokens;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed record JwtSettings(string Issuer, string Audience, SymmetricSecurityKey SigningKey);

public sealed class JwtService(JwtSettings settings, TimeProvider time)
{
    public const string PasswordVersionClaim = "pv";

    public LoginResponse Issue(UserResponse user, string passwordHash, long securityVersion)
    {
        const int lifetime = 7200;
        var now = time.GetUtcNow();
        var token = new JwtSecurityToken(settings.Issuer, settings.Audience,
            [
                new(JwtRegisteredClaimNames.Sub, user.MaTaiKhoan),
                new("role", user.VaiTro),
                new(PasswordVersionClaim, PasswordVersion(user.MaTaiKhoan, passwordHash, securityVersion)),
                new(JwtRegisteredClaimNames.Iat, now.ToUnixTimeSeconds().ToString(
                    System.Globalization.CultureInfo.InvariantCulture), ClaimValueTypes.Integer64),
                new(JwtRegisteredClaimNames.Jti, Guid.NewGuid().ToString("N"))
            ],
            now.UtcDateTime, now.AddSeconds(lifetime).UtcDateTime,
            new SigningCredentials(settings.SigningKey, SecurityAlgorithms.HmacSha256));
        return new LoginResponse(new JwtSecurityTokenHandler().WriteToken(token), "Bearer", lifetime, user);
    }

    internal bool MatchesPasswordVersion(string accountId, string passwordHash, long securityVersion, string version) =>
        version.Length == 43 && CryptographicOperations.FixedTimeEquals(
            Encoding.UTF8.GetBytes(version), Encoding.ASCII.GetBytes(PasswordVersion(accountId, passwordHash, securityVersion)));

    private string PasswordVersion(string accountId, string passwordHash, long securityVersion) =>
        Base64UrlEncoder.Encode(HMACSHA256.HashData(settings.SigningKey.Key,
            Encoding.UTF8.GetBytes(FormattableString.Invariant($"VaoSan:session-version:{accountId.Length}:{accountId}:{securityVersion}:{passwordHash}"))));
}
