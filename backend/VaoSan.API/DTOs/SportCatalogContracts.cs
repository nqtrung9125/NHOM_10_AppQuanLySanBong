using System.Text.Json.Serialization;

namespace VaoSan.API.DTOs;

public sealed record AdminSport(string MaMon, string TenMon, int SoLoaiSan, int SoSan);

[JsonUnmappedMemberHandling(JsonUnmappedMemberHandling.Disallow)]
public sealed record CreateSportRequest(string MaMon, string TenMon);

[JsonUnmappedMemberHandling(JsonUnmappedMemberHandling.Disallow)]
public sealed record RenameSportRequest(string TenMon);
