:ON ERROR EXIT
USE LTTD_Nhom10_VaoSan;
GO
SET XACT_ABORT ON;
SET ANSI_NULLS ON;
SET ANSI_PADDING ON;
SET ANSI_WARNINGS ON;
SET ARITHABORT ON;
SET CONCAT_NULL_YIELDS_NULL ON;
SET QUOTED_IDENTIFIER ON;
SET NUMERIC_ROUNDABORT OFF;
BEGIN TRANSACTION;

IF COL_LENGTH('dbo.TAI_KHOAN', 'SoDienThoaiDangNhap') IS NULL
    ALTER TABLE dbo.TAI_KHOAN ADD SoDienThoaiDangNhap varchar(15) NULL;
GO
IF NOT EXISTS (SELECT 1 FROM sys.check_constraints
               WHERE parent_object_id = OBJECT_ID('dbo.TAI_KHOAN') AND name = 'CK_TaiKhoan_SoDienThoaiDangNhap')
    ALTER TABLE dbo.TAI_KHOAN ADD CONSTRAINT CK_TaiKhoan_SoDienThoaiDangNhap CHECK
        (SoDienThoaiDangNhap IS NULL OR (DATALENGTH(SoDienThoaiDangNhap) = 10
         AND SoDienThoaiDangNhap LIKE '0%' AND SoDienThoaiDangNhap COLLATE Latin1_General_100_BIN2 NOT LIKE '%[^0-9]%'));

IF NOT EXISTS (SELECT 1 FROM sys.indexes
               WHERE object_id = OBJECT_ID('dbo.TAI_KHOAN') AND name = 'UX_TaiKhoan_SoDienThoaiDangNhap')
    CREATE UNIQUE INDEX UX_TaiKhoan_SoDienThoaiDangNhap
        ON dbo.TAI_KHOAN (SoDienThoaiDangNhap) WHERE SoDienThoaiDangNhap IS NOT NULL;

-- Hồ sơ đúng vai trò là nguồn đối soát. Giữ nguyên tên đăng nhập cũ và dữ liệu liên kết.
SELECT t.MaTaiKhoan, t.TenDangNhap, t.SoDienThoaiDangNhap,
       CASE WHEN t.VaiTro = 'KHACH' THEN k.SoDienThoai ELSE n.SoDienThoai END AS DienThoaiHoSo,
       CASE WHEN (t.VaiTro = 'KHACH' AND n.MaNV IS NOT NULL)
              OR (t.VaiTro <> 'KHACH' AND k.MaKH IS NOT NULL) THEN 1 ELSE 0 END AS SaiLienKet
INTO #HoSo
FROM dbo.TAI_KHOAN t
LEFT JOIN dbo.KHACH_HANG k ON k.MaTaiKhoan = t.MaTaiKhoan
LEFT JOIN dbo.NHAN_VIEN n ON n.MaTaiKhoan = t.MaTaiKhoan;

SELECT h.MaTaiKhoan, h.DienThoaiHoSo,
       CASE
           WHEN h.SaiLienKet = 1 THEN N'Hồ sơ không khớp vai trò'
           WHEN h.DienThoaiHoSo IS NULL THEN N'Thiếu số hồ sơ'
           WHEN DATALENGTH(h.DienThoaiHoSo) <> 10 OR h.DienThoaiHoSo NOT LIKE '0%'
             OR h.DienThoaiHoSo COLLATE Latin1_General_100_BIN2 LIKE '%[^0-9]%' THEN N'Số hồ sơ không hợp lệ'
           WHEN h.SoDienThoaiDangNhap IS NOT NULL AND h.SoDienThoaiDangNhap <> h.DienThoaiHoSo
               THEN N'Số đăng nhập khác số hồ sơ'
           WHEN DATALENGTH(h.TenDangNhap) = 10 AND h.TenDangNhap LIKE '0%'
             AND h.TenDangNhap COLLATE Latin1_General_100_BIN2 NOT LIKE '%[^0-9]%'
             AND h.TenDangNhap <> h.DienThoaiHoSo THEN N'Tên đăng nhập dạng số khác số hồ sơ'
           WHEN EXISTS (SELECT 1 FROM dbo.TAI_KHOAN a WHERE a.MaTaiKhoan <> h.MaTaiKhoan
                        AND (a.SoDienThoaiDangNhap = h.DienThoaiHoSo OR a.TenDangNhap = h.DienThoaiHoSo))
             OR EXISTS (SELECT 1 FROM dbo.KHACH_HANG k WHERE k.SoDienThoai = h.DienThoaiHoSo
                        AND (k.MaTaiKhoan IS NULL OR k.MaTaiKhoan <> h.MaTaiKhoan))
             OR EXISTS (SELECT 1 FROM dbo.NHAN_VIEN n WHERE n.SoDienThoai = h.DienThoaiHoSo
                        AND n.MaTaiKhoan <> h.MaTaiKhoan) THEN N'Trùng số với bản ghi khác'
       END AS VanDe
INTO #KiemTra
FROM #HoSo h;

UPDATE t SET SoDienThoaiDangNhap = c.DienThoaiHoSo
FROM dbo.TAI_KHOAN t JOIN #KiemTra c ON c.MaTaiKhoan = t.MaTaiKhoan
WHERE t.SoDienThoaiDangNhap IS NULL AND c.VanDe IS NULL;

SELECT a.MaTaiKhoan, a.VaiTro, a.TrangThai, c.VanDe,
       CASE WHEN a.SoDienThoaiDangNhap IS NULL THEN 1 ELSE 0 END AS ChuaCoSoDangNhap,
       CASE WHEN LEN(a.MatKhauHash) = 64 AND a.MatKhauHash COLLATE Latin1_General_100_BIN2 NOT LIKE '%[^0-9A-Fa-f]%'
            THEN 1 ELSE 0 END AS HashHexCu
FROM dbo.TAI_KHOAN a JOIN #KiemTra c ON c.MaTaiKhoan = a.MaTaiKhoan
WHERE c.VanDe IS NOT NULL OR a.SoDienThoaiDangNhap IS NULL
    OR (LEN(a.MatKhauHash) = 64 AND a.MatKhauHash COLLATE Latin1_General_100_BIN2 NOT LIKE '%[^0-9A-Fa-f]%')
ORDER BY a.VaiTro, a.MaTaiKhoan;
DROP TABLE #KiemTra, #HoSo;
GO
-- Thủ tục nội bộ dành cho vận hành SQL. Android chỉ đăng ký qua API và OTP.
CREATE OR ALTER PROCEDURE dbo.proc_DangKyKhach
    @TenDangNhap varchar(40), @MatKhauHash varchar(255), @HoTen nvarchar(80),
    @SoDienThoai varchar(15), @MaTaiKhoan varchar(20) OUTPUT, @MaKH varchar(20) OUTPUT,
    @Email nvarchar(100) = NULL
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    IF NULLIF(TRIM(@MatKhauHash),'') IS NULL OR NULLIF(TRIM(@HoTen),'') IS NULL
        THROW 51307, N'Cần mật khẩu đã băm và họ tên.', 1;
    IF @SoDienThoai IS NULL OR DATALENGTH(@SoDienThoai) <> 10 OR @SoDienThoai NOT LIKE '0%'
       OR @SoDienThoai COLLATE Latin1_General_100_BIN2 LIKE '%[^0-9]%'
        THROW 51307, N'Số điện thoại phải gồm 10 chữ số và bắt đầu bằng 0.', 1;

    DECLARE @TaiKhoan TABLE(MaTaiKhoan varchar(20));
    DECLARE @Khach TABLE(MaKH varchar(20));
    DECLARE @Lock int, @Resource nvarchar(255) = 'VaoSan:phone:' + @SoDienThoai;
    BEGIN TRY
        BEGIN TRANSACTION;
        EXEC @Lock = sys.sp_getapplock @Resource = @Resource, @LockMode = 'Exclusive',
            @LockOwner = 'Transaction', @LockTimeout = 10000;
        IF @Lock < 0 THROW 51309, N'Không thể khóa số điện thoại để đăng ký.', 1;
        IF EXISTS (SELECT 1 FROM dbo.TAI_KHOAN WHERE SoDienThoaiDangNhap = @SoDienThoai OR TenDangNhap = @SoDienThoai)
           OR EXISTS (SELECT 1 FROM dbo.KHACH_HANG WHERE SoDienThoai = @SoDienThoai)
           OR EXISTS (SELECT 1 FROM dbo.NHAN_VIEN WHERE SoDienThoai = @SoDienThoai)
            THROW 51310, N'Số điện thoại đã được sử dụng.', 1;

        INSERT dbo.TAI_KHOAN(VaiTro,TenDangNhap,MatKhauHash,TrangThai,SoDienThoaiDangNhap)
        OUTPUT inserted.MaTaiKhoan INTO @TaiKhoan
        VALUES('KHACH',@SoDienThoai,@MatKhauHash,'HOAT_DONG',@SoDienThoai);
        SELECT @MaTaiKhoan = MaTaiKhoan FROM @TaiKhoan;
        INSERT dbo.KHACH_HANG(MaTaiKhoan,HoTen,SoDienThoai,Email)
        OUTPUT inserted.MaKH INTO @Khach
        VALUES(@MaTaiKhoan,TRIM(@HoTen),@SoDienThoai,NULLIF(TRIM(@Email),N''));
        SELECT @MaKH = MaKH FROM @Khach;
        COMMIT;
    END TRY
    BEGIN CATCH
        IF @@TRANCOUNT > 0 ROLLBACK;
        THROW;
    END CATCH;
END;
GO
CREATE OR ALTER PROCEDURE dbo.proc_CapNhatHoSoKhach
    @MaTaiKhoan varchar(20), @HoTen nvarchar(80), @SoDienThoai varchar(15),
    @Email nvarchar(100) = NULL, @DiaChi nvarchar(250) = NULL
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    IF NULLIF(TRIM(@HoTen),'') IS NULL THROW 51307, N'Cần họ tên.', 1;
    IF @SoDienThoai IS NULL THROW 51307, N'Cần số điện thoại.', 1;
    DECLARE @Lock int, @SoCu varchar(15), @Resource nvarchar(255) = 'VaoSan:phone:' + @SoDienThoai;
    BEGIN TRY
        BEGIN TRANSACTION;
        EXEC @Lock = sys.sp_getapplock @Resource = @Resource, @LockMode = 'Exclusive',
            @LockOwner = 'Transaction', @LockTimeout = 10000;
        IF @Lock < 0 THROW 51309, N'Không thể khóa số điện thoại để cập nhật.', 1;
        SELECT @SoCu = k.SoDienThoai
        FROM dbo.TAI_KHOAN t WITH (UPDLOCK) JOIN dbo.KHACH_HANG k ON k.MaTaiKhoan = t.MaTaiKhoan
        WHERE t.MaTaiKhoan = @MaTaiKhoan AND t.VaiTro = 'KHACH' AND t.TrangThai = 'HOAT_DONG';
        IF @SoCu IS NULL THROW 51308, N'Tài khoản khách chưa hoạt động.', 1;
        IF @SoCu <> @SoDienThoai
        BEGIN
            IF DATALENGTH(@SoDienThoai) <> 10 OR @SoDienThoai NOT LIKE '0%'
               OR @SoDienThoai COLLATE Latin1_General_100_BIN2 LIKE '%[^0-9]%'
                THROW 51307, N'Số điện thoại phải gồm 10 chữ số và bắt đầu bằng 0.', 1;
            IF EXISTS (SELECT 1 FROM dbo.TAI_KHOAN WHERE MaTaiKhoan <> @MaTaiKhoan
                       AND (SoDienThoaiDangNhap = @SoDienThoai OR TenDangNhap = @SoDienThoai))
               OR EXISTS (SELECT 1 FROM dbo.KHACH_HANG WHERE SoDienThoai = @SoDienThoai)
               OR EXISTS (SELECT 1 FROM dbo.NHAN_VIEN WHERE SoDienThoai = @SoDienThoai)
                THROW 51310, N'Số điện thoại đã được sử dụng.', 1;
            UPDATE dbo.TAI_KHOAN SET SoDienThoaiDangNhap = @SoDienThoai,
                TenDangNhap = CASE WHEN TenDangNhap = @SoCu THEN @SoDienThoai ELSE TenDangNhap END
            WHERE MaTaiKhoan = @MaTaiKhoan;
        END;
        UPDATE dbo.KHACH_HANG SET HoTen = TRIM(@HoTen), SoDienThoai = @SoDienThoai, Email = @Email, DiaChi = @DiaChi
        WHERE MaTaiKhoan = @MaTaiKhoan;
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
