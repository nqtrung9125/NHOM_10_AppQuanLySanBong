using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class CustomerSocialService(VaoSanDbContext db, TimeProvider clock)
{
    private static readonly string[] ValidLevels = ["Vui vẻ", "Trung bình", "Khá", "Mạnh"];

    private Task<DateTime> DbNow(CancellationToken ct) =>
        db.Database.SqlQueryRaw<DateTime>("SELECT SYSDATETIME() AS [Value]").SingleAsync(ct);

    private async Task<KhachHang> RequireCustomer(string accountId, CancellationToken ct)
    {
        var kh = await db.KhachHang.FirstOrDefaultAsync(k => k.MaTaiKhoan == accountId, ct);
        if (kh is null) throw new AuthError(404, "CUSTOMER_NOT_FOUND", "Không tìm thấy hồ sơ khách hàng.");
        return kh;
    }

    // 1. Danh sách sân & bảng giá từ SQL Server
    public Task<List<CourtDetailDto>> GetCourts(CancellationToken ct) => ReadCourts(null, ct);

    public async Task<CourtDetailDto> GetCourt(string id, CancellationToken ct)
    {
        if (string.IsNullOrWhiteSpace(id) || id.Length > 20)
            throw new AuthError(400, "INVALID_REQUEST", "Mã sân không hợp lệ.");
        var result = await ReadCourts(id, ct);
        return result.SingleOrDefault() ?? throw new AuthError(404, "COURT_NOT_FOUND", "Không tìm thấy sân.");
    }

    private async Task<List<CourtDetailDto>> ReadCourts(string? id, CancellationToken ct)
    {
        var today = await db.Database.SqlQueryRaw<DateOnly>("SELECT CONVERT(date,SYSDATETIME()) AS [Value]").SingleAsync(ct);

        var courts = await (
            from s in db.Sans.AsNoTracking()
            join l in db.LoaiSans.AsNoTracking() on s.MaLoaiSan equals l.MaLoaiSan
            join m in db.MonTheThaos.AsNoTracking() on l.MaMon equals m.MaMon
            where id == null || s.MaSan == id
            orderby s.TenSan
            select new
            {
                s.MaSan,
                s.TenSan,
                l.MaLoaiSan,
                m.MaMon,
                m.TenMon,
                l.TenLoaiSan,
                l.SoNguoi,
                l.KichThuoc,
                s.DiaChi,
                s.MoTa,
                s.TrangThaiVanHanh
            }).ToListAsync(ct);

        if (courts.Count == 0) return [];
        var courtTypes = courts.Select(c => c.MaLoaiSan).Distinct().ToArray();
        var prices = await db.BangGiaSans.AsNoTracking().Where(g => courtTypes.Contains(g.MaLoaiSan))
            .Where(g => g.HieuLucTu <= today && (g.HieuLucDen == null || g.HieuLucDen >= today))
            .OrderBy(g => g.LoaiNgay == "THUONG" ? 0 : g.LoaiNgay == "CUOI_TUAN" ? 1 : 2)
            .ThenBy(g => g.GioBatDau)
            .ToListAsync(ct);

        var priceLookup = prices.GroupBy(g => g.MaLoaiSan).ToDictionary(g => g.Key, g => g.ToList());

        return courts.Select(c =>
        {
            var tiers = priceLookup.TryGetValue(c.MaLoaiSan, out var list)
                ? list.Select(g => new CourtPriceTierDto(
                    g.LoaiNgay,
                    FormatPriceLabel(g.LoaiNgay, g.GioBatDau, g.GioKetThuc),
                    g.GioBatDau,
                    g.GioKetThuc,
                    g.DonGiaGio)).ToList()
                : [];

            var maxPlayers = c.SoNguoi * 2;
            return new CourtDetailDto(
                c.MaSan,
                c.TenSan,
                c.MaMon,
                c.TenMon,
                c.TenLoaiSan,
                maxPlayers,
                c.DiaChi,
                c.MoTa,
                c.TrangThaiVanHanh,
                tiers, c.MaLoaiSan, c.SoNguoi, c.KichThuoc);
        }).ToList();
    }

    public async Task<CourtAvailabilityDto> GetCourtAvailability(string courtId, string? date, CancellationToken ct)
    {
        var targetDate = DateOnly.TryParse(date, out var parsed)
            ? parsed
            : DateOnly.FromDateTime(await DbNow(ct));

        var courtStatus = await db.ReceptionCourts.AsNoTracking()
            .Where(c => c.MaSan == courtId)
            .Select(c => c.TrangThaiVanHanh)
            .SingleOrDefaultAsync(ct);
        if (courtStatus is null)
            throw new AuthError(404, "COURT_NOT_FOUND", "Không tìm thấy sân.");

        var dayStart = targetDate.ToDateTime(TimeOnly.MinValue);
        var dayEnd = dayStart.AddDays(1);
        var cancelledStates = new[] { "HUY_HOAN_COC", "HUY_MAT_COC", "TU_DONG_HUY", "DA_HUY", "HET_HAN" };

        var bookings = await db.ReceptionBookings.AsNoTracking()
            .Where(b => b.MaSan == courtId
                && b.BatDauDat < dayEnd
                && b.KetThucDat > dayStart
                && !cancelledStates.Contains(b.TrangThaiHienThi)
                && !cancelledStates.Contains(b.TrangThai))
            .Select(b => new { b.BatDauDat, b.KetThucDat })
            .ToListAsync(ct);

        var bookedHours = new SortedSet<int>();
        foreach (var b in bookings)
        {
            var startHour = Math.Max(5, b.BatDauDat.Date < dayStart ? 5 : b.BatDauDat.Hour);
            var endHour = b.KetThucDat.Date > dayStart ? 22 : b.KetThucDat.Hour + (b.KetThucDat.TimeOfDay.Ticks % TimeSpan.TicksPerHour != 0 ? 1 : 0);
            for (var h = startHour; h < Math.Min(22, endHour); h++)
                bookedHours.Add(h);
        }

        return new CourtAvailabilityDto(courtId, targetDate.ToString("yyyy-MM-dd"), bookedHours.ToList(), courtStatus == "SAN_SANG");
    }

    // 2. Hồ sơ khách hàng
    public async Task<CustomerProfileDto> GetProfile(string accountId, CancellationToken ct)
    {
        var kh = await RequireCustomer(accountId, ct);
        var now = await DbNow(ct);
        var activeStates = new[] { "CHO_COC", "DA_XAC_NHAN" };

        var bookings = await db.ReceptionBookings.AsNoTracking()
            .Where(b => b.MaKH == kh.MaKH)
            .Select(b => new { b.TrangThaiHienThi, b.BatDauDat })
            .ToListAsync(ct);

        var totalBookings = bookings.Count;
        var upcomingBookings = bookings.Count(b => activeStates.Contains(b.TrangThaiHienThi) && b.BatDauDat > now);

        var matchedCount = await db.ThanhVienTrans.AsNoTracking()
            .CountAsync(m => m.MaKH == kh.MaKH, ct);

        var unreadNotifications = await db.Notifications.AsNoTracking()
            .CountAsync(n => n.MaTaiKhoanNhan == accountId && n.ThoiDiemDoc == null, ct);

        var maskedCccd = string.IsNullOrWhiteSpace(kh.SoCCCD) || kh.SoCCCD.Trim().Length < 4
            ? null
            : $"•••• •••• {kh.SoCCCD.Trim()[^4..]}";

        return new CustomerProfileDto(
            accountId,
            kh.MaKH,
            kh.HoTen,
            kh.SoDienThoai,
            kh.Email,
            kh.DiaChi,
            maskedCccd,
            kh.TrangThaiVNeID ?? "CHUA_LIEN_KET",
            kh.TrinhDo ?? "Trung bình",
            totalBookings,
            upcomingBookings,
            matchedCount,
            unreadNotifications);
    }

    public async Task<CustomerProfileDto> UpdateProfile(
        string accountId, UpdateCustomerProfileRequest request, CancellationToken ct)
    {
        var kh = await RequireCustomer(accountId, ct);

        if (!string.IsNullOrWhiteSpace(request.HoTen))
        {
            var name = request.HoTen.Trim();
            if (name.Length < 2 || name.Length > 80)
                throw new AuthError(400, "INVALID_NAME", "Họ tên phải từ 2 đến 80 ký tự.");
            kh.HoTen = name;
        }

        if (request.Email is not null)
            kh.Email = AuthService.NormalizeEmail(request.Email);

        if (request.DiaChi is not null)
        {
            var addr = request.DiaChi.Trim();
            kh.DiaChi = string.IsNullOrEmpty(addr) ? null : addr;
        }

        if (!string.IsNullOrWhiteSpace(request.SoCCCD))
        {
            var cccd = request.SoCCCD.Trim();
            if (!cccd.Contains('•'))
            {
                if (cccd.Length != 12 || !cccd.All(char.IsDigit))
                    throw new AuthError(400, "INVALID_CCCD", "Số CCCD phải gồm đúng 12 chữ số.");
                kh.SoCCCD = cccd;
            }
        }

        if (!string.IsNullOrWhiteSpace(request.TrinhDo))
        {
            if (!ValidLevels.Contains(request.TrinhDo))
                throw new AuthError(400, "INVALID_LEVEL", "Trình độ không hợp lệ.");
            kh.TrinhDo = request.TrinhDo;
        }

        await db.SaveChangesAsync(ct);
        return await GetProfile(accountId, ct);
    }

    // 3. Tạo trận & Tìm trận (TRAN_GHEP)
    public async Task<List<OpenMatchItemDto>> GetOpenMatches(
        string? accountId, string? mode, string? sport, bool todayOnly, CancellationToken ct, string? sportId = null)
    {
        string? currentKh = null;
        if (!string.IsNullOrEmpty(accountId))
        {
            currentKh = await db.KhachHang.AsNoTracking()
                .Where(k => k.MaTaiKhoan == accountId)
                .Select(k => k.MaKH)
                .FirstOrDefaultAsync(ct);
        }

        var today = (await DbNow(ct)).Date;
        var tomorrow = today.AddDays(1);

        var query = from t in db.TranGheps.AsNoTracking()
                    join s in db.Sans.AsNoTracking() on t.MaSan equals s.MaSan
                    join l in db.LoaiSans.AsNoTracking() on s.MaLoaiSan equals l.MaLoaiSan
                    join m in db.MonTheThaos.AsNoTracking() on l.MaMon equals m.MaMon
                    where t.TrangThai == "DANG_MO" || t.TrangThai == "DA_DU"
                    select new { t, s.TenSan, m.MaMon, m.TenMon };

        if (!string.IsNullOrWhiteSpace(mode))
            query = query.Where(x => x.t.LoaiTran == mode);

        if (!string.IsNullOrWhiteSpace(sportId))
            query = query.Where(x => x.MaMon == sportId);
        else if (!string.IsNullOrWhiteSpace(sport))
            query = query.Where(x => x.TenMon.Contains(sport));

        if (todayOnly)
            query = query.Where(x => x.t.BatDau >= today && x.t.BatDau < tomorrow);

        var rows = await query.OrderBy(x => x.t.BatDau).ToListAsync(ct);
        var matchIds = rows.Select(r => r.t.MaTran).ToList();

        var joinedSet = currentKh is null
            ? new HashSet<string>()
            : (await db.ThanhVienTrans.AsNoTracking()
                .Where(m => m.MaKH == currentKh && matchIds.Contains(m.MaTran))
                .Select(m => m.MaTran)
                .ToListAsync(ct)).ToHashSet();

        return rows.Select(r =>
        {
            var perPerson = r.t.SoNguoiToiDa > 0
                ? Math.Round(r.t.TienSan / r.t.SoNguoiToiDa, 0)
                : r.t.TienSan;

            return new OpenMatchItemDto(
                r.t.MaTran,
                r.t.MaDatSan,
                r.t.MaSan,
                r.TenSan,
                r.MaMon,
                r.TenMon,
                r.t.LoaiTran,
                r.t.TrinhDo,
                r.t.SoNguoiHienTai,
                r.t.SoNguoiToiDa,
                r.t.TienSan,
                perPerson,
                r.t.HienThiGanDay,
                r.t.KhoangCachKm,
                r.t.BatDau,
                r.t.KetThuc,
                r.t.TrangThai,
                joinedSet.Contains(r.t.MaTran),
                r.t.MaKHChuTran == currentKh);
        }).ToList();
    }

    public async Task<OpenMatchItemDto> CreateOpenMatch(
        string accountId, CreateOpenMatchRequest request, CancellationToken ct)
    {
        var kh = await RequireCustomer(accountId, ct);
        var mode = request.LoaiTran == "BAT_DOI" ? "BAT_DOI" : "TIM_BAN_CHOI";
        var level = ValidLevels.Contains(request.TrinhDo) ? request.TrinhDo! : (kh.TrinhDo ?? "Trung bình");
        if (request.SoNguoiCanThem is < 1 or > 18)
            throw new AuthError(400, "INVALID_PLAYERS", "Số người cần thêm phải từ 1 đến 18.");

        ReceptionBookingView? booking = null;
        if (!string.IsNullOrWhiteSpace(request.MaDatSan))
        {
            booking = await db.ReceptionBookings.AsNoTracking()
                .FirstOrDefaultAsync(b => b.MaDatSan == request.MaDatSan && b.MaKH == kh.MaKH, ct);
        }
        else if (string.IsNullOrWhiteSpace(request.MaSan))
        {
            booking = await db.ReceptionBookings.AsNoTracking()
                .Where(b => b.MaKH == kh.MaKH && b.TrangThaiHienThi != "DA_HUY" && b.TrangThaiHienThi != "TU_DONG_HUY")
                .OrderByDescending(b => b.BatDauDat)
                .FirstOrDefaultAsync(ct);
        }

        string maSan;
        DateTime start;
        DateTime end;
        decimal tienSan;

        if (booking is not null)
        {
            maSan = booking.MaSan;
            start = booking.BatDauDat;
            end = booking.KetThucDat;
            tienSan = booking.TienSanDaChot;
        }
        else
        {
            if (!string.IsNullOrWhiteSpace(request.MaDatSan))
                throw new AuthError(404, "BOOKING_NOT_FOUND", "Không tìm thấy phiếu đặt sân của bạn.");
            if (string.IsNullOrWhiteSpace(request.MaSan))
                throw new AuthError(400, "COURT_REQUIRED", "Chọn sân hoặc phiếu đặt trước khi tạo trận.");
            maSan = request.MaSan;
            start = clock.GetLocalNow().DateTime.Date.AddDays(1).AddHours(17);
            end = start.AddHours(2);
            var price = await db.Database.SqlQuery<decimal?>($"""
                SELECT s.TienSan AS [Value] FROM dbo.func_TimSanTrong(NULL, {start}, {end}) s
                WHERE s.MaSan = {maSan}
                """).SingleOrDefaultAsync(ct);
            tienSan = price ?? throw new AuthError(409, "COURT_UNAVAILABLE", "Sân đã chọn không còn trống hoặc chưa có giá.");
        }

        const int hostCount = 2;
        var entity = new TranGhepRow
        {
            MaTran = "TG_" + Guid.NewGuid().ToString("N")[..12].ToUpperInvariant(),
            MaDatSan = booking?.MaDatSan,
            MaKHChuTran = kh.MaKH,
            MaSan = maSan,
            LoaiTran = mode,
            TrinhDo = level,
            SoNguoiHienTai = hostCount,
            SoNguoiToiDa = hostCount + request.SoNguoiCanThem,
            TienSan = tienSan,
            HienThiGanDay = request.HienThiGanDay,
            KhoangCachKm = 1.0m,
            BatDau = start,
            KetThuc = end,
            TrangThai = "DANG_MO",
            NgayTao = clock.GetLocalNow().DateTime
        };

        db.TranGheps.Add(entity);
        await db.SaveChangesAsync(ct);

        db.ThanhVienTrans.Add(new ThanhVienTranRow
        {
            MaThanhVien = "TV_" + Guid.NewGuid().ToString("N")[..12].ToUpperInvariant(),
            MaTran = entity.MaTran,
            MaKH = kh.MaKH,
            VaiTro = "CHU_TRAN",
            ThoiDiemThamGia = clock.GetLocalNow().DateTime
        });

        await db.SaveChangesAsync(ct);
        var list = await GetOpenMatches(accountId, null, null, false, ct);
        return list.First(m => m.MaTran == entity.MaTran);
    }

    public async Task<OpenMatchItemDto> JoinOpenMatch(string accountId, string matchId, CancellationToken ct)
    {
        var kh = await RequireCustomer(accountId, ct);
        var match = await db.TranGheps.FirstOrDefaultAsync(t => t.MaTran == matchId, ct);
        if (match is null) throw new AuthError(404, "MATCH_NOT_FOUND", "Không tìm thấy trận.");
        if (match.TrangThai != "DANG_MO") throw new AuthError(409, "MATCH_CLOSED", "Trận đã đủ người hoặc đã đóng.");

        var alreadyJoined = await db.ThanhVienTrans.AnyAsync(m => m.MaTran == matchId && m.MaKH == kh.MaKH, ct);
        if (alreadyJoined) throw new AuthError(409, "ALREADY_JOINED", "Bạn đã tham gia trận này rồi.");

        if (match.SoNguoiHienTai >= match.SoNguoiToiDa)
            throw new AuthError(409, "MATCH_FULL", "Trận đã đủ số người.");

        db.ThanhVienTrans.Add(new ThanhVienTranRow
        {
            MaThanhVien = "TV_" + Guid.NewGuid().ToString("N")[..12].ToUpperInvariant(),
            MaTran = match.MaTran,
            MaKH = kh.MaKH,
            VaiTro = "THANH_VIEN",
            ThoiDiemThamGia = clock.GetLocalNow().DateTime
        });

        match.SoNguoiHienTai += 1;
        if (match.SoNguoiHienTai >= match.SoNguoiToiDa)
            match.TrangThai = "DA_DU";

        await db.SaveChangesAsync(ct);
        var list = await GetOpenMatches(accountId, null, null, false, ct);
        return list.First(m => m.MaTran == matchId);
    }

    // 4. Chia tiền nhóm (CHIA_TIEN_NHOM)
    public async Task<List<SplitBillDto>> GetSplitBills(string accountId, CancellationToken ct)
    {
        var kh = await RequireCustomer(accountId, ct);
        var bills = await db.ChiaTienNhoms.AsNoTracking()
            .Where(b => b.MaKHChuNhom == kh.MaKH || b.MaChiaTien == "CT_SAMPLE_01")
            .OrderByDescending(b => b.NgayTao)
            .ToListAsync(ct);

        var ids = bills.Select(b => b.MaChiaTien).ToList();
        var members = await db.ChiaTienThanhViens.AsNoTracking()
            .Where(m => ids.Contains(m.MaChiaTien))
            .OrderByDescending(m => m.LaBanThan)
            .ThenBy(m => m.MaChiTiet)
            .ToListAsync(ct);

        var memberMap = members.GroupBy(m => m.MaChiaTien).ToDictionary(g => g.Key, g => g.ToList());

        return bills.Select(b =>
        {
            var list = memberMap.TryGetValue(b.MaChiaTien, out var m) ? m : [];
            var paidCount = list.Count(x => x.DaThanhToan);
            var collected = paidCount * b.TienMoiNguoi;

            return new SplitBillDto(
                b.MaChiaTien,
                b.MaDatSan,
                b.TieuDe,
                b.TongTien,
                b.TongSoNguoi,
                b.TienMoiNguoi,
                collected,
                paidCount,
                b.LinkThanhToan,
                list.Select(x => new SplitBillMemberDto(
                    x.MaChiTiet,
                    x.TenHienThi,
                    x.ChuCaiDau,
                    x.MauAvatar,
                    x.DaThanhToan,
                    x.LaBanThan,
                    x.ThoiDiemThanhToan,
                    x.LanNhacCuoi)).ToList());
        }).ToList();
    }

    public async Task<SplitBillDto> RemindSplitMember(
        string accountId, string splitBillId, string memberId, CancellationToken ct)
    {
        await RequireCustomer(accountId, ct);
        var member = await db.ChiaTienThanhViens
            .FirstOrDefaultAsync(m => m.MaChiaTien == splitBillId && m.MaChiTiet == memberId, ct);
        if (member is null) throw new AuthError(404, "MEMBER_NOT_FOUND", "Không tìm thấy thành viên.");
        if (member.DaThanhToan) throw new AuthError(409, "ALREADY_PAID", "Thành viên này đã thanh toán.");

        member.LanNhacCuoi = clock.GetLocalNow().DateTime;
        var bill = await db.ChiaTienNhoms.AsNoTracking()
            .FirstOrDefaultAsync(b => b.MaChiaTien == splitBillId, ct);
        var billTitle = bill?.TieuDe ?? "nhóm";
        var shareText = bill is not null ? $"{bill.TienMoiNguoi:N0}đ" : "";

        db.Notifications.Add(new NotificationRow
        {
            MaThongBao = "TB_" + Guid.NewGuid().ToString("N")[..12].ToUpperInvariant(),
            MaTaiKhoanNhan = accountId,
            NoiDung = $"Đã gửi lời nhắc thanh toán {shareText} tới {member.TenHienThi} ({billTitle}).",
            ThoiDiemGui = clock.GetLocalNow().DateTime,
            ThoiDiemDoc = null,
            LoaiSuKien = "NHAC_CHIA_TIEN",
            MaDoiTuong = null
        });
        await db.SaveChangesAsync(ct);

        var bills = await GetSplitBills(accountId, ct);
        return bills.First(b => b.MaChiaTien == splitBillId);
    }

    private static string FormatPriceLabel(string loaiNgay, TimeSpan start, TimeSpan end)
    {
        var timeRange = $"{start:hh\\:mm} – {end:hh\\:mm}";
        return loaiNgay switch
        {
            "CUOI_TUAN" => $"Cuối tuần {timeRange}",
            "LE" => $"Ngày lễ {timeRange}",
            _ => $"{timeRange} (T2–T6)"
        };
    }
}
