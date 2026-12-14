:ON ERROR EXIT
-- AD04. Bảo vệ sức chứa khi phân loại sân hoặc gửi đề xuất cáp kèo đồng thời.
USE LTTD_Nhom10_VaoSan;
GO
SET XACT_ABORT ON;
BEGIN TRANSACTION;
GO

CREATE OR ALTER TRIGGER dbo.trigger_LoaiSan_BaoVeSucChua ON dbo.LOAI_SAN
AFTER UPDATE AS
BEGIN
    SET NOCOUNT ON;
    IF NOT UPDATE(SoNguoi) RETURN;
    IF NOT EXISTS (SELECT 1 FROM inserted i JOIN deleted d ON d.MaLoaiSan = i.MaLoaiSan
        WHERE i.SoNguoi < d.SoNguoi) RETURN;
    DECLARE @Now datetime2(7) = SYSDATETIME();

    IF EXISTS (
        SELECT 1 FROM inserted i
        JOIN deleted d ON d.MaLoaiSan = i.MaLoaiSan
        JOIN dbo.SAN s WITH (HOLDLOCK) ON s.MaLoaiSan = i.MaLoaiSan
        JOIN dbo.PHIEU_DAT_SAN p WITH (HOLDLOCK) ON p.MaSan = s.MaSan
        WHERE i.SoNguoi < d.SoNguoi AND p.TrangThai = 'DANG_SU_DUNG'
    )
        THROW 51554, N'Có sân thuộc loại này đang phục vụ khách. Hãy đợi khách trả sân trước khi giảm sức chứa.', 1;

    IF EXISTS (
        SELECT 1 FROM inserted i
        JOIN deleted d ON d.MaLoaiSan = i.MaLoaiSan
        JOIN dbo.SAN s WITH (HOLDLOCK) ON s.MaLoaiSan = i.MaLoaiSan
        JOIN dbo.DE_XUAT_CAP_KEO k WITH (HOLDLOCK) ON k.MaSan = s.MaSan
        JOIN dbo.YEU_CAU_CAP_KEO a WITH (HOLDLOCK) ON a.MaYeuCau = k.MaYeuCauA
        JOIN dbo.YEU_CAU_CAP_KEO b WITH (HOLDLOCK) ON b.MaYeuCau = k.MaYeuCauB
        LEFT JOIN dbo.PHIEU_DAT_SAN p WITH (HOLDLOCK) ON p.MaDatSan = k.MaDatSan
        WHERE i.SoNguoi < d.SoNguoi
          AND CONVERT(int, a.SoNguoi) + CONVERT(int, b.SoNguoi) > 2 * CONVERT(int, i.SoNguoi)
          AND ((k.TrangThai = 'CHO_PHAN_HOI' AND k.BatDau > @Now)
            OR (k.TrangThai = 'DA_CHOT' AND p.KetThucDat > @Now AND
                (p.TrangThai = 'DA_XAC_NHAN' OR (p.TrangThai = 'CHO_COC' AND p.HanGiuCho > @Now))))
    )
        THROW 51555, N'Sức chứa mới không đủ cho một đề xuất cáp kèo còn hiệu lực của loại sân này.', 1;
END;
GO

CREATE OR ALTER TRIGGER dbo.trigger_DeXuatCapKeo_SucChua ON dbo.DE_XUAT_CAP_KEO
AFTER INSERT AS
BEGIN
    SET NOCOUNT ON;
    -- Giữ khóa đọc loại sân đến khi ghi đề xuất xong, kể cả khi gọi thủ tục trực tiếp.
    IF EXISTS (
        SELECT 1 FROM inserted i
        JOIN dbo.SAN s WITH (HOLDLOCK) ON s.MaSan = i.MaSan
        JOIN dbo.LOAI_SAN l WITH (HOLDLOCK) ON l.MaLoaiSan = s.MaLoaiSan
        JOIN dbo.YEU_CAU_CAP_KEO a ON a.MaYeuCau = i.MaYeuCauA
        JOIN dbo.YEU_CAU_CAP_KEO b ON b.MaYeuCau = i.MaYeuCauB
        WHERE i.TrangThai = 'CHO_PHAN_HOI'
          AND CONVERT(int, a.SoNguoi) + CONVERT(int, b.SoNguoi) > 2 * CONVERT(int, l.SoNguoi)
    )
        THROW 51509, N'Hai nhóm vượt sức chứa sân hiện tại. Hãy chọn lại sân.', 1;
END;
GO
COMMIT;
GO
