# Hướng dẫn commit và push mã nguồn BC3

Mỗi người dùng tài khoản Git của mình, commit từng chức năng trên nhánh riêng rồi push cả nhánh một lần. GitHub sẽ hiển thị từng commit và ghi chú cho từng file. Nhóm bàn giao theo thứ tự **Trung → Vinh → Vũ**. [Trello nhóm 10](https://trello.com/b/z8lG79PG/126lttd03-group10)

| Người | Nhánh | Phần mã nguồn | Thẻ bàn giao |
| --- | --- | --- | --- |
| Nguyễn Quốc Trung | `NQTrung` | 9 commit đã tạo trên ổ D · 88 file | [BC3-08](https://trello.com/c/tG1ZxeZr) |
| Phan Ngọc Vinh | `PNVinh` | 9 nhóm để tự commit · 87 file | [BC3-04](https://trello.com/c/2hhl7eFP) |
| Lê Hoàng Vũ | `LHVu` | 8 nhóm để tự commit · 87 file | [BC3-12](https://trello.com/c/R4u9Npnv) |

Mở PowerShell tại thư mục gốc của **bản có mã nguồn đã làm**. Trên máy Trung là `D:\NHOM_10_AppQuanLySanBong`. Kiểm tra `git remote -v`, `git config --get user.name` và `git config --get user.email` trước khi bàn giao. Danh sách bên dưới chỉ add các file app được giao. README, kịch bản quay, hướng dẫn push, cấu hình IDE, APK và log nằm ngoài các commit mã nguồn.

## 1. Nguyễn Quốc Trung · nhánh NQTrung

Trên ổ D đã có các commit sau. Trung có thể kiểm tra ngay và tự push nhánh.

| Commit | Chức năng | File |
| --- | --- | ---: |
| `d629367` | Thêm danh mục và bảng giá mẫu theo môn | 2 |
| `61f4822` | Quản lý giữ chỗ, cọc và phiếu mẫu theo ngày | 4 |
| `96bc45c` | Thêm bộ thẻ, nút và tiêu đề dùng chung | 10 |
| `0d62baf` | Chọn khung giờ và xác nhận thanh toán cọc | 21 |
| `01dfa6b` | Tra cứu phiếu, xem chi tiết và yêu cầu hủy | 13 |
| `31e4be5` | Đăng tin và mở chợ pass theo phiếu đặt | 19 |
| `75e7388` | Xác nhận nhận sân và hiển thị kết quả thanh toán | 9 |
| `a0463fa` | Quản lý sân, chỉnh bảng giá và tra cứu tài khoản | 6 |
| `6e76f08` | Hiển thị thông báo cho khách từ dữ liệu demo | 4 |

Xem thứ tự commit và mở phần ghi chú của một chức năng, ví dụ quy tắc giữ sân và cọc.

```powershell
git log --reverse --oneline 14f1675..NQTrung
git show -s --format=%B 61f4822
git show --stat 61f4822
```

Khi đã duyệt đủ 9 commit, Trung chạy lệnh dưới đây. Sau khi push thành công, gửi đường dẫn lịch sử nhánh `NQTrung` vào thẻ BC3-08 để Vinh đối chiếu.

```powershell
git push -u origin NQTrung
if ($LASTEXITCODE -ne 0) { throw 'Chưa push được NQTrung.' }
```

## Chuẩn bị PowerShell cho Vinh và Vũ

Trên bản của mình, mở PowerShell tại thư mục có `gradlew.bat`. Chạy khối dùng chung dưới đây một lần trong cửa sổ đó. Sau đó chuyển đến đúng mục mang tên mình. Mỗi khối chức năng có một tiêu đề và ghi chú cho từng file sau dấu `|`. Đọc hoặc sửa ghi chú cho khớp với việc mình làm trước khi chạy. Hàm sẽ hiển thị danh sách cuối cùng và chỉ commit khi mình nhập `COMMIT`.

Nếu Git báo lỗi sau khi add, xem `git status` và `git diff --cached`. Để đưa file vừa add ra khỏi danh sách chờ commit, dùng `git restore --staged -- <đường-dẫn-file>` rồi chạy lại khối. Nếu thiếu file, đối chiếu bản làm việc với nhiệm vụ được giao.

```powershell
function Save-Bc3Part([string]$branch, [string]$title, [string[]]$entries) {
    if ((git branch --show-current) -ne $branch) { throw "Hãy chuyển sang nhánh $branch." }
    $staged = @(git diff --cached --name-only)
    if ($LASTEXITCODE -ne 0 -or $staged.Count) { throw 'Kiểm tra các file đang chờ commit rồi chạy lại.' }

    $notes = @{}
    foreach ($entry in $entries) {
        $path, $note = $entry -split ' \| ', 2
        if (!$note -or $notes.ContainsKey($path) -or !(Test-Path -LiteralPath $path -PathType Leaf)) {
            throw "Kiểm tra file và ghi chú tại $path."
        }
        $notes[$path] = $note
    }

    $paths = @($notes.Keys | Sort-Object)
    git add -- @paths
    if ($LASTEXITCODE -ne 0) { throw 'Git add gặp lỗi.' }
    $staged = @(git diff --cached --name-only)
    if ($LASTEXITCODE -ne 0) { throw 'Git chưa đọc được danh sách file.' }
    if (!$staged.Count) { Write-Host "Đã có nội dung này trên nhánh. $title"; return }
    $body = foreach ($path in $staged) {
        if (!$notes.ContainsKey($path)) { throw "Có file ngoài danh sách. Kiểm tra $path." }
        "- $path · $($notes[$path])"
    }
    Write-Host $title
    $body | ForEach-Object { Write-Host $_ }
    if ((Read-Host 'Nhập COMMIT để ghi nhóm này, hoặc Enter để xem lại') -ne 'COMMIT') {
        git restore --staged -- @paths
        throw 'Đã dừng trước khi commit. Có thể sửa ghi chú rồi chạy lại nhóm này.'
    }
    git commit -m $title -m ($body -join [Environment]::NewLine)
    if ($LASTEXITCODE -ne 0) { throw 'Git chưa tạo được commit. Kiểm tra git status.' }
}

$src = 'app/src/main/java/com/nhom10/appquanlysanbong'
$res = 'app/src/main/res'
```

## 2. Phan Ngọc Vinh · nhánh PNVinh

Vinh nhận bàn giao từ Trung. Phần lễ tân gọi kho cáp kèo dùng chung. Vinh commit màn gửi đề xuất và trình bày luồng xuyên hai vai trò trong clip. Vũ commit kho dữ liệu và các màn phía khách.


```powershell
git fetch origin
if ($LASTEXITCODE -ne 0) { throw 'Chưa lấy được thông tin nhánh.' }
git switch PNVinh
if ($LASTEXITCODE -ne 0 -or (git branch --show-current) -ne 'PNVinh') { throw 'Kiểm tra nhánh trước khi tiếp tục.' }
```

### 2.1. Cấu hình ứng dụng, lưu dữ liệu và điều hướng · 5 file


```powershell
Save-Bc3Part 'PNVinh' 'feat(app): cấu hình ứng dụng, lưu dữ liệu và điều hướng' @(
    "app/build.gradle.kts | Bật View Binding cho module app."
    "$src/MainActivity.kt | Điều phối màn đang hiển thị và xử lý quay lại."
    "$src/Navigator.kt | Khai báo các thao tác mở và thay màn gốc."
    "$src/data/local/LocalRecords.kt | Đọc và ghi bản ghi demo trên thiết bị."
    "$res/layout/activity_main.xml | Đặt vùng chứa Fragment cho màn hình chính."
)
```

### 2.2. Thống nhất màu, chữ, nút và biểu mẫu · 13 file


```powershell
Save-Bc3Part 'PNVinh' 'style(app): thống nhất màu, chữ, nút và biểu mẫu' @(
    "$res/drawable/bg_button_primary.xml | Tạo nền cho nút hành động chính."
    "$res/drawable/bg_card.xml | Tạo nền bo góc cho thẻ nội dung."
    "$res/drawable/bg_deco_circle.xml | Vẽ vòng tròn trang trí."
    "$res/drawable/bg_filter.xml | Định dạng nền lựa chọn bộ lọc."
    "$res/drawable/bg_header.xml | Tạo nền tiêu đề dùng chung."
    "$res/drawable/bg_icon_circle.xml | Vẽ nền tròn phía sau biểu tượng."
    "$res/drawable/bg_input.xml | Tạo nền và viền cho ô nhập."
    "$res/drawable/bg_outline.xml | Định dạng nút có đường viền."
    "$res/drawable/bg_pill.xml | Vẽ nền nhãn dạng viên."
    "$res/values/colors.xml | Khai báo bảng màu giao diện."
    "$res/values/dimens.xml | Đặt kích thước dùng chung cho bố cục."
    "$res/values/strings.xml | Cập nhật văn bản trong các màn demo."
    "$res/values/styles.xml | Khai báo kiểu chữ và thành phần giao diện dùng chung."
)
```

### 2.3. Thêm khung màn hình và điều hướng dùng chung · 13 file


```powershell
Save-Bc3Part 'PNVinh' 'feat(dieu-huong): thêm khung màn hình và điều hướng dùng chung' @(
    "$src/ui/common/BottomNav.kt | Điều hướng giữa các tab của khách."
    "$src/ui/common/UiExtensions.kt | Định dạng nội dung và trạng thái hiển thị."
    "$src/ui/common/WorkspaceContent.kt | Cung cấp các thành phần dựng nội dung màn nghiệp vụ."
    "$src/ui/common/WorkspaceFragment.kt | Quản lý vòng đời và hành động của màn nghiệp vụ."
    "$res/drawable/bg_appbar.xml | Tạo nền thanh tiêu đề."
    "$res/drawable/bg_nav_bar.xml | Tạo nền thanh điều hướng dưới."
    "$res/drawable/ic_back.xml | Vẽ nút quay lại."
    "$res/drawable/ic_home.xml | Vẽ biểu tượng trang chủ."
    "$res/layout/fragment_workspace.xml | Đặt vùng hiển thị cho các màn nghiệp vụ."
    "$res/layout/item_row.xml | Bố trí một hàng dữ liệu."
    "$res/layout/view_appbar.xml | Bố trí thanh tiêu đề dùng chung."
    "$res/layout/view_bottom_nav.xml | Bố trí các mục điều hướng của khách."
    "$res/layout/view_note.xml | Bố trí khung ghi chú."
)
```

### 2.4. Tra cứu sân và lọc môn trước khi đăng nhập · 19 file


```powershell
Save-Bc3Part 'PNVinh' 'feat(khach): tra cứu sân và lọc môn trước khi đăng nhập' @(
    "$src/data/Court.kt | Mô tả sân và các môn thể thao trong danh mục."
    "$src/ui/guest/GuestHomeFragment.kt | Lọc sân và mở thông tin cho khách vãng lai."
    "$res/drawable/bg_banner.xml | Tạo nền cho banner danh sách."
    "$res/drawable/bg_guest_banner.xml | Tạo nền banner của khách vãng lai."
    "$res/drawable/bg_guest_info.xml | Đặt nền cho thẻ thông tin khách."
    "$res/drawable/bg_guest_outline.xml | Đặt viền cho nút phụ của khách."
    "$res/drawable/ic_ball.xml | Vẽ biểu tượng quả bóng."
    "$res/drawable/ic_court_thumb.xml | Vẽ hình thu nhỏ của sân."
    "$res/drawable/ic_guest_back.xml | Vẽ mũi tên quay lại cho màn khách."
    "$res/drawable/ic_guest_court.xml | Vẽ sân minh họa trên màn khách."
    "$res/drawable/ic_guest_deco_large.xml | Vẽ họa tiết lớn cho banner khách."
    "$res/drawable/ic_guest_deco_small.xml | Vẽ họa tiết nhỏ cho banner khách."
    "$res/layout/fragment_guest_court_list.xml | Bố trí bộ lọc và danh sách sân trước đăng nhập."
    "$res/layout/item_banner.xml | Bố trí banner trong danh sách."
    "$res/layout/item_chip.xml | Bố trí một nhãn lọc."
    "$res/layout/item_court.xml | Bố trí tên, ảnh và thông tin một sân."
    "$res/layout/view_guest_actions.xml | Bố trí các nút hành động cho khách vãng lai."
    "$res/layout/view_guest_appbar.xml | Bố trí thanh tiêu đề màn khách."
    "$res/values/strings_guest.xml | Khai báo văn bản riêng cho khách vãng lai."
)
```

### 2.5. Hiển thị thống kê, tab nghiệp vụ và hồ sơ · 19 file


```powershell
Save-Bc3Part 'PNVinh' 'feat(nhan-vien): hiển thị thống kê, tab nghiệp vụ và hồ sơ' @(
    "$src/ui/common/DashboardViews.kt | Hiển thị chỉ số và tỷ lệ sử dụng sân."
    "$src/ui/common/StaffWorkspaceViews.kt | Dựng các nút thao tác và bộ lọc cho nhân viên."
    "$res/drawable/bg_lt_account_icon.xml | Tạo nền biểu tượng hồ sơ lễ tân."
    "$res/drawable/bg_lt_nav.xml | Tạo nền thanh điều hướng của lễ tân."
    "$res/drawable/bg_lt_progress.xml | Vẽ thanh tiến độ cho khu vực thống kê."
    "$res/drawable/bg_ql_notice_warning.xml | Tạo nền cảnh báo ở màn quản lý."
    "$res/drawable/bg_ql_outline_small.xml | Tạo đường viền cho nút phụ cỡ nhỏ."
    "$res/drawable/bg_staff_tab.xml | Hiển thị trạng thái của tab nhân viên."
    "$res/drawable/ic_lt_account_chevron.xml | Vẽ mũi tên mở mục hồ sơ."
    "$res/drawable/ic_lt_logout.xml | Vẽ biểu tượng đăng xuất."
    "$res/drawable/ic_lt_nav_account.xml | Vẽ biểu tượng tab Cá nhân."
    "$res/drawable/ic_lt_nav_lookup.xml | Vẽ biểu tượng tab Tra cứu."
    "$res/drawable/ic_lt_nav_operations.xml | Vẽ biểu tượng tab Nghiệp vụ."
    "$res/drawable/ic_lt_nav_rentals.xml | Vẽ biểu tượng tab Đang thuê."
    "$res/layout/item_ql_menu.xml | Bố trí một mục trong danh sách nghiệp vụ."
    "$res/layout/item_ql_metric.xml | Bố trí chỉ số theo dõi sân."
    "$res/layout/item_ql_stat.xml | Bố trí một ô thống kê tổng quan."
    "$res/layout/item_staff_tab.xml | Bố trí biểu tượng và nhãn tab nhân viên."
    "$res/layout/view_staff_profile.xml | Bố trí hồ sơ và thao tác đăng xuất của nhân viên."
)
```

### 2.6. Giữ sân, tra cứu và xử lý phiếu tại quầy · 3 file


```powershell
Save-Bc3Part 'PNVinh' 'feat(le-tan): giữ sân, tra cứu và xử lý phiếu tại quầy' @(
    "$src/ui/reception/HoldCourtFragment.kt | Tạo phiếu giữ sân cho khách tại quầy."
    "$src/ui/reception/ReceptionBookingsFragment.kt | Tra cứu phiếu và thao tác thu cọc, nhận hoặc trả sân."
    "$src/ui/reception/ReceptionHomeFragment.kt | Tổ chức các tab và lối vào nghiệp vụ lễ tân."
)
```

### 2.7. Gửi đề xuất ghép trận từ tài khoản lễ tân · 1 file


```powershell
Save-Bc3Part 'PNVinh' 'feat(cap-keo): gửi đề xuất ghép trận từ tài khoản lễ tân' @(
    "$src/ui/reception/ReceptionMatchmakingFragment.kt | Cho lễ tân mở yêu cầu tìm đối và gửi đề xuất đến khách."
)
```

### 2.8. Cảnh báo mưa và hiển thị luồng dời lịch · 13 file


```powershell
Save-Bc3Part 'PNVinh' 'feat(thoi-tiet): cảnh báo mưa và hiển thị luồng dời lịch' @(
    "$src/ui/weather/RescheduleFragment.kt | Chọn phương án dời lịch trong luồng minh họa."
    "$src/ui/weather/RescheduleSuccessFragment.kt | Hiển thị kết quả sau khi chọn dời lịch."
    "$src/ui/weather/WeatherFragment.kt | Hiển thị dự báo và cảnh báo thời tiết cho khách."
    "$res/drawable/bg_kh_rain_alert.xml | Tạo nền cho thẻ cảnh báo mưa."
    "$res/drawable/bg_kh_reschedule_radio.xml | Tạo nền lựa chọn phương án dời lịch."
    "$res/drawable/ic_cloud.xml | Vẽ biểu tượng đám mây."
    "$res/drawable/ic_kh_reschedule_check.xml | Vẽ dấu xác nhận dời lịch."
    "$res/drawable/ic_kh_reschedule_radio.xml | Vẽ vòng chọn phương án dời lịch."
    "$res/drawable/ic_kh_reschedule_rain.xml | Vẽ biểu tượng mưa ở màn dời lịch."
    "$res/drawable/ic_kh_weather_hero.xml | Vẽ hình thời tiết ở đầu màn dự báo."
    "$res/layout/fragment_reschedule.xml | Bố trí các lựa chọn đổi lịch."
    "$res/layout/fragment_reschedule_success.xml | Bố trí thông báo dời lịch thành công."
    "$res/layout/fragment_weather.xml | Bố trí dự báo và các lưu ý khi chơi."
)
```

### 2.9. Kiểm tra quy trình đặt sân và cáp kèo qua các vai trò · 1 file


```powershell
Save-Bc3Part 'PNVinh' 'test(bc3): kiểm tra quy trình đặt sân và cáp kèo qua các vai trò' @(
    "app/src/androidTest/java/com/nhom10/appquanlysanbong/ActorWorkflowTest.kt | Kiểm tra giữ sân, hết hạn, hoàn cọc, chuyển nhượng, cáp kèo và tài khoản trên Android."
)
```

### Kiểm tra và push nhánh PNVinh

Đối chiếu 9 commit và mở ghi chú từng file. Khi đã duyệt, chạy khối push rồi gắn đường dẫn lịch sử nhánh vào thẻ [BC3-04](https://trello.com/c/2hhl7eFP).

```powershell
git log --reverse --oneline 14f1675..PNVinh
git log --reverse --format=%B 14f1675..PNVinh
```


```powershell
git push -u origin PNVinh
if ($LASTEXITCODE -ne 0) { throw 'Chưa push được PNVinh.' }
```

## 3. Lê Hoàng Vũ · nhánh LHVu

Vũ nhận bàn giao từ Vinh. Phần quản lý gọi quy tắc hoàn cọc trong kho đặt sân của Trung. Vũ commit giao diện duyệt và trình bày cả thao tác lẫn quy tắc trong clip.


```powershell
git fetch origin
if ($LASTEXITCODE -ne 0) { throw 'Chưa lấy được thông tin nhánh.' }
git switch LHVu
if ($LASTEXITCODE -ne 0 -or (git branch --show-current) -ne 'LHVu') { throw 'Kiểm tra nhánh trước khi tiếp tục.' }
```

### 3.1. Lưu tài khoản demo và phân trang theo vai trò · 4 file


```powershell
Save-Bc3Part 'LHVu' 'feat(phien): lưu tài khoản demo và phân trang theo vai trò' @(
    "$src/data/session/Actor.kt | Định nghĩa các vai trò và thông tin tài khoản."
    "$src/data/session/DemoAccountRepository.kt | Quản lý tài khoản demo và lưu khách đã đăng ký."
    "$src/data/session/SessionStore.kt | Lưu tài khoản và vai trò đang đăng nhập."
    "$src/ui/auth/ActorNavigation.kt | Mở trang chủ tương ứng với vai trò sau khi xác thực."
)
```

### 3.2. Thêm màn khởi động, đăng ký và xác thực OTP · 21 file


```powershell
Save-Bc3Part 'LHVu' 'feat(dang-nhap): thêm màn khởi động, đăng ký và xác thực OTP' @(
    "$src/ui/auth/LoginFragment.kt | Cho đăng nhập hoặc chọn tài khoản demo."
    "$src/ui/auth/OtpFragment.kt | Xác thực mã OTP demo trước khi vào app."
    "$src/ui/auth/RegisterFragment.kt | Nhận thông tin đăng ký tài khoản khách."
    "$src/ui/splash/SplashFragment.kt | Hiển thị màn khởi động và điều hướng vào app."
    "$res/drawable/bg_logo_circle.xml | Vẽ nền tròn của logo."
    "$res/drawable/bg_otp_digit.xml | Tạo nền ô nhập từng số OTP."
    "$res/drawable/bg_splash_gradient.xml | Vẽ nền chuyển màu màn khởi động."
    "$res/drawable/ic_kh_login_ball.xml | Vẽ quả bóng minh họa ở màn đăng nhập."
    "$res/drawable/ic_kh_login_court.xml | Vẽ hình sân ở màn đăng nhập."
    "$res/drawable/ic_kh_login_deco_large.xml | Thêm họa tiết lớn cho màn đăng nhập."
    "$res/drawable/ic_kh_login_deco_small.xml | Thêm họa tiết nhỏ cho màn đăng nhập."
    "$res/drawable/ic_kh_otp_lock.xml | Vẽ biểu tượng khóa của bước OTP."
    "$res/drawable/ic_kh_splash_ball.xml | Vẽ quả bóng của màn khởi động."
    "$res/drawable/ic_kh_splash_court.xml | Vẽ sân của màn khởi động."
    "$res/drawable/ic_kh_splash_loader.xml | Vẽ chỉ báo tải của màn khởi động."
    "$res/drawable/ic_loader.xml | Cung cấp biểu tượng đang tải dùng chung."
    "$res/drawable/ic_lock.xml | Cung cấp biểu tượng khóa tài khoản."
    "$res/layout/fragment_login.xml | Bố trí các lựa chọn đăng nhập."
    "$res/layout/fragment_otp.xml | Bố trí ô OTP và thao tác gửi lại mã."
    "$res/layout/fragment_register.xml | Bố trí biểu mẫu đăng ký."
    "$res/layout/fragment_splash.xml | Bố trí logo và chỉ báo khởi động."
)
```

### 3.3. Quản lý hồ sơ và đổi mật khẩu · 9 file


```powershell
Save-Bc3Part 'LHVu' 'feat(tai-khoan): quản lý hồ sơ và đổi mật khẩu' @(
    "$src/ui/account/AccountFragment.kt | Mở thông tin và chức năng của tài khoản khách."
    "$src/ui/account/ChangePasswordFragment.kt | Kiểm tra dữ liệu trên biểu mẫu đổi mật khẩu."
    "$src/ui/account/ProfileFragment.kt | Hiển thị hồ sơ và các lựa chọn trình độ."
    "$res/drawable/ic_kh_profile_camera.xml | Vẽ biểu tượng máy ảnh của hồ sơ."
    "$res/drawable/ic_kh_profile_verify.xml | Vẽ dấu xác minh trên hồ sơ."
    "$res/drawable/ic_person.xml | Vẽ biểu tượng tài khoản."
    "$res/layout/fragment_account.xml | Bố trí các mục trong trang tài khoản."
    "$res/layout/fragment_change_password.xml | Bố trí các trường đổi mật khẩu."
    "$res/layout/fragment_profile.xml | Bố trí thông tin cá nhân và trình độ."
)
```

### 3.4. Duyệt danh sách và xem chi tiết sân theo môn · 19 file


```powershell
Save-Bc3Part 'LHVu' 'feat(tim-san): duyệt danh sách và xem chi tiết sân theo môn' @(
    "$src/ui/courts/CourtDetailFragment.kt | Mở thông tin sân và dẫn đến luồng đặt sân."
    "$src/ui/courts/CourtListFragment.kt | Liệt kê và lọc sân sau đăng nhập."
    "$src/ui/football/FootballCourtDetailFragment.kt | Hiển thị chi tiết sân bóng đá và mở lịch đặt."
    "$src/ui/football/FootballCourtListFragment.kt | Hiển thị danh sách sân bóng đá."
    "$res/drawable/bg_hero_gradient.xml | Tạo nền chuyển màu đầu trang."
    "$res/drawable/bg_search.xml | Định dạng ô tìm sân."
    "$res/drawable/ic_court_art_full.xml | Vẽ hình sân cho phần mô tả."
    "$res/drawable/ic_court_art_hero.xml | Vẽ hình sân ở đầu trang."
    "$res/drawable/ic_kh_detail_back.xml | Vẽ nút quay lại ở chi tiết sân."
    "$res/drawable/ic_kh_detail_court.xml | Vẽ hình minh họa chi tiết sân."
    "$res/drawable/ic_kh_football_plan.xml | Vẽ sơ đồ sân bóng đá."
    "$res/drawable/ic_kh_home_search_deco.xml | Vẽ họa tiết của vùng tìm sân."
    "$res/drawable/ic_kh_home_weather.xml | Vẽ biểu tượng thời tiết tại trang chủ khách."
    "$res/drawable/ic_search.xml | Vẽ biểu tượng tìm kiếm."
    "$res/layout/fragment_court_detail.xml | Bố trí thông tin chi tiết của một sân."
    "$res/layout/fragment_court_list.xml | Bố trí bộ lọc và danh sách sân."
    "$res/layout/fragment_football_court_detail.xml | Bố trí thông tin và lối đặt sân bóng đá."
    "$res/layout/fragment_football_court_list.xml | Bố trí danh sách sân bóng đá."
    "$res/layout/item_football_court.xml | Bố trí thẻ của một sân bóng đá."
)
```

### 3.5. Lọc gợi ý, tạo trận và chia tiền · 10 file


```powershell
Save-Bc3Part 'LHVu' 'feat(tim-tran): lọc gợi ý, tạo trận và chia tiền' @(
    "$src/data/MatchItem.kt | Mô tả dữ liệu trận dùng để lọc và hiển thị."
    "$src/ui/match/CreateMatchFragment.kt | Trình bày biểu mẫu tạo trận."
    "$src/ui/match/FindMatchFragment.kt | Lọc danh sách trận và bật gợi ý trình độ Trung bình hoặc Khá."
    "$src/ui/match/SplitBillFragment.kt | Hiển thị phép chia tiền cho thành viên."
    "$res/drawable/ic_kh_nav_match_on.xml | Vẽ biểu tượng tab Tìm trận đang chọn."
    "$res/drawable/ic_kh_split_bill_info.xml | Vẽ biểu tượng hướng dẫn chia tiền."
    "$res/drawable/ic_people.xml | Vẽ biểu tượng nhóm người chơi."
    "$res/layout/fragment_create_match.xml | Bố trí biểu mẫu tạo trận."
    "$res/layout/fragment_find_match.xml | Bố trí bộ lọc và thẻ Gợi ý dễ đọc."
    "$res/layout/fragment_split_bill.xml | Bố trí thông tin chia tiền."
)
```

### 3.6. Tạo yêu cầu ghép trận và xem đề xuất của lễ tân · 10 file


```powershell
Save-Bc3Part 'LHVu' 'feat(cap-keo): tạo yêu cầu ghép trận và xem đề xuất của lễ tân' @(
    "$src/data/matchmaking/MatchmakingRepository.kt | Lưu yêu cầu cáp kèo, đề xuất, phản hồi và dữ liệu mẫu."
    "$src/ui/matchmaking/CustomerMatchmakingFragment.kt | Cho khách gửi yêu cầu và phản hồi đề xuất của lễ tân."
    "$src/ui/matchmaking/MatchmakingMyRequestsFragment.kt | Hiển thị danh sách yêu cầu trong luồng minh họa."
    "$src/ui/matchmaking/MatchmakingProposalFragment.kt | Hiển thị chi tiết một đề xuất trong luồng minh họa."
    "$src/ui/matchmaking/MatchmakingRequestFragment.kt | Trình bày biểu mẫu yêu cầu ghép trận minh họa."
    "$src/ui/matchmaking/MatchmakingSuccessFragment.kt | Hiển thị kết quả gửi yêu cầu minh họa."
    "$res/layout/fragment_matchmaking_my_requests.xml | Bố trí danh sách yêu cầu của khách."
    "$res/layout/fragment_matchmaking_proposal.xml | Bố trí thông tin đối và lịch được đề xuất."
    "$res/layout/fragment_matchmaking_request.xml | Bố trí các trường nhập yêu cầu."
    "$res/layout/fragment_matchmaking_success.xml | Bố trí xác nhận đã gửi yêu cầu."
)
```

### 3.7. Hiển thị kết quả xác nhận và các bước cọc đội · 10 file


```powershell
Save-Bc3Part 'LHVu' 'feat(cap-keo): hiển thị kết quả xác nhận và các bước cọc đội' @(
    "$src/ui/matchmaking/MatchmakingConfirmedFragment.kt | Hiển thị kèo đã xác nhận trong luồng minh họa."
    "$src/ui/matchmaking/MatchmakingRejectedFragment.kt | Hiển thị kết quả từ chối kèo minh họa."
    "$src/ui/matchmaking/MatchmakingTeamPaymentFragment.kt | Trình bày bước thanh toán của đội trong luồng minh họa."
    "$src/ui/matchmaking/MatchmakingWaitingPaymentFragment.kt | Hiển thị trạng thái chờ thanh toán của luồng minh họa."
    "$res/drawable/bg_kh_compact_success.xml | Tạo nền thông báo thành công."
    "$res/drawable/bg_kh_compact_warning.xml | Tạo nền thông báo cần chú ý."
    "$res/layout/fragment_matchmaking_confirmed.xml | Bố trí thông tin kèo đã xác nhận."
    "$res/layout/fragment_matchmaking_rejected.xml | Bố trí kết quả từ chối kèo."
    "$res/layout/fragment_matchmaking_team_payment.xml | Bố trí phương thức thanh toán của đội."
    "$res/layout/fragment_matchmaking_waiting_payment.xml | Bố trí thông tin chờ thanh toán."
)
```

### 3.8. Theo dõi lịch đặt và duyệt hoàn cọc · 4 file


```powershell
Save-Bc3Part 'LHVu' 'feat(quan-ly): theo dõi lịch đặt và duyệt hoàn cọc' @(
    "$src/ui/management/ManagerBookingsFragment.kt | Hiển thị các lượt đặt cho nhân viên quản lý."
    "$src/ui/management/ManagerHomeFragment.kt | Hiển thị tổng quan, lọc lịch và duyệt yêu cầu hoàn cọc."
    "$res/drawable/ic_lt_back_plain.xml | Vẽ mũi tên quay lại trên màn nghiệp vụ."
    "$res/drawable/ic_lt_search.xml | Vẽ biểu tượng tìm kiếm trên màn nghiệp vụ."
)
```

### Kiểm tra và push nhánh LHVu

Đối chiếu 8 commit và mở ghi chú từng file. Khi đã duyệt, chạy khối push rồi gắn đường dẫn lịch sử nhánh vào thẻ [BC3-12](https://trello.com/c/R4u9Npnv).

```powershell
git log --reverse --oneline 14f1675..LHVu
git log --reverse --format=%B 14f1675..LHVu
```


```powershell
git push -u origin LHVu
if ($LASTEXITCODE -ne 0) { throw 'Chưa push được LHVu.' }
```

## Ghép nhánh và giữ lịch sử của từng người

Khi cả ba đã push, nhóm trưởng mở một bản sao sạch của repo và ghép ba nhánh theo thứ tự bàn giao. Tùy chọn `--no-ff` tạo một mốc ghép cho mỗi nhánh và giữ các commit theo chức năng trong lịch sử. Nếu Git báo nhánh từ xa đã có thay đổi mới khi push, kiểm tra thay đổi cùng người phụ trách trước khi tiếp tục.


```powershell
git fetch origin
if ($LASTEXITCODE -ne 0) { throw 'Chưa lấy được các nhánh của nhóm.' }
git switch -c bc3/tich-hop origin/main
if ($LASTEXITCODE -ne 0) { throw 'Chưa tạo được nhánh tích hợp.' }
foreach ($source in @('origin/NQTrung', 'origin/PNVinh', 'origin/LHVu')) {
    git merge --no-ff $source
    if ($LASTEXITCODE -ne 0) { throw "Kiểm tra các file cần xử lý khi ghép $source." }
}
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
if ($LASTEXITCODE -ne 0) { throw 'Bản ghép chưa qua kiểm tra.' }
git log --graph --oneline --decorate origin/main..HEAD
```

Chạy app trên thiết bị để kiểm tra **Lễ tân → Đang thuê**, **Quản lý → Hoàn cọc**, lưu **Bảng giá** và bật **Gợi ý** trong **Tìm trận**. Khi nhóm đã duyệt, đẩy nhánh tích hợp, mở pull request vào `main` và chọn **Create a merge commit** để giữ từng commit và mã đã ghi vào Trello.

```powershell
git push -u origin bc3/tich-hop
if ($LASTEXITCODE -ne 0) { throw 'Chưa push được nhánh tích hợp.' }
```
