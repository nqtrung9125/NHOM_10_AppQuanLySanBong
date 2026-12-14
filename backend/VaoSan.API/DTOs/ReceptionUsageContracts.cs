namespace VaoSan.API.DTOs;

public sealed record ReceptionExtensionOptions(string MaDatSan, string TenSan, DateTime KetThucCu,
    decimal TienSanHienTai, List<DateTime> GioKetThucGoiY, string? LyDoThieuGoiY = null);
public sealed record ReceptionExtensionPreviewRequest(DateTime? KetThucMoi);
public sealed record ReceptionExtendRequest(DateTime? KetThucCu, DateTime? KetThucMoi,
    decimal? TienSanHienTai, decimal? TienGiaHan);
public sealed record ReceptionExtensionPreview(DateTime KetThucCu, DateTime KetThucMoi,
    decimal TienSanHienTai, decimal TienGiaHan, decimal TienSanSauGiaHan);
