using System.Text;
using Microsoft.AspNetCore.Identity;
using Microsoft.EntityFrameworkCore;
using VaoSan.API.Data;

namespace VaoSan.API.Services;

internal static class TestPasswordReset
{
    public static async Task<int> Run(IServiceProvider services, IWebHostEnvironment env, string accountId)
    {
        if (!env.IsDevelopment() || Console.IsInputRedirected)
        {
            Console.Error.WriteLine("Lệnh này cần môi trường Development và terminal tương tác.");
            return 1;
        }
        await using var scope = services.CreateAsyncScope();
        var db = scope.ServiceProvider.GetRequiredService<VaoSanDbContext>();
        try
        {
            var account = await db.TaiKhoan.AsNoTracking().SingleOrDefaultAsync(a => a.MaTaiKhoan == accountId);
            if (account is null)
            {
                Console.Error.WriteLine("Không tìm thấy mã tài khoản được chọn.");
                return 1;
            }
            Console.Write($"Nhập lại mã {account.MaTaiKhoan} để xác nhận đặt mật khẩu cho tài khoản kiểm thử: ");
            if (Console.ReadLine() != account.MaTaiKhoan) return 1;
            var password = ReadPassword("Mật khẩu mới (8–64 ký tự): ");
            if (password.Length is < 8 or > 64 || password != ReadPassword("Nhập lại mật khẩu: "))
            {
                Console.Error.WriteLine("Mật khẩu không hợp lệ hoặc không trùng khớp.");
                return 1;
            }
            var hash = scope.ServiceProvider.GetRequiredService<IPasswordHasher<TaiKhoan>>().HashPassword(account, password);
            var rows = await db.Database.ExecuteSqlInterpolatedAsync($"""
                UPDATE dbo.TAI_KHOAN SET MatKhauHash = {hash}
                WHERE MaTaiKhoan = {account.MaTaiKhoan}
                  AND CONVERT(varbinary(255), MatKhauHash) =
                      CONVERT(varbinary(255), CONVERT(varchar(255), {account.MatKhauHash}));
                """);
            if (rows != 1)
            {
                Console.Error.WriteLine("Tài khoản vừa thay đổi. Hãy thử lại.");
                return 1;
            }
            Console.WriteLine("Đã đổi mật khẩu cho tài khoản kiểm thử được chọn.");
            return 0;
        }
        catch (Microsoft.Data.SqlClient.SqlException ex)
        {
            Console.Error.WriteLine($"SQL Error {ex.Number}: {ex.Message}");
            Console.Error.WriteLine("Không thể truy cập database hoặc cập nhật tài khoản kiểm thử.");
            return 1;
        }
    }

    private static string ReadPassword(string prompt)
    {
        Console.Write(prompt);
        var value = new StringBuilder();
        ConsoleKeyInfo key;
        while ((key = Console.ReadKey(intercept: true)).Key != ConsoleKey.Enter)
        {
            if (key.Key == ConsoleKey.Backspace && value.Length > 0) value.Length--;
            else if (!char.IsControl(key.KeyChar)) value.Append(key.KeyChar);
        }
        Console.WriteLine();
        return value.ToString();
    }
}
