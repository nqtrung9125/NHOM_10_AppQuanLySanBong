:ON ERROR EXIT
-- LT10. Áp dụng sau schema BC4 và 02-reception-shift-swap.sql qua SQLCMD.
USE LTTD_Nhom10_VaoSan;
GO
IF COL_LENGTH(N'dbo.YEU_CAU_DOI_CA', N'MaNVGui') IS NULL
   OR COL_LENGTH(N'dbo.YEU_CAU_DOI_CA', N'MaNVDeXuatLucGui') IS NULL
    THROW 51520, N'Cần áp dụng 02-reception-shift-swap.sql trước.', 1;
GO
SET XACT_ABORT ON;
SET ANSI_NULLS, ANSI_PADDING, ANSI_WARNINGS, ARITHABORT, CONCAT_NULL_YIELDS_NULL, QUOTED_IDENTIFIER ON;
SET NUMERIC_ROUNDABORT OFF;
BEGIN TRANSACTION;

IF COL_LENGTH(N'dbo.THONG_BAO', N'LoaiSuKien') IS NULL
    ALTER TABLE dbo.THONG_BAO ADD LoaiSuKien varchar(24) NULL;
IF COL_LENGTH(N'dbo.THONG_BAO', N'MaDoiTuong') IS NULL
    ALTER TABLE dbo.THONG_BAO ADD MaDoiTuong varchar(20) NULL;
GO
IF NOT EXISTS (SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID(N'dbo.THONG_BAO') AND name = N'UX_ThongBao_SuKien')
    CREATE UNIQUE INDEX UX_ThongBao_SuKien ON dbo.THONG_BAO(MaTaiKhoanNhan, LoaiSuKien, MaDoiTuong)
        WHERE LoaiSuKien IS NOT NULL AND MaDoiTuong IS NOT NULL;

IF NOT EXISTS (SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID(N'dbo.THONG_BAO') AND name = N'IX_ThongBao_NguoiNhan')
    CREATE INDEX IX_ThongBao_NguoiNhan ON dbo.THONG_BAO(MaTaiKhoanNhan, ThoiDiemGui DESC, MaThongBao DESC)
        INCLUDE (ThoiDiemDoc);
GO

CREATE OR ALTER TRIGGER dbo.trigger_DoiCa_ThongBao ON dbo.YEU_CAU_DOI_CA
AFTER UPDATE AS
BEGIN
    SET NOCOUNT ON;
    IF NOT UPDATE(TrangThai) RETURN;

    INSERT dbo.THONG_BAO (MaTaiKhoanNhan, NoiDung, LoaiSuKien, MaDoiTuong)
    SELECT t.MaTaiKhoan, notice.NoiDung, notice.LoaiSuKien, i.MaYeuCau
    FROM inserted i
    JOIN deleted old ON old.MaYeuCau = i.MaYeuCau
    CROSS APPLY (VALUES
        (i.MaNVGui, 'DOI_CA_KET_QUA',
            CASE i.TrangThai WHEN 'DA_DUYET' THEN CONCAT(N'Đã duyệt đề nghị đổi ca ', i.MaYeuCau, N'.')
                ELSE CONCAT(N'Đã từ chối đề nghị đổi ca ', i.MaYeuCau, N'.') END),
        (CASE WHEN i.TrangThai = 'DA_DUYET' THEN i.MaNVDeXuatLucGui END, 'LICH_DOI_CA',
            CONCAT(N'Lịch làm việc của bạn đã đổi theo yêu cầu ', i.MaYeuCau, N'.'))
    ) notice(MaNV, LoaiSuKien, NoiDung)
    JOIN dbo.NHAN_VIEN n ON n.MaNV = notice.MaNV
    JOIN dbo.TAI_KHOAN t ON t.MaTaiKhoan = n.MaTaiKhoan
    WHERE old.TrangThai = 'CHO_DUYET' AND i.TrangThai IN ('DA_DUYET','TU_CHOI')
        AND n.TrangThaiLamViec = 'DANG_LAM' AND t.TrangThai = 'HOAT_DONG' AND t.VaiTro = 'LE_TAN'
        AND NOT EXISTS (SELECT 1 FROM dbo.THONG_BAO tb WITH (UPDLOCK,HOLDLOCK)
            WHERE tb.MaTaiKhoanNhan = t.MaTaiKhoan AND tb.LoaiSuKien = notice.LoaiSuKien AND tb.MaDoiTuong = i.MaYeuCau);
END;
GO

CREATE OR ALTER TRIGGER dbo.trigger_CapKeo_ThongBao ON dbo.DE_XUAT_CAP_KEO
AFTER UPDATE AS
BEGIN
    SET NOCOUNT ON;
    IF NOT UPDATE(TrangThai) RETURN;

    INSERT dbo.THONG_BAO (MaTaiKhoanNhan, NoiDung, LoaiSuKien, MaDoiTuong)
    SELECT t.MaTaiKhoan,
        CASE i.TrangThai WHEN 'DA_CHOT'
            THEN CONCAT(N'Hai khách đã đồng ý đề xuất ', i.MaDeXuat, N'. Phiếu giữ sân ', i.MaDatSan, N'.')
            ELSE CONCAT(N'Có khách từ chối đề xuất cáp kèo ', i.MaDeXuat, N'.') END,
        notice.LoaiSuKien, i.MaDeXuat
    FROM inserted i
    JOIN deleted old ON old.MaDeXuat = i.MaDeXuat
    JOIN dbo.NHAN_VIEN n ON n.MaNV = i.MaNV
    JOIN dbo.TAI_KHOAN t ON t.MaTaiKhoan = n.MaTaiKhoan
    CROSS APPLY (VALUES (CASE i.TrangThai WHEN 'DA_CHOT' THEN 'CAP_KEO_CHOT' ELSE 'CAP_KEO_TU_CHOI' END))
        notice(LoaiSuKien)
    WHERE old.TrangThai = 'CHO_PHAN_HOI' AND i.TrangThai IN ('DA_CHOT','TU_CHOI')
        AND n.TrangThaiLamViec = 'DANG_LAM' AND t.TrangThai = 'HOAT_DONG' AND t.VaiTro = 'LE_TAN'
        AND NOT EXISTS (SELECT 1 FROM dbo.THONG_BAO tb WITH (UPDLOCK,HOLDLOCK)
            WHERE tb.MaTaiKhoanNhan = t.MaTaiKhoan AND tb.LoaiSuKien = notice.LoaiSuKien AND tb.MaDoiTuong = i.MaDeXuat);
END;
GO

CREATE OR ALTER PROCEDURE dbo.proc_ThongBaoCapKeoHetGio
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    DECLARE @Luc datetime2(7) = SYSDATETIME();

    INSERT dbo.THONG_BAO (MaTaiKhoanNhan, NoiDung, LoaiSuKien, MaDoiTuong)
    SELECT TOP (100) t.MaTaiKhoan, CONCAT(N'Đề xuất cáp kèo ', d.MaDeXuat, N' đã qua giờ bắt đầu.'),
        'CAP_KEO_HET_GIO', d.MaDeXuat
    FROM dbo.DE_XUAT_CAP_KEO d WITH (UPDLOCK)
    JOIN dbo.NHAN_VIEN n ON n.MaNV = d.MaNV
    JOIN dbo.TAI_KHOAN t ON t.MaTaiKhoan = n.MaTaiKhoan
    WHERE d.TrangThai = 'CHO_PHAN_HOI' AND d.BatDau <= @Luc AND d.MaDatSan IS NULL
        AND n.TrangThaiLamViec = 'DANG_LAM' AND t.TrangThai = 'HOAT_DONG' AND t.VaiTro = 'LE_TAN'
        AND NOT EXISTS (SELECT 1 FROM dbo.THONG_BAO tb WITH (UPDLOCK,HOLDLOCK)
            WHERE tb.MaTaiKhoanNhan = t.MaTaiKhoan AND tb.LoaiSuKien = 'CAP_KEO_HET_GIO' AND tb.MaDoiTuong = d.MaDeXuat)
    ORDER BY d.BatDau, d.MaDeXuat;
END;
GO
COMMIT;
GO
