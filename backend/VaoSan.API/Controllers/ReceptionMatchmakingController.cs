using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using VaoSan.API.DTOs;
using VaoSan.API.Services;

namespace VaoSan.API.Controllers;

[ApiController]
[Route("api/reception")]
[Authorize(Policy = "LE_TAN")]
[ResponseCache(NoStore = true, Location = ResponseCacheLocation.None)]
public sealed class ReceptionMatchmakingController(MatchmakingService matchmaking) : ControllerBase
{
    [HttpGet("match-requests")]
    public async Task<ApiResponse<ReceptionPage<MatchRequestItem>>> Requests(CancellationToken ct,
        [FromQuery] string? q, [FromQuery] string? maMon, [FromQuery] DateOnly? ngay,
        [FromQuery] int page = 1, [FromQuery] int pageSize = 20) =>
        ApiResponse<ReceptionPage<MatchRequestItem>>.Ok("Yêu cầu đang chờ ghép.",
            await matchmaking.Requests(Account, q, maMon, ngay, page, pageSize, ct));

    [HttpGet("match-requests/{id}")]
    public async Task<ApiResponse<MatchRequestItem>> RequestDetail(string id, CancellationToken ct) =>
        ApiResponse<MatchRequestItem>.Ok("Chi tiết yêu cầu.", await matchmaking.Request(Account, id, ct));

    [HttpGet("match-requests/{id}/compatible")]
    public async Task<ApiResponse<ReceptionPage<MatchRequestItem>>> Compatible(
        string id, CancellationToken ct, [FromQuery] int page = 1, [FromQuery] int pageSize = 20) =>
        ApiResponse<ReceptionPage<MatchRequestItem>>.Ok("Yêu cầu phù hợp.",
            await matchmaking.Compatible(Account, id, page, pageSize, ct));

    [HttpGet("match-requests/{id}/available-courts")]
    public async Task<ApiResponse<List<MatchCourtQuote>>> Available(string id, CancellationToken ct,
        [FromQuery] string partnerId, [FromQuery] DateTime batDau, [FromQuery] DateTime ketThuc) =>
        ApiResponse<List<MatchCourtQuote>>.Ok("Sân và giá dự kiến.",
            await matchmaking.AvailableCourts(Account, id, partnerId, batDau, ketThuc, ct));

    [HttpPost("match-proposals")]
    public async Task<ApiResponse<MatchProposalItem>> Create(CreateMatchProposal request, CancellationToken ct) =>
        ApiResponse<MatchProposalItem>.Ok("Đã gửi đề xuất cho hai bên.", await matchmaking.CreateProposal(Account, request, ct));

    [HttpGet("match-proposals")]
    public async Task<ApiResponse<ReceptionPage<MatchProposalItem>>> Proposals(
        CancellationToken ct, [FromQuery] int page = 1, [FromQuery] int pageSize = 20) =>
        ApiResponse<ReceptionPage<MatchProposalItem>>.Ok("Đề xuất cáp kèo.", await matchmaking.StaffProposals(Account, page, pageSize, ct));

    [HttpGet("match-proposals/{id}")]
    public async Task<ApiResponse<MatchProposalItem>> Proposal(string id, CancellationToken ct) =>
        ApiResponse<MatchProposalItem>.Ok("Chi tiết đề xuất.", await matchmaking.StaffProposal(Account, id, ct));

    [HttpPost("match-proposals/{id}/cancel")]
    public async Task<ApiResponse<MatchProposalItem>> Cancel(string id, CancellationToken ct) =>
        ApiResponse<MatchProposalItem>.Ok("Đã hủy đề xuất.", await matchmaking.Cancel(Account, id, ct));

    private string Account => ((UserResponse)HttpContext.Items[typeof(UserResponse)]!).MaTaiKhoan;
}
