using System.Text.Json.Serialization;

namespace VaoSan.API.DTOs;

public sealed record ReceptionCourtDetail(ReceptionClock Clock, ReceptionCourt Court, DateOnly Ngay, bool CoTheDong,
    ReceptionPage<ReceptionBooking> PhieuChanDong, List<ReceptionBooking> LichDat);

[JsonUnmappedMemberHandling(JsonUnmappedMemberHandling.Disallow)]
public sealed record ChangeCourtStatusRequest(string? TrangThaiHienTai, string? TrangThaiMoi, string? LyDo);
