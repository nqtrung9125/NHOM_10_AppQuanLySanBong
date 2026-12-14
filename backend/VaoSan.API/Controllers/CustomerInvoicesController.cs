using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using VaoSan.API.DTOs;
using VaoSan.API.Services;

namespace VaoSan.API.Controllers;

[ApiController]
[Route("api/customer/invoices")]
[Authorize(Policy = "KHACH")]
[ResponseCache(NoStore = true, Location = ResponseCacheLocation.None)]
public sealed class CustomerInvoicesController(InvoiceReadService invoices) : ControllerBase
{
    [HttpGet]
    public async Task<ApiResponse<ReceptionPage<IssuedInvoiceSummary>>> List(
        CancellationToken ct, [FromQuery] string? q, [FromQuery] int page = 1, [FromQuery] int pageSize = 20) =>
        ApiResponse<ReceptionPage<IssuedInvoiceSummary>>.Ok("Hóa đơn của bạn.",
            await invoices.List(AccountId, q, page, pageSize, ct));

    [HttpGet("{id}")]
    public async Task<ApiResponse<IssuedInvoiceDetail>> Detail(string id, CancellationToken ct) =>
        ApiResponse<IssuedInvoiceDetail>.Ok("Chi tiết hóa đơn.", await invoices.Detail(id, AccountId, ct));

    private string AccountId => ((UserResponse)HttpContext.Items[typeof(UserResponse)]!).MaTaiKhoan;
}
