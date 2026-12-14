namespace VaoSan.API.DTOs;

public sealed record ManagementDashboard(DateOnly Ngay, DateOnly NgayHienTai, int LuotDat,
    ManagementCashFlow ThuChi, ManagementLiveTotals? HienTai, ManagementOccupancy LapDay);

public sealed record ManagementCashFlow(decimal ThuCoc, decimal ThuTatToan, decimal ChiHoanCoc,
    decimal ThuRong, decimal TongThu);

public sealed record ManagementLiveTotals(int TongSan, int DangSuDung, int ConTrong, int CoLich,
    int BaoTri, int TamDong, int ChoCoc, int ChoHoanCoc, int TinPassDangMo);

public sealed record ManagementOccupancy(DateOnly Ngay, decimal? TyLe, IReadOnlyList<ManagementCourtOccupancy> San);

public sealed record ManagementCourtOccupancy(string MaSan, string TenSan, long? GiayDaDat,
    long? GiayKhaiThac, decimal? TyLe);
