:ON ERROR EXIT
-- LT06. Áp dụng sau schema BC4. Giữ lịch sử quyền sở hữu độc lập với hai phân ca có thể đổi người.
USE LTTD_Nhom10_VaoSan;
GO
SET XACT_ABORT ON;
SET ANSI_NULLS, ANSI_PADDING, ANSI_WARNINGS, ARITHABORT, CONCAT_NULL_YIELDS_NULL, QUOTED_IDENTIFIER ON;
SET NUMERIC_ROUNDABORT OFF;
BEGIN TRANSACTION;

IF COL_LENGTH(N'dbo.YEU_CAU_DOI_CA', N'MaNVGui') IS NULL
    ALTER TABLE dbo.YEU_CAU_DOI_CA ADD MaNVGui varchar(20) NULL;
IF COL_LENGTH(N'dbo.YEU_CAU_DOI_CA', N'MaNVDeXuatLucGui') IS NULL
    ALTER TABLE dbo.YEU_CAU_DOI_CA ADD MaNVDeXuatLucGui varchar(20) NULL;
GO

IF OBJECT_ID(N'dbo.FK_DoiCa_NguoiGui', N'F') IS NULL
    ALTER TABLE dbo.YEU_CAU_DOI_CA WITH CHECK ADD CONSTRAINT FK_DoiCa_NguoiGui
        FOREIGN KEY (MaNVGui) REFERENCES dbo.NHAN_VIEN(MaNV);

IF OBJECT_ID(N'dbo.FK_DoiCa_NguoiDeXuatLucGui', N'F') IS NULL
    ALTER TABLE dbo.YEU_CAU_DOI_CA WITH CHECK ADD CONSTRAINT FK_DoiCa_NguoiDeXuatLucGui
        FOREIGN KEY (MaNVDeXuatLucGui) REFERENCES dbo.NHAN_VIEN(MaNV);

IF OBJECT_ID(N'dbo.CK_DoiCa_DanhTinhLucGui', N'C') IS NULL
    ALTER TABLE dbo.YEU_CAU_DOI_CA WITH CHECK ADD CONSTRAINT CK_DoiCa_DanhTinhLucGui CHECK (
        (MaNVGui IS NULL AND MaNVDeXuatLucGui IS NULL) OR
        (MaNVGui IS NOT NULL AND MaNVDeXuatLucGui IS NOT NULL AND
            MaPhanCaDeXuat IS NOT NULL AND MaNVGui <> MaNVDeXuatLucGui)
    );

IF NOT EXISTS (SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID(N'dbo.YEU_CAU_DOI_CA') AND name = N'IX_DoiCa_NguoiGui')
    CREATE INDEX IX_DoiCa_NguoiGui ON dbo.YEU_CAU_DOI_CA(MaNVGui, ThoiDiemGui DESC, MaYeuCau)
        WHERE MaNVGui IS NOT NULL;
GO

CREATE OR ALTER PROCEDURE dbo.proc_DuyetDoiCa
    @MaYeuCau varchar(20), @MaNVDuyet varchar(20), @DongY bit
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;

    BEGIN TRY
        BEGIN TRANSACTION;
        IF NOT EXISTS (
            SELECT 1 FROM dbo.NHAN_VIEN n JOIN dbo.TAI_KHOAN t ON t.MaTaiKhoan = n.MaTaiKhoan
            WHERE n.MaNV = @MaNVDuyet AND n.TrangThaiLamViec = 'DANG_LAM'
                AND t.VaiTro IN ('QUAN_LY','QUAN_TRI') AND t.TrangThai = 'HOAT_DONG'
        )
            THROW 51213, N'Không có quyền duyệt đổi ca.', 1;

        DECLARE @A varchar(20), @B varchar(20), @NVA varchar(20), @NVB varchar(20),
                @NguoiGui varchar(20), @NguoiDeXuat varchar(20);
        SELECT @A = MaPhanCaHienTai, @B = MaPhanCaDeXuat, @NguoiGui = MaNVGui, @NguoiDeXuat = MaNVDeXuatLucGui
        FROM dbo.YEU_CAU_DOI_CA WITH (UPDLOCK,HOLDLOCK)
        WHERE MaYeuCau = @MaYeuCau AND TrangThai = 'CHO_DUYET';
        IF @A IS NULL OR @DongY IS NULL THROW 51214, N'Yêu cầu không còn chờ duyệt.', 1;

        IF @DongY = 1
        BEGIN
            IF @B IS NULL THROW 51215, N'Cần chọn phân ca để đổi.', 1;
            SELECT @NVA = MaNV FROM dbo.PHAN_CA WITH (UPDLOCK,HOLDLOCK) WHERE MaPhanCa = @A;
            SELECT @NVB = MaNV FROM dbo.PHAN_CA WITH (UPDLOCK,HOLDLOCK) WHERE MaPhanCa = @B;
            IF @NguoiGui IS NOT NULL
            BEGIN
                DECLARE @Luc datetime2(7) = SYSDATETIME();
                IF @NVA IS NULL OR @NVB IS NULL OR @NVA <> @NguoiGui OR @NVB <> @NguoiDeXuat OR (
                    SELECT COUNT(*) FROM dbo.PHAN_CA p
                    JOIN dbo.CA_LAM_VIEC c WITH (HOLDLOCK) ON c.MaCa = p.MaCa
                    JOIN dbo.NHAN_VIEN n WITH (HOLDLOCK) ON n.MaNV = p.MaNV
                    JOIN dbo.TAI_KHOAN t WITH (HOLDLOCK) ON t.MaTaiKhoan = n.MaTaiKhoan
                    WHERE p.MaPhanCa IN (@A, @B) AND p.ThoiDiemCongBo <= @Luc
                        AND n.TrangThaiLamViec = 'DANG_LAM' AND t.TrangThai = 'HOAT_DONG' AND t.VaiTro = 'LE_TAN'
                        AND (p.NgayLamViec > CONVERT(date, @Luc) OR
                            (p.NgayLamViec = CONVERT(date, @Luc) AND c.GioBatDau > CONVERT(time(7), @Luc)))
                ) <> 2
                    THROW 51217, N'Phân ca đã đổi người, chưa công bố hoặc không còn đủ điều kiện để đổi.', 1;
            END;

            -- Giữ nguyên hai khung ca. Trigger BC4 kiểm tra chồng giờ trên cả hai nhân viên.
            UPDATE dbo.PHAN_CA SET MaNV = CASE WHEN MaPhanCa = @A THEN @NVB ELSE @NVA END
            WHERE MaPhanCa IN (@A, @B);
        END;

        UPDATE dbo.YEU_CAU_DOI_CA SET MaNVDuyet = @MaNVDuyet,
            TrangThai = CASE WHEN @DongY = 1 THEN 'DA_DUYET' ELSE 'TU_CHOI' END
        WHERE MaYeuCau = @MaYeuCau;
        COMMIT;
    END TRY
    BEGIN CATCH
        IF @@TRANCOUNT > 0 ROLLBACK;
        THROW;
    END CATCH;
END;
GO
COMMIT;
GO
