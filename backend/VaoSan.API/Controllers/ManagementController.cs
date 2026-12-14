using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using VaoSan.API.DTOs;
using VaoSan.API.Services;

namespace VaoSan.API.Controllers;

[ApiController]
[Authorize(Policy = "QUAN_LY")]
[Route("api/management")]
[ResponseCache(NoStore = true, Location = ResponseCacheLocation.None)]
public sealed class ManagementController(ManagementDashboardService management, AuthService auth,
    ReceptionLookupService lookup, InvoiceReadService invoices, ManagementRefundService refunds) : ControllerBase
{
    private string Account => ((UserResponse)HttpContext.Items[typeof(UserResponse)]!).MaTaiKhoan;

    [HttpGet("dashboard")]
    public Task<ApiResponse<ManagementDashboard>> Dashboard([FromQuery] DateOnly? date, CancellationToken ct) =>
        Read("Tổng quan quản lý.", () => management.Dashboard(date, ct), ct);

    [HttpGet("court-occupancy")]
    public Task<ApiResponse<ManagementOccupancy>> Occupancy([FromQuery] DateOnly? date, CancellationToken ct) =>
        Read("Tỷ lệ lấp đầy sân.", () => management.Occupancy(date, ct), ct);

    [HttpGet("bookings")]
    public Task<ApiResponse<ManagementBookingList>> Bookings([FromQuery] ManagementBookingQuery query, CancellationToken ct) =>
        Read("Danh sách phiếu đặt sân.", () => lookup.ManagementBookings(query, schedule: false, ct), ct);

    [HttpGet("booking-schedule")]
    public Task<ApiResponse<ManagementBookingList>> Schedule([FromQuery] ManagementBookingQuery query, CancellationToken ct) =>
        Read("Lịch đặt sân.", () => lookup.ManagementBookings(query, schedule: true, ct), ct);

    [HttpGet("bookings/{id}")]
    public Task<ApiResponse<ManagementBookingDetail>> Booking(string id, CancellationToken ct) =>
        Read("Chi tiết phiếu đặt sân.", () => lookup.ManagementBooking(id, ct), ct);

    [HttpGet("bookings/{id}/payments")]
    public Task<ApiResponse<ReceptionPage<ReceptionPayment>>> Payments(string id, CancellationToken ct,
        [FromQuery] int page = 1, [FromQuery] int pageSize = 20) =>
        Read("Giao dịch của phiếu đặt sân.", () => lookup.Payments(id, page, pageSize, ct), ct);

    [HttpGet("bookings/{id}/invoice")]
    public Task<ApiResponse<ManagementBookingInvoice>> Invoice(string id, CancellationToken ct) =>
        Read("Hóa đơn của phiếu đặt sân.", () => invoices.BookingInvoice(id, ct), ct);

    [HttpGet("invoices")]
    public Task<ApiResponse<ReceptionPage<ManagementInvoiceSummary>>> Invoices([FromQuery] ManagementInvoiceQuery query,
        CancellationToken ct) => Read("Danh sách hóa đơn.", () => invoices.ManagementList(query, ct), ct);

    [HttpGet("invoices/{id}")]
    public Task<ApiResponse<ManagementInvoiceDetail>> InvoiceDetail(string id, CancellationToken ct) =>
        Read("Chi tiết hóa đơn.", () => invoices.ManagementDetail(id, ct), ct);

    [HttpGet("invoices/{id}/payments")]
    public Task<ApiResponse<ReceptionPage<ReceptionPayment>>> InvoicePayments(string id, CancellationToken ct,
        [FromQuery] int page = 1, [FromQuery] int pageSize = 20) =>
        Read("Giao dịch của hóa đơn.", () => invoices.ManagementInvoicePayments(id, page, pageSize, ct), ct);

    [HttpGet("invoices/{id}/charges")]
    public Task<ApiResponse<List<InvoiceLine>>> InvoiceCharges(string id, CancellationToken ct) =>
        Read("Dịch vụ và sản phẩm của hóa đơn.", () => invoices.ManagementCharges(id, ct), ct);

    [HttpGet("payments")]
    public Task<ApiResponse<ReceptionPage<ManagementPayment>>> PaymentList([FromQuery] ManagementPaymentQuery query,
        CancellationToken ct) => Read("Danh sách giao dịch.", () => invoices.ManagementPayments(query, ct), ct);

    [HttpGet("refunds")]
    public Task<ApiResponse<ReceptionPage<ManagementRefundItem>>> Refunds([FromQuery] ManagementRefundQuery query, CancellationToken ct) =>
        Read("Danh sách yêu cầu hoàn cọc.", () => refunds.List(query, ct), ct);

    [HttpGet("refunds/{id}")]
    public Task<ApiResponse<ManagementRefundDetail>> Refund(string id, CancellationToken ct) =>
        Read("Chi tiết yêu cầu hoàn cọc.", () => refunds.Detail(id, ct), ct);

    [HttpPost("refunds/{id}/approve")]
    public async Task<ApiResponse<ManagementRefundDetail>> ApproveRefund(string id, ApproveRefundRequest request, CancellationToken ct) =>
        ApiResponse<ManagementRefundDetail>.Ok("Đã duyệt yêu cầu hoàn cọc.",
            await refunds.Decide(Account, id, true, request.SoTienDuyet, ct));

    [HttpPost("refunds/{id}/reject")]
    public async Task<ApiResponse<ManagementRefundDetail>> RejectRefund(string id, CancellationToken ct) =>
        ApiResponse<ManagementRefundDetail>.Ok("Đã từ chối yêu cầu hoàn cọc.",
            await refunds.Decide(Account, id, false, null, ct));

    [HttpPost("refunds/{id}/confirm-payment")]
    public async Task<ApiResponse<ManagementRefundDetail>> ConfirmRefund(string id, ConfirmRefundRequest request, CancellationToken ct) =>
        ApiResponse<ManagementRefundDetail>.Ok("Đã xác nhận hoàn tiền.", await refunds.Confirm(Account, id, request, ct));

    private async Task<ApiResponse<T>> Read<T>(string message, Func<Task<T>> read, CancellationToken ct)
    {
        await auth.RequireActiveManager(Account, ct);
        return ApiResponse<T>.Ok(message, await read());
    }
}
