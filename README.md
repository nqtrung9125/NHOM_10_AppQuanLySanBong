# NHÓM 10 · Ứng dụng quản lý sân thể thao (Vào Sân)

**Vào Sân** là ứng dụng Android kết hợp Backend ASP.NET Core và SQL Server của **Nhóm 10 · lớp 126LTTD03**. Ứng dụng hỗ trợ đặt sân đa môn (bóng đá 5/7/11 người, cầu lông, pickleball, bóng chuyền), giữ chỗ 15 phút, cọc 30%, hoàn cọc trước 12 tiếng, pass sân, chia tiền nhóm, cáp kèo, vận hành quầy lễ tân, báo cáo thu chi quản lý và phân quyền quản trị viên.

- **Thành viên:** Nguyễn Quốc Trung · Phan Ngọc Vinh · Lê Hoàng Vũ
- **Công nghệ:** Kotlin (XML + View Binding + Retrofit + Coroutines) · ASP.NET Core (.NET 10, EF Core, JWT) · SQL Server
- **Liên kết:** [Thiết kế Figma](https://www.figma.com/design/ooh5gKL5IddomP5pHi9GH5/126LTTD03-Nhom10?node-id=0-1) · [Bảng Trello](https://trello.com/b/z8lG79PG/126lttd03-group10) · [GitHub](https://github.com/nqtrung9125/NHOM_10_AppQuanLySanBong)

---

## 1. Yêu cầu môi trường

- **SQL Server 2017+** và `sqlcmd` (hoặc SSMS).
- **.NET SDK 10** (`dotnet --version` >= `10.0`).
- **Android Studio** với **Android SDK 37** (project dùng Gradle Wrapper 9.5.0, AGP 9.3.3, Kotlin 2.2.10).

---

## 2. Hướng dẫn cài đặt & khởi động

### Cách nhanh (1 chạm — chạy trên cả CMD lẫn PowerShell)

Mở **CMD** hoặc **PowerShell** tại thư mục gốc của repo và chạy:

```powershell
powershell -ExecutionPolicy Bypass -File .\setup-local.ps1
dotnet run --project backend/VaoSan.API/VaoSan.API.csproj
```

Script tự nhận diện SQL Server đang chạy (`localhost`, `.\SQLDEV`, `.\SQLEXPRESS`), tạo database `LTTD_Nhom10_VaoSan`, chạy đủ `01` → `09-demo-accounts.sql` và sinh `backend\VaoSan.API\appsettings.Local.json` kèm `Jwt:SigningKey`. Nếu gặp lỗi `error: 26` hoặc `-1` khi chạy Backend, hãy mở **SQL Server Configuration Manager** → bật **TCP/IP** rồi **Restart** dịch vụ SQL Server.

---
    
### Cách cài thủ công (3 bước)

#### Bước 1 · Khởi tạo cơ sở dữ liệu SQL Server

Mở PowerShell tại thư mục gốc của repo. Thay `localhost` bằng tên instance SQL Server trên máy bạn (ví dụ `.\SQLEXPRESS` hoặc `.\SQLDEV`):

```powershell
$sqlServer = "localhost"

# Chỉ chạy file gốc này ở lần cài mới khi chưa có database LTTD_Nhom10_VaoSan
sqlcmd -S $sqlServer -I -E -C -b -f 65001 -i ".\docs\dbQLSanBong_Nhom10_VaoSan.sql"

# Chạy lần lượt 9 script cập nhật & tạo tài khoản demo
@(
    "docs\01-auth-phone.sql",
    "docs\02-reception-shift-swap.sql",
    "docs\03-reception-notifications.sql",
    "docs\04-customer-social-features.sql",
    "docs\05-management-notifications.sql",
    "docs\06-admin-account-security.sql",
    "docs\07-admin-employee-role-security.sql",
    "docs\08-admin-court-type-capacity.sql",
    "docs\09-demo-accounts.sql"
) | ForEach-Object {
    Write-Host "Running $_..." -ForegroundColor Cyan
    sqlcmd -S $sqlServer -I -E -C -b -f 65001 -i $_
}
```

> **Lưu ý:** Luôn giữ cờ **`-I`** (`QUOTED_IDENTIFIER ON`) khi chạy `sqlcmd` để các trigger và filtered index trên bảng `TAI_KHOAN` hoạt động đúng.

---

### Bước 2 · Cấu hình & chạy Backend API (`port 5080`)

Chọn **1 trong 2 cách** cấu hình chuỗi kết nối và khóa JWT (tối thiểu 32 ký tự):

**Cách A · Dùng file cục bộ `appsettings.Local.json` (đã có trong `.gitignore`):**

```powershell
Copy-Item "backend\VaoSan.API\appsettings.Local.example.json" "backend\VaoSan.API\appsettings.Local.json"
```

Mở `backend\VaoSan.API\appsettings.Local.json`, sửa `Server=localhost` theo SQL Server của máy bạn và thay `Jwt:SigningKey` bằng chuỗi ngẫu nhiên >= 32 ký tự.

**Cách B · Dùng `dotnet user-secrets`:**

```powershell
$project = ".\backend\VaoSan.API\VaoSan.API.csproj"
dotnet user-secrets set --project $project "ConnectionStrings:VaoSan" 'Server=localhost;Database=LTTD_Nhom10_VaoSan;Integrated Security=True;Encrypt=True;TrustServerCertificate=True'

$bytes = New-Object byte[] 32
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
dotnet user-secrets set --project $project "Jwt:SigningKey" ([Convert]::ToBase64String($bytes))
```

**Khởi động Backend:**

```powershell
dotnet run --project backend/VaoSan.API/VaoSan.API.csproj
```

Backend mặc định chạy tại **`http://0.0.0.0:5080`** (Swagger UI tại `http://localhost:5080/swagger`, dùng được cho cả Emulator và điện thoại LAN).

---

### Bước 3 · Chạy ứng dụng Android

1. Mở thư mục gốc repo bằng **Android Studio**, chờ Gradle Sync hoàn tất.
2. Bật máy ảo Android (Emulator) và bấm **Run** (`app`). Bản `debug` trỏ sẵn về `http://10.0.2.2:5080/` để kết nối thẳng vào Backend trên máy tính.

**Nếu chạy trên điện thoại thật qua cùng mạng Wi-Fi:**

Tìm IP LAN của máy tính (`ipconfig`, ví dụ `192.168.1.15`), mở cổng `5080` trên Windows Firewall nếu cần và chạy:

```powershell
dotnet run --project backend/VaoSan.API/VaoSan.API.csproj
.\gradlew.bat installDebug -PvaosanApiBaseUrl=http://192.168.1.15:5080/
```

---

## 3. Tài khoản & mật khẩu để Demo

Sau khi chạy `docs\09-demo-accounts.sql`, toàn bộ 5 tài khoản demo bên dưới dùng chung mật khẩu **`VaoSan@123`**:

| Vai trò | Họ tên | Tên tài khoản | SĐT đăng nhập | Mật khẩu |
| --- | --- | --- | --- | --- |
| **Khách vãng lai** | *(Không cần tài khoản)* | — | Bấm *Tiếp tục với tư cách khách* | — |
| **Khách hàng** | Phan Ngọc Vinh | `khach.ngocvinh` | `0900000101` | `VaoSan@123` |
| **Khách hàng** | Lê Hoàng Vũ | `khach.hoangvu` | `0902000002` | `VaoSan@123` |
| **Lễ tân** | Phan Ngọc Vinh | `letan.ngocvinh` | `0901000001` | `VaoSan@123` |
| **Quản lý** | Nguyễn Quốc Trung | `quanly.quoctrung` | `0901000007` | `VaoSan@123` |
| **Quản trị viên** | Nguyễn Quốc Trung | `quantri.quoctrung` | `0909000001` | `VaoSan@123` |

*(Cũng có thể tự bấm **Đăng ký** trên app để tạo thêm tài khoản Khách hàng mới lưu trực tiếp vào SQL Server.)*

### Kịch bản kiểm thử nhanh từng vai trò

1. **Khách vãng lai:** Xem danh sách sân theo môn (Bóng đá, Cầu lông, Pickleball, Bóng chuyền), bảng giá và lịch trống thực tế.
2. **Khách hàng (`0900000101` / `0902000002`):** Đặt sân & thanh toán cọc 30%, xem lịch sử, hủy/dời lịch, đăng tin & nhận pass sân, tạo trận / ghép kèo, nhận thông báo nhắc chia tiền nhóm.
3. **Lễ tân (`0901000001`):** Theo dõi sân đang chơi/sắp tới, giữ sân hộ khách tại quầy, thu cọc, giao sân, gia hạn, ghi dịch vụ/sản phẩm, tất toán hóa đơn, cáp kèo và xin đổi ca.
4. **Quản lý (`0901000007`):** Xem tổng quan doanh thu, duyệt/từ chối hoàn cọc, duyệt đơn đổi ca, quản lý hóa đơn và báo cáo thu chi.
5. **Quản trị viên (`0909000001`):** Quản lý tài khoản, phân quyền nhân viên, thêm/sửa môn thể thao, loại sân, sân, bảng giá và xem nhật ký hệ thống (`Audit Logs`).

---

## 4. Lệnh build & kiểm tra nhanh

```powershell
# Build & kiểm tra bảo mật/OTP Backend
dotnet build backend/VaoSan.API/VaoSan.API.csproj
dotnet run --project backend/VaoSan.AuthChecks/VaoSan.AuthChecks.csproj

# Chạy Unit Test & build APK Debug Android
.\gradlew.bat testDebugUnitTest assembleDebug
```

---

## 5. Cấu trúc thư mục & tài liệu liên quan

```text
├── app/                              # Ứng dụng Android (Kotlin, XML, View Binding, Retrofit)
├── backend/
│   ├── VaoSan.API/                   # Web API ASP.NET Core (.NET 10)
│   └── VaoSan.AuthChecks/            # Kiểm thử OTP & xác thực
└── docs/
    ├── dbQLSanBong_Nhom10_VaoSan.sql # Script khởi tạo CSDL SQL Server (22 bảng, 36 proc, 8 view)
    ├── 01-auth-phone.sql ... 09-demo-accounts.sql # Các script cập nhật schema & dữ liệu demo
    ├── bao-cao-4.md                  # Tài liệu Báo cáo 4 (CSDL & minh chứng kiểm thử)
    ├── dac-ta-chuc-nang-api.md       # Đặc tả chi tiết màn hình & API từng vai trò
    └── kich-ban-demo-bc3.md          # Kịch bản trình bày demo
```

---

## 6. Xử lý lỗi thường gặp khi clone về máy mới

| Lỗi | Nguyên nhân & Cách khắc phục |
| --- | --- |
| `Không tìm thấy ConnectionStrings:VaoSan` / `Jwt:SigningKey` | Chưa tạo `appsettings.Local.json` hoặc chưa set `dotnet user-secrets` (xem Bước 2). |
| `error: 26` / `Error Number: -1` khi chạy Backend | SQL Server chưa chạy, sai tên Server, hoặc SQL Server mới cài đang **tắt TCP/IP** (`.NET` bắt buộc dùng TCP/IP). Mở **SQL Server Configuration Manager** → **Protocols** → bật **TCP/IP** → **Restart** dịch vụ SQL Server. |
| `DATABASE_UNAVAILABLE` (HTTP 503) | Sai tên SQL Server instance trong chuỗi kết nối (thử `localhost`, `.\SQLEXPRESS`, `.\SQLDEV`) hoặc SQL Server service chưa chạy. |
| App Android báo lỗi không kết nối được máy chủ | Quên bật `VaoSan.API` trên cổng `5080`, hoặc chạy máy thật nhưng chưa truyền `-PvaosanApiBaseUrl=http://<IP_LAN>:5080/`. |
| Lỗi `QUOTED_IDENTIFIER` khi chạy SQL | Thiếu cờ **`-I`** trong câu lệnh `sqlcmd`. |
