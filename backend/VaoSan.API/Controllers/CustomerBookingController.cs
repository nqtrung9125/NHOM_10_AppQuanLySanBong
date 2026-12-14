using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using VaoSan.API.DTOs;
using VaoSan.API.Services;

namespace VaoSan.API.Controllers;

[ApiController]
[Route("api/customer/bookings")]
[ResponseCache(NoStore = true, Location = ResponseCacheLocation.None)]
[Authorize(Policy = "KHACH")]
public sealed class CustomerBookingController(CustomerBookingService bookingService) : ControllerBase
{
    [HttpPost("quote")]
    public async Task<ApiResponse<ReceptionHoldQuote>> Quote(CustomerQuoteRequest request, CancellationToken ct) =>
        ApiResponse<ReceptionHoldQuote>.Ok("Báo giá đặt sân.", await bookingService.Quote(Account, request, ct));

    [HttpPost]
    public async Task<ApiResponse<CustomerBookingItem>> Create(CustomerHoldRequest request, CancellationToken ct) =>
        ApiResponse<CustomerBookingItem>.Ok("Đặt sân thành công. Vui lòng hoàn tất thanh toán cọc.", await bookingService.Hold(Account, request, ct));

    [HttpPost("{id}/deposit")]
    public async Task<ApiResponse<CustomerBookingItem>> Deposit(
        string id, CustomerDepositRequest request, CancellationToken ct) =>
        ApiResponse<CustomerBookingItem>.Ok("Đã xác nhận cọc thành công.", await bookingService.Deposit(Account, id, request, ct));

    [HttpPost("{id}/cancel")]
    public async Task<ApiResponse<CustomerBookingItem>> Cancel(
        string id, CustomerCancelRequest request, CancellationToken ct) =>
        ApiResponse<CustomerBookingItem>.Ok("Đã xử lý hủy phiếu đặt.", await bookingService.CancelBooking(Account, id, request, ct));

    [HttpPost("{id}/reschedule")]
    public async Task<ApiResponse<CustomerBookingItem>> Reschedule(
        string id, CustomerRescheduleRequest request, CancellationToken ct) =>
        ApiResponse<CustomerBookingItem>.Ok("Đã dời lịch đặt sân thành công.", await bookingService.RescheduleBooking(Account, request with { MaDatSan = id }, ct));

    [HttpGet("/api/customer/pass-market")]
    public async Task<ApiResponse<List<CustomerPassItem>>> PassMarket(CancellationToken ct) =>
        ApiResponse<List<CustomerPassItem>>.Ok("Danh sách tin pass sân đang mở.", await bookingService.GetPassMarket(ct));

    [HttpPost("/api/customer/pass-market")]
    public async Task<ApiResponse<CustomerPassItem>> PostPass(CustomerPostPassRequest request, CancellationToken ct) =>
        ApiResponse<CustomerPassItem>.Ok("Đã đăng tin pass sân thành công.", await bookingService.PostPass(Account, request, ct));

    [HttpPost("/api/customer/pass-market/{passId}/withdraw")]
    public async Task<ApiResponse<bool>> WithdrawPass(string passId, CancellationToken ct) =>
        ApiResponse<bool>.Ok("Đã gỡ tin pass sân.", await bookingService.WithdrawPass(Account, passId, ct));

    [HttpPost("/api/customer/pass-market/{passId}/accept")]
    public async Task<ApiResponse<CustomerBookingItem>> AcceptPass(string passId, CancellationToken ct) =>
        ApiResponse<CustomerBookingItem>.Ok("Nhận pass sân thành công.", await bookingService.AcceptPass(Account, passId, ct));

    [HttpGet]
    public async Task<ApiResponse<List<CustomerBookingItem>>> MyBookings(CancellationToken ct) =>
        ApiResponse<List<CustomerBookingItem>>.Ok("Danh sách phiếu đặt sân của bạn.", await bookingService.MyBookings(Account, ct));

    [HttpGet("{id}")]
    public async Task<ApiResponse<CustomerBookingItem>> GetBookingDetail(string id, CancellationToken ct) =>
        ApiResponse<CustomerBookingItem>.Ok("Chi tiết phiếu đặt sân.", await bookingService.GetBookingDetail(Account, id, ct));

    private string Account => ((UserResponse)HttpContext.Items[typeof(UserResponse)]!).MaTaiKhoan;
}
