:ON ERROR EXIT
-- QL10. Áp dụng sau 03-reception-notifications.sql.
USE LTTD_Nhom10_VaoSan;
GO
IF COL_LENGTH(N'dbo.THONG_BAO', N'LoaiSuKien') IS NULL
   OR COL_LENGTH(N'dbo.THONG_BAO', N'MaDoiTuong') IS NULL
   OR NOT EXISTS (SELECT 1 FROM sys.indexes
       WHERE object_id = OBJECT_ID(N'dbo.THONG_BAO') AND name = N'UX_ThongBao_SuKien')
    THROW 51530, N'Cần áp dụng 03-reception-notifications.sql trước.', 1;
GO
SET XACT_ABORT ON;
SET ANSI_NULLS, ANSI_PADDING, ANSI_WARNINGS, ARITHABORT, CONCAT_NULL_YIELDS_NULL, QUOTED_IDENTIFIER ON;
SET NUMERIC_ROUNDABORT OFF;
BEGIN TRANSACTION;
GO

CREATE OR ALTER TRIGGER dbo.trigger_HoanCoc_ThongBaoQuanLy ON dbo.THANH_TOAN
AFTER INSERT AS
BEGIN
    SET NOCOUNT ON;
    IF NOT EXISTS (SELECT 1 FROM inserted WHERE LoaiThanhToan = 'HOAN_COC' AND TrangThai = 'CHO_XU_LY')
        RETURN;

    INSERT dbo.THONG_BAO (MaTaiKhoanNhan, NoiDung, LoaiSuKien, MaDoiTuong)
    SELECT t.MaTaiKhoan, CONCAT(N'Có yêu cầu hoàn cọc mới ', i.MaThanhToan, N'.'),
        'YEU_CAU_HOAN_COC', i.MaThanhToan
    FROM inserted i
    CROSS JOIN dbo.TAI_KHOAN t
    JOIN dbo.NHAN_VIEN n ON n.MaTaiKhoan = t.MaTaiKhoan
    WHERE i.LoaiThanhToan = 'HOAN_COC' AND i.TrangThai = 'CHO_XU_LY'
      AND t.VaiTro = 'QUAN_LY' AND t.TrangThai = 'HOAT_DONG' AND n.TrangThaiLamViec = 'DANG_LAM'
      AND NOT EXISTS (
          SELECT 1 FROM dbo.THONG_BAO b WITH (UPDLOCK, HOLDLOCK)
          WHERE b.MaTaiKhoanNhan = t.MaTaiKhoan AND b.LoaiSuKien = 'YEU_CAU_HOAN_COC'
            AND b.MaDoiTuong = i.MaThanhToan
      );
END;
GO

CREATE OR ALTER TRIGGER dbo.trigger_DoiCa_ThongBaoQuanLy ON dbo.YEU_CAU_DOI_CA
AFTER INSERT AS
BEGIN
    SET NOCOUNT ON;
    INSERT dbo.THONG_BAO (MaTaiKhoanNhan, NoiDung, LoaiSuKien, MaDoiTuong)
    SELECT t.MaTaiKhoan, CONCAT(N'Có yêu cầu đổi ca mới ', i.MaYeuCau, N'.'),
        'YEU_CAU_DOI_CA', i.MaYeuCau
    FROM inserted i
    CROSS JOIN dbo.TAI_KHOAN t
    JOIN dbo.NHAN_VIEN n ON n.MaTaiKhoan = t.MaTaiKhoan
    WHERE i.TrangThai = 'CHO_DUYET' AND i.MaNVGui IS NOT NULL AND i.MaNVDeXuatLucGui IS NOT NULL
      AND t.VaiTro = 'QUAN_LY' AND t.TrangThai = 'HOAT_DONG' AND n.TrangThaiLamViec = 'DANG_LAM'
      AND NOT EXISTS (
          SELECT 1 FROM dbo.THONG_BAO b WITH (UPDLOCK, HOLDLOCK)
          WHERE b.MaTaiKhoanNhan = t.MaTaiKhoan AND b.LoaiSuKien = 'YEU_CAU_DOI_CA'
            AND b.MaDoiTuong = i.MaYeuCau
      );
END;
GO

COMMIT;
GO
