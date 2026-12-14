:ON ERROR EXIT
-- AD01. Áp dụng sau 01-auth-phone.sql và trước khi triển khai Backend AD01.
USE LTTD_Nhom10_VaoSan;
GO
IF COL_LENGTH(N'dbo.TAI_KHOAN', N'SoDienThoaiDangNhap') IS NULL
    THROW 51540, N'Cần áp dụng 01-auth-phone.sql trước.', 1;
GO
SET XACT_ABORT ON;
BEGIN TRANSACTION;

IF COL_LENGTH(N'dbo.TAI_KHOAN', N'PhienBaoMat') IS NULL
    ALTER TABLE dbo.TAI_KHOAN ADD PhienBaoMat bigint NOT NULL
        CONSTRAINT DF_TaiKhoan_PhienBaoMat DEFAULT (0);
GO

CREATE OR ALTER TRIGGER dbo.trigger_TaiKhoan_ThuHoiPhien ON dbo.TAI_KHOAN
AFTER UPDATE AS
BEGIN
    SET NOCOUNT ON;
    IF NOT UPDATE(TrangThai) RETURN;

    UPDATE t SET PhienBaoMat = t.PhienBaoMat + 1
    FROM dbo.TAI_KHOAN t
    JOIN inserted i ON i.MaTaiKhoan = t.MaTaiKhoan
    JOIN deleted d ON d.MaTaiKhoan = i.MaTaiKhoan
    WHERE i.TrangThai = 'KHOA' AND d.TrangThai <> 'KHOA';
END;
GO

COMMIT;
GO
