:ON ERROR EXIT
-- AD02. Giữ cơ chế khóa của AD01 và thu hồi phiên khi đổi vai trò.
USE LTTD_Nhom10_VaoSan;
GO
IF COL_LENGTH(N'dbo.TAI_KHOAN', N'PhienBaoMat') IS NULL
    THROW 51543, N'Cần áp dụng 06-admin-account-security.sql trước.', 1;
GO
SET XACT_ABORT ON;
BEGIN TRANSACTION;
GO

CREATE OR ALTER TRIGGER dbo.trigger_TaiKhoan_ThuHoiPhien ON dbo.TAI_KHOAN
AFTER UPDATE AS
BEGIN
    SET NOCOUNT ON;
    IF NOT UPDATE(TrangThai) AND NOT UPDATE(VaiTro) RETURN;

    UPDATE t SET PhienBaoMat = t.PhienBaoMat + 1
    FROM dbo.TAI_KHOAN t
    JOIN inserted i ON i.MaTaiKhoan = t.MaTaiKhoan
    JOIN deleted d ON d.MaTaiKhoan = i.MaTaiKhoan
    WHERE (i.TrangThai = 'KHOA' AND d.TrangThai <> 'KHOA')
       OR i.VaiTro <> d.VaiTro;
END;
GO

COMMIT;
GO
