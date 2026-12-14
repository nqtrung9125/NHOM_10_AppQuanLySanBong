:ON ERROR EXIT
-- Cập nhật schema cho các tính năng Khách hàng: Trình độ hồ sơ, Tạo/Tìm trận (TRAN_GHEP), Chia tiền nhóm (CHIA_TIEN_NHOM).
USE LTTD_Nhom10_VaoSan;
GO
SET XACT_ABORT ON;
SET ANSI_NULLS, ANSI_PADDING, ANSI_WARNINGS, ARITHABORT, CONCAT_NULL_YIELDS_NULL, QUOTED_IDENTIFIER ON;
SET NUMERIC_ROUNDABORT OFF;
BEGIN TRANSACTION;

-- 1. Bổ sung cột TrinhDo cho KHACH_HANG
IF COL_LENGTH(N'dbo.KHACH_HANG', N'TrinhDo') IS NULL
    ALTER TABLE dbo.KHACH_HANG ADD TrinhDo nvarchar(30) NULL CONSTRAINT DF_KhachHang_TrinhDo DEFAULT N'Trung bình';
GO

UPDATE dbo.KHACH_HANG SET TrinhDo = N'Trung bình' WHERE TrinhDo IS NULL;
GO

IF OBJECT_ID(N'dbo.CK_KhachHang_TrinhDo', N'C') IS NULL
    ALTER TABLE dbo.KHACH_HANG WITH CHECK ADD CONSTRAINT CK_KhachHang_TrinhDo
        CHECK (TrinhDo IS NULL OR TrinhDo IN (N'Vui vẻ', N'Trung bình', N'Khá', N'Mạnh'));
GO

-- 2. Bảng TRAN_GHEP (Tìm trận / Tạo trận công khai)
IF OBJECT_ID(N'dbo.TRAN_GHEP', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.TRAN_GHEP (
        MaTran varchar(20) NOT NULL DEFAULT ('TG_' + RIGHT(REPLACE(CONVERT(varchar(36), NEWID()), '-', ''), 12)) PRIMARY KEY,
        MaDatSan varchar(20) NULL REFERENCES dbo.PHIEU_DAT_SAN(MaDatSan),
        MaKHChuTran varchar(20) NOT NULL REFERENCES dbo.KHACH_HANG(MaKH),
        MaSan varchar(20) NOT NULL REFERENCES dbo.SAN(MaSan),
        LoaiTran varchar(20) NOT NULL CHECK (LoaiTran IN ('BAT_DOI', 'TIM_BAN_CHOI')),
        TrinhDo nvarchar(30) NOT NULL CHECK (TrinhDo IN (N'Vui vẻ', N'Trung bình', N'Khá', N'Mạnh')),
        SoNguoiHienTai int NOT NULL CHECK (SoNguoiHienTai >= 1),
        SoNguoiToiDa int NOT NULL CHECK (SoNguoiToiDa >= 2),
        TienSan decimal(12,0) NOT NULL CHECK (TienSan >= 0),
        HienThiGanDay bit NOT NULL DEFAULT 1,
        KhoangCachKm decimal(4,1) NOT NULL DEFAULT 1.5,
        BatDau datetime2(0) NOT NULL,
        KetThuc datetime2(0) NOT NULL,
        TrangThai varchar(16) NOT NULL DEFAULT 'DANG_MO' CHECK (TrangThai IN ('DANG_MO', 'DA_DU', 'DA_HUY', 'HOAN_THANH')),
        NgayTao datetime2(0) NOT NULL DEFAULT SYSDATETIME(),
        CHECK (SoNguoiHienTai <= SoNguoiToiDa),
        CHECK (KetThuc > BatDau)
    );
END
GO

-- 3. Bảng THANH_VIEN_TRAN
IF OBJECT_ID(N'dbo.THANH_VIEN_TRAN', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.THANH_VIEN_TRAN (
        MaThanhVien varchar(20) NOT NULL DEFAULT ('TV_' + RIGHT(REPLACE(CONVERT(varchar(36), NEWID()), '-', ''), 12)) PRIMARY KEY,
        MaTran varchar(20) NOT NULL REFERENCES dbo.TRAN_GHEP(MaTran),
        MaKH varchar(20) NOT NULL REFERENCES dbo.KHACH_HANG(MaKH),
        VaiTro varchar(16) NOT NULL DEFAULT 'THANH_VIEN' CHECK (VaiTro IN ('CHU_TRAN', 'THANH_VIEN')),
        ThoiDiemThamGia datetime2(0) NOT NULL DEFAULT SYSDATETIME(),
        UNIQUE (MaTran, MaKH)
    );
END
GO

-- 4. Bảng CHIA_TIEN_NHOM & CHIA_TIEN_THANH_VIEN
IF OBJECT_ID(N'dbo.CHIA_TIEN_NHOM', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.CHIA_TIEN_NHOM (
        MaChiaTien varchar(20) NOT NULL DEFAULT ('CT_' + RIGHT(REPLACE(CONVERT(varchar(36), NEWID()), '-', ''), 12)) PRIMARY KEY,
        MaDatSan varchar(20) NULL REFERENCES dbo.PHIEU_DAT_SAN(MaDatSan),
        MaKHChuNhom varchar(20) NOT NULL REFERENCES dbo.KHACH_HANG(MaKH),
        TieuDe nvarchar(120) NOT NULL,
        TongTien decimal(12,0) NOT NULL CHECK (TongTien >= 0),
        TongSoNguoi int NOT NULL CHECK (TongSoNguoi >= 1),
        TienMoiNguoi decimal(12,0) NOT NULL CHECK (TienMoiNguoi >= 0),
        LinkThanhToan nvarchar(250) NULL,
        NgayTao datetime2(0) NOT NULL DEFAULT SYSDATETIME()
    );
END
GO

IF OBJECT_ID(N'dbo.CHIA_TIEN_THANH_VIEN', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.CHIA_TIEN_THANH_VIEN (
        MaChiTiet varchar(20) NOT NULL DEFAULT ('CTM_' + RIGHT(REPLACE(CONVERT(varchar(36), NEWID()), '-', ''), 12)) PRIMARY KEY,
        MaChiaTien varchar(20) NOT NULL REFERENCES dbo.CHIA_TIEN_NHOM(MaChiaTien),
        MaKH varchar(20) NULL REFERENCES dbo.KHACH_HANG(MaKH),
        TenHienThi nvarchar(80) NOT NULL,
        ChuCaiDau nvarchar(4) NOT NULL,
        MauAvatar varchar(16) NOT NULL DEFAULT '#6366F1',
        DaThanhToan bit NOT NULL DEFAULT 0,
        LaBanThan bit NOT NULL DEFAULT 0,
        ThoiDiemThanhToan datetime2(0) NULL,
        LanNhacCuoi datetime2(0) NULL
    );
END
GO

-- 5. Dữ liệu mẫu cho TRAN_GHEP (nếu chưa có)
DECLARE @DefaultKH varchar(20) = (SELECT TOP 1 MaKH FROM dbo.KHACH_HANG ORDER BY MaKH);
DECLARE @SanA1 varchar(20) = (SELECT TOP 1 MaSan FROM dbo.SAN WHERE TenSan LIKE N'%A1%' OR MaSan = 'S_A1' ORDER BY MaSan);
DECLARE @SanA2 varchar(20) = (SELECT TOP 1 MaSan FROM dbo.SAN WHERE TenSan LIKE N'%A2%' OR MaSan = 'S_A2' ORDER BY MaSan);
DECLARE @SanB1 varchar(20) = (SELECT TOP 1 MaSan FROM dbo.SAN WHERE TenSan LIKE N'%B1%' OR MaSan = 'S_B1' ORDER BY MaSan);
IF @SanA1 IS NULL SET @SanA1 = (SELECT TOP 1 MaSan FROM dbo.SAN ORDER BY MaSan);
IF @SanA2 IS NULL SET @SanA2 = @SanA1;
IF @SanB1 IS NULL SET @SanB1 = @SanA1;

IF @DefaultKH IS NOT NULL AND @SanA1 IS NOT NULL AND NOT EXISTS (SELECT 1 FROM dbo.TRAN_GHEP)
BEGIN
    DECLARE @Today date = CAST(SYSDATETIME() AS date);
    INSERT INTO dbo.TRAN_GHEP (MaTran, MaKHChuTran, MaSan, LoaiTran, TrinhDo, SoNguoiHienTai, SoNguoiToiDa, TienSan, HienThiGanDay, KhoangCachKm, BatDau, KetThuc, TrangThai)
    VALUES
        ('TG_SAMPLE_01', @DefaultKH, @SanA2, 'TIM_BAN_CHOI', N'Vui vẻ', 2, 4, 200000, 1, 1.2, DATEADD(HOUR, 18, CAST(@Today AS datetime2(0))), DATEADD(HOUR, 19, CAST(@Today AS datetime2(0))), 'DANG_MO'),
        ('TG_SAMPLE_02', @DefaultKH, @SanB1, 'TIM_BAN_CHOI', N'Trung bình', 2, 4, 192000, 1, 2.8, DATEADD(HOUR, 19, DATEADD(DAY, 1, CAST(@Today AS datetime2(0)))), DATEADD(MINUTE, 90, DATEADD(HOUR, 19, DATEADD(DAY, 1, CAST(@Today AS datetime2(0))))), 'DANG_MO'),
        ('TG_SAMPLE_03', @DefaultKH, @SanA1, 'TIM_BAN_CHOI', N'Khá', 3, 4, 100000, 1, 3.5, DATEADD(HOUR, 20, DATEADD(DAY, 2, CAST(@Today AS datetime2(0)))), DATEADD(HOUR, 21, DATEADD(DAY, 2, CAST(@Today AS datetime2(0)))), 'DANG_MO');

    INSERT INTO dbo.THANH_VIEN_TRAN (MaTran, MaKH, VaiTro)
    VALUES
        ('TG_SAMPLE_01', @DefaultKH, 'CHU_TRAN'),
        ('TG_SAMPLE_02', @DefaultKH, 'CHU_TRAN'),
        ('TG_SAMPLE_03', @DefaultKH, 'CHU_TRAN');
END
GO

-- 6. Dữ liệu mẫu cho CHIA_TIEN_NHOM (nếu chưa có)
DECLARE @OwnerKH varchar(20) = (SELECT TOP 1 MaKH FROM dbo.KHACH_HANG ORDER BY MaKH);
IF @OwnerKH IS NOT NULL AND NOT EXISTS (SELECT 1 FROM dbo.CHIA_TIEN_NHOM)
BEGIN
    INSERT INTO dbo.CHIA_TIEN_NHOM (MaChiaTien, MaKHChuNhom, TieuDe, TongTien, TongSoNguoi, TienMoiNguoi, LinkThanhToan)
    VALUES ('CT_SAMPLE_01', @OwnerKH, N'Sân C1 · 15/10 · 17:00 – 19:00', 500000, 10, 50000, N'https://vaosan.app/pay/CT_SAMPLE_01');

    INSERT INTO dbo.CHIA_TIEN_THANH_VIEN (MaChiTiet, MaChiaTien, MaKH, TenHienThi, ChuCaiDau, MauAvatar, DaThanhToan, LaBanThan, ThoiDiemThanhToan)
    VALUES
        ('CTM_01', 'CT_SAMPLE_01', @OwnerKH, N'Trung (bạn)', N'T', '#F97316', 1, 1, SYSDATETIME()),
        ('CTM_02', 'CT_SAMPLE_01', NULL, N'Vinh', N'V', '#6366F1', 1, 0, SYSDATETIME()),
        ('CTM_03', 'CT_SAMPLE_01', NULL, N'Vũ', N'V', '#4F46E5', 1, 0, SYSDATETIME()),
        ('CTM_04', 'CT_SAMPLE_01', NULL, N'Khoa', N'K', '#D97706', 1, 0, SYSDATETIME()),
        ('CTM_05', 'CT_SAMPLE_01', NULL, N'Nam', N'N', '#374151', 1, 0, SYSDATETIME()),
        ('CTM_06', 'CT_SAMPLE_01', NULL, N'Minh', N'M', '#0EA5E9', 1, 0, SYSDATETIME()),
        ('CTM_07', 'CT_SAMPLE_01', NULL, N'Huy', N'H', '#10B981', 1, 0, SYSDATETIME()),
        ('CTM_08', 'CT_SAMPLE_01', NULL, N'Long', N'L', '#F43F5E', 0, 0, NULL),
        ('CTM_09', 'CT_SAMPLE_01', NULL, N'Phát', N'P', '#6366F1', 0, 0, NULL),
        ('CTM_10', 'CT_SAMPLE_01', NULL, N'Đạt', N'Đ', '#4F46E5', 0, 0, NULL);
END
GO

COMMIT TRANSACTION;
GO
