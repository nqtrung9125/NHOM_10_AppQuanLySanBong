using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using VaoSan.API.DTOs;
using VaoSan.API.Services;

namespace VaoSan.API.Controllers;

[ApiController]
[Route("api/customer")]
[ResponseCache(NoStore = true, Location = ResponseCacheLocation.None)]
public sealed class CustomerMatchmakingController(MatchmakingService matchmaking, SportCatalogService catalog) : ControllerBase
{
    [HttpGet("/api/matchmaking/sports")]
    [Authorize(Roles = "KHACH,LE_TAN")]
    public async Task<ApiResponse<List<ReceptionSport>>> Sports(CancellationToken ct) =>
        ApiResponse<List<ReceptionSport>>.Ok("Danh mục môn thể thao.", await catalog.List(ct));

    [HttpGet("match-requests")]
    [Authorize(Policy = "KHACH")]
    public async Task<ApiResponse<ReceptionPage<MatchRequestItem>>> Requests(
        CancellationToken ct, [FromQuery] int page = 1, [FromQuery] int pageSize = 20) =>
        ApiResponse<ReceptionPage<MatchRequestItem>>.Ok("Yêu cầu của bạn.", await matchmaking.MyRequests(Account, page, pageSize, ct));

    [HttpPost("match-requests")]
    [Authorize(Policy = "KHACH")]
    public async Task<ApiResponse<MatchRequestItem>> Create(CreateMatchRequest request, CancellationToken ct) =>
        ApiResponse<MatchRequestItem>.Ok("Đã gửi yêu cầu.", await matchmaking.CreateRequest(Account, request, ct));

    [HttpPost("match-requests/{id}/withdraw")]
    [Authorize(Policy = "KHACH")]
    public async Task<ApiResponse<MatchRequestItem>> Withdraw(string id, CancellationToken ct) =>
        ApiResponse<MatchRequestItem>.Ok("Đã rút yêu cầu.", await matchmaking.Withdraw(Account, id, ct));

    [HttpGet("match-proposals")]
    [Authorize(Policy = "KHACH")]
    public async Task<ApiResponse<ReceptionPage<MatchProposalItem>>> Proposals(
        CancellationToken ct, [FromQuery] int page = 1, [FromQuery] int pageSize = 20) =>
        ApiResponse<ReceptionPage<MatchProposalItem>>.Ok("Đề xuất có bạn tham gia.",
            await matchmaking.MyProposals(Account, page, pageSize, ct));

    [HttpGet("match-proposals/count")]
    [Authorize(Policy = "KHACH")]
    public async Task<ApiResponse<int>> ConfirmedCount(CancellationToken ct) =>
        ApiResponse<int>.Ok("Số kèo đã ghép.", await matchmaking.MyConfirmedCount(Account, ct));

    [HttpPost("match-proposals/{id}/respond")]
    [Authorize(Policy = "KHACH")]
    public async Task<ApiResponse<MatchProposalItem>> Respond(string id, MatchResponse response, CancellationToken ct) =>
        ApiResponse<MatchProposalItem>.Ok("Đã ghi nhận phản hồi.", await matchmaking.Respond(Account, id, response, ct));

    private string Account => ((UserResponse)HttpContext.Items[typeof(UserResponse)]!).MaTaiKhoan;
}
