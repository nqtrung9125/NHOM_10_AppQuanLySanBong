using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class AdminDashboardService(VaoSanDbContext db)
{
    public Task<AdminDashboard> Get(CancellationToken ct) =>
        db.Database.SqlQueryRaw<AdminDashboard>("""
            SELECT accounts.TaiKhoan, accounts.Khach, accounts.LeTan, accounts.QuanLy, accounts.QuanTri,
                   accounts.HoatDong, accounts.ChoDuyet, accounts.Khoa, accounts.TuChoi,
                   (SELECT COUNT(*) FROM dbo.MON_THE_THAO) AS MonTheThao,
                   (SELECT COUNT(*) FROM dbo.LOAI_SAN) AS LoaiSan,
                   courts.San, courts.SanSang, courts.BaoTri, courts.TamDong,
                   prices.GiaDangHieuLuc, prices.GiaSapApDung, prices.GiaHetHieuLuc
            FROM (
                SELECT COUNT(*) AS TaiKhoan,
                       COUNT(CASE WHEN VaiTro = 'KHACH' THEN 1 END) AS Khach,
                       COUNT(CASE WHEN VaiTro = 'LE_TAN' THEN 1 END) AS LeTan,
                       COUNT(CASE WHEN VaiTro = 'QUAN_LY' THEN 1 END) AS QuanLy,
                       COUNT(CASE WHEN VaiTro = 'QUAN_TRI' THEN 1 END) AS QuanTri,
                       COUNT(CASE WHEN TrangThai = 'HOAT_DONG' THEN 1 END) AS HoatDong,
                       COUNT(CASE WHEN TrangThai = 'CHO_DUYET' THEN 1 END) AS ChoDuyet,
                       COUNT(CASE WHEN TrangThai = 'KHOA' THEN 1 END) AS Khoa,
                       COUNT(CASE WHEN TrangThai = 'TU_CHOI' THEN 1 END) AS TuChoi
                FROM dbo.TAI_KHOAN
            ) AS accounts
            CROSS JOIN (
                SELECT COUNT(*) AS San,
                       COUNT(CASE WHEN TrangThaiVanHanh = 'SAN_SANG' THEN 1 END) AS SanSang,
                       COUNT(CASE WHEN TrangThaiVanHanh = 'BAO_TRI' THEN 1 END) AS BaoTri,
                       COUNT(CASE WHEN TrangThaiVanHanh = 'TAM_DONG' THEN 1 END) AS TamDong
                FROM dbo.SAN
            ) AS courts
            CROSS JOIN (
                SELECT COUNT(CASE WHEN HieuLucTu <= today.HomNay
                                      AND (HieuLucDen IS NULL OR HieuLucDen >= today.HomNay) THEN 1 END) AS GiaDangHieuLuc,
                       COUNT(CASE WHEN HieuLucTu > today.HomNay THEN 1 END) AS GiaSapApDung,
                       COUNT(CASE WHEN HieuLucDen < today.HomNay THEN 1 END) AS GiaHetHieuLuc
                FROM dbo.BANG_GIA_SAN
                CROSS JOIN (VALUES (CONVERT(date, SYSDATETIME()))) AS today(HomNay)
            ) AS prices
            """).SingleAsync(ct);
}
