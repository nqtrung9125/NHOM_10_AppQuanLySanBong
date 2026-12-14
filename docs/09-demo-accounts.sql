:ON ERROR EXIT
-- 09. Chuẩn hóa 5 tài khoản demo theo thành viên nhóm 10 (mật khẩu chung: VaoSan@123).
USE LTTD_Nhom10_VaoSan;
GO
IF COL_LENGTH(N'dbo.TAI_KHOAN', N'SoDienThoaiDangNhap') IS NULL
    THROW 51590, N'Cần áp dụng 01-auth-phone.sql trước.', 1;
GO
SET XACT_ABORT ON;
SET QUOTED_IDENTIFIER ON;
BEGIN TRANSACTION;

DECLARE @DemoHash varchar(255) = 'AQAAAAIAAYagAAAAECgtueERcrtaDHjRD1SBAuaYi8zznmX9BlIvoob4VT48QVRbMJGzsnOSTt309Q/e/w==';

-- 1. Khách hàng 1: Phan Ngọc Vinh (0900000101)
UPDATE dbo.TAI_KHOAN
SET TenDangNhap = 'khach.ngocvinh',
    SoDienThoaiDangNhap = '0900000101',
    MatKhauHash = @DemoHash,
    TrangThai = 'HOAT_DONG'
WHERE MaTaiKhoan = 'TK_KH_MINH_AN';

UPDATE dbo.KHACH_HANG
SET HoTen = N'Phan Ngọc Vinh',
    SoDienThoai = '0900000101'
WHERE MaTaiKhoan = 'TK_KH_MINH_AN';

-- 2. Khách hàng 2: Lê Hoàng Vũ (0902000002)
UPDATE dbo.TAI_KHOAN
SET TenDangNhap = 'khach.hoangvu',
    SoDienThoaiDangNhap = '0902000002',
    MatKhauHash = @DemoHash,
    TrangThai = 'HOAT_DONG'
WHERE MaTaiKhoan = 'TK_KH_QUOC_TRUNG';

UPDATE dbo.KHACH_HANG
SET HoTen = N'Lê Hoàng Vũ',
    SoDienThoai = '0902000002'
WHERE MaTaiKhoan = 'TK_KH_QUOC_TRUNG';

-- 3. Nhân viên lễ tân: Phan Ngọc Vinh (0901000001)
UPDATE dbo.TAI_KHOAN
SET TenDangNhap = 'letan.ngocvinh',
    SoDienThoaiDangNhap = '0901000001',
    MatKhauHash = @DemoHash,
    TrangThai = 'HOAT_DONG'
WHERE MaTaiKhoan = 'TK_LE_ANH';

UPDATE dbo.NHAN_VIEN
SET HoTen = N'Phan Ngọc Vinh',
    SoDienThoai = '0901000001',
    TrangThaiLamViec = 'DANG_LAM'
WHERE MaTaiKhoan = 'TK_LE_ANH';

-- 4. Quản lý: Nguyễn Quốc Trung (0901000007)
UPDATE dbo.TAI_KHOAN
SET TenDangNhap = 'quanly.quoctrung',
    SoDienThoaiDangNhap = '0901000007',
    MatKhauHash = @DemoHash,
    TrangThai = 'HOAT_DONG'
WHERE MaTaiKhoan = 'TK_VU_LAN';

UPDATE dbo.NHAN_VIEN
SET HoTen = N'Nguyễn Quốc Trung',
    SoDienThoai = '0901000007',
    TrangThaiLamViec = 'DANG_LAM'
WHERE MaTaiKhoan = 'TK_VU_LAN';

-- 5. Quản trị viên: Nguyễn Quốc Trung (0909000001)
UPDATE dbo.TAI_KHOAN
SET TenDangNhap = 'quantri.quoctrung',
    SoDienThoaiDangNhap = '0909000001',
    MatKhauHash = @DemoHash,
    TrangThai = 'HOAT_DONG'
WHERE MaTaiKhoan = 'TK_QUANTRI_UYEN';

IF EXISTS (SELECT 1 FROM dbo.NHAN_VIEN WHERE MaTaiKhoan = 'TK_QUANTRI_UYEN')
    UPDATE dbo.NHAN_VIEN
    SET HoTen = N'Nguyễn Quốc Trung',
        SoDienThoai = '0909000001',
        ChucVu = N'Quản trị viên',
        TrangThaiLamViec = 'DANG_LAM'
    WHERE MaTaiKhoan = 'TK_QUANTRI_UYEN';
ELSE
    INSERT INTO dbo.NHAN_VIEN (MaNV, MaTaiKhoan, HoTen, SoDienThoai, ChucVu, HeSoLuong, TrangThaiLamViec)
    VALUES ('NV_QUANTRI_TRUNG', 'TK_QUANTRI_UYEN', N'Nguyễn Quốc Trung', '0909000001', N'Quản trị viên', 2.50, 'DANG_LAM');

COMMIT;
GO
