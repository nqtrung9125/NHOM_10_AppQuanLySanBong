using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using VaoSan.API.DTOs;
using VaoSan.API.Services;
using ChargeChange = VaoSan.API.Services.ReceptionChargesService.ChargeChange;
using ChargeKind = VaoSan.API.Services.ReceptionChargesService.ChargeKind;

namespace VaoSan.API.Controllers;

[ApiController]
[Route("api/reception")]
[Authorize(Policy = "LE_TAN")]
[ResponseCache(NoStore = true, Location = ResponseCacheLocation.None)]
public sealed class ReceptionController(
    ReceptionService reception, ReceptionLookupService lookup, ReceptionHoldService counter,
    ReceptionUsageService usage, ReceptionChargesService charges) : ControllerBase
{
    [HttpGet("dashboard")]
    public async Task<ApiResponse<ReceptionDashboard>> Dashboard(CancellationToken ct) =>
        ApiResponse<ReceptionDashboard>.Ok("Tổng quan sân.", await reception.Dashboard(ct));

    [HttpGet("active-bookings")]
    public async Task<ApiResponse<ReceptionList<ReceptionBooking>>> ActiveBookings(CancellationToken ct) =>
        ApiResponse<ReceptionList<ReceptionBooking>>.Ok("Các lượt đang sử dụng.", await reception.ActiveBookings(ct));

    [HttpGet("upcoming-bookings")]
    public async Task<ApiResponse<ReceptionList<ReceptionBooking>>> UpcomingBookings(CancellationToken ct) =>
        ApiResponse<ReceptionList<ReceptionBooking>>.Ok("Các lượt sắp hoặc đã đến giờ nhận.",
            await reception.UpcomingBookings(ct));

    [HttpGet("booking-schedule")]
    public async Task<ApiResponse<ReceptionSchedule>> BookingSchedule(
        [FromQuery] DateOnly? ngay, [FromQuery] string? maMon, [FromQuery] string? trangThai, CancellationToken ct) =>
        ApiResponse<ReceptionSchedule>.Ok("Lịch đặt sân.", await reception.Schedule(ngay, maMon, trangThai, ct));

    [HttpGet("court-status")]
    public async Task<ApiResponse<ReceptionList<ReceptionCourt>>> CourtStatus(CancellationToken ct) =>
        ApiResponse<ReceptionList<ReceptionCourt>>.Ok("Tình trạng sân.", await reception.CourtStatus(ct));

    [HttpGet("bookings")]
    public async Task<ApiResponse<ReceptionPage<ReceptionBookingMatch>>> Bookings(
        CancellationToken ct, [FromQuery] string? q, [FromQuery] DateOnly? ngay, [FromQuery] string? trangThai,
        [FromQuery] string? maKH, [FromQuery] int page = 1, [FromQuery] int pageSize = 20) =>
        ApiResponse<ReceptionPage<ReceptionBookingMatch>>.Ok("Kết quả tra cứu phiếu.",
            await lookup.Bookings(q, ngay, trangThai, maKH, page, pageSize, ct));

    [HttpGet("bookings/{id}")]
    public async Task<ApiResponse<ReceptionBookingDetail>> Booking(string id, CancellationToken ct) =>
        ApiResponse<ReceptionBookingDetail>.Ok("Chi tiết phiếu đặt sân.", await lookup.Booking(id, ct));

    [HttpGet("customers")]
    public async Task<ApiResponse<ReceptionPage<ReceptionCustomer>>> Customers(
        CancellationToken ct, [FromQuery] string? q, [FromQuery] int page = 1, [FromQuery] int pageSize = 20) =>
        ApiResponse<ReceptionPage<ReceptionCustomer>>.Ok("Kết quả tra cứu khách hàng.",
            await lookup.Customers(q, page, pageSize, ct));

    [HttpGet("customers/{id}")]
    public async Task<ApiResponse<ReceptionCustomer>> Customer(string id, CancellationToken ct) =>
        ApiResponse<ReceptionCustomer>.Ok("Thông tin khách hàng.", await lookup.Customer(id, ct));

    [HttpGet("bookings/{id}/payments")]
    public async Task<ApiResponse<ReceptionPage<ReceptionPayment>>> Payments(
        string id, CancellationToken ct, [FromQuery] int page = 1, [FromQuery] int pageSize = 20) =>
        ApiResponse<ReceptionPage<ReceptionPayment>>.Ok("Giao dịch của phiếu.",
            await lookup.Payments(id, page, pageSize, ct));

    [HttpGet("bookings/{id}/invoice")]
    public async Task<ApiResponse<ReceptionInvoice>> Invoice(string id, CancellationToken ct) =>
        ApiResponse<ReceptionInvoice>.Ok("Hóa đơn của phiếu.", await lookup.Invoice(id, ct));

    [HttpPost("bookings/quote")]
    public async Task<ApiResponse<ReceptionHoldQuote>> Quote(ReceptionQuoteRequest request, CancellationToken ct) =>
        ApiResponse<ReceptionHoldQuote>.Ok("Báo giá giữ sân.", await counter.Quote(AccountId, request, ct));

    [HttpPost("bookings/hold")]
    public async Task<ActionResult<ApiResponse<ReceptionHoldStatus>>> Hold(ReceptionHoldRequest request, CancellationToken ct)
    {
        var result = await counter.Hold(AccountId, request, ct);
        return CreatedAtAction(nameof(Booking), new { id = result.MaDatSan },
            ApiResponse<ReceptionHoldStatus>.Ok("Đã giữ sân. Phiếu đang chờ cọc.", result));
    }

    [HttpPost("bookings/{id}/deposit")]
    public async Task<ApiResponse<ReceptionHoldStatus>> Deposit(
        string id, ReceptionDepositRequest request, CancellationToken ct) =>
        ApiResponse<ReceptionHoldStatus>.Ok("Đã đối chiếu biên nhận tiền cọc.",
            await counter.Deposit(AccountId, id, request, ct));

    [HttpPost("bookings/{id}/cancel")]
    public async Task<ApiResponse<ReceptionHoldStatus>> Cancel(
        string id, ReceptionCancelRequest request, CancellationToken ct) =>
        ApiResponse<ReceptionHoldStatus>.Ok("Đã hủy phiếu.", await counter.Cancel(AccountId, id, request, ct));

    [HttpGet("bookings/{id}/payment-status")]
    public async Task<ApiResponse<ReceptionHoldStatus>> PaymentStatus(string id, CancellationToken ct) =>
        ApiResponse<ReceptionHoldStatus>.Ok("Trạng thái giữ sân và tiền cọc.", await counter.Status(id, ct));

    [HttpPost("bookings/{id}/check-in")]
    public async Task<ApiResponse<ReceptionBookingDetail>> CheckIn(string id, CancellationToken ct) =>
        ApiResponse<ReceptionBookingDetail>.Ok("Đã ghi nhận nhận sân.", await usage.CheckIn(AccountId, id, ct));

    [HttpGet("bookings/{id}/extension-options")]
    public async Task<ApiResponse<ReceptionExtensionOptions>> ExtensionOptions(string id, CancellationToken ct) =>
        ApiResponse<ReceptionExtensionOptions>.Ok("Các giờ có thể gia hạn.", await usage.Options(AccountId, id, ct));

    [HttpPost("bookings/{id}/extension-preview")]
    public async Task<ApiResponse<ReceptionExtensionPreview>> ExtensionPreview(
        string id, ReceptionExtensionPreviewRequest request, CancellationToken ct) =>
        ApiResponse<ReceptionExtensionPreview>.Ok("Báo giá gia hạn.", await usage.Preview(AccountId, id, request, ct));

    [HttpPost("bookings/{id}/extend")]
    public async Task<ApiResponse<ReceptionBookingDetail>> Extend(
        string id, ReceptionExtendRequest request, CancellationToken ct) =>
        ApiResponse<ReceptionBookingDetail>.Ok("Đã gia hạn sân.", await usage.Extend(AccountId, id, request, ct));

    [HttpPost("bookings/{id}/check-out")]
    public async Task<ApiResponse<ReceptionBookingDetail>> CheckOut(string id, CancellationToken ct) =>
        ApiResponse<ReceptionBookingDetail>.Ok("Đã trả sân. Phiếu đang chờ tất toán.",
            await usage.CheckOut(AccountId, id, ct));

    [HttpGet("services")]
    public async Task<ApiResponse<ReceptionPage<ReceptionServiceItem>>> Services(
        CancellationToken ct, [FromQuery] string? q, [FromQuery] int page = 1, [FromQuery] int pageSize = 20) =>
        ApiResponse<ReceptionPage<ReceptionServiceItem>>.Ok("Danh mục dịch vụ.",
            await charges.Services(AccountId, q, page, pageSize, ct));

    [HttpGet("products")]
    public async Task<ApiResponse<ReceptionProductCatalog>> Products(
        CancellationToken ct, [FromQuery] string? q, [FromQuery] string? maDV,
        [FromQuery] int page = 1, [FromQuery] int pageSize = 20) =>
        ApiResponse<ReceptionProductCatalog>.Ok("Danh mục sản phẩm.",
            await charges.Products(AccountId, q, maDV, page, pageSize, ct));

    [HttpGet("bookings/{id}/charges")]
    public async Task<ApiResponse<ReceptionCharges>> Charges(string id, CancellationToken ct) =>
        ApiResponse<ReceptionCharges>.Ok("Chi phí của phiếu.", await charges.Charges(AccountId, id, ct));

    [HttpPost("bookings/{id}/services")]
    public async Task<ApiResponse<ReceptionCharges>> AddService(
        string id, ReceptionAddServiceRequest request, CancellationToken ct) =>
        ApiResponse<ReceptionCharges>.Ok("Đã ghi dịch vụ.", await charges.Change(AccountId, id, request.MaDV,
            ChargeKind.Service, ChargeChange.Add, request.SoLuong, request.SoLuongHienTai, ct));

    [HttpPut("bookings/{id}/services/{serviceId}")]
    public async Task<ApiResponse<ReceptionCharges>> SetService(
        string id, string serviceId, ReceptionChargeQuantityRequest request, CancellationToken ct) =>
        ApiResponse<ReceptionCharges>.Ok("Đã cập nhật số lượng dịch vụ.", await charges.Change(AccountId, id, serviceId,
            ChargeKind.Service, ChargeChange.Set, request.SoLuong, request.SoLuongHienTai, ct));

    [HttpDelete("bookings/{id}/services/{serviceId}")]
    public async Task<ApiResponse<ReceptionCharges>> RemoveService(
        string id, string serviceId, [FromQuery] int? soLuongHienTai, CancellationToken ct) =>
        ApiResponse<ReceptionCharges>.Ok("Đã xóa dòng dịch vụ.", await charges.Change(AccountId, id, serviceId,
            ChargeKind.Service, ChargeChange.Remove, 0, soLuongHienTai, ct));

    [HttpPost("bookings/{id}/products")]
    public async Task<ApiResponse<ReceptionCharges>> AddProduct(
        string id, ReceptionAddProductRequest request, CancellationToken ct) =>
        ApiResponse<ReceptionCharges>.Ok("Đã ghi sản phẩm.", await charges.Change(AccountId, id, request.MaSP,
            ChargeKind.Product, ChargeChange.Add, request.SoLuong, request.SoLuongHienTai, ct));

    [HttpPut("bookings/{id}/products/{productId}")]
    public async Task<ApiResponse<ReceptionCharges>> SetProduct(
        string id, string productId, ReceptionChargeQuantityRequest request, CancellationToken ct) =>
        ApiResponse<ReceptionCharges>.Ok("Đã cập nhật số lượng sản phẩm.", await charges.Change(AccountId, id, productId,
            ChargeKind.Product, ChargeChange.Set, request.SoLuong, request.SoLuongHienTai, ct));

    [HttpDelete("bookings/{id}/products/{productId}")]
    public async Task<ApiResponse<ReceptionCharges>> RemoveProduct(
        string id, string productId, [FromQuery] int? soLuongHienTai, CancellationToken ct) =>
        ApiResponse<ReceptionCharges>.Ok("Đã xóa dòng sản phẩm.", await charges.Change(AccountId, id, productId,
            ChargeKind.Product, ChargeChange.Remove, 0, soLuongHienTai, ct));

    private string AccountId => ((UserResponse)HttpContext.Items[typeof(UserResponse)]!).MaTaiKhoan;
}
