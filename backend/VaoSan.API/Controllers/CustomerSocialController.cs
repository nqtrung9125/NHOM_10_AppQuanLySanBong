using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using VaoSan.API.DTOs;
using VaoSan.API.Services;

namespace VaoSan.API.Controllers;

[ApiController]
[ResponseCache(NoStore = true, Location = ResponseCacheLocation.None)]
public sealed class CustomerSocialController(CustomerSocialService social) : ControllerBase
{
    [HttpGet("/api/customer/courts")]
    [AllowAnonymous]
    public async Task<ApiResponse<List<CourtDetailDto>>> Courts(CancellationToken ct) =>
        ApiResponse<List<CourtDetailDto>>.Ok("Danh sách sân và bảng giá.", await social.GetCourts(ct));

    [HttpGet("/api/customer/courts/{id}")]
    [AllowAnonymous]
    public async Task<ApiResponse<CourtDetailDto>> Court(string id, CancellationToken ct) =>
        ApiResponse<CourtDetailDto>.Ok("Thông tin sân và bảng giá.", await social.GetCourt(id, ct));

    [HttpGet("/api/customer/courts/{id}/availability")]
    [AllowAnonymous]
    public async Task<ApiResponse<CourtAvailabilityDto>> Availability(
        string id, [FromQuery] string? date, CancellationToken ct) =>
        ApiResponse<CourtAvailabilityDto>.Ok("Lịch trống của sân.", await social.GetCourtAvailability(id, date, ct));

    [HttpGet("/api/customer/profile")]
    [Authorize(Policy = "KHACH")]
    public async Task<ApiResponse<CustomerProfileDto>> GetProfile(CancellationToken ct) =>
        ApiResponse<CustomerProfileDto>.Ok("Hồ sơ khách hàng.", await social.GetProfile(Account, ct));

    [HttpPut("/api/customer/profile")]
    [Authorize(Policy = "KHACH")]
    public async Task<ApiResponse<CustomerProfileDto>> UpdateProfile(
        UpdateCustomerProfileRequest request, CancellationToken ct) =>
        ApiResponse<CustomerProfileDto>.Ok("Đã cập nhật hồ sơ.", await social.UpdateProfile(Account, request, ct));

    [HttpGet("/api/customer/matches")]
    [AllowAnonymous]
    public async Task<ApiResponse<List<OpenMatchItemDto>>> GetMatches(
        [FromQuery] string? mode,
        [FromQuery] string? sport,
        [FromQuery] string? maMon,
        [FromQuery] bool todayOnly = false,
        CancellationToken ct = default)
    {
        var accountId = (HttpContext.Items[typeof(UserResponse)] as UserResponse)?.MaTaiKhoan;
        return ApiResponse<List<OpenMatchItemDto>>.Ok(
            "Danh sách trận đang mở.",
            await social.GetOpenMatches(accountId, mode, sport, todayOnly, ct, maMon));
    }

    [HttpPost("/api/customer/matches")]
    [Authorize(Policy = "KHACH")]
    public async Task<ApiResponse<OpenMatchItemDto>> CreateMatch(
        CreateOpenMatchRequest request, CancellationToken ct) =>
        ApiResponse<OpenMatchItemDto>.Ok("Đã tạo trận thành công.", await social.CreateOpenMatch(Account, request, ct));

    [HttpPost("/api/customer/matches/{id}/join")]
    [Authorize(Policy = "KHACH")]
    public async Task<ApiResponse<OpenMatchItemDto>> JoinMatch(string id, CancellationToken ct) =>
        ApiResponse<OpenMatchItemDto>.Ok("Đã tham gia trận thành công.", await social.JoinOpenMatch(Account, id, ct));

    [HttpGet("/api/customer/split-bills")]
    [Authorize(Policy = "KHACH")]
    public async Task<ApiResponse<List<SplitBillDto>>> GetSplitBills(CancellationToken ct) =>
        ApiResponse<List<SplitBillDto>>.Ok("Danh sách chia tiền nhóm.", await social.GetSplitBills(Account, ct));

    [HttpPost("/api/customer/split-bills/{id}/members/{memberId}/remind")]
    [Authorize(Policy = "KHACH")]
    public async Task<ApiResponse<SplitBillDto>> RemindMember(
        string id, string memberId, CancellationToken ct) =>
        ApiResponse<SplitBillDto>.Ok("Đã gửi nhắc thanh toán.", await social.RemindSplitMember(Account, id, memberId, ct));

    private string Account => ((UserResponse)HttpContext.Items[typeof(UserResponse)]!).MaTaiKhoan;
}
