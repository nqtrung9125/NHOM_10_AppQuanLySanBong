using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using VaoSan.API.DTOs;
using VaoSan.API.Services;

namespace VaoSan.API.Controllers;

[ApiController]
[Route("api/notifications")]
[Authorize]
[ResponseCache(NoStore = true, Location = ResponseCacheLocation.None)]
public sealed class NotificationsController(NotificationService notifications) : ControllerBase
{
    [HttpGet]
    public async Task<ApiResponse<ReceptionPage<NotificationItem>>> List(CancellationToken ct,
        [FromQuery] bool unread = false, [FromQuery] int page = 1, [FromQuery] int pageSize = 20) =>
        ApiResponse<ReceptionPage<NotificationItem>>.Ok("Thông báo của tài khoản.",
            await notifications.List(Account, unread, page, pageSize, ct));

    [HttpGet("unread-count")]
    public async Task<ApiResponse<int>> UnreadCount(CancellationToken ct) =>
        ApiResponse<int>.Ok("Số thông báo chưa đọc.", await notifications.UnreadCount(Account, ct));

    [HttpPatch("{id}/read")]
    public async Task<ApiResponse<bool>> Read(string id, CancellationToken ct)
    {
        await notifications.Read(Account, id, ct);
        return ApiResponse<bool>.Ok("Đã đánh dấu thông báo là đã đọc.", true);
    }

    [HttpPatch("read-all")]
    public async Task<ApiResponse<bool>> ReadAll(CancellationToken ct)
    {
        await notifications.ReadAll(Account, ct);
        return ApiResponse<bool>.Ok("Đã đánh dấu tất cả thông báo là đã đọc.", true);
    }

    private string Account => ((UserResponse)HttpContext.Items[typeof(UserResponse)]!).MaTaiKhoan;
}
