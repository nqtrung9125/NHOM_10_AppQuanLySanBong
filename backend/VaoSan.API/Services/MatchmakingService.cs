using System.Data;
using Microsoft.Data.SqlClient;
using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;
using VaoSan.API.DTOs;

namespace VaoSan.API.Services;

public sealed class MatchmakingService(VaoSanDbContext db, ReceptionService reception)
{
    private IQueryable<MatchRequestItem> Waiting => db.Database.SqlQueryRaw<MatchRequestItem>("""
        SELECT y.MaYeuCau, y.HoTen, y.MaMon, m.TenMon, y.BatDauRanh, y.KetThucRanh,
            CONVERT(int,y.TrinhDo) AS TrinhDo, CONVERT(int,y.SoNguoi) AS SoNguoi, y.GhiChu, y.NgayTao,
            'CHO_GHEP' AS TrangThai, CONVERT(bit,0) AS DaHetGio
        FROM dbo.v_YeuCauCapKeoCho y JOIN dbo.MON_THE_THAO m ON m.MaMon = y.MaMon
        """);

    private IQueryable<MatchRequestItem> ForCustomer(string customer) => db.Database.SqlQuery<MatchRequestItem>($"""
        SELECT y.MaYeuCau, k.HoTen, y.MaMon, m.TenMon, y.BatDauRanh, y.KetThucRanh,
            CONVERT(int,y.TrinhDo) AS TrinhDo, CONVERT(int,y.SoNguoi) AS SoNguoi, y.GhiChu, y.NgayTao, y.TrangThai,
            CONVERT(bit,CASE WHEN y.KetThucRanh <= SYSDATETIME() THEN 1 ELSE 0 END) AS DaHetGio
        FROM dbo.YEU_CAU_CAP_KEO y JOIN dbo.KHACH_HANG k ON k.MaKH = y.MaKH
        JOIN dbo.MON_THE_THAO m ON m.MaMon = y.MaMon
        WHERE y.MaKH = CONVERT(varchar(20), {customer})
        """);

    private IQueryable<MatchProposalItem> Proposals(string? customer) => db.Database.SqlQuery<MatchProposalItem>($"""
        SELECT v.MaDeXuat, v.MaYeuCauA, v.MaYeuCauB, a.HoTen AS HoTenA, b.HoTen AS HoTenB,
            m.TenMon, v.MaSan, s.TenSan, v.BatDau, v.KetThuc, v.NgayTao, v.GhiChu,
            v.DongYA, v.DongYB, v.PhanHoiLucA, v.PhanHoiLucB, v.TrangThai, v.TrangThaiHienThi,
            v.MaDatSan, v.HanGiuCho, p.TienSanDaChot, p.TienCocYeuCau,
            g.TienSan AS TienSanDuKien, CONVERT(decimal(12,0), ROUND(g.TienSan * 0.30, 0)) AS TienCocDuKien,
            CASE WHEN v.MaKHA = CAST({customer} AS varchar(20)) THEN 'A'
                 WHEN v.MaKHB = CAST({customer} AS varchar(20)) THEN 'B' END AS BenCuaToi
        FROM dbo.v_DeXuatCapKeo v
        JOIN dbo.KHACH_HANG a ON a.MaKH = v.MaKHA
        JOIN dbo.KHACH_HANG b ON b.MaKH = v.MaKHB
        JOIN dbo.MON_THE_THAO m ON m.MaMon = v.MaMon
        JOIN dbo.SAN s ON s.MaSan = v.MaSan
        LEFT JOIN dbo.PHIEU_DAT_SAN p ON p.MaDatSan = v.MaDatSan
        OUTER APPLY (
            SELECT price.TienSan FROM dbo.func_TienSan(v.MaSan, v.BatDau, v.KetThuc) price
            WHERE v.TrangThaiHienThi = 'CHO_PHAN_HOI'
        ) g
        WHERE CAST({customer} AS varchar(20)) IS NULL OR v.MaKHA = CAST({customer} AS varchar(20))
            OR v.MaKHB = CAST({customer} AS varchar(20))
        """);

    public async Task<ReceptionPage<MatchRequestItem>> Requests(string account, string? q, string? sport,
        DateOnly? day, int page, int size, CancellationToken ct)
    {
        await reception.ActiveEmployee(account, ct);
        var query = Waiting;
        var term = ReceptionLookupService.SearchTerm(q);
        if (term.Length != 0)
            query = query.Where(r => r.MaYeuCau.ToUpper().Contains(term) || r.HoTen.ToUpper().Contains(term));
        if (sport is not null)
        {
            var code = Id(sport);
            query = query.Where(r => r.MaMon == code);
        }
        if (day is { } date)
        {
            if (date == DateOnly.MaxValue) throw Invalid("Ngày tìm kiếm không hợp lệ.");
            var from = date.ToDateTime(TimeOnly.MinValue);
            var to = from.AddDays(1);
            query = query.Where(r => r.BatDauRanh < to && r.KetThucRanh > from);
        }
        return await ReceptionLookupService.ReadPage(query.OrderBy(r => r.BatDauRanh).ThenBy(r => r.MaYeuCau), page, size, ct);
    }

    public async Task<MatchRequestItem> Request(string account, string id, CancellationToken ct)
    {
        await reception.ActiveEmployee(account, ct);
        return await FindWaiting(Id(id), ct);
    }

    public async Task<ReceptionPage<MatchRequestItem>> Compatible(
        string account, string id, int page, int size, CancellationToken ct)
    {
        await reception.ActiveEmployee(account, ct);
        var first = await FindWaiting(Id(id), ct);
        var now = (await reception.SqlNow(ct)).DateTime;
        var start = first.BatDauRanh > now ? first.BatDauRanh : now;
        var query = db.Database.SqlQuery<MatchRequestItem>($"""
            SELECT b.MaYeuCau, b.HoTen, b.MaMon, m.TenMon, b.BatDauRanh, b.KetThucRanh,
                CONVERT(int,b.TrinhDo) AS TrinhDo, CONVERT(int,b.SoNguoi) AS SoNguoi, b.GhiChu, b.NgayTao,
                'CHO_GHEP' AS TrangThai, CONVERT(bit,0) AS DaHetGio
            FROM dbo.v_YeuCauCapKeoCho b
            JOIN dbo.v_YeuCauCapKeoCho a ON a.MaYeuCau = {first.MaYeuCau}
            JOIN dbo.MON_THE_THAO m ON m.MaMon = b.MaMon
            WHERE a.MaKH <> b.MaKH AND a.MaMon = b.MaMon
                AND b.BatDauRanh < {first.KetThucRanh} AND b.KetThucRanh > {start}
                AND EXISTS (SELECT 1 FROM dbo.SAN s JOIN dbo.LOAI_SAN l ON l.MaLoaiSan = s.MaLoaiSan
                    WHERE l.MaMon = a.MaMon AND s.TrangThaiVanHanh = 'SAN_SANG'
                        AND 2 * CONVERT(int,l.SoNguoi) >= CONVERT(int,a.SoNguoi) + CONVERT(int,b.SoNguoi))
            """);
        return await ReceptionLookupService.ReadPage(query.OrderBy(r => r.BatDauRanh).ThenBy(r => r.MaYeuCau), page, size, ct);
    }

    public async Task<List<MatchCourtQuote>> AvailableCourts(
        string account, string id, string partner, DateTime start, DateTime end, CancellationToken ct)
    {
        await reception.ActiveEmployee(account, ct);
        return await Available(Id(id), Id(partner), start, end).OrderBy(s => s.TenSan).ToListAsync(ct);
    }

    public async Task<MatchProposalItem> CreateProposal(string account, CreateMatchProposal request, CancellationToken ct)
    {
        var first = Id(request.MaYeuCauA);
        var second = Id(request.MaYeuCauB);
        var court = Id(request.MaSan);
        var note = Note(request.GhiChu);
        await using var transaction = await db.Database.BeginTransactionAsync(ct);
        var employee = await reception.ActiveEmployee(account, ct);
        var selected = await Available(first, second, request.BatDau, request.KetThuc)
            .SingleOrDefaultAsync(s => s.MaSan == court, ct)
            ?? throw Conflict("MATCH_SLOT_UNAVAILABLE", "Cặp yêu cầu, sân hoặc khung giờ đã thay đổi. Hãy tìm lại sân.");
        if (selected.TienSan != request.TienSan || selected.TienCoc != request.TienCoc)
            throw Conflict("QUOTE_CHANGED", "Giá hoặc tiền cọc dự kiến đã đổi. Hãy kiểm tra lại.");

        var output = Output("@MaDeXuat");
        await Execute("""
            EXEC dbo.proc_DeXuatCapKeo @MaNV=@MaNV, @MaYeuCauA=@A, @MaYeuCauB=@B, @MaSan=@MaSan,
                @BatDau=@BatDau, @KetThuc=@KetThuc, @MaDeXuat=@MaDeXuat OUTPUT, @GhiChu=@GhiChu
            """, ct, Code("@MaNV", employee), Code("@A", first), Code("@B", second), Code("@MaSan", court),
            DateParam("@BatDau", request.BatDau), DateParam("@KetThuc", request.KetThuc), output, NoteParam(note));
        var proposal = await FindProposal(OutputId(output), null, ct);
        await transaction.CommitAsync(ct);
        return proposal;
    }

    public async Task<ReceptionPage<MatchProposalItem>> StaffProposals(
        string account, int page, int size, CancellationToken ct)
    {
        await reception.ActiveEmployee(account, ct);
        return await ProposalPage(null, page, size, ct);
    }

    public async Task<MatchProposalItem> StaffProposal(string account, string id, CancellationToken ct)
    {
        await reception.ActiveEmployee(account, ct);
        return await FindProposal(Id(id), null, ct);
    }

    public async Task<MatchProposalItem> Cancel(string account, string id, CancellationToken ct)
    {
        var code = Id(id);
        var employee = await reception.ActiveEmployee(account, ct);
        await Execute("EXEC dbo.proc_HuyDeXuatCapKeo @MaDeXuat=@Id, @MaNV=@MaNV",
            ct, Code("@Id", code), Code("@MaNV", employee));
        return await FindProposal(code, null, ct);
    }

    public async Task<ReceptionPage<MatchRequestItem>> MyRequests(string account, int page, int size, CancellationToken ct) =>
        await ReceptionLookupService.ReadPage(ForCustomer(await Customer(account, ct))
            .OrderByDescending(r => r.NgayTao).ThenBy(r => r.MaYeuCau), page, size, ct);

    public async Task<MatchRequestItem> CreateRequest(string account, CreateMatchRequest request, CancellationToken ct)
    {
        var sport = Id(request.MaMon);
        var note = Note(request.GhiChu);
        CheckWindow(request.BatDauRanh, request.KetThucRanh);
        if (request.TrinhDo is < 1 or > 5 || request.SoNguoi is < 1 or > 255)
            throw Invalid("Trình độ từ 1 đến 5 và số người từ 1 đến 255.");
        var customer = await Customer(account, ct);
        var output = Output("@MaYeuCau");
        await Execute("""
            EXEC dbo.proc_TaoYeuCauCapKeo @MaKH=@MaKH, @MaMon=@MaMon, @BatDauRanh=@BatDau, @KetThucRanh=@KetThuc,
                @TrinhDo=@TrinhDo, @SoNguoi=@SoNguoi, @MaYeuCau=@MaYeuCau OUTPUT, @GhiChu=@GhiChu
            """, ct, Code("@MaKH", customer), Code("@MaMon", sport), DateParam("@BatDau", request.BatDauRanh),
            DateParam("@KetThuc", request.KetThucRanh), new SqlParameter("@TrinhDo", SqlDbType.TinyInt) { Value = (byte)request.TrinhDo },
            new SqlParameter("@SoNguoi", SqlDbType.TinyInt) { Value = (byte)request.SoNguoi }, output, NoteParam(note));
        var id = OutputId(output);
        return await ForCustomer(customer).SingleAsync(r => r.MaYeuCau == id, ct);
    }

    public async Task<MatchRequestItem> Withdraw(string account, string id, CancellationToken ct)
    {
        var code = Id(id);
        var customer = await Customer(account, ct);
        await Execute("EXEC dbo.proc_RutYeuCauCapKeo @MaYeuCau=@Id, @MaKH=@MaKH", ct, Code("@Id", code), Code("@MaKH", customer));
        return await ForCustomer(customer).SingleAsync(r => r.MaYeuCau == code, ct);
    }

    public async Task<ReceptionPage<MatchProposalItem>> MyProposals(string account, int page, int size, CancellationToken ct) =>
        await ProposalPage(await Customer(account, ct), page, size, ct);

    public async Task<int> MyConfirmedCount(string account, CancellationToken ct) =>
        await Proposals(await Customer(account, ct)).CountAsync(p => p.TrangThai == "DA_CHOT", ct);

    public async Task<MatchProposalItem> Respond(string account, string id, MatchResponse response, CancellationToken ct)
    {
        var code = Id(id);
        var accepted = response.DongY ?? throw Invalid("Chọn đồng ý hoặc từ chối.");
        await using var transaction = await db.Database.BeginTransactionAsync(ct);
        var customer = await Customer(account, ct);
        await db.Database.ExecuteSqlInterpolatedAsync($"""
            DECLARE @Locked varchar(20);
            SELECT @Locked = MaDeXuat FROM dbo.DE_XUAT_CAP_KEO WITH (UPDLOCK,HOLDLOCK)
            WHERE MaDeXuat = CONVERT(varchar(20), {code})
            """, ct);
        var proposal = await FindProposal(code, customer, ct);
        var mine = proposal.BenCuaToi == "A" ? proposal.DongYA : proposal.DongYB;
        if (mine == accepted)
        {
            await transaction.CommitAsync(ct);
            return proposal;
        }
        if (proposal.TrangThaiHienThi != "CHO_PHAN_HOI" || mine is not null)
            throw Conflict("MATCH_NOT_PENDING", "Đề xuất hết giờ, đã phản hồi hoặc đã được xử lý.");
        if (accepted && !await PairCanConfirm(code, ct))
            throw Conflict("MATCH_PAIR_CHANGED", "Hai nhóm hoặc sức chứa sân đã thay đổi. Hãy liên hệ lễ tân để chọn lại.");

        await Execute("""
            EXEC dbo.proc_PhanHoiCapKeo @MaDeXuat=@Id, @MaKH=@MaKH, @DongY=@DongY, @MaDatSan=@MaDatSan OUTPUT
            """, ct, Code("@Id", code), Code("@MaKH", customer),
            new SqlParameter("@DongY", SqlDbType.Bit) { Value = accepted }, Output("@MaDatSan"));
        var updated = await FindProposal(code, customer, ct);
        await transaction.CommitAsync(ct);
        return updated;
    }

    private IQueryable<MatchCourtQuote> Available(string first, string second, DateTime start, DateTime end)
    {
        CheckWindow(start, end);
        if (start.Date != end.Date) throw Invalid("Chọn khung giờ chơi trong cùng ngày.");
        if (string.Equals(first, second, StringComparison.OrdinalIgnoreCase)) throw Invalid("Chọn hai yêu cầu khác nhau.");
        return db.Database.SqlQuery<MatchCourtQuote>($"""
            SELECT s.MaSan, s.TenSan, 2 * CONVERT(int,s.SoNguoi) AS SucChua, s.TienSan,
                CONVERT(decimal(12,0), ROUND(s.TienSan * 0.30, 0)) AS TienCoc
            FROM dbo.v_YeuCauCapKeoCho a
            JOIN dbo.v_YeuCauCapKeoCho b ON b.MaYeuCau = {second} AND b.MaKH <> a.MaKH AND b.MaMon = a.MaMon
            CROSS APPLY dbo.func_TimSanTrong(a.MaMon, {start}, {end}) s
            WHERE a.MaYeuCau = {first} AND a.BatDauRanh <= {start} AND b.BatDauRanh <= {start}
                AND a.KetThucRanh >= {end} AND b.KetThucRanh >= {end}
                AND CONVERT(int,a.SoNguoi) + CONVERT(int,b.SoNguoi) <= 2 * CONVERT(int,s.SoNguoi)
            """);
    }

    private Task<bool> PairCanConfirm(string id, CancellationToken ct) => db.Database.SqlQuery<bool>($"""
        SELECT CONVERT(bit,CASE WHEN EXISTS (
            SELECT 1 FROM dbo.DE_XUAT_CAP_KEO d
            JOIN dbo.YEU_CAU_CAP_KEO a WITH (HOLDLOCK) ON a.MaYeuCau = d.MaYeuCauA
            JOIN dbo.YEU_CAU_CAP_KEO b WITH (HOLDLOCK) ON b.MaYeuCau = d.MaYeuCauB
            JOIN dbo.KHACH_HANG ka WITH (HOLDLOCK) ON ka.MaKH = a.MaKH
            JOIN dbo.KHACH_HANG kb WITH (HOLDLOCK) ON kb.MaKH = b.MaKH
            JOIN dbo.TAI_KHOAN ta WITH (HOLDLOCK) ON ta.MaTaiKhoan = ka.MaTaiKhoan
            JOIN dbo.TAI_KHOAN tb WITH (HOLDLOCK) ON tb.MaTaiKhoan = kb.MaTaiKhoan
            JOIN dbo.SAN s WITH (UPDLOCK,HOLDLOCK) ON s.MaSan = d.MaSan
            JOIN dbo.LOAI_SAN l WITH (HOLDLOCK) ON l.MaLoaiSan = s.MaLoaiSan
            WHERE d.MaDeXuat = {id} AND a.TrangThai = 'CHO_PHAN_HOI' AND b.TrangThai = 'CHO_PHAN_HOI'
                AND a.MaKH <> b.MaKH AND a.MaMon = l.MaMon AND b.MaMon = l.MaMon
                AND ta.VaiTro = 'KHACH' AND tb.VaiTro = 'KHACH' AND ta.TrangThai = 'HOAT_DONG' AND tb.TrangThai = 'HOAT_DONG'
                AND a.BatDauRanh <= d.BatDau AND b.BatDauRanh <= d.BatDau
                AND a.KetThucRanh >= d.KetThuc AND b.KetThucRanh >= d.KetThuc
                AND s.TrangThaiVanHanh = 'SAN_SANG' AND CONVERT(int,a.SoNguoi) + CONVERT(int,b.SoNguoi) <= 2 * CONVERT(int,l.SoNguoi)
        ) THEN 1 ELSE 0 END) AS [Value]
        """).SingleAsync(ct);

    private async Task<MatchRequestItem> FindWaiting(string id, CancellationToken ct) =>
        await Waiting.SingleOrDefaultAsync(r => r.MaYeuCau == id, ct)
        ?? throw new AuthError(404, "MATCH_REQUEST_NOT_FOUND", "Yêu cầu không còn chờ ghép hoặc đã hết giờ rảnh.");

    private async Task<MatchProposalItem> FindProposal(string id, string? customer, CancellationToken ct) =>
        await Proposals(customer).SingleOrDefaultAsync(p => p.MaDeXuat == id, ct)
        ?? throw new AuthError(404, "MATCH_PROPOSAL_NOT_FOUND", "Không tìm thấy đề xuất cáp kèo.");

    private Task<ReceptionPage<MatchProposalItem>> ProposalPage(string? customer, int page, int size, CancellationToken ct) =>
        ReceptionLookupService.ReadPage(Proposals(customer).OrderByDescending(p => p.NgayTao).ThenBy(p => p.MaDeXuat), page, size, ct);

    private async Task<string> Customer(string account, CancellationToken ct) =>
        await db.KhachHang.Where(k => k.MaTaiKhoan == account).Select(k => k.MaKH).SingleOrDefaultAsync(ct)
        ?? throw new AuthError(403, "CUSTOMER_REQUIRED", "Tài khoản chưa có hồ sơ khách hàng.");

    private async Task Execute(string sql, CancellationToken ct, params object[] parameters)
    {
        try
        {
            await db.Database.ExecuteSqlRawAsync(sql, parameters, ct);
        }
        catch (SqlException e) when (e.Number is >= 51500 and <= 51516 or 51001 or 51002 or 51101 or 51102 or
            51103 or 51302 or 51303 or 51304 or 1205 or 2601 or 2627)
        {
            throw e.Number switch
            {
                51500 or 51501 or 51503 or 51505 or 51506 or 51512 => Invalid(e.Message),
                51502 or 51507 or 51303 or 51304 => new AuthError(403, "MATCH_ACCESS_DENIED", e.Message),
                51513 or 51514 or 51302 => new AuthError(404, "MATCH_NOT_FOUND", "Không tìm thấy yêu cầu hoặc đề xuất."),
                51002 or 51511 => Conflict("COURT_UNAVAILABLE", "Sân vừa có lượt đặt khác. Phản hồi hoặc đề xuất chưa được ghi nhận."),
                51001 or 51101 or 51102 or 51103 or 51508 or 51509 or 51510 or 51516 =>
                    Conflict("MATCH_SLOT_UNAVAILABLE", e.Message),
                51504 or 51515 => Conflict("MATCH_NOT_PENDING", e.Message),
                _ => Conflict("MATCH_CONFLICT", "Dữ liệu vừa thay đổi. Hãy tải lại trước khi thử lại.")
            };
        }
    }

    private static string Id(string? id) => !string.IsNullOrWhiteSpace(id) && id.Length <= 20
        ? id : throw Invalid("Mã yêu cầu, môn hoặc sân không hợp lệ.");

    private static string? Note(string? note) => note?.Length > 250
        ? throw Invalid("Ghi chú dài tối đa 250 ký tự.") : note?.Trim();

    private static void CheckWindow(DateTime start, DateTime end)
    {
        if (start == default || start >= end || start.Kind != DateTimeKind.Unspecified || end.Kind != DateTimeKind.Unspecified ||
            start.Ticks % TimeSpan.TicksPerSecond != 0 || end.Ticks % TimeSpan.TicksPerSecond != 0)
            throw Invalid("Nhập giờ địa phương của sân theo YYYY-MM-DDTHH:mm:ss.");
    }

    private static SqlParameter Code(string name, string id) => new(name, SqlDbType.VarChar, 20) { Value = id };
    private static SqlParameter Output(string name) => new(name, SqlDbType.VarChar, 20) { Direction = ParameterDirection.Output };
    private static string OutputId(SqlParameter output) => output.Value as string
        ?? throw new InvalidOperationException("Matchmaking procedure did not return an ID.");
    private static SqlParameter DateParam(string name, DateTime time) => new(name, SqlDbType.DateTime2) { Scale = 0, Value = time };
    private static SqlParameter NoteParam(string? note) => new("@GhiChu", SqlDbType.NVarChar, 250) { Value = (object?)note ?? DBNull.Value };
    private static AuthError Invalid(string message) => new(400, "INVALID_REQUEST", message);
    private static AuthError Conflict(string code, string message) => new(409, code, message);
}
