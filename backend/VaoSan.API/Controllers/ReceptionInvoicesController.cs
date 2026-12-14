using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using VaoSan.API.DTOs;
using VaoSan.API.Services;

namespace VaoSan.API.Controllers;

[ApiController]
[Route("api/reception")]
[Authorize(Policy = "LE_TAN")]
[ResponseCache(NoStore = true, Location = ResponseCacheLocation.None)]
public sealed class ReceptionInvoicesController(
    ReceptionSettlementService settlement, InvoiceReadService invoices) : ControllerBase
{
    [HttpGet("bookings/{id}/invoice-draft")]
    public async Task<ApiResponse<ReceptionInvoiceDraft>> Draft(string id, CancellationToken ct) =>
        ApiResponse<ReceptionInvoiceDraft>.Ok("Chi phí hóa đơn nháp.", await settlement.Draft(AccountId, id, ct));

    [HttpPost("bookings/{id}/settle")]
    public async Task<ApiResponse<IssuedInvoiceDetail>> Settle(string id, ReceptionSettleRequest request, CancellationToken ct) =>
        ApiResponse<IssuedInvoiceDetail>.Ok("Hóa đơn đã phát hành.", await settlement.Settle(AccountId, id, request, ct));

    [HttpGet("invoices")]
    public async Task<ApiResponse<ReceptionPage<IssuedInvoiceSummary>>> List(
        CancellationToken ct, [FromQuery] string? q, [FromQuery] int page = 1, [FromQuery] int pageSize = 20) =>
        ApiResponse<ReceptionPage<IssuedInvoiceSummary>>.Ok("Hóa đơn đã phát hành.",
            await invoices.List(null, q, page, pageSize, ct));

    [HttpGet("invoices/{id}")]
    public async Task<ApiResponse<IssuedInvoiceDetail>> Detail(string id, CancellationToken ct) =>
        ApiResponse<IssuedInvoiceDetail>.Ok("Chi tiết hóa đơn.", await invoices.Detail(id, null, ct));

    [HttpGet("invoices/{id}/payments")]
    public async Task<ApiResponse<ReceptionPage<ReceptionPayment>>> Payments(
        string id, CancellationToken ct, [FromQuery] int page = 1, [FromQuery] int pageSize = 20) =>
        ApiResponse<ReceptionPage<ReceptionPayment>>.Ok("Giao dịch của hóa đơn.",
            await invoices.Payments(id, page, pageSize, ct));

    private string AccountId => ((UserResponse)HttpContext.Items[typeof(UserResponse)]!).MaTaiKhoan;
}
