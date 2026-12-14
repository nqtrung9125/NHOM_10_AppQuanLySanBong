# Báo cáo 4 · Cơ sở dữ liệu Vào Sân

**Nhóm 10 · Lớp 126LTTD03 · SQL Server**

## Mục tiêu

Thiết kế và kiểm thử dữ liệu cho ứng dụng quản lý sân thể thao Vào Sân. BC1 xác định đề tài, BC2 thiết kế giao diện trên Figma, BC3 trình diễn app Android. Tài liệu này trình bày cách SQL Server lưu và kiểm tra các nghiệp vụ đã mô tả trong app.

Bản SQL BC4 tạo database `LTTD_Nhom10_VaoSan` với **22 bảng, 36 thủ tục, 8 view, 8 trigger và 4 hàm**. Script 03 đưa schema lên **37 thủ tục và 10 trigger**. Script 04 thêm **4 bảng** cho tính năng xã hội của khách. Sau khi áp dụng thêm script 05, schema có **26 bảng, 37 thủ tục, 8 view, 12 trigger và 4 hàm**. Script 06 nâng số trigger lên **13**. Sau khi áp dụng script 08, schema có **15 trigger**. Dữ liệu minh họa có **15 sân thuộc 4 môn** gồm bóng đá, cầu lông, pickleball và bóng chuyền. Android đọc và ghi các nghiệp vụ lễ tân qua REST API và SQL Server. Cả khách hàng và lễ tân dùng chung dữ liệu cáp kèo và API thông báo. Các màn quản lý đọc và cập nhật nghiệp vụ qua REST API và SQL Server. [File SQL có chú thích](dbQLSanBong_Nhom10_VaoSan.sql) · [Cấu hình](../README.md#chạy-xác-thực-tài-khoản)

## Vai trò và nghiệp vụ

| Vai trò | Phạm vi trong SQL Server | Điểm trình bày |
| --- | --- | --- |
| Khách vãng lai | Tìm và lọc sân, xem chi tiết, giá, lịch trống, đăng ký và đăng nhập OTP | `v_DanhMucSan`, `func_TimSanTrong` |
| Khách hàng | Đặt sân, cọc, lịch sử, đổi hoặc hủy lịch, theo dõi hoàn cọc, hóa đơn, pass, cáp kèo, tìm trận, chia tiền, thời tiết, hồ sơ và thông báo | `proc_DatSan`, `proc_XacNhanCoc`, `proc_DoiLichDatSan`, `proc_YeuCauHoanCoc`, `proc_NhanPassSan`, `proc_PhanHoiCapKeo` |
| Nhân viên lễ tân | Xem tổng quan, lịch, hóa đơn, tra cứu phiếu và khách. Giữ sân hộ, thu cọc tiền mặt, hủy, nhận sân, gia hạn, ghi chi phí, trả sân, tất toán, xem lịch làm, đổi ca, cáp kèo, cập nhật vận hành sân, liên hệ và thông báo qua REST. | `v_DanhMucSan`, `v_LichDatSan`, `HOA_DON`, `THANH_TOAN`, `PHAN_CA`, `YEU_CAU_DOI_CA`, `NHAN_VIEN`, `THONG_BAO`, `proc_DatSan`, `proc_TatToan`, `proc_DeXuatCapKeo` và `proc_DoiTrangThaiSan` |
| Nhân viên quản lý | Xem tổng quan, lịch đặt, hóa đơn, giao dịch và thu chi. Phân ca, công bố, duyệt đổi ca, duyệt và xác nhận hoàn cọc, đổi trạng thái vận hành, quản lý liên hệ và đọc thông báo qua REST | `v_LichDatSan`, `v_ThuChiTheoNgay`, `v_HoaDon`, `proc_CongBoLichTuan`, `proc_DuyetDoiCa`, `proc_DuyetHoanCoc` |
| Quản trị viên | Tra cứu, duyệt, từ chối, khóa, mở khóa tài khoản và phân vai trò nhân viên qua REST. BC4 còn quy định thủ tục cập nhật danh mục sân | `proc_DoiTrangThaiTaiKhoan`, `proc_PhanVaiTroNhanVien`, `proc_LuuMonTheThao`, `proc_LuuLoaiSan`, `proc_LuuSan`, `proc_LuuBangGia` |

## Quan hệ và quy tắc chính

| Nhóm dữ liệu | Quan hệ và quy tắc cần giải thích |
| --- | --- |
| Danh mục và giá | Mỗi môn có nhiều loại sân, mỗi loại có nhiều sân và khung giá. `SoNguoi` là sức chứa mỗi bên. Bảng giá theo loại ngày, giờ và thời gian hiệu lực. Phiếu lưu giá đã chốt để lần sửa bảng giá sau đó không thay đổi số tiền của phiếu. |
| Phiếu đặt sân | Một sân có nhiều lượt đặt theo giờ. Hai lượt có hiệu lực trên cùng sân không được giao nhau. Lượt chờ cọc giữ tối đa **15 phút** và kết thúc sớm hơn nếu đến giờ chơi. Cọc **30%**. View hiển thị lượt giữ đã hết hạn theo giờ máy chủ, còn `proc_GiaiPhongGiuCho` cập nhật trạng thái đã lưu. |
| Hóa đơn và hoàn cọc | Hóa đơn gồm tiền sân, dịch vụ và sản phẩm. Tất toán trừ cọc đã thu. Phiếu đã hủy trước giờ chơi **ít nhất 12 tiếng** có thể gửi yêu cầu hoàn khoản cọc đã thu. Quản lý duyệt rồi mới ghi nhận hoàn tiền thành công. `v_HoaDon` thể hiện hóa đơn đã tất toán. `v_ThuChiTheoNgay` tổng hợp cọc, tất toán và hoàn cọc theo ngày thực hiện. |
| Pass sân | Một phiếu đã xác nhận và chưa tới giờ chơi có thể có một tin đang mở. Giá pass dương và tối đa bằng tiền cọc. Khi có người nhận, thủ tục cập nhật chủ trên cùng MaDatSan. `TIN_PASS_SAN` lưu người đăng, người nhận và giá pass. Khoản pass nằm ngoài báo cáo thu tiền sân. |
| Cáp kèo | Hai khách gửi yêu cầu cùng môn và có giờ rảnh giao nhau. Lễ tân chọn sân, giờ và hai yêu cầu phù hợp. Mỗi bên phản hồi riêng. Khi cả hai đồng ý, SQL tạo một phiếu chờ cọc dưới tên bên A và ghi mã lễ tân lập phiếu. |

## Chạy file SQL

1. Kết nối SQL Server bằng tài khoản có quyền tạo database. File yêu cầu SQL Server 2017 trở lên. Bản này đã được chạy thử trên SQL Server 2022.
2. Tại thư mục gốc repo, chạy lệnh PowerShell bên dưới. Thay .\SQLDEV nếu máy dùng tên instance khác.
3. Sau khi thấy thông báo ngày demo, mở truy vấn mới trong database LTTD_Nhom10_VaoSan. Script dừng nếu database cùng tên đã tồn tại.

```powershell
sqlcmd -S ".\SQLDEV" -E -C -b -f 65001 -i ".\docs\dbQLSanBong_Nhom10_VaoSan.sql"
```

Nếu dùng SSMS, mở file .sql, bật **Query → SQLCMD Mode** rồi chạy toàn bộ file. Lệnh `:ON ERROR EXIT` ở đầu file dừng việc cài khi gặp lỗi.

## Dữ liệu và cảnh demo

Ngày chơi mẫu là **ngày chạy script + 2 ngày** theo đồng hồ máy chủ SQL. Phiếu giữ mẫu hết hạn sau tối đa 15 phút kể từ lúc cài. Khi cần quay lại trạng thái đang giữ, tạo phiếu mới ở một giờ trống. Dùng mã phiếu và mã đề xuất trả về từ truy vấn vì script sinh mã khi chạy.

| Cảnh | Dữ liệu mở sẵn | Điểm cần chỉ trên màn hình |
| --- | --- | --- |
| Tra sân đa môn | `v_DanhMucSan` | Mã môn BD, CL, PB và BC, loại sân và trạng thái vận hành |
| Lễ tân giữ sân | `SAN_CL02` đang giữ khi mới cài. `SAN_PB02` có lịch lễ tân đã thu cọc | `MaNVLap`, giờ chơi, hạn giữ và trạng thái hiển thị |
| Lễ tân nhận, gia hạn và trả sân | Chọn phiếu SQL đã xác nhận vào đúng khung nhận, sân sẵn sàng và có khoảng trống sau giờ kết thúc | Nhân viên giao, giờ nhận trả thực tế, báo giá phần gia hạn và trạng thái `CHO_TAT_TOAN` trước khi tất toán |
| Pass sân | `SAN_5A` đã chuyển từ `KH_MINH_AN` sang KH_THANH_VINH. `SAN_PB01` có tin đang mở | `MaDatSan` giữ nguyên và người nhận xuất hiện trên phiếu |
| Cáp kèo | Hai yêu cầu CL đang chờ. Đề xuất PB có `KH_BAO_NGOC` đồng ý và `KH_MINH_AN` chờ phản hồi | `DongYA`, `DongYB`, `MaDatSan` và trạng thái chờ cọc khi cả hai đồng ý |
| Hoàn cọc | `SAN_5B` có yêu cầu demo đang chờ quản lý | Loại thanh toán hoàn cọc, số tiền, thời điểm hủy và trạng thái |

Chạy nhóm truy vấn sau để mở số liệu trước khi quay.

```sql
USE LTTD_Nhom10_VaoSan;
GO

SELECT MaMon, COUNT(*) AS SoSan
FROM dbo.v_DanhMucSan
GROUP BY MaMon ORDER BY MaMon;

SELECT MaDatSan, MaSan, MaKH, MaNVLap, BatDauDat, HanGiuCho, TrangThaiHienThi
FROM dbo.v_LichDatSan
WHERE BatDauDat > SYSDATETIME()
ORDER BY BatDauDat, MaSan;

SELECT t.MaTinPass, t.MaDatSan, t.MaKHDang, t.MaKHNhan, p.MaKH AS ChuHienTai, t.GiaPass, t.TrangThai
FROM dbo.TIN_PASS_SAN t JOIN dbo.PHIEU_DAT_SAN p ON p.MaDatSan = t.MaDatSan
ORDER BY t.ThoiDiemDang DESC;

SELECT MaYeuCau, MaKH, MaMon, BatDauRanh, KetThucRanh FROM dbo.v_YeuCauCapKeoCho;
SELECT MaDeXuat, MaKHA, MaKHB, DongYA, DongYB, MaDatSan, TrangThaiHienThi
FROM dbo.v_DeXuatCapKeo;

SELECT v.MaThanhToan, v.MaDatSan, p.MaSan, v.ThoiDiemHuy, v.BatDauDat, v.SoTien, v.TrangThai
FROM dbo.v_YeuCauHoanCoc v JOIN dbo.PHIEU_DAT_SAN p ON p.MaDatSan = v.MaDatSan
WHERE v.TrangThai = 'CHO_XU_LY';
```

## Minh chứng kiểm thử

| Ca kiểm thử đã chạy trên SQL Server 2022 | Kết quả |
| --- | --- |
| Báo giá qua hai khung giá, giữ 15 phút và cọc 30% | Tính theo thời gian dùng từng khung, ghi đúng hạn giữ và tiền cọc. |
| Đặt cùng sân bị trùng giờ, giữ hai sân khác môn cùng giờ | Trùng sân bị chặn. Hai sân khác nhau vẫn có thể đặt cùng giờ. |
| Xác nhận cọc hai lần với cùng mã tham chiếu | Chỉ có một biên nhận. |
| Hết hạn giữ, đổi lịch, nhận/trả sân và tất toán | Giờ hết hạn hoặc giờ cũ được giải phóng. Hóa đơn phù hợp với giá đã chốt sau khi trừ cọc. |
| Hủy đúng hạn và hủy trước giờ chơi 11 giờ 59 phút 59 giây | Yêu cầu đủ 12 giờ được xử lý. Trường hợp sát hơn bị từ chối. |
| Hai người nhận cùng một tin pass | Chỉ một người nhận thành công, lưu lịch sử trên cùng phiếu. |
| Hai bên đồng ý cáp kèo đồng thời hoặc sân vừa có phiếu trùng | Tạo đúng một phiếu khi còn sân. Nếu sân bị đặt trùng, thao tác xác nhận thứ hai được hoàn tác. |
| Duyệt tài khoản, cập nhật danh mục và phân vai trò | Thủ tục quản trị thực hiện được với tài khoản quản trị đang hoạt động. |

Các ca trên là minh chứng cho nghiệp vụ SQL của BC4. Phần xác thực dưới đây có bộ kiểm thử và kết quả riêng.

## Tích hợp xác thực tài khoản

Trước thay đổi, Android tự kiểm tra thông tin mẫu và OTP, lưu phiên theo số điện thoại cục bộ và tự đăng nhập khi đăng ký xong. Database BC4 dùng `TAI_KHOAN.TenDangNhap` duy nhất, số điện thoại ở hai bảng hồ sơ và mật khẩu mẫu dưới dạng chuỗi hex. `proc_DangKyKhach` trước đây để SQL dùng trạng thái mặc định `CHO_DUYET`.

### Cấu trúc và đối soát SQL

- `TAI_KHOAN` có khóa `MaTaiKhoan` và ràng buộc duy nhất `TenDangNhap`. `KHACH_HANG` liên kết bằng khóa ngoại có thể rỗng và chỉ mục duy nhất có lọc. `NHAN_VIEN` liên kết bằng khóa ngoại bắt buộc và duy nhất. Schema BC4 có giới hạn `nvarchar(80)` cho họ tên, `nvarchar(100)` cho email khách và `varchar(255)` cho hash. Hai bảng tạo trong luồng này dùng giá trị mặc định dựa trên `NEWID()` để sinh `TK_…` và `KH_…`. Schema gốc không có cột ngày tạo trên hai bảng.
- Script cập nhật thêm `TAI_KHOAN.SoDienThoaiDangNhap` có chỉ mục duy nhất toàn hệ thống, cho phép rỗng đối với dữ liệu cũ chưa đối soát. Tên đăng nhập cũ và dữ liệu liên kết được giữ. Hồ sơ khách chưa có tài khoản vẫn giữ số điện thoại vì cột số hồ sơ có ràng buộc duy nhất. API từ chối đăng ký khi số đã tồn tại ở tài khoản hoặc hồ sơ.
- `proc_DangKyKhach` dùng số làm tên đăng nhập nội bộ, tạo `KHACH / HOAT_DONG` và dùng cùng khóa theo số với API. `proc_CapNhatHoSoKhach` đồng bộ số đăng nhập khi người vận hành thay đổi số hồ sơ. Ứng dụng Android gọi API, xác thực OTP, rồi EF Core ghi hai bảng trong một giao dịch. Những thủ tục quản trị và trigger nghiệp vụ của BC4 tiếp tục dùng các mã khóa cũ.
- Chạy đối soát trên dữ liệu BC4 cách ly đã điền được 15/19 số. `TK_LETAN_TIEN`, `TK_LETAN_VINH`, `TK_QUANLY_TRUNG` chưa có số hồ sơ. `TK_QUANTRI_UYEN` chưa có hồ sơ mang số điện thoại. Dữ liệu mẫu khi chạy kiểm thử không ghi nhận trùng số. 19 hash mẫu là chuỗi hex 64 ký tự, không khớp định dạng của `PasswordHasher`. Lệnh CLI Development trong README đặt lại một tài khoản kiểm thử được chọn. [Script cập nhật SQL](01-auth-phone.sql) · [Thiết lập tài khoản kiểm thử](../README.md#kiểm-thử-đăng-ký-đăng-nhập-và-từng-vai-trò)

### Luồng và API

Bảng dưới đây ghi lại API của đợt tích hợp xác thực có OTP. Checkout hiện tại đăng ký trực tiếp qua `POST /api/auth/register` và cấp JWT từ `POST /api/auth/login` với số điện thoại và mật khẩu. API đổi mật khẩu và thông báo hiện tại nằm ở mục LT10.

| Endpoint | Kết quả |
| --- | --- |
| `POST /api/auth/register` | Kiểm tra form, băm mật khẩu và cấp challenge đăng ký. |
| `POST /api/auth/register/verify-otp` | Xác thực mã, kiểm tra số lần nữa và tạo tài khoản cùng hồ sơ. Trả HTTP 201 rồi Android về màn đăng nhập. |
| `POST /api/auth/login` | Tra cứu theo số điện thoại hoặc `TAI_KHOAN.TenDangNhap`, kiểm tra PasswordHasher và trạng thái `HOAT_DONG`, sau đó cấp challenge đăng nhập. Hai cách dùng chung giới hạn theo mã tài khoản. |
| `POST /api/auth/login/verify-otp` | Xác thực mã, đọc lại tài khoản và cấp JWT 2 giờ. Android điều hướng theo `KHACH`, `LE_TAN`, `QUAN_LY` hoặc `QUAN_TRI`. |
| `POST /api/auth/resend-otp` | Trả challenge mới và vô hiệu hóa challenge trước. Giữ giới hạn nhập sai theo số và tài khoản. |
| `POST /api/auth/cancel-otp` | Vô hiệu hóa challenge khi người dùng thoát màn OTP. |
| `GET /api/auth/me` | Trả hồ sơ của chủ JWT hợp lệ từ SQL Server. |
| `GET /api/auth/access/{vaiTro}` | Kiểm tra chính sách của vai trò trên máy chủ, dùng để xác minh quyền trong Swagger. |

API trả JSON với `success`, `message`, `data` và `code`. JWT được kiểm tra chữ ký, issuer, audience, thời hạn, vai trò và trạng thái hiện tại trong SQL. Trong đợt OTP, challenge Development nằm trong `IMemoryCache`, có hiệu lực 5 phút, được gửi lại sau 60 giây và có tối đa 5 lần sai. Android giữ JWT trong RAM, xóa phiên khi hết hạn, nhận HTTP 401 hoặc đăng xuất. LT10 bổ sung sửa liên hệ của lễ tân và đổi mật khẩu dùng chung.

### Tệp tạo mới, thay đổi và loại bỏ

| Nhóm | Tệp |
| --- | --- |
| Backend mới | `backend/VaoSan.API/VaoSan.API.csproj`, `Program.cs`, `appsettings.json`, `appsettings.Development.json`, `Controllers/AuthController.cs`, `Data/VaoSanDbContext.cs`, `DTOs/AuthContracts.cs`, `Services/AuthService.cs`, `OtpService.cs`, `JwtService.cs`, `SwaggerAuthorization.cs` và `TestPasswordReset.cs`. |
| SQL và kiểm thử mới | `docs/01-auth-phone.sql`, `backend/VaoSan.AuthChecks/VaoSan.AuthChecks.csproj`, `backend/VaoSan.AuthChecks/Program.cs`, `AuthIdentityTest.kt` và `AuthUiTest.kt`. |
| Android mới | `data/remote/AuthApi.kt`, `data/remote/AuthRepository.kt`, `data/local/DemoCustomers.kt`, `ui/auth/AuthForm.kt` và `app/src/debug/AndroidManifest.xml`. |
| Android cập nhật | `MainActivity.kt`, `Actor.kt`, `SessionStore.kt`, `ActorNavigation.kt`, `LoginFragment.kt`, `RegisterFragment.kt`, `OtpFragment.kt`, `GuestHomeFragment.kt`, `SplashFragment.kt`, `AccountFragment.kt` và `ProfileFragment.kt`. Tài nguyên cập nhật gồm `fragment_login.xml`, `fragment_register.xml`, `fragment_otp.xml`, `fragment_profile.xml`, `view_guest_actions.xml`, `strings.xml` và `strings_guest.xml`. |
| Tương thích nghiệp vụ đang dùng dữ liệu mẫu | `DemoData.kt`, `BookingRepository.kt`, `StaffBookingExamples.kt`, `CourtCatalog.kt` và `ActorWorkflowTest.kt` giữ dữ liệu minh họa BC3 tách khỏi luồng xác thực. Kho cáp kèo cũ nằm trong nguồn kiểm thử để hỗ trợ các tình huống cục bộ đã có. |
| Cấu hình và tài liệu cập nhật | `.gitignore`, `app/build.gradle.kts`, `gradle/libs.versions.toml`, `app/src/main/AndroidManifest.xml`, `README.md` và báo cáo này. |
| Mã demo đã bỏ | `DemoAccountRepository.kt`, thông tin đăng nhập và OTP demo trong Kotlin, bỏ trống để đăng nhập, trình chọn tài khoản demo, lần tự điền OTP, lưu người đăng ký cục bộ và xác nhận đổi mật khẩu giả trong `ChangePasswordFragment.kt`. |

### Kiểm thử xác thực đã chạy

| Kiểm tra | Kết quả |
| --- | --- |
| SQL Server 2022 | Cài BC4 và chạy script cập nhật hai lần trên database cách ly. Truy vấn chỉ đọc trên database Vào Sân hiện có xác nhận 19 hash cũ, bốn bản ghi thiếu số và không có nhóm số trùng trong các hồ sơ. |
| .NET 10 | Build và khởi động API Development, Swagger trả đủ tám endpoint. Với bộ nhớ đệm NuGet offline của máy, hai gói phụ thuộc gián tiếp được thay bằng bản có sẵn và phát sinh cảnh báo `NU1603`. |
| OTP | Bộ kiểm thử có đồng hồ điều khiển đã chạy các ca 5 phút, 60 giây, 5 lần sai qua nhiều challenge, sai mục đích, hủy, dùng lại, song song, và vô hiệu hóa mã cố định trong Production. |
| API và EF Core | Chạy trên SQL Server với dữ liệu kiểm thử. Đã kiểm tra dữ liệu thiếu/sai, số trùng khách/nhân viên, số bị chiếm sau challenge, đăng ký đồng thời, rollback khi hồ sơ lỗi, trạng thái tài khoản và bốn vai trò. Kiểm tra JWT hợp lệ, không hợp lệ, hết hạn, quyền đúng, quyền sai, lỗi cơ sở dữ liệu và đặt lại mật khẩu của từng tài khoản mẫu bằng CLI. |
| Đăng nhập theo tên tài khoản | Kiểm thử API trên SQL Server với một quản trị viên chưa có số điện thoại. Tên đăng nhập và mật khẩu hợp lệ cấp challenge, JWT được cấp sau OTP và `/api/auth/me` trả đúng vai trò. Kiểm tra số đã định dạng và tên đăng nhập của cùng tài khoản dùng chung thời gian chờ OTP. Trên Pixel_9, ba tên `le_anh`, `vu_lan` và `quantri.uyen` đều mở đúng giao diện sau OTP. |
| Gradle Android | Build debug, build APK kiểm thử và chạy unit test thành công với Gradle 9.5.0. Kiểm tra manifest đã gộp xác nhận chỉ debug cho phép cleartext. |
| Android trên Pixel_9 | Bộ instrumentation báo `OK (11 tests)` trong lần chạy BC4 trước LT08. Đợt chạy này kiểm tra xác thực, điều hướng theo vai trò và các tình huống nghiệp vụ cục bộ lúc đó. |
| Quyền mạng cục bộ trên Android 17 | Thu hồi quyền trên Pixel_9, mở lại ca đăng ký và cấp quyền qua hộp thoại hệ thống. Đăng ký và đăng nhập tiếp tục thành công sau khi cấp quyền. |
| Kết nối Android | Hai ca chạy riêng đều đạt. Ca thứ nhất tắt Wi‑Fi và dữ liệu di động trong khi API vẫn chạy. Ca thứ hai bật lại mạng và dừng API. Retrofit trả lỗi kết nối và ứng dụng vẫn ở trạng thái khách vãng lai trong cả hai ca. |
| Khởi động lại Android | Sau khi đăng nhập lễ tân, lệnh `am force-stop` và mở lại app tạo tiến trình mới tại trang khách vãng lai. |

Kiểm thử Android chạy trên Pixel_9. Điện thoại thật chưa có kết quả chạy thử. Phần cấu hình kết nối qua mạng nội bộ có hướng dẫn trong README. Database Vào Sân hiện có chỉ được dùng cho đối soát đọc. Các phép ghi SQL và đặt lại mật khẩu kiểm thử chạy trên bản cài cách ly.

## Tích hợp tổng quan và lịch đặt của lễ tân

### Nguồn dữ liệu và luồng nghiệp vụ

| Phần | Nguồn và quy tắc |
| --- | --- |
| Danh mục và tình trạng sân | `v_DanhMucSan` ghép `SAN`, `LOAI_SAN` và `MON_THE_THAO`. `TrangThaiVanHanh` có ba giá trị `SAN_SANG`, `BAO_TRI`, `TAM_DONG`. API trả thêm tình trạng sử dụng. Sân sẵn sàng chỉ được tính là trống nếu không có khách chưa trả và không có lịch chiếm khung giờ hiện tại. Việc giữ khung theo phiếu đã trả sân tuân theo các trạng thái chặn trùng lịch của BC4 đến khi kết thúc khung. |
| Theo dõi đang thuê | `v_LichDatSan` ghép `PHIEU_DAT_SAN`, `v_DanhMucSan` và `KHACH_HANG`. Lượt đã nhận có `GioNhanSanThucTe` và rời danh sách khi có `GioTraSanThucTe`. Chỉ số sân sắp hết giờ và quá giờ đếm theo `MaSan`. API đọc `KetThucDat` hiện hành, kể cả khi `proc_GiaHanSan` đã cập nhật giờ. |
| Lượt sắp nhận | Phiếu `DA_XAC_NHAN` chưa nhận có giờ bắt đầu trong cửa sổ sắp nhận hoặc hiện còn trong khung nhận. Chỉ số **Lượt sắp nhận** đếm riêng các lượt chưa đến giờ bắt đầu. Cửa sổ mặc định 60 phút. |
| Lịch theo ngày | Lọc theo ngày bắt đầu đặt, mã môn và `TrangThaiHienThi`. Các giá trị gồm `CHO_COC`, `DA_XAC_NHAN`, `DANG_SU_DUNG`, `CHO_TAT_TOAN`, `HOAN_TAT`, `DA_HUY`, `HET_HAN`. Khi `HanGiuCho` đến hạn, view trả `HET_HAN` ngay cả khi thủ tục `proc_GiaiPhongGiuCho` chưa lưu trạng thái mới. Lượt hết hạn có thể xem trong lịch sử và đã được loại khỏi phần giữ chỗ có hiệu lực. |

1. `ReceptionController` kiểm tra JWT và chính sách `LE_TAN`. `ReceptionService` đọc hai view qua ánh xạ chỉ đọc của `VaoSanDbContext`. Đồng hồ lấy từ `SYSDATETIMEOFFSET()` của SQL Server. API trả mốc giờ dưới dạng mili giây Unix cùng độ lệch UTC để Android trình bày theo giờ sân.
2. `ReceptionRepository` tải tổng quan hoặc lịch đặt. Android cập nhật tiến độ từ giờ nhận thực tế tới giờ kết thúc đã đặt và đếm ngược theo thời gian trôi qua từ mốc Backend. Mốc kết thúc tạo cảnh báo quá giờ. Việc nhận, trả và tất toán tiếp tục do dữ liệu SQL quyết định.
3. Android đọc lại dữ liệu khi trở lại màn, theo thao tác tải lại và mỗi 60 giây khi tab LT01 đang hiển thị. Khi lượt chờ cọc vừa đến hạn, màn lịch truy vấn lại để lấy trạng thái hiệu lực từ Backend. Phiếu giữ tại quầy của LT03 xuất hiện trên cùng lịch SQL.

### API lễ tân

| Endpoint | Kết quả |
| --- | --- |
| `GET /api/reception/dashboard` | Đồng hồ, bảy chỉ số tổng quan, danh mục sân kèm tình trạng và hai danh sách phiếu đang thuê, sắp hoặc đã đến giờ nhận. |
| `GET /api/reception/active-bookings` | Lượt đã nhận và chưa trả, gồm cả lượt quá giờ. |
| `GET /api/reception/upcoming-bookings` | Lượt đã xác nhận sắp hoặc đang đến giờ nhận. |
| `GET /api/reception/booking-schedule` | Lịch của `ngay` theo `YYYY-MM-DD`, mặc định ngày hiện tại của SQL Server. `maMon` và `trangThai` là bộ lọc tùy chọn. |
| `GET /api/reception/court-status` | Tình trạng hiện tại của từng sân cùng trạng thái vận hành. |

Các endpoint trả cùng cấu trúc `success`, `message`, `data` và `code` của API hiện có. Ngưỡng sắp hết giờ lấy từ `Reception:EndingSoonMinutes`, mặc định **15 phút**. LT01 dùng schema và thủ tục SQL hiện có. Phần LT01 được rà soát tĩnh, còn các bảng minh chứng trên ghi kết quả của những đợt kiểm thử trước.

## Tích hợp tra cứu phiếu và khách hàng của lễ tân

### Tìm kiếm, phân quyền và nguồn dữ liệu

1. `ReceptionBookingsFragment` gửi từ khóa qua Retrofit sau 350 ms ngừng nhập. Người dùng có thể tìm ngay bằng nút **Tra cứu**. Chọn một kết quả để mở chi tiết hoặc mở lịch sử phiếu theo chính xác mã khách.
2. `ReceptionLookupService` dùng `v_LichDatSan` để tìm mã phiếu, tên khách, tên sân và số điện thoại. Bộ lọc `ngay` dùng khoảng ngày của `PHIEU_DAT_SAN.NgayLap`. Bộ lọc trạng thái dùng `TrangThaiHienThi`, kể cả lượt chờ cọc đã hết hạn. Tên được tìm dưới dạng Unicode với phép chuyển chữ hoa và collation của database. Số điện thoại giữ kiểu chuỗi. Mã phiếu trùng chính xác được ưu tiên trong kết quả thỏa các bộ lọc.
3. `ReceptionController` dùng JWT và chính sách `LE_TAN`. Backend đối chiếu vai trò và trạng thái `HOAT_DONG` trong `TAI_KHOAN` trước khi xử lý yêu cầu. DTO khách hàng chỉ có mã, họ tên và số điện thoại. DTO giao dịch chỉ có thông tin nghiệp vụ và mã tham chiếu giao dịch.

| Phần | Nguồn SQL Server |
| --- | --- |
| Phiếu, sân và khách | `v_LichDatSan` đọc `PHIEU_DAT_SAN`, `KHACH_HANG` và `v_DanhMucSan`. View danh mục đọc `SAN`, `LOAI_SAN` và `MON_THE_THAO`. Tên nhân viên lập và nhận sân lấy từ `NHAN_VIEN`. |
| Chi phí | Giá thuê dùng `PHIEU_DAT_SAN.TienSanDaChot`. Hóa đơn đã lập đọc số tiền đã lưu trong `HOA_DON`. Hóa đơn nháp dùng `func_TinhCacKhoanTienHoaDon`, lấy chi phí từ đơn giá đã áp dụng trong `CHI_TIET_DICH_VU` và `CHI_TIET_SAN_PHAM`. |
| Thanh toán | `THANH_TOAN` liên kết qua `HOA_DON.MaHoaDon`. Cọc yêu cầu lấy từ phiếu. Cọc thực thu, hoàn cọc và tất toán tổng hợp riêng theo loại giao dịch có trạng thái `THANH_CONG`. Trên phiếu còn hiệu lực, số còn phải thu lấy tổng chi phí trừ cọc thực thu và khoản tất toán thành công. Phiếu hủy, hết hạn và hoàn tất hiển thị số còn phải thu bằng 0. |

### Thao tác hiển thị

| Trạng thái | Thông tin và thao tác phù hợp |
| --- | --- |
| `CHO_COC` | Còn hạn giữ và chưa đến giờ chơi thì có thể hủy giữ. Xác nhận cọc còn yêu cầu sân sẵn sàng, số cọc dương và hóa đơn nháp. |
| `DA_XAC_NHAN` | Nhận sân trong khung giờ đặt, khi sân sẵn sàng và lượt dùng trước đã trả sân. |
| `DANG_SU_DUNG` | Trả sân. Gia hạn khi sân sẵn sàng. Ghi dịch vụ hoặc sản phẩm khi còn hóa đơn nháp. |
| `CHO_TAT_TOAN` | Xem chi phí nháp và thao tác tất toán. Thủ tục SQL tất toán yêu cầu phân ca đã công bố đang trực và số tiền nhận khớp chi phí. |
| `HOAN_TAT`, `DA_HUY`, `HET_HAN` | Xem lại phiếu, hóa đơn và giao dịch nếu có. |

LT02 cung cấp API đọc. Màn tra cứu mở luồng thu cọc và hủy phiếu LT03, luồng nhận sân, gia hạn và trả sân LT04, màn dịch vụ và sản phẩm LT05 và màn hóa đơn nháp, tất toán LT07. Các thủ tục `proc_XacNhanCoc`, `proc_HuyDatSan`, `proc_NhanSan`, `proc_GiaHanSan`, `proc_ThemDichVu`, `proc_ThemSanPham`, `proc_TraSan` và `proc_TatToan` là căn cứ nghiệp vụ.

### API tra cứu

| Endpoint | Kết quả |
| --- | --- |
| `GET /api/reception/bookings` | Danh sách phiếu với `q`, `ngay`, `trangThai` và `maKH` tùy chọn. |
| `GET /api/reception/bookings/{id}` | Chi tiết phiếu, khách hàng, nhân viên, chi phí, tình hình thanh toán và thao tác theo trạng thái. |
| `GET /api/reception/customers` | Danh sách khách theo từ khóa `q`. |
| `GET /api/reception/customers/{id}` | Hồ sơ liên hệ theo mã khách. |
| `GET /api/reception/bookings/{id}/payments` | Danh sách giao dịch theo phiếu. |
| `GET /api/reception/bookings/{id}/invoice` | Hóa đơn theo phiếu, có số liệu nháp theo chi phí hiện có hoặc số đã phát hành. |

Danh sách phiếu, khách và giao dịch hỗ trợ `page`, `pageSize` và cờ `hasMore`. Trang bắt đầu từ 1 và có tối đa 50 mục. Thời điểm trong dữ liệu tra cứu là giờ địa phương của SQL Server. LT02 dùng schema BC4 hiện có và được rà soát tĩnh.

## Tích hợp giữ sân hộ và thu cọc của lễ tân

1. Android tìm hồ sơ thật trong `KHACH_HANG` bằng API LT02 và lấy danh mục từ `v_DanhMucSan`. Lễ tân chọn sân, ngày và hai mốc giờ trong cùng ngày. Backend sử dụng đồng hồ SQL Server để kiểm tra thời điểm bắt đầu.
2. `func_TimSanTrong` kết hợp trạng thái `SAN_SANG`, các phiếu còn hiệu lực và `func_TienSan`. Hàm tính giá lấy đơn giá có hiệu lực từ `BANG_GIA_SAN`, tính theo phần giao của từng khung giờ rồi làm tròn trong SQL. Cọc bằng `ROUND(TienSanDaChot * 0.30, 0)`.
3. Backend đối chiếu chủ JWT với `TAI_KHOAN` đang hoạt động và `NHAN_VIEN.TrangThaiLamViec = DANG_LAM`. Mã nhân viên lấy từ hồ sơ SQL được truyền vào `proc_DatSan` làm `MaNVLap`. Thủ tục khóa bản ghi `SAN`, tạo `PHIEU_DAT_SAN` ở trạng thái `CHO_COC` và đặt hạn bằng mốc sớm hơn giữa giờ bắt đầu và giờ SQL cộng 15 phút. `trigger_DatSan_ChongTrung` kiểm tra giao nhau và tạo `HOA_DON` nháp. API đối chiếu lại giá của phiếu với báo giá trong cùng giao dịch và hoàn tác nếu giá thay đổi.
4. Android hiển thị mã phiếu, mã hóa đơn và đếm ngược theo mốc Backend. SQL bỏ qua lượt giữ hết hạn khi tra sân. `HoldExpiryWorker` gọi `proc_GiaiPhongGiuCho` mỗi phút để lưu `HET_HAN`. Trigger cập nhật hóa đơn nháp liên quan.

| Thao tác | Kiểm tra và kết quả |
| --- | --- |
| Thu cọc tiền mặt | Lễ tân nhập số thực nhận và mã biên nhận thực tế. Backend kiểm tra quyền, mã tham chiếu và số tiền. `proc_XacNhanCoc` khóa sân, phiếu và hóa đơn để kiểm tra lại hạn giữ, rồi ghi `THANH_TOAN.DAT_COC` thành công và chuyển phiếu sang `DA_XAC_NHAN`. Gửi lại cùng phiếu, số tiền, phương thức và mã tham chiếu trả biên nhận hiện có. Hai chỉ mục duy nhất `UX_ThanhToan_ThamChieu` và `UX_ThanhToan_ThuCoc` bảo vệ mã giao dịch và một khoản cọc thành công mỗi hóa đơn. |
| Chuyển khoản và ví điện tử | Hai mã `NGAN_HANG` và `VI_DIEN_TU` được đối chiếu với giao dịch thành công đã có theo hóa đơn, phương thức, số tiền và mã tham chiếu. Kết quả chưa có bằng chứng trong SQL trả `PAYMENT_NOT_VERIFIED`. Checkout hiện tại chưa có nguồn xác nhận điện tử để ghi giao dịch mới. |
| Hủy phiếu | Lễ tân nhập lý do. Backend khóa sân và phiếu trước khi gọi `proc_HuyDatSan`, kiểm tra xác nhận riêng nếu cọc vừa chuyển thành công. Hủy giữ áp dụng trước giờ chơi và khi phiếu còn đủ điều kiện. Phiếu đã cọc giữ lại giao dịch. Phiếu đã hủy đủ 12 giờ trước giờ chơi có thể tiếp tục yêu cầu hoàn qua `proc_YeuCauHoanCoc` và luồng duyệt hiện có. |

| Endpoint | Kết quả |
| --- | --- |
| `GET /api/reception/customers`, `GET /api/reception/court-status` | Tìm khách và xem danh mục sân. |
| `POST /api/reception/bookings/quote` | Kiểm tra sân và báo giá. |
| `POST /api/reception/bookings/hold` | Tạo phiếu giữ và trả hóa đơn liên kết cùng hạn giữ. |
| `POST /api/reception/bookings/{id}/deposit` | Ghi nhận cọc tiền mặt đã nhận hoặc trả kết quả đối chiếu. |
| `POST /api/reception/bookings/{id}/cancel` | Hủy phiếu đủ điều kiện. |
| `GET /api/reception/bookings/{id}/payment-status` | Đọc trạng thái, hạn giữ, mốc giờ và biên nhận. |
| `GET /api/reception/bookings/{id}` | Đọc chi tiết phiếu. |

Các API dùng JWT và chính sách `LE_TAN`. LT03 dùng schema BC4 hiện có và cùng thủ tục tạo phiếu với nhánh SQL của khách tự đặt. Màn đặt sân của khách dùng kho cục bộ trong bản Android hiện tại. Phần LT03 được rà soát tĩnh.

## Tích hợp nhận sân, gia hạn và trả sân của lễ tân

Luồng sử dụng sân chuyển từ `DA_XAC_NHAN` → `DANG_SU_DUNG` → `CHO_TAT_TOAN`. Gia hạn cập nhật phiếu `DANG_SU_DUNG`. Nghiệp vụ tất toán riêng mới ghi nhận thu đủ và phát hành hóa đơn để chuyển sang `HOAN_TAT`.

| Bước | Kiểm tra và dữ liệu |
| --- | --- |
| Nhận sân | Backend đọc tài khoản từ JWT, đối chiếu `TAI_KHOAN` và `NHAN_VIEN`. Phiếu yêu cầu cọc cần có giao dịch đủ tiền ở trạng thái `THANH_CONG` trong `THANH_TOAN`. Chi tiết và yêu cầu giao sân dùng chung kiểm tra của Backend và lấy giờ SQL cùng độ chính xác giây với `proc_NhanSan`. Thủ tục kiểm tra lại `DA_XAC_NHAN`, sân `SAN_SANG`, `BatDauDat <= giờ SQL < KetThucDat` và chưa có lượt đã nhận mà chưa trả. Thủ tục lưu `MaNVNhanSan` và `GioNhanSanThucTe` trên `PHIEU_DAT_SAN`. |
| Lựa chọn gia hạn | Backend loại các mốc vượt ngày, vượt lịch kế tiếp hoặc thiếu bảng giá. Lịch chiếm chỗ gồm phiếu đã xác nhận, đang dùng, chờ tất toán, hoàn tất và lượt chờ cọc còn hạn. Khung liền kề tại đúng giờ bắt đầu của phiếu kế tiếp được phép. Gợi ý dùng bước 15 phút và thêm mốc biên lịch, bảng giá. Người dùng cũng có thể gửi một mốc khác để kiểm tra. |
| Báo giá và xác nhận gia hạn | `func_TienSan` tính từ `KetThucDat` cũ tới mốc mới theo các khung giá còn hiệu lực, kể cả khi lượt đang dùng đã quá giờ. Mốc mới phải sau cả giờ kết thúc cũ và giờ SQL, cùng ngày với lượt thuê. Backend khóa `SAN` rồi `PHIEU_DAT_SAN`, kiểm tra lại lịch và báo giá. `proc_GiaHanSan` cập nhật giờ kết thúc và cộng tiền phần kéo dài vào `TienSanDaChot`. Nếu số đã lưu khác mức báo, Backend hoàn tác giao dịch. `trigger_DatSan_ChongTrung` chặn lịch giao nhau. Các khoản cọc và hóa đơn liên kết dùng dữ liệu đã có. |
| Trả sân | `proc_TraSan` ghi giờ trả thực tế vào `GioTraSanThucTe` và chuyển phiếu `DANG_SU_DUNG` sang `CHO_TAT_TOAN`. Chi phí dùng giá sân đã chốt cùng chi phí nháp đang có, kể cả khi trả sớm hoặc muộn. Khung đặt còn lại vẫn chiếm lịch đến `KetThucDat` theo quy tắc của BC4. |

Android hiển thị thời gian đã dùng và thời gian còn lại hoặc quá giờ theo mốc SQL. Chi tiết tự tải lại khi đến hoặc hết giờ nhận sân. Trong lúc gửi thao tác, màn tạm khóa nút gửi. Khi thành công, app dùng chi tiết từ API hoặc tải lại phiếu khi quay về từ gia hạn, rồi tải lại danh sách thuê khi quay lại Tổng quan. Trả sân cuộn đến phần chi phí và hóa đơn nháp của phiếu, đọc `HOA_DON`, `THANH_TOAN` và hàm tính chi phí BC4. Cảnh trình diễn LT04 dùng dữ liệu SQL qua REST API.

| Endpoint | Kết quả |
| --- | --- |
| `POST /api/reception/bookings/{id}/check-in` | Ghi giờ và nhân viên giao sân, trả chi tiết phiếu. |
| `GET /api/reception/bookings/{id}/extension-options` | Trả giờ kết thúc cũ, tiền sân đã chốt, các mốc gợi ý hoặc lý do chưa có gợi ý. |
| `POST /api/reception/bookings/{id}/extension-preview` | Nhận giờ mới và trả tiền phát sinh cùng tổng tiền sau gia hạn. |
| `POST /api/reception/bookings/{id}/extend` | Đối chiếu giờ và tiền đã báo, cập nhật phiếu hiện tại. |
| `POST /api/reception/bookings/{id}/check-out` | Ghi giờ trả và trả chi tiết chi phí của phiếu chờ tất toán. |

Tất cả API LT04 yêu cầu JWT của lễ tân có hồ sơ nhân viên đang làm việc. Phần triển khai dùng schema và thủ tục BC4 hiện có. Kết quả LT04 được rà soát tĩnh.

## Tích hợp ghi nhận dịch vụ và sản phẩm

| Phần | Nguồn và quy tắc SQL Server |
| --- | --- |
| Danh mục | `DICH_VU` và `SAN_PHAM` cung cấp mã, tên, đơn vị, đơn giá hiện tại và tồn kho. `SAN_PHAM.MaDV` xác định nhóm dùng để lọc danh mục. Dịch vụ có giá 0 dẫn đến sản phẩm trong nhóm. |
| Dòng dịch vụ | `CHI_TIET_DICH_VU` có khóa `(MaDatSan, MaDV)`. `proc_ThemDichVu` lưu giá tại lần thêm đầu tiên và cộng số lượng vào dòng có sẵn. API đặt lại số lượng hoặc xóa dòng khi đủ điều kiện sửa. |
| Dòng sản phẩm | `CHI_TIET_SAN_PHAM` có khóa `(MaHoaDon, MaSP)`. Backend tìm hóa đơn theo `HOA_DON.MaDatSan`. `proc_ThemSanPham` lưu giá khi tạo dòng và cộng số lượng khi dòng đã có. |
| Tiền phát sinh | Thành tiền từng dòng bằng số lượng nhân `DonGiaApDung`. Tổng phát sinh bằng tổng tiền dịch vụ cộng tổng tiền sản phẩm. `func_TinhCacKhoanTienHoaDon` cộng tổng phát sinh với tiền sân đã chốt. Backend dùng `decimal`, hoàn tác thao tác tăng vượt giới hạn hóa đơn và cho phép giảm hoặc xóa dòng để sửa hóa đơn nháp cũ đã vượt giới hạn. |

1. Android mở màn chi phí từ chi tiết phiếu. Lễ tân tìm danh mục từ SQL Server, chọn dịch vụ hoặc sản phẩm rồi nhập số lượng trong giới hạn của dòng và lượng sản phẩm còn trong kho. Hộp thoại hiển thị thành tiền tạm tính theo giá của dòng đã ghi hoặc giá hiện tại khi tạo dòng mới. Yêu cầu gửi mã mặt hàng, số lượng và số lượng hiện tại để đối chiếu khi dữ liệu thay đổi đồng thời. Đơn giá và tổng cuối cùng lấy từ SQL.
2. Mọi tuyến dùng JWT và chính sách `LE_TAN`. `ReceptionChargesService` xác nhận tài khoản hoạt động và nhân viên đang làm việc cho cả đọc và ghi. Khi ghi, service khóa `PHIEU_DAT_SAN` rồi `HOA_DON` trong giao dịch. Phiếu phải `DANG_SU_DUNG`, đã nhận và chưa trả sân, hóa đơn phải `NHAP`. Số lượng lưu từ 1 đến 32767 theo kiểu `smallint`.
3. Khi ghi sản phẩm, Backend giữ khóa dòng `SAN_PHAM` và so phần tăng với tồn kho hiện tại. `trigger_SanPham_TonKho` sử dụng chênh lệch giữa `inserted` và `deleted` để trừ hoặc hoàn kho đúng một lần. Ràng buộc của `SAN_PHAM` chặn tồn âm. Khi hóa đơn nháp chuyển sang `DA_HUY`, `trigger_HoaDon_KiemTra` hoàn lại lượng sản phẩm của hóa đơn theo quy tắc hiện có.
4. `trigger_DichVu_KhoaSauTatToan` và `trigger_SanPham_TonKho` chặn sửa chi tiết khi hóa đơn rời trạng thái `NHAP`. `trigger_HoaDon_KiemTra` khóa hóa đơn đã lập, chặn mở lại hóa đơn đã hủy và đối chiếu tổng tiền khi phát hành. LT05 giữ nguyên dữ liệu thanh toán và dùng schema, thủ tục, trigger BC4 hiện có.

| Endpoint | Kết quả |
| --- | --- |
| `GET /api/reception/services` | Tìm dịch vụ theo `q`, hỗ trợ phân trang. |
| `GET /api/reception/products` | Tìm sản phẩm và lọc theo `maDV`, hỗ trợ phân trang. |
| `GET /api/reception/bookings/{id}/charges` | Tổng chi phí, các dòng dịch vụ và sản phẩm, trạng thái và quyền sửa. |
| `POST /api/reception/bookings/{id}/services` | Thêm số lượng dịch vụ theo `maDV`. |
| `PUT /api/reception/bookings/{id}/services/{serviceId}` | Đặt số lượng mới, giữ giá áp dụng. |
| `DELETE /api/reception/bookings/{id}/services/{serviceId}` | Xóa dòng dịch vụ trong hóa đơn nháp đủ điều kiện. |
| `POST /api/reception/bookings/{id}/products` | Thêm sản phẩm theo `maSP` và kiểm tra tồn kho. |
| `PUT /api/reception/bookings/{id}/products/{productId}` | Đặt số lượng mới và áp dụng chênh lệch tồn kho. |
| `DELETE /api/reception/bookings/{id}/products/{productId}` | Xóa dòng sản phẩm và hoàn lại số lượng qua trigger. |

Các API ghi trả lại chi phí sau thao tác. Android giữ trạng thái đang lưu để tránh gửi lại khi màn tạm mất tiêu điểm, rồi tải lại danh mục để lấy tồn kho mới. Khi thao tác thất bại hoặc kết quả chưa xác định, app đọc lại chi phí để đối chiếu số lượng. Phần LT05 được rà soát tĩnh.

## Tích hợp lịch làm việc và đổi ca của lễ tân

| Phần | Nguồn SQL Server và quy tắc |
| --- | --- |
| Lịch cá nhân | JWT được đối chiếu với `TAI_KHOAN` và `NHAN_VIEN`. `PHAN_CA.MaNV` là người được phân, `PHAN_CA.MaCa` nối tới `CA_LAM_VIEC` để lấy tên và giờ. API lọc chính nhân viên đó và chỉ trả dòng có `ThoiDiemCongBo` đã đến. Đầu tuần là Thứ Hai. `proc_CongBoLichTuan` gọi `proc_CongBoLich` để công bố lịch nháp theo quyền quản lý hoặc quản trị. |
| Ca đang trực | `StaffShiftService` lấy giờ SQL Server và lọc phân ca đã công bố của chính lễ tân đang làm, có tài khoản hoạt động. Ca phải thuộc hôm nay và thỏa `GioBatDau <= giờ hiện tại < GioKetThuc`. Nhân viên `DANG_LAM` có thể đang ngoài giờ hoặc ngày không có phân ca. API trả rỗng khi không có ca đang trực. Lịch tuần và hôm nay trả thêm `mocCapNhatCa` là giờ kết thúc ca hiện tại hoặc giờ bắt đầu ca kế tiếp trong ngày. |
| Gửi đổi ca | Nguồn phải thuộc người gửi. Hai phân ca phải khác nhau, đã công bố và chưa bắt đầu. Ca đích thuộc một lễ tân khác có tài khoản `HOAT_DONG` và hồ sơ `DANG_LAM`. Có thể khác ngày hoặc quầy nếu lịch hai người phù hợp sau khi đổi. Kiểm tra giao khoảng theo bất đẳng thức nghiêm ngặt, bỏ qua hai dòng đang hoán đổi và tính cả lịch nháp như trigger SQL. |
| Lưu và theo dõi | Giao dịch `Serializable` kiểm tra lựa chọn, quyền sở hữu và yêu cầu đang chờ trước khi thêm `YEU_CAU_DOI_CA` ở `CHO_DUYET`. Backend đối chiếu lại giờ SQL trước khi commit và hoàn tác nếu một ca đã bắt đầu. Chỉ mục lọc `UX_DoiCa_DangCho` bảo vệ mỗi ca nguồn. Backend còn loại ca đang tham gia yêu cầu chờ duyệt với tư cách nguồn hoặc đích. Lịch sử lọc theo mã người gửi đã lưu. |
| Duyệt trong SQL | `proc_DuyetDoiCa` kiểm tra người duyệt là quản lý hoặc quản trị viên đang hoạt động. Với yêu cầu LT06, thủ tục kiểm tra hai nhân viên vẫn đúng như lúc gửi, lịch còn ở tương lai và đã công bố. Thủ tục hoán đổi `MaNV` của hai dòng `PHAN_CA` trong một câu lệnh. `MaCa`, ngày và quầy của từng phân ca giữ nguyên. `trigger_PhanCa_ChongTrung` kiểm tra lại chồng giờ và chặn thay đổi nếu lịch đã xung đột. |

Android hiển thị mã phân ca, tên ca, quầy, giờ, ngày và giờ công bố, phân biệt sắp tới, đang trực, đã qua và ngày chưa có ca công bố. Nhãn **Đang trực** dùng kết quả Backend và lịch được tải lại khi đến mốc chuyển ca, sang ngày hoặc quay lại màn. Khi gửi đổi ca, màn giữ trạng thái đang gửi và dùng mã yêu cầu API trả về để mở kết quả. Chi tiết đang chờ được tải lại mỗi phút. Kết quả dùng `CHO_DUYET`, `DA_DUYET` và `TU_CHOI` đã có trong SQL, kèm tên người duyệt khi có.

API và giao diện quản lý gọi thủ tục công bố lịch và duyệt đổi ca của BC4. API lễ tân chỉ thêm yêu cầu chờ duyệt và đọc kết quả. Khi tải lại lịch, Android đọc phân ca thực tế từ SQL sau khi quản lý xử lý.

`proc_TatToan` yêu cầu mã phân ca đã công bố đang trực. `StaffShiftService.CurrentSlot` dùng chung truy vấn xác định ca với `StaffShiftService.Current` và được dùng ở màn hồ sơ. Khi ghi tất toán, Backend giữ khóa phân ca của chính nhân viên từ JWT trong giao dịch SQL.

| Endpoint | Kết quả |
| --- | --- |
| `GET /api/reception/shifts/my` | Phân ca đã công bố trong tuần có ngày `ngay` hoặc tuần hiện tại. |
| `GET /api/reception/shifts/today` | Phân ca đã công bố trong hôm nay. |
| `GET /api/reception/shifts/current` | Ca đang trực theo giờ SQL. |
| `GET /api/reception/shifts/{id}/swap-options` | Ca có thể đề xuất, chỉ gồm mã phân ca, ngày, tên ca, giờ và quầy. |
| `POST /api/reception/shift-swap-requests` | Tạo yêu cầu chờ duyệt cho hai ca đủ điều kiện. |
| `GET /api/reception/shift-swap-requests/my` | Lịch sử yêu cầu đúng người gửi. |
| `GET /api/reception/shift-swap-requests/{id}` | Chi tiết yêu cầu đúng người gửi. |

Áp dụng [script LT06](02-reception-shift-swap.sql) sau schema BC4 để bổ sung `MaNVGui`, `MaNVDeXuatLucGui`, hai khóa ngoại, ràng buộc nhận diện, chỉ mục lịch sử và bước kiểm tra khi duyệt. Schema BC4 cũ thiếu thông tin người gửi bất biến. Các yêu cầu cũ giữ giá trị rỗng ở hai cột mới và chỉ được xử lý theo cơ chế đã có. Bản cập nhật được rà soát tĩnh.

## Tích hợp hóa đơn và tất toán của lễ tân

| Trạng thái hóa đơn | Nguồn SQL Server và quy tắc |
| --- | --- |
| `NHAP` | `trigger_DatSan_ChongTrung` tạo một `HOA_DON` cho `PHIEU_DAT_SAN`. Màn tất toán đọc hóa đơn đã gắn với phiếu. `func_TinhCacKhoanTienHoaDon` cộng `TienSanDaChot`, dịch vụ theo `CHI_TIET_DICH_VU.MaDatSan` và sản phẩm theo `CHI_TIET_SAN_PHAM.MaHoaDon`. `func_TongHoaDon` là hàm tổng hợp dựa trên cùng phép tính. |
| `DA_LAP` | `proc_TatToan` ghi `MaNVLap`, `NgayPhatHanh`, các khoản tiền, giao dịch `TAT_TOAN` gắn với `MaPhanCa` và trạng thái phiếu `HOAN_TAT` trong cùng giao dịch. `trigger_HoaDon_KiemTra`, `trigger_ThanhToan_KiemTra`, `trigger_DichVu_KhoaSauTatToan` và `trigger_SanPham_TonKho` bảo vệ hóa đơn, thanh toán và các dòng chi phí theo ràng buộc BC4. |
| `DA_HUY` | Hóa đơn nháp của phiếu bị hủy hoặc hết hạn chuyển sang đã hủy theo quy tắc SQL. API tất toán yêu cầu trạng thái `NHAP`. Hóa đơn đã hủy vẫn xem được qua chi tiết phiếu khi có dữ liệu liên quan. |

1. `proc_TraSan` ghi giờ trả thực tế và chuyển phiếu sang `CHO_TAT_TOAN`. Android mở phần chi phí và cho phép mở hóa đơn nháp để tất toán. API lễ tân chỉ gọi `proc_TatToan` cho phiếu `CHO_TAT_TOAN` đã ghi giờ nhận và trả sân.
2. Backend dùng kiểu `decimal` với các khoản tiền nguyên đồng. Tiền sân đã chốt đã bao gồm gia hạn. Tiền dịch vụ và sản phẩm dùng `DonGiaApDung` trên dòng chi tiết. **Còn phải thu = tiền sân + tiền dịch vụ + tiền sản phẩm − tiền cọc thành công**. Chỉ `THANH_TOAN` có `LoaiThanhToan = DAT_COC` và `TrangThai = THANH_CONG` được khấu trừ. Android gửi các khoản đã hiển thị để Backend phát hiện báo giá cũ.
3. Chính sách JWT `LE_TAN` kiểm tra `TAI_KHOAN` và `NHAN_VIEN`. `StaffShiftService.CurrentSlot` tìm phân ca đã công bố thuộc chính nhân viên từ JWT, theo ngày và giờ SQL trong `PHAN_CA` và `CA_LAM_VIEC`. Khi tất toán mới, Backend giữ khóa sân, phiếu, hóa đơn và phân ca, kiểm tra lại số tiền, điều kiện phiếu và thanh toán đã có trước khi gọi thủ tục. Nếu ghi hóa đơn, ghi thanh toán hoặc hoàn tất phiếu thất bại, giao dịch được hoàn tác.
4. `TIEN_MAT` yêu cầu xác nhận đã thực nhận và mã biên nhận khi còn tiền phải thu. Android tính tiền thừa từ tiền khách đưa, còn Backend ghi đúng số còn thu. Khoản 0 đồng dùng mã tham chiếu nội bộ cố định theo phiếu. Với `NGAN_HANG` và `VI_DIEN_TU`, đối chiếu hóa đơn đã phát hành và giao dịch `TAT_TOAN` thành công theo mã tham chiếu, phương thức và số tiền. Khi chưa có xác nhận điện tử trong SQL, API trả `PAYMENT_NOT_VERIFIED`.
5. `UX_ThanhToan_ThamChieu` giữ mã tham chiếu duy nhất. `UX_ThanhToan_TatToan` bảo vệ một lần tất toán thành công trên mỗi hóa đơn. Yêu cầu lặp với các khoản, phương thức và tham chiếu khớp trả hóa đơn đã lập. Yêu cầu dùng báo giá cũ trả `INVOICE_CHANGED` để Android tải chi phí và yêu cầu xác nhận lại.
6. `InvoiceReadService` đọc hóa đơn phát hành từ `v_HoaDon`, nối `v_LichDatSan`, `KHACH_HANG` và giao dịch thành công trong `THANH_TOAN`. Tuyến khách hàng yêu cầu JWT vai trò `KHACH` và ràng buộc `KHACH_HANG.MaTaiKhoan` theo tài khoản đăng nhập. Android tải danh sách và chi tiết từ API trong mục hóa đơn của **Lịch sử đặt sân**. Dữ liệu hóa đơn đọc trực tiếp từ SQL Server khi mở hoặc tải lại.

| Endpoint | Kết quả |
| --- | --- |
| `GET /api/reception/bookings/{id}/invoice-draft` | Hóa đơn nháp, từng khoản, cọc thực thu, số còn thu và ca đang trực. |
| `POST /api/reception/bookings/{id}/settle` | Đối chiếu báo giá và xác nhận khoản thu. Trả hóa đơn đã phát hành. |
| `GET /api/reception/invoices` | Tra cứu hóa đơn đã lập theo `q`, `page` và `pageSize`. |
| `GET /api/reception/invoices/{id}` | Chi tiết hóa đơn đã lập, gồm các dòng dịch vụ và sản phẩm. |
| `GET /api/reception/invoices/{id}/payments` | Danh sách giao dịch của hóa đơn, có phân trang. |
| `GET /api/customer/invoices` | Danh sách hóa đơn đã lập của chính khách đang đăng nhập. |
| `GET /api/customer/invoices/{id}` | Chi tiết hóa đơn sau khi kiểm tra quyền sở hữu. |

LT07 dùng bảng, view, hàm, trigger và thủ tục có sẵn trong schema BC4. Phần tích hợp được rà soát tĩnh.

## Tích hợp cáp kèo qua lễ tân

| Khâu | Nguồn SQL Server và quy tắc |
| --- | --- |
| Khách gửi yêu cầu | JWT vai trò `KHACH` xác định `KHACH_HANG.MaKH` qua tài khoản hoạt động. `proc_TaoYeuCauCapKeo` lưu môn từ `MON_THE_THAO`, khoảng rảnh, trình độ 1–5, số người và ghi chú vào `YEU_CAU_CAP_KEO`. Khách có thể rút yêu cầu cá nhân đang chờ ghép qua `proc_RutYeuCauCapKeo`. |
| Lễ tân tìm cặp | `v_YeuCauCapKeoCho` chỉ trả yêu cầu `CHO_GHEP` còn giờ rảnh của khách có tài khoản hoạt động. Hai yêu cầu thuộc hai khách khác nhau, cùng môn, giao khoảng rảnh và có sân sẵn sàng đủ sức chứa. `LOAI_SAN.SoNguoi` là sức chứa mỗi bên, nên điều kiện ghép là tổng hai nhóm ≤ `2 × SoNguoi`. Trình độ chỉ hiển thị để hỗ trợ chọn cặp. |
| Chọn sân, gửi đề xuất | Chọn khung giờ cùng ngày trong khoảng rảnh chung. `func_TimSanTrong` đọc `v_DanhMucSan`, lịch `PHIEU_DAT_SAN` và `func_TienSan` để trả sân đủ chỗ, còn trống và có giá. Giá và cọc 30% được đối chiếu lại khi gửi. Backend lấy `NHAN_VIEN.MaNV` từ JWT của lễ tân đang làm việc. `proc_DeXuatCapKeo` khóa yêu cầu theo thứ tự mã, kiểm tra lại điều kiện và ghi `DE_XUAT_CAP_KEO`, chuyển cả hai yêu cầu sang `CHO_PHAN_HOI`. |
| Hai bên phản hồi | Khách thấy đề xuất theo phạm vi bên A hoặc B trong `v_DeXuatCapKeo`. Cùng view cung cấp `DongYA`, `DongYB`, `PhanHoiLucA`, `PhanHoiLucB` và `TrangThaiHienThi`, gồm `HET_GIO` nếu đề xuất còn chờ sau giờ bắt đầu. Backend lấy bên phản hồi từ tài khoản, khóa đề xuất và kiểm tra lại hai nhóm trước khi chuyển phản hồi đồng ý vào `proc_PhanHoiCapKeo`. Phản hồi giống lần gửi thành công trước đó trả kết quả hiện tại. |
| Phiếu sau khi ghép | Phản hồi đồng ý thứ hai gọi `proc_DatSan` trong giao dịch SQL và chỉ tạo một phiếu `CHO_COC` đứng tên A, có mã của lễ tân lập đề xuất tại `MaNVLap`. `trigger_DatSan_ChongTrung` ngăn giao nhau và tạo hóa đơn nháp. Khi sân vừa bị đặt, giao dịch hoàn tác phản hồi thứ hai. Khi thành công, đề xuất `DA_CHOT` liên kết phiếu và hai yêu cầu chuyển `DA_GHEP`. Cọc, giá và hạn giữ lấy từ phiếu. Tiền cọc được thu qua luồng LT03. |
| Từ chối hoặc hủy đề xuất | Khi khách từ chối, SQL ghi `TU_CHOI` và đưa hai yêu cầu về `CHO_GHEP`. `proc_HuyDeXuatCapKeo` làm tương tự cho đề xuất còn chờ khi lễ tân hủy, với trạng thái `DA_HUY`. Đề xuất quá giờ vẫn có thể được lễ tân hủy nếu chưa được xử lý. View lọc theo hạn rảnh trước khi hiển thị yêu cầu chờ trở lại. Khi đã tạo phiếu, lễ tân dùng nghiệp vụ hủy phiếu. |

Android tải yêu cầu và đề xuất từ Retrofit. Đề xuất xuất hiện cho hai khách khi mở hoặc tải lại tab **Đề xuất**. Màn lễ tân theo dõi được cả hai phản hồi, giá dự kiến, thông tin phiếu thực tế và có lối tắt sang chi tiết phiếu. Luồng này xuất phát từ mục **Nhờ lễ tân cáp kèo** trong tab **Tìm trận**. Bảng tin cộng đồng có luồng riêng.

| Tuyến | API triển khai |
| --- | --- |
| Danh mục môn | `GET /api/matchmaking/sports` |
| Yêu cầu phía lễ tân | `GET /api/reception/match-requests`, `GET /api/reception/match-requests/{id}`, `GET /api/reception/match-requests/{id}/compatible`, `GET /api/reception/match-requests/{id}/available-courts` |
| Đề xuất phía lễ tân | `POST /api/reception/match-proposals`, `GET /api/reception/match-proposals`, `GET /api/reception/match-proposals/{id}`, `POST /api/reception/match-proposals/{id}/cancel` |
| Yêu cầu của khách | `GET /api/customer/match-requests`, `POST /api/customer/match-requests`, `POST /api/customer/match-requests/{id}/withdraw` |
| Đề xuất của khách | `GET /api/customer/match-proposals`, `GET /api/customer/match-proposals/count`, `POST /api/customer/match-proposals/{id}/respond` |

Các danh sách dùng `page` và `pageSize`. Bộ lọc yêu cầu lễ tân dùng `q`, `maMon` và `ngay` theo `YYYY-MM-DD`. Giờ chơi dùng giờ địa phương của sân theo `YYYY-MM-DDTHH:mm:ss`. LT08 dùng nghiệp vụ, ràng buộc và schema BC4 có sẵn. Phần tích hợp được rà soát tĩnh.

## Tích hợp cập nhật vận hành sân

| Khâu | Nguồn SQL Server và quy tắc |
| --- | --- |
| Xem sân | `v_DanhMucSan` cung cấp tên sân, môn và `SAN.TrangThaiVanHanh`. Các giá trị là `SAN_SANG`, `BAO_TRI`, `TAM_DONG`. API trả thêm `tinhTrangLich` từ phiếu đặt, cho biết sân đang được sử dụng, có lịch trong khung giờ hiện tại hoặc chưa có lượt. |
| Xem lịch và điều kiện | Chi tiết lấy lịch cùng sân qua `v_LichDatSan`, dựa trên khoảng giao nhau với ngày chọn. Danh sách phiếu chặn dùng mọi ngày và áp dụng đúng điều kiện của `proc_DoiTrangThaiSan`. |
| Chặn đóng và bảo trì | `PHIEU_DAT_SAN.KetThucDat` sau giờ SQL và phiếu thuộc `DA_XAC_NHAN`, `DANG_SU_DUNG`, `CHO_TAT_TOAN`, hoặc thuộc `CHO_COC` với `HanGiuCho` sau giờ SQL. Một lượt có `GioNhanSanThucTe` và chưa có `GioTraSanThucTe` chặn thao tác bất kể giờ kết thúc. Điều kiện này áp dụng cho mọi lần chuyển sang `BAO_TRI` hoặc `TAM_DONG`. |
| Mở lại và xác nhận | Lễ tân và quản lý có thể chuyển từ `BAO_TRI` hoặc `TAM_DONG` về `SAN_SANG` với lý do. API nhận trạng thái vừa xem để phát hiện cập nhật đồng thời. `CourtOperationsService` khóa dòng `SAN` trước khi đối chiếu và gọi thủ tục. `proc_DatSan` khóa cùng dòng trước khi kiểm tra sân sẵn sàng, nhờ đó đặt sân và đóng sân được tuần tự hóa. |
| Quyền và nhật ký | Policy `COURT_OPERATIONS` của `CourtOperationsController` cho phép JWT `LE_TAN` hoặc `QUAN_LY` vào tuyến chi tiết và cập nhật. Quản lý phải có hồ sơ đang làm việc để xem chi tiết. Khi đổi trạng thái, service kiểm tra tài khoản hoạt động và hồ sơ `DANG_LAM` theo vai trò đã xác thực. `proc_DoiTrangThaiSan` ghi `SAN.TrangThaiVanHanh` và một dòng `NHAT_KY_HE_THONG` có tài khoản, hành động `DOI_TRANG_THAI`, đối tượng `SAN:<mã sân>`, trạng thái cũ → mới, lý do và thời điểm SQL. Khi thất bại, giao dịch hoàn tác cả hai bảng. |
| Đồng bộ với các vai trò | Khách, lễ tân, quản lý và quản trị viên có thể đọc danh sách qua JWT. Tìm theo khung giờ dùng `func_TimSanTrong`, kiểm tra trạng thái `SAN_SANG`, lịch giao nhau và giá từ `func_TienSan`. `proc_DatSan` tiếp tục kiểm tra sân sẵn sàng khi giữ sân, bao gồm khi cáp kèo có phản hồi đồng ý thứ hai. |

Android phân biệt vận hành và sử dụng, hỗ trợ quản lý tìm theo tên hoặc mã và lọc theo môn, trạng thái. Màn chi tiết nêu lý do chặn cho từng phiếu và mở chi tiết phiếu theo đúng vai trò. Sau khi Backend phản hồi, app tải lại chi tiết, rồi đọc lại danh sách và dashboard khi quay về. Khách và quản trị viên dùng lối tắt đọc chung để xem danh mục SQL Server và tìm sân trống. Đổi trạng thái sân chỉ cập nhật sân và nhật ký. Phiếu đặt và khoản cọc được xử lý qua các nghiệp vụ của phiếu.

| Endpoint | Kết quả |
| --- | --- |
| `GET /api/reception/court-status` | Danh sách sân, trạng thái vận hành và tình trạng hiện tại. |
| `GET /api/reception/courts/{id}` | Lễ tân và quản lý xem lịch theo `ngay` dạng `YYYY-MM-DD`, điều kiện đóng và phiếu chặn theo `page`, `pageSize`. |
| `PATCH /api/reception/courts/{id}/operational-status` | Lễ tân và quản lý đổi trạng thái. API đối chiếu trạng thái đang xem và trả sân sau khi ghi nhật ký thành công. |
| `GET /api/courts` | Danh sách đọc chung. Khi có cặp `batDau`, `ketThuc` theo `YYYY-MM-DDTHH:mm:ss`, trả sân trống có giá trong khoảng đó. |

LT09 và QL09 dùng chung API và service với bảng, view, hàm và thủ tục có sẵn trong schema SQL Server BC4. Phần tích hợp được rà soát tĩnh.

## Tích hợp thông tin cá nhân và thông báo

| Khâu | Nguồn SQL Server và quy tắc |
| --- | --- |
| Hồ sơ lễ tân | JWT vai trò `LE_TAN` xác định tài khoản đang hoạt động. `EmployeeProfileService` đọc `TAI_KHOAN.VaiTro` và các trường nghiệp vụ trên `NHAN_VIEN`. API chỉ trả mã nhân viên, họ tên, điện thoại liên hệ, email, địa chỉ, chức vụ, ngày vào làm và tình trạng làm việc. `StaffShiftService.CurrentSlot` lấy ca cá nhân đang trực từ `PHAN_CA` và `CA_LAM_VIEC` theo giờ SQL. |
| Cập nhật liên hệ | DTO chỉ nhận email và địa chỉ. Backend kiểm tra email tối đa 100 ký tự và địa chỉ tối đa 250 ký tự. API cập nhật chính hồ sơ gắn với JWT. Android lấy phản hồi để hiển thị và cập nhật danh tính trong phiên hiện tại. Số điện thoại dùng cho đăng nhập và các trường nhân sự do quản lý theo quy trình riêng. |
| Đổi mật khẩu | `AuthService` dùng chung cho các vai trò. Sau khi kiểm tra mật khẩu cũ và giới hạn số lần thử, service băm mật khẩu mới bằng `PasswordHasher` và gọi `proc_DoiMatKhau` với phiên bản hash đã đối chiếu để tránh ghi đè một lần đổi đồng thời. JWT mang dấu phiên bản được tạo bằng HMAC từ hash hiện tại. Lần xác thực sau khi đổi mật khẩu hoặc triển khai LT10 yêu cầu đăng nhập lại đối với JWT đã hết hiệu lực. |
| Phiên Android | `SessionStore` giữ JWT trong RAM. Retrofit gắn request với phiên tạo request. Đổi mật khẩu, đăng xuất và HTTP 401 làm sạch phiên tương ứng, điều hướng về màn đăng nhập hoặc khách vãng lai và xóa back stack được bảo vệ. App khởi động tiến trình mới ở trạng thái khách vãng lai. |
| Đọc thông báo | `NotificationService` lọc `THONG_BAO.MaTaiKhoanNhan` theo JWT. `proc_DocThongBao` ghi thời điểm đọc của một thông báo, thao tác đọc tất cả cập nhật các dòng chưa đọc của chính tài khoản. Danh sách phân trang, lọc chưa đọc và trả nội dung, thời điểm gửi, đọc, loại sự kiện và mã đối tượng nếu có. Màn đích tiếp tục kiểm tra quyền qua API của từng nghiệp vụ. |
| Công bố và đổi ca | `proc_CongBoLichTuan` gọi `proc_CongBoLich` để ghi thông báo cho nhân viên có phân ca vừa công bố. Bản ghi này hiển thị nội dung. `trigger_DoiCa_ThongBao` ghi kết quả duyệt hoặc từ chối cho người gửi có danh tính đã lưu. Khi duyệt thành công, đối tác nhận thêm thông báo lịch đã đổi. |
| Đề xuất cáp kèo | `trigger_CapKeo_ThongBao` ghi thông báo chốt hoặc từ chối cùng giao dịch cập nhật đề xuất. Tác vụ mỗi phút gọi `proc_ThongBaoCapKeoHetGio` để phát hiện đề xuất còn chờ đã qua giờ bắt đầu. Các sự kiện này gửi cho lễ tân đang làm việc đã lập đề xuất. `UX_ThongBao_SuKien` giữ duy nhất bộ tài khoản, loại sự kiện và mã đối tượng. |

| Endpoint | Kết quả |
| --- | --- |
| `GET /api/auth/me` | Đọc tài khoản đang đăng nhập. |
| `GET /api/employees/me` | Đọc hồ sơ và ca đang trực của lễ tân. |
| `PUT /api/employees/me` | Lưu email và địa chỉ. |
| `POST /api/auth/change-password` | Đổi mật khẩu và làm hết hiệu lực JWT cũ. |
| `GET /api/notifications` | Đọc theo `unread`, `page`, `pageSize`. |
| `GET /api/notifications/unread-count` | Đếm thông báo chưa đọc. |
| `PATCH /api/notifications/{id}/read` | Đánh dấu một thông báo đã đọc. |
| `PATCH /api/notifications/read-all` | Đánh dấu toàn bộ thông báo đã đọc. |

Áp dụng [03-reception-notifications.sql](03-reception-notifications.sql) sau [02-reception-shift-swap.sql](02-reception-shift-swap.sql). Script bổ sung hai cột nullable, hai chỉ mục, hai trigger và một thủ tục vào schema hiện có. Thông báo cũ giữ nguyên. Bản cập nhật LT10 chưa được thực thi. Lịch được công bố và yêu cầu đổi ca được xử lý từ giao diện quản lý. Sự kiện yêu cầu cáp kèo mới cần phân công người nhận trước khi tích hợp thông báo.

## Rà soát tĩnh LT01–LT10

| Nhóm | Điểm đối chiếu |
| --- | --- |
| LT01–LT02 | Mã sân, trạng thái và hạn giữ từ `v_DanhMucSan`, `v_LichDatSan`; thống kê theo mã sân; tra cứu phân trang và quyền lễ tân. |
| LT03–LT04 | `proc_DatSan`, `proc_XacNhanCoc`, `proc_HuyDatSan`, `proc_GiaiPhongGiuCho`, `proc_NhanSan`, `proc_GiaHanSan`, `proc_TraSan`; giá từ `func_TienSan`, sân trống từ `func_TimSanTrong`; chuyển trạng thái và khóa phiếu. |
| LT05 và LT07 | Chi tiết dịch vụ, sản phẩm, tồn kho qua `trigger_SanPham_TonKho`, khóa hóa đơn qua `trigger_HoaDon_KiemTra`, khấu trừ giao dịch cọc thành công và tất toán qua `proc_TatToan`. `HOA_DON.TongTien` là cột computed, Backend ghi hóa đơn bằng thủ tục SQL và đọc giá trị từ view hoặc hàm. |
| LT06 | Lịch công bố, ca đang trực và quyền sở hữu yêu cầu đổi ca. EF Core tắt `OUTPUT` trực tiếp trên bảng `YEU_CAU_DOI_CA` có trigger LT10. Script 02 và 03 đặt các tùy chọn kết nối SQL cần thiết cho chỉ mục có lọc. |
| LT08–LT09 | Hai phản hồi cáp kèo, điều kiện tạo một phiếu bên A, trạng thái vận hành và nhật ký. Cập nhật vận hành kiểm tra hồ sơ lễ tân đang làm việc trước khi gọi thủ tục. |
| LT10 | Hồ sơ, thông báo, phiên và mật khẩu dùng API thật. Kho thông báo mẫu được gỡ khỏi ứng dụng. Bộ dữ liệu minh họa của các luồng quản lý, quản trị và khách cục bộ được ghi nhận riêng. |

Rà soát dựa trên mã nguồn, hợp đồng JSON, tuyến Retrofit, cấu hình EF Core và SQL. Lần LT10 chưa chạy build, kiểm thử, emulator, Backend hoặc script SQL. Các kết quả kiểm thử xác thực đã ghi ở phần trên thuộc những lần chạy trước.

## Tích hợp tổng quan quản lý (QL01)

| Chỉ số | Nguồn SQL Server và quy tắc |
| --- | --- |
| Ngày nghiệp vụ | `ReceptionService.SqlNow` đọc `SYSDATETIMEOFFSET()`. Mặc định lấy ngày địa phương của SQL Server. Dashboard dùng ngày chọn cho thu chi và lịch đặt. Chỉ số vận hành, sử dụng và chờ xử lý phản ánh hiện tại, chỉ trả khi ngày chọn là hôm nay. |
| Thu chi | `CashFlowReportService.Day` gộp các dòng theo môn từ `v_ThuChiTheoNgay` và dùng chung cách tính với QL08. View đọc `THANH_TOAN`, `HOA_DON`, `PHIEU_DAT_SAN`, `SAN` và `LOAI_SAN`. Chỉ giao dịch `THANH_CONG` được ghi nhận theo ngày của `ThoiDiemHoanTat`. Tổng thu = `DAT_COC` + `TAT_TOAN`. Thu ròng = tổng thu − `HOAN_COC`. Khoản sân đã chốt là giá đặt, còn tiền pass là khoản chuyển giữa khách. Hai khoản này nằm ngoài nguồn tổng hợp thu chi. |
| Lượt đặt | `ReceptionService.ScheduleBookings` đọc theo ngày bắt đầu từ `v_LichDatSan`. Đếm các phiếu `DA_XAC_NHAN`, `DANG_SU_DUNG`, `CHO_TAT_TOAN`, `HOAN_TAT` và `CHO_COC` còn hạn. Lịch của ngày đã qua phản ánh trạng thái hợp lệ của phiếu lúc đọc. |
| Vận hành và sử dụng | `v_DanhMucSan` đọc trạng thái vận hành từ `SAN`. Phiếu `DANG_SU_DUNG` chưa trả được tính vào sân đang sử dụng, kể cả quá giờ. Sân `SAN_SANG` chưa có người dùng nhưng có lịch hiệu lực giao với thời điểm đọc được tính vào **Có lịch**. Sân sẵn sàng không thuộc hai nhóm đó được tính vào **Còn trống**. Bảo trì và tạm đóng được đếm riêng từ trạng thái vận hành. Mỗi chỉ số đếm mỗi mã sân một lần. |
| Lấp đầy theo lịch | `BANG_GIA_SAN` cung cấp các khung có hiệu lực theo ngày và loại sân. Chọn ngày lễ trước, sau đó chọn loại ngày thường hoặc cuối tuần theo quy tắc của `func_TienSan`. Với mỗi sân, gộp khung giá và lịch hợp lệ, lấy số giây lịch nằm trong hợp của khung giá chia cho tổng số giây của hợp đó và nhân 100. Tỷ lệ chung lấy tổng số giây đã đặt chia cho tổng số giây khai thác. |
| Công suất theo ngày | Hôm nay dùng danh mục sân sẵn sàng ở thời điểm tải. Ngày khác dùng công suất theo khung giá của ngày và danh mục sân hiện có, vì schema thiếu lịch sử đầy đủ về danh mục và vận hành. Kết quả này mô tả lịch đặt theo khung giá. Tỷ lệ từng sân là `null` nếu thiếu khung giờ hoặc có công suất bằng 0. Tỷ lệ chung là `null` nếu thiếu khung giờ ở một sân được tính vào công suất hoặc tổng số giây khai thác bằng 0. |
| Các mục đang chờ | `PHIEU_DAT_SAN` đếm phiếu `CHO_COC` còn hạn. `v_YeuCauHoanCoc` đếm yêu cầu `CHO_XU_LY` và yêu cầu `DA_DUYET` còn chờ chuyển tiền. `v_TinPassSanDangMo` đếm tin còn đủ điều kiện để nhận pass. Ba chỉ số bao quát toàn cơ sở tại thời điểm tải. |

| Endpoint | Kết quả |
| --- | --- |
| `GET /api/management/dashboard` | Tổng quan ngày SQL hiện tại. |
| `GET /api/management/dashboard?date=YYYY-MM-DD` | Thu chi, lượt đặt và lấp đầy của ngày chọn. Trường `hienTai` trả `null` cho các ngày khác hôm nay. |
| `GET /api/management/court-occupancy?date=YYYY-MM-DD` | Tỷ lệ chung, danh sách sân và số giây khả dụng, đã đặt của từng sân. Bỏ `date` để dùng ngày SQL hiện tại. |

JWT dùng policy `QUAN_LY` của API hiện có. `ManagementController` dùng `AuthService` để kiểm tra tài khoản `HOAT_DONG` và hồ sơ `NHAN_VIEN.DANG_LAM` trước khi đọc báo cáo bằng EF Core. Android dùng `ManagementDashboardRepository` và phiên JWT của Retrofit/OkHttp. Màn Tổng quan đã bỏ `ensureStaffExamples()`, số liệu từ `BookingRepository`, sân mẫu từ `CourtCatalog` và khung cao điểm cố định. Khi API lỗi, màn hiển thị thông báo và nút thử lại. QL01 dùng các bảng và view BC4 hiện có. Trạng thái tích hợp được rà soát tĩnh trên mã nguồn và schema.

## Tích hợp lịch đặt và tra cứu phiếu của quản lý (QL02)

| Khâu | Nguồn SQL Server và quy tắc |
| --- | --- |
| Tìm và lọc | `ReceptionLookupService` dùng truy vấn chung cho từ khóa mã phiếu, tên sân, họ tên và số điện thoại khách. Bộ lọc ngày sử dụng dựa trên `BatDauDat` qua truy vấn lịch dùng chung của `ReceptionService`. Có thể kết hợp ngày, `maMon`, `maSan`, `trangThai` và `dangPass`. Danh mục bộ lọc đến từ `v_DanhMucSan` qua `GET /api/courts`. |
| Trạng thái phiếu | `v_LichDatSan` đọc `PHIEU_DAT_SAN`. Các trạng thái gồm `CHO_COC`, `DA_XAC_NHAN`, `DANG_SU_DUNG`, `CHO_TAT_TOAN`, `HOAN_TAT`, `DA_HUY`, `HET_HAN`. View hiển thị phiếu đã quá hạn giữ là `HET_HAN` theo giờ SQL ngay cả trước khi tác vụ `HoldExpiryWorker` gọi `proc_GiaiPhongGiuCho` để cập nhật. |
| Pass sân | `v_TinPassSanDangMo` xác định cờ đang đăng pass, tách khỏi trạng thái phiếu. `proc_NhanPassSan` đổi `PHIEU_DAT_SAN.MaKH` trên phiếu gốc. Chi tiết đọc chủ hiện tại từ `v_LichDatSan` và các lần đăng, nhận, rút hoặc hết hiệu lực từ `TIN_PASS_SAN`, kèm tên người đăng và nhận từ `KHACH_HANG`. |
| Chi tiết phiếu | `v_LichDatSan`, `v_DanhMucSan` và `LOAI_SAN` cung cấp mã phiếu, sân, môn, loại sân, ngày lập, khung đặt, hạn giữ, thời gian nhận trả, lý do và thời điểm hủy. `KHACH_HANG` cung cấp mã, họ tên, điện thoại của chủ hiện tại. `NHAN_VIEN` cung cấp mã và tên người lập phiếu và người nhận sân. |
| Số tiền và giao dịch | `ReceptionLookupService` đọc giá sân đã chốt, cọc yêu cầu và hóa đơn trong `HOA_DON`. Hóa đơn nháp dùng `func_TinhCacKhoanTienHoaDon`, còn hóa đơn đã phát hành dùng các khoản đã lưu. Số thực thu và hoàn cọc tổng hợp từ `THANH_TOAN` có trạng thái `THANH_CONG`. Số còn phải thu bằng tổng chi phí trừ cọc thực thu và tất toán, tối thiểu bằng 0. Phiếu đã hủy, hết hạn hoặc hoàn tất có số còn phải thu bằng 0. Lịch sử giao dịch bao gồm các trạng thái thanh toán và mã tham chiếu. |
| Dòng hóa đơn | `InvoiceReadService` dùng chung truy vấn chi tiết từ `ReceptionChargesService`. `CHI_TIET_DICH_VU` và `CHI_TIET_SAN_PHAM` lưu số lượng và đơn giá đã áp dụng khi ghi nhận. |

| Endpoint | Kết quả |
| --- | --- |
| `GET /api/management/bookings` | Tra cứu theo `q`, `ngay` dạng `YYYY-MM-DD`, `maMon`, `maSan`, `trangThai`, `dangPass`. Ưu tiên mã phiếu trùng chính xác, sau đó sắp xếp theo ngày lập giảm dần. |
| `GET /api/management/booking-schedule` | Dùng cùng bộ lọc, mặc định ngày SQL Server, sắp xếp theo giờ bắt đầu, tên sân và mã phiếu. |
| `GET /api/management/bookings/{id}` | Chi tiết phiếu, khách, nhân viên, số tiền, tóm tắt hóa đơn và lịch sử pass. |
| `GET /api/management/bookings/{id}/payments` | Giao dịch theo phiếu, thứ tự mới nhất trước. |
| `GET /api/management/bookings/{id}/invoice` | Hóa đơn và dòng dịch vụ, sản phẩm theo phiếu. |

Danh sách phiếu, lịch và giao dịch dùng `page` bắt đầu từ 1, `pageSize` mặc định 20 và tối đa 50, kèm `hasMore`. Policy JWT `QUAN_LY` và `AuthService` kiểm tra tài khoản hoạt động, vai trò hiện hành và hồ sơ nhân viên `DANG_LAM`. Các tuyến này chỉ đọc dữ liệu nghiệp vụ của cơ sở trong database Vào Sân.

`ManagerBookingsFragment` và `ManagerBookingDetailsFragment` dùng Retrofit, coroutine và XML dùng chung của màn tra cứu. Tra cứu đã thay danh sách và chi tiết phiếu mẫu trong `BookingRepository` bằng SQL Server, bỏ luồng duyệt hoàn demo khỏi màn Lịch đặt. Màn hiển thị trạng thái tải, danh sách trống và nút thử lại khi lỗi. QL02 dùng schema BC4 hiện có và được rà soát tĩnh trên mã nguồn.

## Tích hợp duyệt và xác nhận hoàn cọc (QL03)

| Khâu | Nguồn SQL Server và quy tắc |
| --- | --- |
| Khách gửi yêu cầu | `CustomerBookingService` khóa phiếu của chính chủ hiện tại, gọi `proc_HuyDatSan` và đọc thời điểm hủy đã lưu trong `PHIEU_DAT_SAN`. Hủy ít nhất 12 tiếng trước giờ chơi và có giao dịch `DAT_COC` thành công thì dùng số cọc thực thu và tài khoản nhận khách nhập để gọi `proc_YeuCauHoanCoc`. Hai bước nằm trong cùng giao dịch, nên lỗi tạo yêu cầu đủ điều kiện sẽ hoàn tác thao tác hủy. |
| Danh sách và lịch sử | `ManagementRefundService` đọc `v_YeuCauHoanCoc`, nối phiếu, sân, khách, nhân viên, hóa đơn và khoản cọc gốc. Bộ lọc khoảng ngày theo ngày gửi yêu cầu và bao gồm hai ngày đầu, cuối. Ngày có định dạng `YYYY-MM-DD` theo giờ địa phương SQL Server. |
| Số tiền đề nghị và số dư | `CHO_XU_LY` và `TU_CHOI` giữ số tiền đề nghị trên `THANH_TOAN.SoTien`. Với khoản được duyệt hoặc đã hoàn, giá trị này là số tiền duyệt. API lấy số tiền gốc từ bản ghi duyệt duy nhất, đúng mã giao dịch và đối chiếu được số tiền duyệt trong `NHAT_KY_HE_THONG`. Lịch sử thiếu bản ghi phù hợp hiển thị **Không có dữ liệu**. Số dư của yêu cầu = cọc thực thu trừ các khoản hoàn khác đang chờ, đã duyệt hoặc đã hoàn. |
| Duyệt và từ chối | JWT phải là `QUAN_LY`. `AuthService` đọc `TAI_KHOAN` hoạt động và `NHAN_VIEN.DANG_LAM`, trả mã nhân viên cho `proc_DuyetHoanCoc`. Thủ tục chỉ xử lý `CHO_XU_LY`, ghi người duyệt và nhật ký. Duyệt toàn bộ hoặc một phần chuyển sang `DA_DUYET` nếu số tiền dương, trong số đề nghị và số dư. Từ chối chuyển sang `TU_CHOI`. |
| Xác nhận chuyển tiền | Sau khi chuyển khoản thủ công tại ngân hàng, quản lý nhập số tiền đúng bằng số đã duyệt và mã tham chiếu thực tế. `proc_XacNhanHoanCoc` chuyển `DA_DUYET` sang `THANH_CONG`, lưu thời điểm hoàn tất. API ghi tài khoản xác nhận vào nhật ký. |
| Chống trùng | API khóa phiếu, hóa đơn và giao dịch khi chuyển trạng thái. `trigger_ThanhToan_KiemTra` đối chiếu phiếu đã hủy đúng hạn, cọc gốc thành công, hóa đơn và tổng khoản hoàn. `UX_ThanhToan_ThamChieu` giữ mã tham chiếu duy nhất. Gọi lại xác nhận với cùng yêu cầu, số tiền và mã tham chiếu trả bản ghi hiện tại mà không tạo thêm nhật ký hay thông báo. |
| Thông báo | `NotificationService` ghi vào `THONG_BAO` trong cùng giao dịch xử lý. Sự kiện duyệt, từ chối và hoàn tất có loại riêng và dùng mã khoản hoàn làm đối tượng. `UX_ThongBao_SuKien` chống gửi lặp. Khách có tài khoản liên kết đọc kết quả trong màn Thông báo hiện có. |

| Endpoint | Kết quả |
| --- | --- |
| `GET /api/management/refunds` | Tra tên khách, mã phiếu hoặc mã giao dịch bằng `q`, lọc `trangThai`, `tuNgay`, `denNgay` và phân trang. |
| `GET /api/management/refunds/{id}` | Chi tiết yêu cầu, khoản cọc, thông tin nhận tiền và giới hạn hoàn. |
| `POST /api/management/refunds/{id}/approve` | Nhận `soTienDuyet`, mặc định toàn bộ khi gửi đối tượng JSON rỗng. |
| `POST /api/management/refunds/{id}/reject` | Từ chối yêu cầu đang chờ. |
| `POST /api/management/refunds/{id}/confirm-payment` | Nhận `soTien`, `maThamChieu`, `daHoanTien` để xác nhận chuyển tiền. |

Tab **Hoàn cọc** Android dùng Retrofit và các màn quản lý mới thay cho danh sách và duyệt cục bộ. Sau thao tác, màn hiển thị kết quả từ API và tải lại danh sách khi quay về. QL03 dùng schema BC4 và [03-reception-notifications.sql](03-reception-notifications.sql) hiện có. Phần triển khai được rà soát tĩnh.

## Tích hợp lịch làm việc và đổi ca của quản lý (QL04–QL06)

| Khâu | Nguồn SQL Server và quy tắc |
| --- | --- |
| Xem lịch tuần | `ManagementStaffService` dùng lại truy vấn `StaffShiftService.Rows` từ `PHAN_CA` và `CA_LAM_VIEC`, nối `NHAN_VIEN` lấy tên lễ tân. Tuần từ thứ Hai đến Chủ nhật theo ngày SQL. Quản lý thấy cả lịch nháp và đã công bố. |
| Phân ca | Chọn lễ tân có tài khoản `LE_TAN`, `HOAT_DONG` và hồ sơ `DANG_LAM`, khung ca có sẵn, ngày và quầy A/B. Backend chỉ tạo hoặc sửa phân ca nháp chưa bắt đầu. Chỉ mục duy nhất và `trigger_PhanCa_ChongTrung` chặn trùng ca cho nhân viên hoặc quầy, kể cả các dòng nháp. |
| Công bố tuần | `proc_CongBoLichTuan` gọi `proc_CongBoLich` để đặt `ThoiDiemCongBo` trên các dòng nháp, ghi `NHAT_KY_HE_THONG` và gửi `THONG_BAO` cho người được phân ca cùng giao dịch. Lễ tân chỉ đọc lịch đã công bố. Kiểm tra ca đang trực và tất toán tiếp tục dùng mốc giờ SQL và phân ca cá nhân. |
| Xem yêu cầu | `YEU_CAU_DOI_CA` lưu hai phân ca, người giữ ca lúc gửi, lý do, trạng thái và người xử lý. Phân trang, lọc theo `CHO_DUYET`, `DA_DUYET`, `TU_CHOI`. Với yêu cầu cũ thiếu danh tính lúc gửi, quản lý có thể xem hoặc từ chối. |
| Xử lý yêu cầu | API lấy mã người duyệt từ JWT và `NHAN_VIEN`, khóa yêu cầu và gọi `proc_DuyetDoiCa` bản 02. Thủ tục chỉ xử lý yêu cầu đang chờ và kiểm tra lại hai ca đã công bố, chưa bắt đầu và vẫn thuộc đúng người. Khi duyệt, cập nhật `MaNV` trên cả hai dòng cùng giao dịch, giữ nguyên ngày, khung giờ và quầy, rồi trigger kiểm tra chồng giờ. |
| Đồng bộ lễ tân | `trigger_DoiCa_ThongBao` của script 03 gửi kết quả cho người yêu cầu và gửi thông báo lịch đổi cho lễ tân còn lại khi duyệt. Hai người đọc lịch mới từ `PHAN_CA` qua API cá nhân. |

Các tuyến `api/management/shifts` (GET, POST), `shifts/options` (GET), `shifts/{id}` (PUT), `shifts/publish` (POST), `shift-swap-requests` và `shift-swap-requests/{id}` (GET), `shift-swap-requests/{id}/decision` (POST) đều yêu cầu JWT `QUAN_LY` và nhân viên đang làm việc.

## Tích hợp tra cứu hóa đơn và giao dịch quản lý (QL07)

| Khâu | Nguồn SQL Server và quy tắc |
| --- | --- |
| Danh mục hóa đơn | `InvoiceReadService` dùng `HOA_DON` và `v_LichDatSan` để xem cả `NHAP`, `DA_LAP` và `DA_HUY`. `HOA_DON.MaNVLap` nối `NHAN_VIEN` để lấy người lập hóa đơn. `v_LichDatSan` cung cấp khách hiện tại, sân, môn, khung giờ và trạng thái phiếu từ `PHIEU_DAT_SAN` cùng các nguồn liên quan. API hóa đơn đã phát hành của lễ tân và khách hàng tiếp tục dùng `v_HoaDon`. |
| Lọc và sắp xếp | Lọc khoảng ngày theo `HOA_DON.NgayLap`, bao gồm ngày đầu và cuối, và kết hợp trạng thái, sân và môn. Tìm theo mã hóa đơn, mã phiếu, tên khách, điện thoại hoặc tên sân. Xếp theo `NgayPhatHanh` nếu có, nếu chưa phát hành dùng `NgayLap`, rồi phân thứ tự ổn định bằng mã hóa đơn. |
| Chi phí | Truy vấn hóa đơn dùng chung của `ReceptionLookupService` lấy tiền đã chốt trên `HOA_DON` khi `DA_LAP`, và dùng `func_TinhCacKhoanTienHoaDon` khi `NHAP`. Chi tiết lấy số lượng, `DonGiaApDung` và thành tiền từ `CHI_TIET_DICH_VU`, `CHI_TIET_SAN_PHAM` qua `ReceptionChargesService`. `PHIEU_DAT_SAN.TienSanDaChot` đã bao gồm gia hạn. `TongTien` là cột computed. Hóa đơn đã hủy giữ dòng lịch sử để tra cứu, tổng thanh toán và số phải thu không áp dụng. |
| Đối soát | Tổng thực thu cọc, tất toán và hoàn cọc lấy riêng theo `LoaiThanhToan` của `THANH_TOAN` với `TrangThai = 'THANH_CONG'`. Còn phải thu tạm tính = max(0, tổng chi phí − cọc thực thu − tất toán thực thu) với hóa đơn nháp của phiếu còn hiệu lực. Phiếu đã hủy, hết hạn hoặc hoàn tất không có số còn phải thu. |
| Giao dịch | Truy vấn dùng chung đọc `THANH_TOAN` theo `MaHoaDon`. DTO trả loại, số tiền, phương thức, trạng thái, thời điểm, mã tham chiếu và mã giao dịch gốc nếu có. Màn tra cứu toàn cơ sở thêm mã phiếu và hóa đơn, lọc loại hoặc trạng thái và tìm theo mã. Tài khoản ngân hàng, chủ tài khoản và thông tin thanh toán nhạy cảm nằm ngoài DTO tra cứu. |
| Phân quyền | `ManagementController` dùng policy JWT `QUAN_LY` và `AuthService` để kiểm tra tài khoản hoạt động, nhân viên `DANG_LAM`. Các tuyến QL07 chỉ đọc. Android mở chi tiết phiếu QL02 hoặc điều hướng sang QL03 khi chọn một giao dịch hoàn cọc. `proc_TatToan` tiếp tục thuộc luồng lễ tân. |

| Endpoint | Kết quả |
| --- | --- |
| `GET /api/management/invoices` | Danh sách hóa đơn với `q`, `tuNgay`, `denNgay`, `trangThai`, `maMon`, `maSan`. Ngày dùng `YYYY-MM-DD`. |
| `GET /api/management/invoices/{id}` | Chi tiết hóa đơn và tổng tiền theo trạng thái. |
| `GET /api/management/invoices/{id}/charges` | Chi tiết dịch vụ và sản phẩm đã ghi nhận. |
| `GET /api/management/invoices/{id}/payments` | Lịch sử giao dịch của hóa đơn. |
| `GET /api/management/payments` | Tra cứu toàn cơ sở theo `q`, `loaiThanhToan` và `trangThai`. |

Danh sách hóa đơn và giao dịch hỗ trợ `page`, `pageSize` và `hasMore`. Tab **Hóa đơn** và màn giao dịch dùng Retrofit để đọc SQL Server. QL07 dùng schema BC4 hiện có và được rà soát tĩnh.

## Tích hợp báo cáo thu chi quản lý (QL08)

| Khâu | Nguồn SQL Server và quy tắc |
| --- | --- |
| Mốc ghi nhận | Dùng ngày địa phương của `THANH_TOAN.ThoiDiemHoanTat` và trạng thái `THANH_CONG`. Khi truy vấn theo sân, phạm vi được mở từ đầu ngày bắt đầu và kết thúc trước 00:00 của ngày kế sau ngày cuối. |
| Công thức | Thu cọc = tổng `SoTien` của `DAT_COC`. Thu tất toán = tổng `SoTien` của `TAT_TOAN`. Chi hoàn cọc = tổng `SoTien` của `HOAN_COC`. Tổng thu = thu cọc + thu tất toán. Thu ròng = tổng thu − chi hoàn cọc. Thu ròng là dòng tiền sau hoàn cọc, còn lợi nhuận cần thêm dữ liệu lương, hàng nhập và các chi phí vận hành. |
| Dữ liệu đưa vào báo cáo | Hóa đơn liên kết giao dịch với phiếu, sân và môn. Giá niêm yết, `HOA_DON.TongTien`, giao dịch chưa thành công và tiền pass giữa khách nằm ngoài tổng thu chi. Tiền tất toán đã phản ánh phần tiền còn phải thu sau cọc. |
| Tổng hợp theo môn | `v_ThuChiTheoNgay` cung cấp ngày SQL, mã môn và các khoản thu chi đã tổng hợp. `CashFlowReportService` dùng view cho dashboard QL01 và các tuyến QL08 không yêu cầu chi tiết sân. `MON_THE_THAO` cung cấp tên môn. |
| Tổng hợp theo sân | Truy vấn `THANH_TOAN` nối `HOA_DON`, `PHIEU_DAT_SAN`, `SAN`, `LOAI_SAN` và cộng số tiền theo ngày và sân trong SQL. Báo cáo gộp sử dụng cùng tập hàng tổng hợp để tính tổng, biểu đồ và bảng. Cùng ngày và bộ lọc, các khoản thu chi áp dụng cùng công thức với dashboard. |
| Khoảng thời gian và nhóm | Hôm nay, tuần này và tháng này lấy từ đồng hồ SQL Server. Tuần bắt đầu thứ Hai. Khoảng tùy chọn tối đa 366 ngày, tính cả hai đầu. Có thể chọn nhóm ngày, tuần hoặc tháng và kết hợp môn với sân. Các nhóm giao một phần với kỳ được cắt theo ngày đầu và cuối của báo cáo. Backend điền số 0 cho ngày hoặc kỳ thiếu giao dịch sau khi truy vấn hoàn tất. |
| Hiển thị và phân quyền | `ManagementCashFlowController` yêu cầu JWT `QUAN_LY` và nhân viên đang làm việc. Kotlin nhận các tổng số tiền dạng số thập phân, vẽ biểu đồ cột tổng thu và thu ròng, hiển thị tỷ trọng tổng thu theo môn và bảng chi tiết. Các sân trong phạm vi được xếp theo thu ròng cao hoặc thấp, kể cả sân có giá trị 0. |

| Endpoint | Kết quả |
| --- | --- |
| `GET /api/management/reports/cash-flow` | Báo cáo gộp cho Android, gồm tổng hợp, chuỗi thời gian, số liệu theo môn và sân. |
| `GET /api/management/reports/cash-flow/summary` | Kỳ báo cáo, cờ có giao dịch và 5 chỉ số thu chi. |
| `GET /api/management/reports/cash-flow/timeline` | Số liệu theo ngày, tuần hoặc tháng. |
| `GET /api/management/reports/cash-flow/by-sport` | Số liệu theo môn thể thao. |
| `GET /api/management/reports/cash-flow/by-court` | Số liệu theo sân theo thứ tự thu ròng giảm dần. |

Tham số gồm `period`, `fromDate`, `toDate`, `sportId`, `courtId` và `groupBy`. Màn Android cập nhật biểu đồ và bảng từ cùng phản hồi. Khi lỗi kết nối, màn báo lỗi và cho thử lại. QL08 dùng schema BC4 hiện có và được rà soát tĩnh.

## Tích hợp hồ sơ và thông báo quản lý (QL10)

| Khâu | Nguồn SQL Server và quy tắc |
| --- | --- |
| Hồ sơ | `EmployeeProfileService` dùng tài khoản và vai trò từ JWT để nối `TAI_KHOAN` với `NHAN_VIEN`. Hiển thị riêng `VaiTro` và `ChucVu`. `GET /api/employees/me` và `PUT /api/employees/me` hỗ trợ `LE_TAN` và `QUAN_LY`. Ca đang trực áp dụng riêng cho lễ tân. DTO chỉ nhận `email` và `diaChi`. Sau khi ghi SQL, Retrofit cập nhật liên hệ trong phiên RAM. |
| Bảo mật phiên | `GET /api/auth/me` và `POST /api/auth/change-password` dùng cơ chế xác thực hiện có. `PasswordHasher` kiểm tra mật khẩu và `proc_DoiMatKhau` ghi hash mới. JWT cũ hết hiệu lực theo phiên bản mật khẩu. Đăng xuất hoặc đổi mật khẩu thành công xóa phiên RAM và thay gốc điều hướng. |
| Nhận thông báo mới | `trigger_HoanCoc_ThongBaoQuanLy` bắt giao dịch `HOAN_COC` mới ở trạng thái `CHO_XU_LY`. `trigger_DoiCa_ThongBaoQuanLy` bắt yêu cầu mới có hai nhân viên được xác định ở trạng thái `CHO_DUYET`. SQL ghi `THONG_BAO` cùng giao dịch với sự kiện. Người nhận là quản lý `HOAT_DONG`, `DANG_LAM` tại cơ sở duy nhất của schema. `UX_ThongBao_SuKien` giới hạn một thông báo cho mỗi người nhận, loại sự kiện và đối tượng. |
| Đọc thông báo | `NotificationService` lọc theo tài khoản JWT, đếm chưa đọc, dùng `proc_DocThongBao` cho một dòng và cập nhật các dòng chưa đọc cho thao tác đánh dấu tất cả. Tuyến dùng chung là `GET /api/notifications`, `GET /api/notifications/unread-count`, `PATCH /api/notifications/{id}/read` và `PATCH /api/notifications/read-all`. |
| Điều hướng | Mã đối tượng của `YEU_CAU_HOAN_COC` trỏ đến chi tiết giao dịch hoàn cọc. `YEU_CAU_DOI_CA` trỏ đến chi tiết yêu cầu đổi ca. Backend trả mã chỉ khi còn đối tượng đúng loại. API mở chi tiết kiểm tra quyền quản lý riêng. Thông báo thiếu đối tượng hiển thị nội dung. |
| Phạm vi sự kiện | Thủ tục công bố lịch gửi thông báo cho người được phân ca. Thông báo xử lý hoàn cọc và đổi ca gửi đúng khách hoặc lễ tân theo quy tắc tương ứng. Script 05 chỉ bổ sung hai sự kiện mới cho quản lý và không phát lại dữ liệu lịch sử. |

Áp dụng [05-management-notifications.sql](05-management-notifications.sql) sau [03-reception-notifications.sql](03-reception-notifications.sql). Script tạo hai trigger trên bảng hiện có. QL10 chưa thực thi script.

## Rà soát tĩnh QL01–QL10

| Nhóm | Liên kết đã đối chiếu trên mã nguồn |
| --- | --- |
| QL01 · Tổng quan | Dashboard đọc phiếu, trạng thái sân và bảng giá. Tỷ lệ lấp đầy dùng hợp các khoảng đặt hợp lệ trên thời lượng khai thác. Dữ liệu lịch sử dùng lịch giá ngày đã chọn. |
| QL02 · Lịch đặt | `ReceptionLookupService` và `InvoiceReadService` dùng truy vấn chung qua các tuyến quản lý riêng, bảo toàn chủ phiếu hiện tại và giá đã chốt. |
| QL03 · Hoàn cọc | `proc_DuyetHoanCoc` và `proc_XacNhanHoanCoc` xử lý hai bước riêng. Thông báo kết quả ghi cùng giao dịch để khách đọc qua API. |
| QL04 · Lịch làm việc | Màn tuần đọc `PHAN_CA`, `CA_LAM_VIEC` và phân biệt lịch nháp với lịch đã công bố. |
| QL05 · Phân ca và công bố | Chỉ sửa lịch nháp chưa bắt đầu. SQL kiểm tra xung đột, công bố lịch và thông báo cho lễ tân. |
| QL06 · Duyệt đổi ca | Duyệt qua thủ tục kiểm tra yêu cầu đang chờ và cập nhật hai phân ca. Hai nhân viên đọc lại lịch SQL. |
| QL07 · Hóa đơn | Quản lý đọc hóa đơn, dịch vụ, sản phẩm và các giao dịch do lễ tân xử lý. Quyền tất toán thuộc lễ tân. |
| QL08 · Thu chi | Dashboard và báo cáo dùng chung `CashFlowReportService`. Thu ròng bằng thu cọc cộng thu tất toán trừ chi hoàn cọc thành công. |
| QL09 · Vận hành sân | API quản lý và lễ tân đọc chung `SAN` và `v_LichDatSan`. Thủ tục kiểm tra lịch, đổi trạng thái và ghi nhật ký trong một giao dịch. |
| QL10 · Cá nhân và thông báo | Hồ sơ và hộp thư dùng chung. Các màn quản lý gọi Retrofit với phiên JWT, báo lỗi khi tải thất bại. |

Rà soát định tuyến, đăng ký DI, hợp đồng dữ liệu, phân quyền, trạng thái nghiệp vụ và vòng đời tải dữ liệu trên mã nguồn. Các màn quản lý không gọi `ensureStaffExamples()` hay dùng `DemoData`, `BookingRepository`, `CourtCatalog` hoặc `SharedPreferences` làm nguồn nghiệp vụ. Mã mẫu còn dùng trong kiểm thử lịch sử và các nguồn cục bộ phục vụ phần ngoài quản lý. Đợt này chỉ chỉnh sửa và rà soát tĩnh.

## Tích hợp quản lý tài khoản người dùng (AD01)

| Khâu | Nguồn SQL Server và quy tắc |
| --- | --- |
| Danh sách | `AdminAccountService` đọc `TAI_KHOAN` và hai hồ sơ liên kết `KHACH_HANG`, `NHAN_VIEN` qua EF Core. Giữ tài khoản thiếu hồ sơ, gồm cả quản trị viên. Tìm theo mã, họ tên, tên đăng nhập, số điện thoại đăng nhập hoặc liên hệ. Kết hợp lọc theo vai trò, trạng thái và phân trang. |
| Vai trò và dữ liệu | Dùng `KHACH`, `LE_TAN`, `QUAN_LY`, `QUAN_TRI`. Khách vãng lai nằm ngoài tập tài khoản. Phân biệt `TAI_KHOAN.SoDienThoaiDangNhap` với số liên hệ. Schema chưa có thời điểm tạo. DTO trả mã tài khoản và thông tin hồ sơ phục vụ tra cứu, loại trừ hash mật khẩu, JWT, CCCD và hệ số lương. |
| Đăng ký và duyệt | Đăng ký hiện tại tạo khách hàng ở trạng thái `HOAT_DONG` ngay khi thành công qua API số điện thoại và mật khẩu. Luồng OTP lịch sử thuộc đợt trước. AD01 duyệt các dòng thực tế đang `CHO_DUYET`. |
| Đổi trạng thái | Các chuyển đổi hợp lệ là `CHO_DUYET → HOAT_DONG`, `CHO_DUYET → TU_CHOI`, `HOAT_DONG → KHOA` và `KHOA → HOAT_DONG`. Backend lấy quản trị viên từ JWT, xác minh `QUAN_TRI / HOAT_DONG`, khóa dòng đích và so sánh trạng thái trước khi gọi `proc_DoiTrangThaiTaiKhoan`. Thủ tục chặn thay đổi tài khoản `QUAN_TRI`, bao gồm chính người thao tác. |
| Nhật ký | `proc_DoiTrangThaiTaiKhoan` ghi đúng một dòng `NHAT_KY_HE_THONG` với `DOI_TT_TAI_KHOAN`, mã quản trị viên, mã tài khoản đích, trạng thái mới và giờ SQL. Thay đổi trạng thái, nhật ký và thu hồi phiên được ghi trong cùng giao dịch. |
| Thu hồi phiên | `trigger_TaiKhoan_ThuHoiPhien` tăng `TAI_KHOAN.PhienBaoMat` khi tài khoản chuyển sang `KHOA`. `JwtService` dùng phiên bản bảo mật và hash mật khẩu để tạo dấu phiên `pv` có HMAC. Mỗi yêu cầu JWT xác thực lại tài khoản, vai trò, trạng thái và dấu phiên. JWT cũ vẫn bị từ chối sau khi mở khóa. Đăng nhập mới bị chặn khi khóa. Android xóa JWT trong RAM khi nhận HTTP 401 và mở lại màn đăng nhập. |
| Android | `AdminHomeFragment`, `AdminUserViews` và `AdminAccountDetailsFragment` thay `demoUserDirectory` bằng API qua Retrofit. Màn hiển thị trạng thái tải, kết quả trống và lỗi. Thao tác ghi cần xác nhận. Sau cập nhật, chi tiết dùng phản hồi SQL và danh sách tải lại khi quay về. |

| Endpoint | Kết quả |
| --- | --- |
| `GET /api/admin/accounts` | Danh sách theo `q`, `vaiTro`, `trangThai`, `page` và `pageSize`. |
| `GET /api/admin/accounts/summary` | Tổng số tài khoản và số lượng theo trạng thái. |
| `GET /api/admin/accounts/{id}` | Chi tiết tài khoản và hồ sơ liên quan. |
| `PATCH /api/admin/accounts/{id}/status` | Ghi trạng thái mới nếu trạng thái hiện tại khớp, trả chi tiết mới nhất sau cập nhật. |

Áp dụng [06-admin-account-security.sql](06-admin-account-security.sql) sau [01-auth-phone.sql](01-auth-phone.sql) và trước khi triển khai Backend AD01. Script thêm một cột có giá trị mặc định và một trigger trên bảng hiện có. JWT phát hành trước khi cập nhật dùng dấu phiên cũ nên người dùng cần đăng nhập lại. Đợt này chỉ rà soát tĩnh, chưa thực thi script.

## Tích hợp phân quyền nhân viên (AD02)

| Khâu | Nguồn SQL Server và quy tắc |
| --- | --- |
| Danh sách và chi tiết | `AdminEmployeeService` nối `NHAN_VIEN` với `TAI_KHOAN` theo mã tài khoản. Truy vấn tìm kiếm, lọc và phân trang trong SQL. Hiển thị mã, tên, liên hệ, vai trò, chức vụ, trạng thái làm việc và trạng thái tài khoản. `VaiTro` quyết định quyền truy cập, còn `ChucVu` là thông tin nhân sự. |
| Điều kiện | Chỉ cho phép `LE_TAN → QUAN_LY` hoặc `QUAN_LY → LE_TAN` khi có tài khoản hợp lệ và nhân viên `DANG_LAM`. SQL kiểm tra người thao tác là `QUAN_TRI / HOAT_DONG`. Vai trò đích không áp dụng cho `KHACH` hay `QUAN_TRI`. Theo thủ tục, trạng thái tài khoản đích được giữ nguyên và chỉ ảnh hưởng khả năng đăng nhập. |
| Kiểm tra trước thao tác | Backend dùng thời gian SQL và lịch đã công bố trong `PHAN_CA` nối `CA_LAM_VIEC` để đếm ca đang trong khung giờ và ca sắp tới. Đếm yêu cầu `CHO_DUYET` theo nhân viên lưu lúc gửi, hoặc theo phân ca liên kết đối với yêu cầu cũ thiếu danh tính. Quản trị viên xem các cảnh báo trước khi xác nhận. Điều kiện đổi quyền lấy từ thủ tục. |
| Ghi nhận phân quyền | Backend lấy mã quản trị viên từ JWT, khóa hồ sơ và tài khoản đích, đối chiếu vai trò đang xem, rồi gọi `proc_PhanVaiTroNhanVien`. Thủ tục cập nhật `TAI_KHOAN.VaiTro` và ghi một dòng `NHAT_KY_HE_THONG` với `PHAN_VAI_TRO`, tài khoản thực hiện, mã nhân viên, vai trò mới và thời gian SQL. |
| Nghiệp vụ liên quan | Dữ liệu lịch, đổi ca, hóa đơn và hồ sơ nhân sự được giữ lại. Lễ tân cần tài khoản phù hợp và phân ca đã công bố đang trực để tất toán. Thủ tục duyệt đổi ca kiểm tra lại hai nhân viên còn có vai trò lễ tân. Quyền công bố lịch và xử lý hoàn cọc được kiểm tra theo vai trò quản lý hiện tại. |
| Thu hồi phiên | Script 07 mở rộng `trigger_TaiKhoan_ThuHoiPhien` của AD01. Mỗi lần đổi vai trò tăng `PhienBaoMat` trong giao dịch phân quyền. API chỉ ghi nhận thành công khi phiên bản tăng, nếu thiếu cập nhật SQL thì hoàn tác. `AuthService` kiểm tra cả vai trò và dấu phiên JWT, nên JWT cũ vẫn bị từ chối sau khi đổi trở lại vai trò ban đầu. Android xử lý HTTP 401 bằng cơ chế phiên RAM hiện có và chọn actor theo tài khoản khi đăng nhập lại. |

| Endpoint | Kết quả |
| --- | --- |
| `GET /api/admin/employees` | Tìm kiếm, lọc và phân trang danh sách nhân viên. |
| `GET /api/admin/employees/{id}` | Nhân viên và tài khoản liên kết theo `MaNV`. |
| `GET /api/admin/employees/{id}/role-change-conditions` | Điều kiện phân quyền và các cảnh báo từ lịch và yêu cầu đổi ca. |
| `PATCH /api/admin/employees/{id}/role` | Đối chiếu vai trò hiện tại và xác nhận vai trò mới. |

Áp dụng [07-admin-employee-role-security.sql](07-admin-employee-role-security.sql) sau [06-admin-account-security.sql](06-admin-account-security.sql). Script sửa trigger hiện có nên số lượng bảng, thủ tục và trigger giữ nguyên. AD02 chỉ được rà soát tĩnh. Script 07 chưa được thực thi.

## Tích hợp danh mục môn thể thao (AD03)

| Khâu | Nguồn SQL Server và quy tắc |
| --- | --- |
| Cấu trúc | `MON_THE_THAO.MaMon varchar(20)` là khóa chính. `TenMon nvarchar(60)` bắt buộc, duy nhất và hỗ trợ tiếng Việt. `LOAI_SAN` và `YEU_CAU_CAP_KEO` tham chiếu mã môn. Sân, bảng giá, phiếu đặt và tin pass liên kết qua sân và loại sân. |
| Danh sách và chi tiết | EF Core đọc môn và đếm `LOAI_SAN`, `SAN` theo mã. Môn chưa có sân có số lượng bằng 0. Quản trị viên tìm theo mã hoặc tên và phân trang ở Backend. |
| Thêm và đổi tên | Backend dùng quyền `QUAN_TRI`, xác minh tài khoản đang hoạt động và validate độ dài. Khi gọi thủ tục upsert `proc_LuuMonTheThao`, API giữ khóa trên mã hoặc khoảng khóa tương ứng. POST yêu cầu mã chưa tồn tại, PUT yêu cầu mã đã tồn tại. Tên trùng theo collation do truy vấn và ràng buộc UNIQUE chặn, kể cả ghi đồng thời. |
| Nhật ký | `SportCatalogService` ghi `THEM_MON_THE_THAO` hoặc `DOI_TEN_MON_THE_THAO` vào `NHAT_KY_HE_THONG` trong giao dịch gọi thủ tục, gồm tài khoản, mã môn, tên mới và tên cũ khi đổi tên. Gửi lại cùng tên giữ nguyên dữ liệu và số nhật ký. |
| Danh mục dùng chung | `GET /api/sports` và tuyến `/api/matchmaking/sports` dùng cùng truy vấn từ `MON_THE_THAO`. Khách vãng lai, khách hàng, cáp kèo và admin dùng danh mục này. Tìm trận gửi `maMon` tới API. API danh sách sân trả `maMon`, `tenMon`. Hình minh họa mặc định dùng được cho mã chưa có trong enum Kotlin. |
| Dữ liệu các vai trò | `v_DanhMucSan` và các truy vấn sân đọc tên môn hiện tại. Lễ tân giữ sân từ sân đủ điều kiện và tra cứu theo dữ liệu SQL. Quản lý lọc phiếu, hóa đơn và thu chi theo mã môn, các báo cáo tiếp tục dùng cùng dữ liệu thu chi. Phiếu và tin pass giữ mã sân, đọc tên môn theo liên kết hiện có, giữ nguyên giá đã chốt. |

| Endpoint | Kết quả |
| --- | --- |
| `GET /api/sports` | Danh mục chung mã và tên môn. |
| `GET /api/admin/sports`, `GET /api/admin/sports/{id}` | Danh sách tìm kiếm và chi tiết môn, kèm số loại sân và sân. |
| `POST /api/admin/sports`, `PUT /api/admin/sports/{id}` | Thêm môn hoặc đổi tên. |
| `GET /api/customer/courts/{id}` | Chi tiết sân theo mã, dùng chung dữ liệu với danh sách sân. |

Android giữ enum cho trình bày các môn quen thuộc và đọc dữ liệu cục bộ BC3 cũ. Danh sách môn nghiệp vụ và lựa chọn trên màn quản trị lấy từ API. Khi chưa có sân cho môn mới, màn tìm kiếm hiển thị kết quả trống. Đặt sân dùng báo giá hiện có cho khung giờ được chọn thay cho giả định ba dòng giá của danh mục cục bộ. AD03 dùng SQL BC4 hiện có và được rà soát tĩnh.

## Tích hợp danh mục loại sân (AD04)

| Khâu | Nguồn SQL Server và quy tắc |
| --- | --- |
| Cấu trúc | `LOAI_SAN` gồm `MaLoaiSan varchar(20)` khóa chính, `MaMon varchar(20)` khóa ngoại, `TenLoaiSan nvarchar(40)`, `SoNguoi tinyint` và `KichThuoc nvarchar(50)` có thể bỏ trống. Một môn có nhiều loại sân. Mỗi dòng `SAN` và `BANG_GIA_SAN` tham chiếu một loại sân. Phiếu đặt và đề xuất cáp kèo liên kết đến sân thực tế. |
| Đọc danh mục | `CourtTypeCatalogService` nối `LOAI_SAN` với `MON_THE_THAO`, đếm sân và khung giá. Tuyến quản trị tìm theo mã hoặc tên và lọc theo môn. Danh sách sân và khung giá truy vấn theo `MaLoaiSan`, gồm cả khung giá ngoài kỳ hiện hành. |
| Tạo và sửa | POST nhận môn đã tồn tại, tên, 1–255 người mỗi bên và kích thước nếu có. `proc_LuuLoaiSan` tự sinh mã qua OUTPUT. PUT xác định `MaMon` từ dòng loại sân được khóa, giữ nguyên mã và môn. SQL dùng `UNIQUE(MaMon, TenLoaiSan)` để chặn tên trùng trong cùng môn. |
| Sức chứa | `SoNguoi` là số người mỗi bên. `proc_DeXuatCapKeo` giữ nguyên điều kiện tổng người của hai yêu cầu không vượt `2 × SoNguoi`. `trigger_LoaiSan_BaoVeSucChua` chặn giảm khi có sân `DANG_SU_DUNG` hoặc khi đề xuất chờ phản hồi còn giờ, hay kèo đã chốt còn phiếu hiệu lực, sẽ vượt sức chứa mới. `trigger_DeXuatCapKeo_SucChua` đối chiếu lại sức chứa và giữ khóa loại sân khi ghi đề xuất. Xung đột trả lỗi, dữ liệu lịch và cáp kèo được giữ nguyên. |
| Nhật ký | Cùng giao dịch với thủ tục, `AdminAuditLog` ghi `THEM_LOAI_SAN` hoặc `SUA_LOAI_SAN` vào `NHAT_KY_HE_THONG`, dùng tài khoản từ JWT. Gửi lại giá trị giống hệt ghi nhận kết quả hiện tại và giữ nguyên nhật ký. |
| Đồng bộ | `v_DanhMucSan` cung cấp mã và tên loại sân, môn và sức chứa. Danh sách sân bóng đá bỏ chip 5/7/11 cố định để lọc theo mã loại sân SQL. Lễ tân dùng mã loại sân khi lọc sân giữ hộ. Form sân và bản nháp giá lấy danh mục từ API, kể cả khi loại sân chưa có sân hoặc giá. AD05 ghi sửa sân qua REST API. AD06 quản lý bảng giá thực tế qua REST API. |

| Endpoint | Kết quả |
| --- | --- |
| `GET /api/court-types` | Đọc chung, có thể lọc `maMon`. |
| `GET /api/admin/court-types`, `GET /api/admin/court-types/{id}` | Tìm kiếm quản trị và chi tiết. |
| `GET /api/admin/court-types/{id}/courts`, `GET /api/admin/court-types/{id}/prices` | Danh sách sân và khung giá liên quan. |
| `POST /api/admin/court-types`, `PUT /api/admin/court-types/{id}` | Tạo loại hoặc đổi tên, sức chứa và kích thước. |

[08-admin-court-type-capacity.sql](08-admin-court-type-capacity.sql) bổ sung hai trigger, dùng cấu trúc bảng và thủ tục BC4. API từ chối giảm sức chứa khi thiếu trigger bảo vệ. Script chưa được thực thi. AD04 được rà soát tĩnh.

## Tích hợp quản lý sân và vận hành (AD05)

| Khâu | Nguồn SQL Server và quy tắc |
| --- | --- |
| Danh mục | `SAN` giữ mã, tên duy nhất, địa chỉ, mô tả và `TrangThaiVanHanh`. `LOAI_SAN` cung cấp môn và sức chứa, `BANG_GIA_SAN` lưu giá theo loại. `v_DanhMucSan` phục vụ danh sách đọc chung. |
| Ghi sân | `proc_LuuSan` sinh `MaSan` qua OUTPUT, dùng trạng thái mặc định `SAN_SANG`. Backend xác minh loại thuộc môn đã chọn. Khóa dòng sân được giữ khi kiểm tra và lưu. Thủ tục kiểm tra mọi phiếu trong `PHIEU_DAT_SAN` trước khi đổi loại, kể cả phiếu đã hủy hoặc hoàn tất. |
| Vận hành | Policy `COURT_OPERATIONS` cho phép thêm `QUAN_TRI`. Service xác minh tài khoản đang hoạt động. `proc_DoiTrangThaiSan` khóa sân, kiểm tra trạng thái hiện tại, lịch hiệu lực, hạn giữ chỗ và lượt đã nhận chưa trả. `proc_DatSan` dùng khóa trên cùng dòng sân. |
| Nhật ký | `AdminAuditLog` ghi `THEM_SAN` hoặc `SUA_SAN` cùng giao dịch. `proc_DoiTrangThaiSan` ghi `DOI_TRANG_THAI` kèm lý do và tài khoản từ JWT. |
| Đồng bộ | Form sân và danh sách quản trị đọc REST API. Khách vãng lai, khách hàng, lễ tân và quản lý đọc cùng dữ liệu SQL. `func_TimSanTrong` yêu cầu sân sẵn sàng, lịch trống và giá hợp lệ. |

Các tuyến `GET /api/admin/courts`, `GET /api/admin/courts/{id}`, `POST /api/admin/courts` và `PUT /api/admin/courts/{id}` yêu cầu `QUAN_TRI`. Xem lịch và đổi trạng thái dùng `GET /api/reception/courts/{id}` và `PATCH /api/reception/courts/{id}/operational-status`. AD05 dùng schema và thủ tục BC4 hiện có. Phần triển khai được rà soát tĩnh.

## Tích hợp bảng giá theo loại sân (AD06)

| Khâu | Nguồn SQL Server và quy tắc |
| --- | --- |
| Mô hình | `BANG_GIA_SAN` có `MaGia varchar(20)`, `MaLoaiSan varchar(20)` tham chiếu `LOAI_SAN`, `LoaiNgay varchar(10)`, hai cột giờ `time(0)`, `DonGiaGio decimal(12,0)` và hai ngày `date`. `HieuLucDen` có thể NULL. Các sân cùng loại dùng chung bảng giá. |
| Ngày và hiệu lực | `func_TienSan` ưu tiên cấu hình `LE` của loại sân tại ngày thuê, sau đó chọn `CUOI_TUAN` vào thứ Bảy hoặc Chủ nhật, hoặc `THUONG`. Giá lễ chỉ một ngày và không lấy giá loại ngày khác nếu bị thiếu giờ. Trạng thái sắp, đang hoặc hết hiệu lực dựa vào ngày SQL và khoảng ngày đóng ở cả hai đầu. |
| Kiểm tra giao nhau | Cùng loại sân và loại ngày, hai giá chồng lấn khi `A.GioBatDau < B.GioKetThuc` và `B.GioBatDau < A.GioKetThuc` và hai khoảng ngày giao nhau. NULL ở ngày kết thúc nghĩa là vô hạn. Trigger `trigger_BangGia_ChongLan` bỏ chính dòng đang sửa và chặn ghi xung đột. Backend tuần tự hóa thao tác ghi và giữ khóa dòng giá khi sửa hoặc thay thế. |
| Lưu và thay giá | `proc_LuuBangGia` sinh mã cho giá mới. Admin chỉ sửa trực tiếp khung tương lai. Kết thúc giá nghĩa là rút ngắn ngày cuối của giá thường hoặc cuối tuần từ hôm nay trở đi. Thay giá từ một ngày tương lai giữ cùng khung, cắt ngày cuối giá cũ vào ngày trước đó, rồi tạo phiên bản mới. Nếu bước ghi mới lỗi, giá cũ giữ nguyên. `AdminAuditLog` ghi thêm, sửa, kết thúc hoặc thay giá cùng giao dịch. |
| Tính tiền và liên kết | Preview dùng `func_TienSan`, cộng đơn giá nhân số giây giao nhau, chia 3600 và làm tròn một lần. Tổng số giây phủ phải đủ cả lượt thuê trong cùng ngày. Guest xem khung giá theo ngày SQL. Khách và lễ tân tạo phiếu bằng `proc_DatSan`, so sánh tiền sân và cọc đã chốt với báo giá trong giao dịch. `proc_GiaHanSan` và `proc_DoiLichDatSan` tiếp tục áp dụng quy tắc hiện có. Đổi bảng giá không cập nhật phiếu cũ, tin pass, giao dịch hay hóa đơn đã lập. |
| Android | Tab Bảng giá và liên kết từ loại sân mở `AdminPricesFragment`. Bộ lọc, chi tiết và thao tác gọi Retrofit. DatePicker, TimePicker và xác nhận được dùng trong form. Bản nháp giá ba mức cục bộ đã bỏ khỏi giao diện quản trị. |

API JWT `QUAN_TRI` gồm `GET /api/admin/prices`, `GET /api/admin/prices/{id}`, `POST /api/admin/prices`, `PUT /api/admin/prices/{id}`, `POST /api/admin/prices/{id}/end-effective-rate`, `POST /api/admin/prices/replace-effective-rate` và `POST /api/admin/prices/preview`. AD06 dùng bảng, thủ tục, trigger và hàm BC4 hiện có. Đợt này chỉ rà soát tĩnh.

## Tích hợp tra cứu nhật ký hệ thống (AD07)

Chức năng quản trị bổ sung dùng `NHAT_KY_HE_THONG` của BC4. Bảng gồm `MaNhatKy varchar(20)` là khóa chính, `MaTaiKhoan varchar(20)` tham chiếu `TAI_KHOAN`, `HanhDong varchar(32)`, `DoiTuong varchar(80)`, `NoiDung nvarchar(1000)` và `ThoiDiem datetime2(0)` theo thời gian SQL Server.

| Khâu | Nguồn SQL Server và quy tắc |
| --- | --- |
| Người thực hiện | `AdminAuditReadService` dùng EF Core đọc `NHAT_KY_HE_THONG`, nối `TAI_KHOAN` và tên trong `NHAN_VIEN` hoặc `KHACH_HANG`. Nếu thiếu hồ sơ, dùng tên đăng nhập. Vai trò hiển thị và bộ lọc lấy giá trị hiện tại của tài khoản. |
| Tìm và lọc | Từ khóa khớp mã nhật ký, mã tài khoản, tên đăng nhập, họ tên, hành động, đối tượng hoặc nội dung hiển thị. Kết hợp mã tài khoản chính xác, vai trò, hành động, loại đối tượng, ngày bắt đầu và ngày kết thúc. Ngày cuối được tính đến hết ngày theo SQL Server. Phân trang theo `ThoiDiem DESC, MaNhatKy DESC`. |
| Hành động và đối tượng | Bộ lọc lấy mã thực tế từ SQL. Loại đối tượng lấy tiền tố của `DoiTuong`. Dữ liệu cũ ghi mã phân ca hoặc tin pass trực tiếp được phân loại theo thủ tục ghi đã xác định. Hành động chưa có nhãn riêng hiển thị bằng mã đã lưu. |
| Chi tiết | Giữ nội dung đã ghi. Trường ngân hàng và mã tham chiếu trong nội dung `CHUYEN_HOAN_COC` cũ được che ở API trước khi tìm kiếm và hiển thị. Liên kết sang tài khoản, hồ sơ nhân viên hoặc sân xuất hiện khi mã đúng định dạng và đối tượng còn tồn tại. |
| Android | **Cá nhân → Nhật ký hệ thống** dùng `AdminAuditLogsFragment` và `AdminAuditRepository`. Bộ lọc, trang và chi tiết đọc qua Retrofit. |

| Nguồn nhật ký | Mã hành động |
| --- | --- |
| `proc_DoiTrangThaiTaiKhoan`, `proc_PhanVaiTroNhanVien`, `proc_DoiTrangThaiSan` | `DOI_TT_TAI_KHOAN`, `PHAN_VAI_TRO`, `DOI_TRANG_THAI`. |
| `proc_CongBoLich` được gọi qua `proc_CongBoLichTuan`, và `proc_DuyetHoanCoc` | `CONG_BO_LICH`, `DUYET_HOAN_COC`. |
| `proc_DangPassSan`, `proc_RutTinPassSan`, `proc_NhanPassSan` | `DANG_PASS_SAN`, `RUT_TIN_PASS_SAN`, `NHAN_PASS_SAN`. |
| Bản ghi chuyển đổi cũ | `CHUYEN_HOA_DON`, `CHUYEN_HOAN_COC`. |
| `SportCatalogService`, `CourtTypeCatalogService`, `AdminCourtService` qua `AdminAuditLog` | `THEM_MON_THE_THAO`, `DOI_TEN_MON_THE_THAO`, `THEM_LOAI_SAN`, `SUA_LOAI_SAN`, `THEM_SAN`, `SUA_SAN`. |
| `AdminPriceService` qua `AdminAuditLog` và `ManagementRefundService` | `THEM_KHUNG_GIA`, `SUA_KHUNG_GIA`, `KET_THUC_KHUNG_GIA`, `THAY_KHUNG_GIA`, `XAC_NHAN_HOAN_COC`. |

Các thủ tục ghi nhật ký trong giao dịch của chính nghiệp vụ. Backend dùng tài khoản từ phiên JWT và ghi trong cùng giao dịch khi chịu trách nhiệm tạo nhật ký. Với hành động đã được thủ tục ghi, gọi thủ tục là đủ để có một bản ghi. Nội dung ghi mới dùng dữ liệu nghiệp vụ, loại trừ mật khẩu, hash, JWT, chuỗi kết nối và bí mật thanh toán.

`GET /api/admin/audit-logs`, `GET /api/admin/audit-logs/actions` và `GET /api/admin/audit-logs/{id}` yêu cầu JWT `QUAN_TRI` hợp lệ và chỉ có quyền đọc. AD07 dùng schema BC4 hiện có. Phần triển khai được rà soát tĩnh.

## Tích hợp tổng quan, hồ sơ và thông báo quản trị (AD08)

| Phạm vi | Quy tắc và thành phần |
| --- | --- |
| Tổng quan | `GET /api/admin/dashboard` yêu cầu `QUAN_TRI`. `AdminDashboardService` tổng hợp `TAI_KHOAN`, `MON_THE_THAO`, `LOAI_SAN`, `SAN` và `BANG_GIA_SAN`. Khung đang hiệu lực có ngày bắt đầu không sau hôm nay và ngày kết thúc rỗng hoặc không trước hôm nay. Khung có ngày bắt đầu sau hôm nay là sắp áp dụng. Khung có ngày kết thúc trước hôm nay là hết hiệu lực. Hôm nay lấy từ `SYSDATETIME()`. Chỉ thống kê hiệu lực của khung giá, chưa đánh giá độ phủ giờ khai thác. |
| Cá nhân | `GET /api/admin/accounts/{id}` đọc tài khoản của phiên hiện tại, kèm hồ sơ nếu có. `TAI_KHOAN` chưa có ngày tạo. `GET/PUT /api/employees/me` dùng `EmployeeProfileService` và mở cho `QUAN_TRI` có hồ sơ `NHAN_VIEN`. Quyền ghi giới hạn email và địa chỉ, xác định tài khoản từ JWT. |
| Bảo mật phiên | Kiểm tra nguồn đăng nhập và số điện thoại theo `01-auth-phone.sql`. Admin chưa có số đăng nhập cần đối soát. `POST /api/auth/change-password` dùng cơ chế chung. `AuthService.Me` đối chiếu trạng thái, vai trò và phiên bản bảo mật khi xác thực JWT. Android dùng phiên trong bộ nhớ, đăng xuất thay màn gốc và xóa ngăn xếp điều hướng cũ. |
| Thông báo | `NotificationService` đọc `THONG_BAO` theo `MaTaiKhoanNhan`. API dùng chung đọc danh sách, đếm chưa đọc và đánh dấu qua `proc_DocThongBao` hoặc cập nhật tất cả trong phạm vi tài khoản. Admin chưa có loại sự kiện riêng được định nghĩa để điều hướng, nên hiển thị nội dung. |
| Android | `AdminHomeFragment` giữ bốn tab, thêm lối tắt Tổng quan, Hồ sơ, Nhật ký, Thông báo và Đổi mật khẩu. `AdminOverviewFragment` đọc dữ liệu bằng các repository Retrofit. Số đếm cục bộ đã được thay bằng truy vấn tổng hợp. |

AD01–AD07 tiếp tục quản lý tài khoản, khóa và mở khóa qua `proc_DoiTrangThaiTaiKhoan`, phân quyền qua `proc_PhanVaiTroNhanVien`, danh mục môn và loại sân, sân và vận hành qua `proc_LuuLoaiSan`, `proc_LuuSan`, `v_DanhMucSan` và `proc_DoiTrangThaiSan`. Khung giá dùng `proc_LuuBangGia`, `trigger_BangGia_ChongLan` và `func_TienSan`. Nhật ký dùng `NHAT_KY_HE_THONG` và API chỉ đọc của AD07.

Khách vãng lai và khách hàng tra danh mục qua API, lịch hợp lệ và giá dùng `func_TimSanTrong` và `func_TienSan`. Lễ tân giữ sân qua `proc_DatSan` và gia hạn qua `proc_GiaHanSan`. Quản lý đọc cùng danh mục và dữ liệu giao dịch đã ghi. Các tuyến này giữ quy tắc hiện hành về trạng thái sân, giá đã chốt và phân quyền. AD08 không thêm đối tượng database hay script SQL. Đợt này chỉ triển khai và rà soát tĩnh.

## Đối chiếu tĩnh các luồng liên vai trò

| Luồng | Quy tắc và điểm nối trong mã nguồn |
| --- | --- |
| Danh mục và đặt sân | `MON_THE_THAO → LOAI_SAN → SAN`. Các màn khách đọc môn, sân, lịch và giá qua API công khai. `func_TimSanTrong` dùng chung khi báo giá. `proc_DatSan` chốt giá và giữ tối đa 15 phút, giới hạn ở giờ bắt đầu. `trigger_DatSan_ChongTrung` bảo vệ lịch. |
| Đặt sân và tất toán | `proc_XacNhanCoc`, `proc_NhanSan`, `proc_GiaHanSan` và `proc_TraSan` cập nhật từng bước. `CHO_TAT_TOAN` là đã trả sân và đang chờ thanh toán. `func_TinhCacKhoanTienHoaDon` tổng hợp tiền sân đã cập nhật, dịch vụ và sản phẩm. `trigger_SanPham_TonKho` quản lý tồn kho. `proc_TatToan` dùng ca hợp lệ và trừ cọc đã thu. API khách đọc hóa đơn từ `v_HoaDon`. |
| Hoàn cọc | Hủy trước ít nhất 12 giờ và có cọc đã thu mới đủ điều kiện gửi yêu cầu. `proc_HuyDatSan` và `proc_YeuCauHoanCoc` chạy trong cùng giao dịch khi đủ điều kiện. Quản lý đọc `v_YeuCauHoanCoc` và dùng `proc_DuyetHoanCoc`, `proc_XacNhanHoanCoc`. Android phân biệt `CHO_XU_LY`, `DA_DUYET`, `TU_CHOI` và `THANH_CONG` theo `THANH_TOAN`. |
| Phân ca | Quản lý ghi `PHAN_CA` với `trigger_PhanCa_ChongTrung` và công bố bằng `proc_CongBoLichTuan`. Lễ tân đọc lịch đã công bố và dùng ca đang trực của đúng nhân viên để tất toán. |
| Đổi ca | `YEU_CAU_DOI_CA` liên kết hai phân ca. Thủ tục ở script 02 hoán đổi nhân viên khi duyệt, giữ ngày, ca và quầy. Trigger ở script 03 và 05 chuyển thông báo theo vai trò. |
| Cáp kèo | `proc_DeXuatCapKeo` kiểm tra hai khách, môn, thời gian và sân. Trigger ở script 08 kiểm tra sức chứa. `proc_PhanHoiCapKeo` chỉ tạo một phiếu đứng tên bên A khi cả hai đồng ý và lịch vẫn hợp lệ. Bên A dùng luồng cọc chung, bên B xem trạng thái đề xuất. |
| Pass | `v_TinPassSanDangMo` lọc tin còn đủ điều kiện. `proc_DangPassSan`, `proc_RutTinPassSan` và `proc_NhanPassSan` quản lý vòng đời tin. Nhận pass đổi chủ trên cùng phiếu để lễ tân tra đúng khách. Android tách giá pass khỏi tiền cọc của cơ sở. |
| Vận hành sân | `proc_DoiTrangThaiSan` cập nhật trạng thái theo quyền hiện có. Danh mục, lịch trống, báo giá và thao tác giữ sân dùng dữ liệu SQL. |
| Bảng giá và đổi lịch | `proc_LuuBangGia`, `trigger_BangGia_ChongLan` và `func_TienSan` dùng loại ngày, khung giờ và thời gian hiệu lực. Giá mới áp dụng khi báo giá lượt mới. Khi khách chủ động đổi lịch, `proc_DoiLichDatSan` tính giá khung mới, giữ cọc đã thu hoặc cập nhật cọc yêu cầu của phiếu còn giữ. |
| Thông báo | `THONG_BAO` lưu người nhận và tham chiếu khi có. `NotificationService` đọc theo phiên và `proc_DocThongBao` đánh dấu đã đọc. Với nhận pass, dùng thông báo đã ghi trong thủ tục. |

Dashboard và báo cáo quản lý dùng chung `CashFlowReportService`. Thu ròng bằng cọc cộng tất toán trừ hoàn cọc, tính trên giao dịch `THANH_CONG`.

Lịch sử khách đối chiếu `v_LichDatSan`, `TIN_PASS_SAN`, `HOA_DON` và `THANH_TOAN` thay cho dữ liệu lưu trên máy. Tính năng xã hội dùng bốn bảng từ script 04. Dự báo Open-Meteo được đối chiếu với lịch từ API. Khi nguồn dự báo lỗi, Android hiển thị tình trạng thiếu dữ liệu.

Đợt này chỉ rà soát tĩnh mã nguồn và câu truy vấn. Các kết quả kiểm thử ghi phía trên là kết quả lịch sử. Không có script SQL mới. Tích hợp xác thực nhà cung cấp thanh toán và chuyển tiền pass giữa khách còn cần đặc tả.
