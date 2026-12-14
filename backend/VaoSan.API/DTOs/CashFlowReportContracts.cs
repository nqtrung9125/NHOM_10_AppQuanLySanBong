namespace VaoSan.API.DTOs;

public sealed class CashFlowReportQuery
{
    public string? Period { get; set; }
    public DateOnly? FromDate { get; set; }
    public DateOnly? ToDate { get; set; }
    public string? SportId { get; set; }
    public string? CourtId { get; set; }
    public string? GroupBy { get; set; }
}

public sealed record CashFlowPeriod(DateOnly FromDate, DateOnly ToDate, string GroupBy);
public sealed record CashFlowSummary(CashFlowPeriod Ky, bool CoGiaoDich, ManagementCashFlow ThuChi);
public sealed record CashFlowPoint(DateOnly FromDate, DateOnly ToDate, ManagementCashFlow ThuChi);
public sealed record CashFlowGroup(string Ma, string Ten, ManagementCashFlow ThuChi);
public sealed record CashFlowReport(CashFlowSummary TongHop, IReadOnlyList<CashFlowPoint> TheoThoiGian,
    IReadOnlyList<CashFlowGroup> TheoMon, IReadOnlyList<CashFlowGroup> TheoSan);
