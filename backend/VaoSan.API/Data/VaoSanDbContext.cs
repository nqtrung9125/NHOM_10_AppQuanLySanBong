using Microsoft.EntityFrameworkCore;

namespace VaoSan.API.Data;

// Ánh xạ Database First từ SQL BC4 và bản cập nhật định danh đăng nhập.
public sealed class VaoSanDbContext(DbContextOptions<VaoSanDbContext> options) : DbContext(options)
{
    public DbSet<TaiKhoan> TaiKhoan => Set<TaiKhoan>();
    public DbSet<KhachHang> KhachHang => Set<KhachHang>();
    public DbSet<NhanVien> NhanVien => Set<NhanVien>();
    public DbSet<ReceptionCourtView> ReceptionCourts => Set<ReceptionCourtView>();
    public DbSet<ReceptionBookingView> ReceptionBookings => Set<ReceptionBookingView>();
    internal DbSet<StaffSwapRequest> StaffSwapRequests => Set<StaffSwapRequest>();
    internal DbSet<NotificationRow> Notifications => Set<NotificationRow>();
    internal DbSet<AuditLogRow> AuditLogs => Set<AuditLogRow>();
    public DbSet<SanRow> Sans => Set<SanRow>();
    public DbSet<LoaiSanRow> LoaiSans => Set<LoaiSanRow>();
    public DbSet<MonTheThaoRow> MonTheThaos => Set<MonTheThaoRow>();
    public DbSet<BangGiaSanRow> BangGiaSans => Set<BangGiaSanRow>();
    public DbSet<TranGhepRow> TranGheps => Set<TranGhepRow>();
    public DbSet<ThanhVienTranRow> ThanhVienTrans => Set<ThanhVienTranRow>();
    public DbSet<ChiaTienNhomRow> ChiaTienNhoms => Set<ChiaTienNhomRow>();
    public DbSet<ChiaTienThanhVienRow> ChiaTienThanhViens => Set<ChiaTienThanhVienRow>();

    internal static int IsJson(string value) => throw new NotSupportedException();
    internal static string JsonModify(string json, string path, string value) => throw new NotSupportedException();

    protected override void OnModelCreating(ModelBuilder model)
    {
        var accounts = model.Entity<TaiKhoan>();
        accounts.ToTable("TAI_KHOAN", "dbo", table => table.UseSqlOutputClause(false));
        accounts.HasKey(a => a.MaTaiKhoan);
        accounts.Property(a => a.MaTaiKhoan).HasColumnType("varchar(20)").HasDefaultValueSql(
            "('TK_'+RIGHT(REPLACE(CONVERT(varchar(36),NEWID()),'-',''),12))");
        accounts.Property(a => a.VaiTro).HasColumnType("varchar(16)");
        accounts.Property(a => a.TenDangNhap).HasColumnType("varchar(40)");
        accounts.Property(a => a.MatKhauHash).HasColumnType("varchar(255)");
        accounts.Property(a => a.TrangThai).HasColumnType("varchar(12)").HasDefaultValue("CHO_DUYET");
        accounts.Property(a => a.PhienBaoMat).HasDefaultValue(0L);
        accounts.Property(a => a.SoDienThoaiDangNhap).HasColumnType("varchar(15)");
        accounts.HasIndex(a => a.TenDangNhap).IsUnique();
        accounts.HasIndex(a => a.SoDienThoaiDangNhap).IsUnique()
            .HasDatabaseName("UX_TaiKhoan_SoDienThoaiDangNhap").HasFilter("[SoDienThoaiDangNhap] IS NOT NULL");

        var customers = model.Entity<KhachHang>();
        customers.ToTable("KHACH_HANG", "dbo");
        customers.HasKey(c => c.MaKH);
        customers.Property(c => c.MaKH).HasColumnType("varchar(20)").HasDefaultValueSql(
            "('KH_'+RIGHT(REPLACE(CONVERT(varchar(36),NEWID()),'-',''),12))");
        customers.Property(c => c.MaTaiKhoan).HasColumnType("varchar(20)");
        customers.Property(c => c.HoTen).HasColumnType("nvarchar(80)");
        customers.Property(c => c.SoDienThoai).HasColumnType("varchar(15)");
        customers.Property(c => c.Email).HasColumnType("nvarchar(100)");
        customers.Property(c => c.DiaChi).HasColumnType("nvarchar(250)");
        customers.Property(c => c.SoCCCD).HasColumnType("char(12)");
        customers.Property(c => c.TrangThaiVNeID).HasColumnType("varchar(20)").HasDefaultValue("CHUA_LIEN_KET");
        customers.Property(c => c.TrinhDo).HasColumnType("nvarchar(30)");
        customers.HasOne<TaiKhoan>().WithOne(a => a.KhachHang)
            .HasForeignKey<KhachHang>(c => c.MaTaiKhoan).OnDelete(DeleteBehavior.NoAction);

        var employees = model.Entity<NhanVien>();
        employees.ToTable("NHAN_VIEN", "dbo");
        employees.HasKey(e => e.MaNV);
        employees.Property(e => e.MaNV).HasColumnType("varchar(20)");
        employees.Property(e => e.MaTaiKhoan).HasColumnType("varchar(20)");
        employees.Property(e => e.HoTen).HasColumnType("nvarchar(80)");
        employees.Property(e => e.SoDienThoai).HasColumnType("varchar(15)");
        employees.Property(e => e.Email).HasColumnType("nvarchar(100)");
        employees.Property(e => e.DiaChi).HasColumnType("nvarchar(250)");
        employees.Property(e => e.ChucVu).HasColumnType("nvarchar(50)");
        employees.Property(e => e.NgayVaoLam).HasColumnType("date");
        employees.Property(e => e.TrangThaiLamViec).HasColumnType("varchar(16)");
        employees.HasOne<TaiKhoan>().WithOne(a => a.NhanVien)
            .HasForeignKey<NhanVien>(e => e.MaTaiKhoan).OnDelete(DeleteBehavior.NoAction);

        var audit = model.Entity<AuditLogRow>();
        audit.ToTable("NHAT_KY_HE_THONG", "dbo");
        audit.HasKey(log => log.MaNhatKy);
        audit.Property(log => log.MaNhatKy).HasColumnType("varchar(20)");
        audit.Property(log => log.MaTaiKhoan).HasColumnType("varchar(20)");
        audit.Property(log => log.HanhDong).HasColumnType("varchar(32)");
        audit.Property(log => log.DoiTuong).HasColumnType("varchar(80)");
        audit.Property(log => log.NoiDung).HasColumnType("nvarchar(1000)");
        audit.Property(log => log.ThoiDiem).HasColumnType("datetime2(0)");

        model.HasDbFunction(() => IsJson(string.Empty)).HasName("ISJSON").IsBuiltIn();
        model.HasDbFunction(() => JsonModify(string.Empty, string.Empty, string.Empty)).HasName("JSON_MODIFY").IsBuiltIn();

        var courts = model.Entity<ReceptionCourtView>();
        courts.HasNoKey().ToView("v_DanhMucSan", "dbo");
        courts.Property(c => c.MaSan).HasColumnType("varchar(20)");
        courts.Property(c => c.MaLoaiSan).HasColumnType("varchar(20)");
        courts.Property(c => c.MaMon).HasColumnType("varchar(20)");
        courts.Property(c => c.TrangThaiVanHanh).HasColumnType("varchar(12)");

        var bookings = model.Entity<ReceptionBookingView>();
        bookings.HasNoKey().ToView("v_LichDatSan", "dbo");
        bookings.Property(b => b.MaDatSan).HasColumnType("varchar(20)");
        bookings.Property(b => b.MaKH).HasColumnType("varchar(20)");
        bookings.Property(b => b.MaNVLap).HasColumnType("varchar(20)");
        bookings.Property(b => b.MaNVNhanSan).HasColumnType("varchar(20)");
        bookings.Property(b => b.SoDienThoai).HasColumnType("varchar(15)");
        bookings.Property(b => b.NguonDat).HasColumnType("varchar(12)");
        bookings.Property(b => b.MaSan).HasColumnType("varchar(20)");
        bookings.Property(b => b.MaMon).HasColumnType("varchar(20)");
        bookings.Property(b => b.TrangThai).HasColumnType("varchar(16)");
        bookings.Property(b => b.TrangThaiHienThi).HasColumnType("varchar(16)");
        bookings.Property(b => b.NgayLap).HasColumnType("datetime2(0)");
        bookings.Property(b => b.TienSanDaChot).HasPrecision(12, 0);
        bookings.Property(b => b.TienCocYeuCau).HasPrecision(12, 0);
        bookings.Property(b => b.BatDauDat).HasColumnType("datetime2(0)");
        bookings.Property(b => b.KetThucDat).HasColumnType("datetime2(0)");
        bookings.Property(b => b.HanGiuCho).HasColumnType("datetime2(0)");
        bookings.Property(b => b.ThoiDiemHuy).HasColumnType("datetime2(0)");
        bookings.Property(b => b.LyDoHuy).HasMaxLength(250);
        bookings.Property(b => b.GioNhanSanThucTe).HasColumnType("datetime2(0)");
        bookings.Property(b => b.GioTraSanThucTe).HasColumnType("datetime2(0)");

        var swaps = model.Entity<StaffSwapRequest>();
        swaps.ToTable("YEU_CAU_DOI_CA", "dbo", table => table.UseSqlOutputClause(false));
        swaps.HasKey(r => r.MaYeuCau);
        swaps.Property(r => r.MaYeuCau).HasColumnType("varchar(20)").HasDefaultValueSql(
            "('DC_'+RIGHT(REPLACE(CONVERT(varchar(36),NEWID()),'-',''),12))");
        swaps.Property(r => r.MaPhanCaHienTai).HasColumnType("varchar(20)");
        swaps.Property(r => r.MaPhanCaDeXuat).HasColumnType("varchar(20)");
        swaps.Property(r => r.MaNVGui).HasColumnType("varchar(20)");
        swaps.Property(r => r.MaNVDeXuatLucGui).HasColumnType("varchar(20)");
        swaps.Property(r => r.MaNVDuyet).HasColumnType("varchar(20)");
        swaps.Property(r => r.LyDo).HasColumnType("nvarchar(250)");
        swaps.Property(r => r.ThoiDiemGui).HasColumnType("datetime2(0)");
        swaps.Property(r => r.TrangThai).HasColumnType("varchar(12)");

        var notifications = model.Entity<NotificationRow>();
        notifications.ToTable("THONG_BAO", "dbo");
        notifications.HasKey(n => n.MaThongBao);
        notifications.Property(n => n.MaThongBao).HasColumnType("varchar(20)");
        notifications.Property(n => n.MaTaiKhoanNhan).HasColumnType("varchar(20)");
        notifications.Property(n => n.NoiDung).HasColumnType("nvarchar(500)");
        notifications.Property(n => n.ThoiDiemGui).HasColumnType("datetime2(0)");
        notifications.Property(n => n.ThoiDiemDoc).HasColumnType("datetime2(0)");
        notifications.Property(n => n.LoaiSuKien).HasColumnType("varchar(24)");
        notifications.Property(n => n.MaDoiTuong).HasColumnType("varchar(20)");

        var sans = model.Entity<SanRow>();
        sans.ToTable("SAN", "dbo");
        sans.HasKey(s => s.MaSan);

        var loaiSans = model.Entity<LoaiSanRow>();
        loaiSans.ToTable("LOAI_SAN", "dbo");
        loaiSans.HasKey(l => l.MaLoaiSan);

        var mons = model.Entity<MonTheThaoRow>();
        mons.ToTable("MON_THE_THAO", "dbo");
        mons.HasKey(m => m.MaMon);

        var bangGias = model.Entity<BangGiaSanRow>();
        bangGias.ToTable("BANG_GIA_SAN", "dbo");
        bangGias.HasKey(g => g.MaGia);
        bangGias.Property(g => g.DonGiaGio).HasPrecision(12, 0);

        var tranGheps = model.Entity<TranGhepRow>();
        tranGheps.ToTable("TRAN_GHEP", "dbo");
        tranGheps.HasKey(t => t.MaTran);
        tranGheps.Property(t => t.MaTran).HasColumnType("varchar(20)").HasDefaultValueSql(
            "('TG_'+RIGHT(REPLACE(CONVERT(varchar(36),NEWID()),'-',''),12))");
        tranGheps.Property(t => t.TienSan).HasPrecision(12, 0);
        tranGheps.Property(t => t.KhoangCachKm).HasPrecision(4, 1);

        var thanhVienTrans = model.Entity<ThanhVienTranRow>();
        thanhVienTrans.ToTable("THANH_VIEN_TRAN", "dbo");
        thanhVienTrans.HasKey(m => m.MaThanhVien);
        thanhVienTrans.Property(m => m.MaThanhVien).HasColumnType("varchar(20)").HasDefaultValueSql(
            "('TV_'+RIGHT(REPLACE(CONVERT(varchar(36),NEWID()),'-',''),12))");

        var chiaTiens = model.Entity<ChiaTienNhomRow>();
        chiaTiens.ToTable("CHIA_TIEN_NHOM", "dbo");
        chiaTiens.HasKey(c => c.MaChiaTien);
        chiaTiens.Property(c => c.MaChiaTien).HasColumnType("varchar(20)").HasDefaultValueSql(
            "('CT_'+RIGHT(REPLACE(CONVERT(varchar(36),NEWID()),'-',''),12))");
        chiaTiens.Property(c => c.TongTien).HasPrecision(12, 0);
        chiaTiens.Property(c => c.TienMoiNguoi).HasPrecision(12, 0);

        var chiaTienMembers = model.Entity<ChiaTienThanhVienRow>();
        chiaTienMembers.ToTable("CHIA_TIEN_THANH_VIEN", "dbo");
        chiaTienMembers.HasKey(m => m.MaChiTiet);
        chiaTienMembers.Property(m => m.MaChiTiet).HasColumnType("varchar(20)").HasDefaultValueSql(
            "('CTM_'+RIGHT(REPLACE(CONVERT(varchar(36),NEWID()),'-',''),12))");
    }
}

public sealed class TaiKhoan
{
    public string MaTaiKhoan { get; set; } = null!;
    public required string VaiTro { get; set; }
    public required string TenDangNhap { get; set; }
    public required string MatKhauHash { get; set; }
    public string TrangThai { get; set; } = "HOAT_DONG";
    public string? SoDienThoaiDangNhap { get; set; }
    public long PhienBaoMat { get; set; }
    public KhachHang? KhachHang { get; set; }
    public NhanVien? NhanVien { get; set; }
}

public sealed class KhachHang
{
    public string MaKH { get; set; } = null!;
    public string? MaTaiKhoan { get; set; }
    public required string HoTen { get; set; }
    public required string SoDienThoai { get; set; }
    public string? Email { get; set; }
    public string? DiaChi { get; set; }
    public string? SoCCCD { get; set; }
    public string? TrangThaiVNeID { get; set; }
    public string? TrinhDo { get; set; }
}

public sealed class NhanVien
{
    public string MaNV { get; set; } = null!;
    public required string MaTaiKhoan { get; set; }
    public required string HoTen { get; set; }
    public string? SoDienThoai { get; set; }
    public string? Email { get; set; }
    public string? DiaChi { get; set; }
    public string ChucVu { get; set; } = null!;
    public DateOnly? NgayVaoLam { get; set; }
    public string TrangThaiLamViec { get; set; } = null!;
}
