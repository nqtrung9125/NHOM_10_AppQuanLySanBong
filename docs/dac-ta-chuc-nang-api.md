# Đặc tả chức năng & API · Ứng dụng Vào Sân (Nhóm 10)

Tài liệu này tổng hợp đặc tả chi tiết các màn hình và endpoint API theo từng vai trò (tách từ README chính để giữ gọn phần hướng dẫn cài đặt).

## Khách vãng lai và khách hàng

Android dùng Kotlin, Fragment, XML, View Binding và RecyclerView. Retrofit và OkHttp gọi ASP.NET Core Web API. API dùng JWT phân quyền, EF Core và SQL Server BC4.

| Vai trò | Chức năng và tuyến REST chính |
| --- | --- |
| Khách vãng lai | Tìm và lọc sân theo môn, xem chi tiết, bảng giá và lịch trống qua `/api/sports` và `/api/customer/courts`. Đăng ký, đăng nhập và OTP qua `/api/auth`. |
| Khách hàng | Giữ sân, cọc, hủy, đổi lịch và theo dõi hoàn cọc qua `/api/customer/bookings`. Có pass sân, cáp kèo, tìm trận, chia tiền, thời tiết, hóa đơn, hồ sơ và thông báo. |
| Lễ tân | Tổng quan, tra cứu, đặt hộ, thu cọc, nhận sân, gia hạn, ghi chi phí, trả sân, hóa đơn, lịch làm và cáp kèo qua `/api/reception`. |
| Quản lý | Tổng quan, lịch đặt, hoàn cọc, phân ca, đổi ca, hóa đơn và thu chi qua `/api/management`. |
| Quản trị viên | Tài khoản, nhân viên, danh mục, bảng giá, tổng quan và nhật ký qua `/api/admin`. |

Khách và lễ tân dùng chung báo giá theo `func_TimSanTrong` và giữ sân theo `proc_DatSan`. API lịch sử trả tiền cọc đã thu và trạng thái giao dịch hoàn cọc. Pass chuyển chủ trên cùng mã phiếu. Cáp kèo lập một phiếu đứng tên bên A sau khi cả hai đồng ý, sau đó bên A xác nhận cọc qua luồng đặt sân chung.

Android hiển thị mã phiếu để lễ tân tra cứu. Màn thời tiết đọc Open-Meteo và đối chiếu giờ mưa với lịch đặt từ API. Màn đổi lịch báo giá cùng giờ trong ba ngày sau ngày đặt và hiển thị chênh lệch tiền sân theo phiếu cập nhật.

Kho đặt sân, sân mẫu và dữ liệu lễ tân BC3 được chuyển sang `app/src/androidTest`. Màn chi tiết cũ, bí danh mã sân BC3 và QR minh họa đã được gỡ. Các script SQL 01–08 vẫn theo thứ tự ở phần cấu hình. Đợt rà soát này không thêm script.

API hiện ghi nhận tiền cọc qua thủ tục SQL. Xác thực giao dịch với nhà cung cấp thanh toán và chuyển tiền pass giữa hai khách chưa có tích hợp trong mã nguồn.

## Lễ tân · Tổng quan, theo dõi sân và lịch đặt

1. Đăng nhập bằng tài khoản lễ tân. Mở **Tổng quan** để xem tổng số sân, sân đang dùng, còn trống, sắp hết giờ, quá giờ, bảo trì hoặc tạm đóng và lượt sắp nhận. Các chỉ số theo sân đếm mỗi mã sân một lần.
2. Chọn **Đang thuê**, **Giờ nhận** hoặc **Tình trạng sân** và lọc theo môn. Danh sách đang thuê có bộ lọc **Sắp hết giờ** và **Quá giờ**. Lượt đã nhận còn trên màn theo dõi đến khi SQL ghi giờ trả. Thời gian còn lại và tiến độ dùng mốc SQL Server cùng giờ kết thúc đã đặt. Sau gia hạn, lần tải tiếp theo hiển thị giờ kết thúc mới. Trạng thái **Sẵn sàng** mô tả vận hành. Nhãn **Còn trống** áp dụng khi sân sẵn sàng, không có khách chưa trả và không bị chiếm bởi lịch trong khung hiện tại.
3. Mở **Lịch đặt**, chọn ngày và lọc theo môn hoặc trạng thái phiếu. Phiếu đã hết hạn giữ xuất hiện ở lịch sử với nhãn **Hết hạn giữ**. Màn hình tải lại khi quay lại hoặc chọn **Tải lại** và làm mới định kỳ khi đang hiển thị.

Các yêu cầu gửi JWT của vai trò `LE_TAN`. Retrofit dùng chung phiên xác thực. API lấy dữ liệu từ `v_DanhMucSan` và `v_LichDatSan` qua EF Core. Hai view đọc `SAN`, `LOAI_SAN`, `MON_THE_THAO`, `PHIEU_DAT_SAN` và `KHACH_HANG`. Kết quả theo dõi dùng thời gian SQL Server. App xử lý riêng trạng thái tải, danh sách trống và lỗi kết nối.

Để gọi API LT01 trên checkout hiện tại, gửi `soDienThoai` và `matKhau` tới `POST /api/auth/login`, rồi dùng `data.accessToken` trong Swagger hoặc trong header `Authorization: Bearer <token>`. Mã đăng nhập trong checkout này cấp JWT ngay ở bước đó.

| GET | Kết quả |
| --- | --- |
| `/api/reception/dashboard` | Số liệu tổng quan và dữ liệu cho ba danh sách trên cùng màn hình. |
| `/api/reception/active-bookings` | Phiếu đã nhận sân và chưa ghi giờ trả, kể cả phiếu quá giờ. |
| `/api/reception/upcoming-bookings` | Phiếu đã xác nhận sắp bắt đầu hoặc đang trong giờ nhận. |
| `/api/reception/booking-schedule?ngay=YYYY-MM-DD` | Lịch theo ngày SQL Server, mặc định hôm nay. Có thể truyền thêm `maMon` và `trangThai`. |
| `/api/reception/court-status` | Trạng thái vận hành và trạng thái sử dụng tại thời điểm truy vấn. |

`Reception:EndingSoonMinutes` mặc định 15 phút. `Reception:UpcomingMinutes` mặc định 60 phút. Hai giá trị nằm trong [appsettings.json](backend/VaoSan.API/appsettings.json). `v_LichDatSan` xác định hạn giữ theo đồng hồ SQL. `proc_GiaiPhongGiuCho` là thủ tục hiện có để lưu trạng thái hết hạn. Các API LT01 đọc dữ liệu từ schema BC4 hiện có. [Luồng và quy tắc SQL trong BC4](docs/bao-cao-4.md#tích-hợp-tổng-quan-và-lịch-đặt-của-lễ-tân)

## Lễ tân · Tra cứu phiếu và khách hàng

1. Mở **Nghiệp vụ** hoặc **Lịch đặt** → **Tra cứu phiếu và khách hàng**. Tab **Phiếu đặt sân** tìm theo mã phiếu, số điện thoại, tên khách hoặc tên sân. Có thể kết hợp từ khóa với ngày lập phiếu và trạng thái. Tab **Khách hàng** tìm theo họ tên, số điện thoại hoặc mã khách. **Xem phiếu của khách** lọc lịch sử theo đúng mã khách.
2. Mở chi tiết từ kết quả, lịch đặt hoặc danh sách theo dõi. Phiếu hiển thị giờ đặt, nhận và trả, nguồn đặt, nhân viên, giá thuê đã chốt, cọc yêu cầu, cọc thực thu, khoản hoàn, số còn phải thu và hóa đơn nếu có. **Xem giao dịch** mở danh sách giao dịch phân trang.
3. Backend xác định thao tác phù hợp với trạng thái và giờ nghiệp vụ. Nút **Mở giữ sân và tiền cọc** dẫn tới màn thu cọc hoặc hủy phiếu. Màn chi tiết cũng có các nút **Xác nhận giao sân**, **Gia hạn sân** và **Xác nhận trả sân** theo điều kiện Backend trả về. Màn tải lại khi quay lại hoặc khi chọn **Tải lại**.

| GET | Kết quả |
| --- | --- |
| `/api/reception/bookings` | Tìm theo `q`, `ngay` (ngày lập, `YYYY-MM-DD`), `trangThai` và `maKH`. |
| `/api/reception/bookings/{id}` | Chi tiết phiếu, thông tin liên hệ, chi phí, hóa đơn và thao tác theo trạng thái. |
| `/api/reception/customers` | Tìm khách theo `q`, gồm mã, họ tên và số điện thoại. |
| `/api/reception/customers/{id}` | Hồ sơ liên hệ của khách. |
| `/api/reception/bookings/{id}/payments` | Giao dịch của phiếu, gồm cả giao dịch đang chờ hoặc thất bại. |
| `/api/reception/bookings/{id}/invoice` | Hóa đơn nháp, đã phát hành hoặc đã hủy nếu có. |

Các danh sách nhận `page` và `pageSize`, mặc định 20 mục, tối đa 50 mục mỗi trang. Android đợi 350 ms sau khi nhập rồi gửi bộ lọc qua Retrofit. SQL Server tìm tên Unicode không phân biệt hoa thường theo collation của database, đối chiếu số điện thoại dưới dạng chuỗi và phân trang trước khi trả dữ liệu.

JWT phải thuộc tài khoản `LE_TAN` đang hoạt động. API dùng `ReceptionLookupService` để đọc `v_LichDatSan`, `v_DanhMucSan`, `KHACH_HANG`, `NHAN_VIEN`, `HOA_DON` và `THANH_TOAN`. Hai view lấy thông tin phiếu và sân từ `PHIEU_DAT_SAN` và `SAN`. Phần xác thực đối chiếu `TAI_KHOAN`. [Quy tắc thanh toán, phân quyền và thao tác theo trạng thái](docs/bao-cao-4.md#tích-hợp-tra-cứu-phiếu-và-khách-hàng-của-lễ-tân)

## Lễ tân · Giữ sân hộ và thu cọc

1. Mở **Nghiệp vụ → Tạo giữ sân**. Tìm một khách có hồ sơ trong SQL Server bằng tên hoặc số điện thoại, rồi chọn môn, sân, ngày và giờ bắt đầu, kết thúc trong cùng ngày. Chọn **Kiểm tra sân trống và báo giá** để xem tổng tiền và cọc 30%. Xác nhận giữ để mở phiếu `CHO_COC` và hóa đơn nháp.
2. Hạn giữ tối đa 15 phút và không quá giờ bắt đầu. Backend lấy `MaNVLap` bằng tài khoản trong JWT, đối chiếu `TAI_KHOAN` và `NHAN_VIEN`, yêu cầu vai trò `LE_TAN`, tài khoản `HOAT_DONG` và hồ sơ `DANG_LAM`. `proc_DatSan` tính lại giá theo SQL. Khi giá thay đổi, app yêu cầu báo giá lại. Khóa sân và `trigger_DatSan_ChongTrung` chặn phiếu giao nhau và tạo hóa đơn nháp duy nhất.
3. Với **Tiền mặt**, lễ tân nhập số thực nhận và mã biên nhận thực tế, sau đó xác nhận đã nhận đủ. `proc_XacNhanCoc` kiểm tra hạn, số tiền và mã tham chiếu rồi ghi `DAT_COC` và chuyển phiếu sang `DA_XAC_NHAN`. Với `NGAN_HANG` và `VI_DIEN_TU`, API chỉ đối chiếu giao dịch thành công đã ghi trong SQL. Checkout này chưa có nguồn xác nhận điện tử để tạo giao dịch mới.
4. Khi hủy, lễ tân nhập lý do và xác nhận riêng nếu phiếu đã cọc. `proc_HuyDatSan` kiểm tra điều kiện trước giờ chơi. Hủy phiếu giữ nguyên giao dịch cọc. Phiếu đã hủy ít nhất 12 giờ trước giờ chơi có thể gửi yêu cầu hoàn cọc theo luồng riêng. Backend gọi `proc_GiaiPhongGiuCho` mỗi phút để lưu trạng thái hết hạn, còn lịch trống tự bỏ qua phiếu hết hạn theo thời gian SQL.

| API | Kết quả |
| --- | --- |
| `GET /api/reception/customers`, `GET /api/reception/court-status` | Tìm khách và lấy danh mục sân cùng trạng thái vận hành. |
| `POST /api/reception/bookings/quote` | Kiểm tra trống và báo giá bằng `func_TimSanTrong` và `func_TienSan`. |
| `POST /api/reception/bookings/hold` | Tạo phiếu và trả mã phiếu, mã hóa đơn, giá đã chốt và hạn giữ. |
| `POST /api/reception/bookings/{id}/deposit` | Xác nhận tiền mặt thực nhận hoặc đối chiếu giao dịch điện tử đã có. |
| `POST /api/reception/bookings/{id}/cancel` | Hủy phiếu hợp lệ và trả trạng thái hiện tại. |
| `GET /api/reception/bookings/{id}/payment-status` | Mốc giờ Backend, hạn giữ, thao tác đủ điều kiện và kết quả giao dịch cọc. |
| `GET /api/reception/bookings/{id}` | Xem lại chi tiết phiếu. |

Luồng LT03 dùng lịch SQL chung với mọi luồng tạo phiếu qua `proc_DatSan`, gồm cả trường hợp `MaNVLap` rỗng cho khách tự đặt. Màn đặt sân cục bộ của khách trên Android vẫn lưu riêng trong checkout này. [Chi tiết giao dịch và nguồn SQL](docs/bao-cao-4.md#tích-hợp-giữ-sân-hộ-và-thu-cọc-của-lễ-tân)

## Lễ tân · Nhận sân, gia hạn và trả sân

1. Mở chi tiết phiếu từ **Tra cứu**, **Giờ nhận** hoặc **Lịch đặt**. Lễ tân chỉ giao sân khi phiếu `DA_XAC_NHAN`, đã thu đủ cọc nếu phiếu yêu cầu cọc, sân `SAN_SANG`, thời điểm SQL nằm từ giờ bắt đầu đến trước giờ kết thúc và sân không còn lượt chưa trả. Màn chi tiết hiển thị lý do chưa giao được sân và tự tải lại ở hai mốc này. Backend lấy nhân viên từ JWT, kiểm tra tài khoản `HOAT_DONG` và nhân viên `DANG_LAM`, rồi gọi `proc_NhanSan` để ghi `MaNVNhanSan`, `GioNhanSanThucTe` và chuyển sang `DANG_SU_DUNG`.
2. Với phiếu đang sử dụng, chọn **Gia hạn sân**, chọn mốc gợi ý hoặc một giờ khác cùng ngày. Giờ mới phải sau giờ kết thúc cũ và thời điểm hiện tại, phần nối thêm phải trống và có giá cho toàn bộ khoảng. `func_TienSan` chỉ tính từ giờ kết thúc cũ đến giờ mới. Backend khóa sân và phiếu, đối chiếu lại báo giá rồi gọi `proc_GiaHanSan`. Tiền phát sinh cộng vào giá đã chốt của cùng phiếu, cọc giữ nguyên. Bộ đếm hiển thị thời gian đã dùng và thời gian còn lại hoặc quá giờ theo mốc mới.
3. Chọn **Xác nhận trả sân** khi khách trả sân thực tế. `proc_TraSan` ghi `GioTraSanThucTe`, chuyển sang `CHO_TAT_TOAN` và đưa lượt thuê khỏi danh sách đang sử dụng. Android cuộn đến phần chi phí và hóa đơn nháp. Giờ trả sớm hoặc muộn được ghi nhận, giá sân đã chốt và lịch đến giờ kết thúc đã đặt vẫn áp dụng. API tất toán thực hiện bước riêng sau khi đã ghi giờ trả, xác nhận thu đủ tiền và phát hành hóa đơn để chuyển sang `HOAN_TAT`.

| API có tiền tố `/api/reception/bookings/{id}` | Kết quả |
| --- | --- |
| `POST /check-in` | Giao sân và trả chi tiết phiếu đã cập nhật. |
| `GET /extension-options` | Mốc kết thúc khả thi theo lịch và bảng giá hiện tại, hoặc lý do chưa có gợi ý. |
| `POST /extension-preview` | Báo giá theo `ketThucMoi` là giờ địa phương của sân, định dạng `YYYY-MM-DDTHH:mm:ss`. |
| `POST /extend` | Đối chiếu `ketThucCu`, `ketThucMoi`, `tienSanHienTai`, `tienGiaHan` với dữ liệu hiện hành và gia hạn phiếu. |
| `POST /check-out` | Ghi giờ trả và trả chi tiết phiếu chờ tất toán. |

JWT phải thuộc vai trò `LE_TAN` với hồ sơ nhân viên hợp lệ. Service dùng `PHIEU_DAT_SAN`, `SAN`, `NHAN_VIEN`, `TAI_KHOAN`, `BANG_GIA_SAN`, `HOA_DON`, `THANH_TOAN` và `v_LichDatSan`. `trigger_DatSan_ChongTrung` tiếp tục bảo vệ khung giờ và hóa đơn liên kết. Khi trình diễn LT04, chọn phiếu SQL đã xác nhận đang trong khung nhận sân và có phần lịch tiếp theo trống, thay cho dữ liệu nhận hoặc trả sân cục bộ của BC3. [Quy tắc SQL và chuyển trạng thái trong BC4](docs/bao-cao-4.md#tích-hợp-nhận-sân-gia-hạn-và-trả-sân-của-lễ-tân)

## Lễ tân · Ghi dịch vụ và sản phẩm

1. Mở chi tiết phiếu → **Dịch vụ và sản phẩm**. Tra dịch vụ theo tên hoặc mã. Với dịch vụ có giá 0, chọn **Xem sản phẩm trong nhóm**. Danh mục sản phẩm hiển thị nhóm, đơn vị tính, giá hiện tại và tồn kho từ SQL Server.
2. Trên phiếu `DANG_SU_DUNG` đã nhận và chưa trả sân, với hóa đơn `NHAP`, chọn mặt hàng và nhập số lượng. Hộp thoại hiển thị thành tiền tạm tính theo giá hiện tại cho dòng mới hoặc giá đã lưu cho dòng có sẵn. Màn **Đã ghi** hiển thị kết quả từ Backend và có nút **Sửa số lượng**, **Xóa dòng**. Các phiếu còn lại có thể xem chi phí đã ghi.
3. Backend lấy giá khi thêm dòng mới. Số lượng tăng thêm trên dòng có sẵn giữ đơn giá đã lưu. Dịch vụ liên kết theo `MaDatSan`, sản phẩm theo `MaHoaDon` mà Backend tìm từ phiếu. `proc_ThemDichVu` và `proc_ThemSanPham` xử lý thêm dòng. Sửa số lượng và xóa dòng dùng câu lệnh tham số hóa trong giao dịch có khóa.
4. Android giới hạn số lượng theo tồn kho đã tải. Backend đối chiếu lại phần tăng dưới khóa sản phẩm trước khi ghi, rồi `trigger_SanPham_TonKho` trừ hoặc hoàn kho đúng một lần theo chênh lệch số lượng. Khi có xung đột số lượng hoặc thiếu tồn kho, app báo lỗi và đọc lại chi phí, danh mục. `func_TinhCacKhoanTienHoaDon` dùng giá đã chốt và đơn giá đã lưu để tính tiền sân, tiền dịch vụ, tiền sản phẩm, tổng phát sinh và tổng chi phí.

| API | Kết quả |
| --- | --- |
| `GET /api/reception/services` | Danh mục dịch vụ, hỗ trợ `q`, `page` và `pageSize`. |
| `GET /api/reception/products` | Danh mục sản phẩm, hỗ trợ bộ lọc nhóm `maDV` cùng từ khóa và phân trang. |
| `GET /api/reception/bookings/{id}/charges` | Dòng chi phí, các tổng tiền và quyền sửa theo trạng thái phiếu, hóa đơn. |
| `POST /api/reception/bookings/{id}/services` | Thêm `soLuong` theo `maDV`. |
| `PUT /api/reception/bookings/{id}/services/{serviceId}` | Đặt số lượng mới cho dòng dịch vụ. |
| `DELETE /api/reception/bookings/{id}/services/{serviceId}` | Xóa dòng dịch vụ. |
| `POST /api/reception/bookings/{id}/products` | Thêm `soLuong` theo `maSP`. |
| `PUT /api/reception/bookings/{id}/products/{productId}` | Đặt số lượng mới cho dòng sản phẩm. |
| `DELETE /api/reception/bookings/{id}/products/{productId}` | Xóa dòng sản phẩm và hoàn số lượng vào kho qua trigger. |

JWT yêu cầu vai trò `LE_TAN`, tài khoản hoạt động và hồ sơ nhân viên đang làm việc cho cả danh mục, xem chi phí và thao tác ghi. Android gửi `soLuongHienTai` để Backend phát hiện thay đổi đồng thời. API ghi chỉ nhận mã và số lượng. Hóa đơn `DA_LAP` và `DA_HUY` ở chế độ chỉ xem. LT05 dùng schema BC4 hiện có. [Chi tiết liên kết, giao dịch và khóa tồn kho](docs/bao-cao-4.md#tích-hợp-ghi-nhận-dịch-vụ-và-sản-phẩm)

## Lễ tân · Lịch làm việc và đổi ca

Trước khi dùng LT06, áp dụng [script cập nhật đổi ca](docs/02-reception-shift-swap.sql) trên database BC4 qua SQLCMD (kèm cờ `-I`) hoặc SSMS ở SQLCMD Mode. Script thêm mã người gửi và mã nhân viên của ca đối tác tại lúc gửi, cùng khóa ngoại, ràng buộc và chỉ mục lịch sử. Hai mã này giúp lịch sử vẫn thuộc đúng người gửi sau khi hoán đổi. Yêu cầu cũ thiếu danh tính vẫn lưu trong SQL và được quản lý theo cơ chế cũ. API lịch sử cá nhân chỉ trả yêu cầu xác định được người gửi.

1. Mở **Cá nhân → Lịch làm việc và đổi ca**. Chuyển giữa **Hôm nay**, **Theo tuần**, **Tuần trước** và **Tuần sau**. Lịch hiển thị các phân ca cá nhân đã công bố từ Thứ Hai đến Chủ nhật, với tên ca, giờ làm, quầy và thời điểm công bố.
2. Mục **Đang trực** dùng kết quả Backend. Backend lấy `MaNV` từ JWT, đối chiếu tài khoản `HOAT_DONG` và nhân viên `DANG_LAM`, rồi tìm phân ca đã công bố trong hôm nay có giờ bắt đầu ≤ hiện tại < giờ kết thúc. Android tự tải lại tại mốc chuyển ca hoặc sang ngày, kể cả khi đang xem tuần khác. Luồng tất toán dùng chung service này để xác định phân ca của lễ tân.
3. Chọn **Đề nghị đổi ca** trên ca tương lai của mình, chọn ca tương lai đã công bố của lễ tân khác đang làm việc và nhập lý do tối đa 250 ký tự. Backend kiểm tra giờ sau khi hoán đổi, kể cả phân ca nháp có khả năng chồng giờ. Một phân ca đang tham gia yêu cầu chờ duyệt sẽ chưa được chọn cho yêu cầu khác. Giao dịch gửi kiểm tra lại giờ bắt đầu trước khi lưu kết quả `CHO_DUYET`.
4. Xem mã yêu cầu sau khi gửi và theo dõi kết quả trong **Lịch sử yêu cầu đổi ca**. Chi tiết tự làm mới mỗi phút khi đang mở một yêu cầu chờ duyệt. Khi SQL ghi `DA_DUYET` hoặc `TU_CHOI`, màn hiển thị kết quả và tên người duyệt. Chọn **Xem lịch đã cập nhật** trên yêu cầu đã duyệt để tải tuần của ca nhận được. SQL có `proc_DuyetDoiCa` dành cho quản lý hoặc quản trị viên để hoán đổi `MaNV` trên hai phân ca. Quản lý xử lý yêu cầu trên màn **Yêu cầu đổi ca**.

| API | Kết quả |
| --- | --- |
| `GET /api/reception/shifts/my` | Lịch tuần chứa `ngay` theo `YYYY-MM-DD`. Mặc định là tuần hiện tại theo giờ SQL. Kèm ca đang trực và mốc chuyển ca nếu có. |
| `GET /api/reception/shifts/today` | Các ca cá nhân đã công bố hôm nay, ca đang trực và mốc chuyển ca nếu có. |
| `GET /api/reception/shifts/current` | Ca cá nhân đang trực hoặc giá trị rỗng. |
| `GET /api/reception/shifts/{id}/swap-options` | Các ca phù hợp để đề xuất đổi, có phân trang. |
| `POST /api/reception/shift-swap-requests` | Gửi `maPhanCaHienTai`, `maPhanCaDeXuat` và `lyDo`. |
| `GET /api/reception/shift-swap-requests/my` | Lịch sử của người gửi, có phân trang. |
| `GET /api/reception/shift-swap-requests/{id}` | Chi tiết một yêu cầu thuộc người gửi. |

API yêu cầu JWT vai trò `LE_TAN`. Backend dùng `TAI_KHOAN`, `NHAN_VIEN`, `PHAN_CA`, `CA_LAM_VIEC` và `YEU_CAU_DOI_CA`. Công bố lịch tiếp tục do `proc_CongBoLichTuan` thực hiện. `trigger_PhanCa_ChongTrung` chặn lịch chồng giờ khi SQL cập nhật hai phân ca. [Chi tiết ràng buộc và phụ thuộc quản lý](docs/bao-cao-4.md#tích-hợp-lịch-làm-việc-và-đổi-ca-của-lễ-tân)

## Lễ tân · Hóa đơn và tất toán

1. Sau khi trả sân, mở **Mở hóa đơn nháp và tất toán** trong chi tiết phiếu `CHO_TAT_TOAN`. Backend đọc hóa đơn `NHAP` đã được `trigger_DatSan_ChongTrung` tạo khi đặt sân. Màn hình hiển thị mã hóa đơn, mã phiếu, khách, sân, giờ thuê và từng dòng dịch vụ, sản phẩm.
2. `func_TinhCacKhoanTienHoaDon` cộng tiền sân đã chốt, tiền dịch vụ và tiền sản phẩm theo đơn giá lưu trên từng dòng. Tiền sân đã gồm phần gia hạn. Số còn thu bằng tổng hóa đơn trừ các giao dịch `DAT_COC` có trạng thái `THANH_CONG`.
3. Với **Tiền mặt**, nhập tiền khách đưa và mã biên nhận thực tế, kiểm tra tiền thừa rồi xác nhận. Số tiền ghi nhận bằng đúng số còn thu. Nếu cọc đã đủ, chọn tất toán 0 đồng và Backend dùng mã tham chiếu nội bộ cố định cho phiếu. Với **Chuyển khoản** hoặc **Ví điện tử**, Backend chỉ đối chiếu tất toán đã được xác nhận trong SQL. Việc ghi tất toán điện tử mới cần nguồn xác nhận từ hệ thống thanh toán.
4. Backend lấy phân ca đang trực đã công bố của chính lễ tân, đối chiếu lại báo giá và gọi `proc_TatToan`. Hóa đơn chuyển `DA_LAP`, giao dịch `TAT_TOAN` được ghi nhận và phiếu chuyển `HOAN_TAT` trong cùng giao dịch SQL. Báo giá đổi thì Android tải lại để lễ tân xác nhận lại. Gửi lại giao dịch khớp mã tham chiếu, phương thức và số tiền trả hóa đơn đã có. Các chỉ mục duy nhất của `THANH_TOAN` bảo vệ mã tham chiếu và số lần tất toán thành công.
5. **Nghiệp vụ → Hóa đơn đã phát hành** tra cứu danh sách, chi tiết và giao dịch qua `v_HoaDon`, `v_LichDatSan` và các bảng chi tiết. Khách đăng nhập mở **Lịch sử đặt sân → Hóa đơn đã phát hành** để xem hóa đơn SQL thuộc tài khoản của mình. Hóa đơn `DA_LAP` và `DA_HUY` ở chế độ chỉ xem. Hai trạng thái này được bảo vệ bằng trigger của BC4.

| API | Kết quả |
| --- | --- |
| `GET /api/reception/bookings/{id}/invoice-draft` | Chi phí nháp, số còn thu, dòng chi tiết và điều kiện tất toán. |
| `POST /api/reception/bookings/{id}/settle` | Kiểm tra báo giá, ca trực và khoản thu. Trả hóa đơn đã phát hành. |
| `GET /api/reception/invoices` | Tra hóa đơn đã phát hành theo từ khóa và phân trang. |
| `GET /api/reception/invoices/{id}` | Chi tiết hóa đơn đã phát hành. |
| `GET /api/reception/invoices/{id}/payments` | Giao dịch của hóa đơn, có phân trang. |
| `GET /api/customer/invoices` | Danh sách hóa đơn đã phát hành của tài khoản khách, hỗ trợ tìm kiếm và phân trang. |
| `GET /api/customer/invoices/{id}` | Chi tiết hóa đơn thuộc tài khoản khách. |

LT07 dùng schema SQL Server BC4 hiện có. [Vòng đời hóa đơn, bảng SQL và quy tắc tất toán](docs/bao-cao-4.md#tích-hợp-hóa-đơn-và-tất-toán-của-lễ-tân)

## Khách hàng và lễ tân · Cáp kèo

1. Khách mở **Tìm trận → Nhờ lễ tân cáp kèo**, chọn môn, khoảng rảnh, trình độ và số người, rồi gửi yêu cầu. Phần cáp kèo qua lễ tân có luồng riêng với bảng tin tìm trận cộng đồng.
2. Lễ tân mở **Nghiệp vụ → Yêu cầu và đề xuất cáp kèo**. Danh sách từ `v_YeuCauCapKeoCho` lọc theo mã, tên khách, môn và ngày rảnh. Chọn bên A để tìm các bên B khác khách, cùng môn, còn hiệu lực và có khoảng rảnh giao nhau. Trình độ giúp lễ tân cân nhắc. Sức chứa hai bên cộng lại phải ≤ `2 × LOAI_SAN.SoNguoi`.
3. Chọn giờ trong cùng ngày và trong khoảng rảnh chung, tìm sân trống đủ sức chứa, xem tiền sân và cọc dự kiến 30%, rồi chọn sân và gửi đề xuất. `proc_DeXuatCapKeo` lấy mã lễ tân đã xác thực, khóa hai yêu cầu và chuyển chúng sang `CHO_PHAN_HOI`. Đề xuất ở bước này chưa phát sinh phiếu giữ.
4. Hai khách đọc đề xuất trong tab **Đề xuất** và phản hồi riêng. Khi bên thứ hai đồng ý, `proc_PhanHoiCapKeo` gọi `proc_DatSan` để tạo đúng một phiếu `CHO_COC` đứng tên bên A, ghi `MaNVLap` của lễ tân tạo đề xuất. Nếu lịch vừa bị chiếm, phản hồi thứ hai được hoàn tác. Lễ tân mở phiếu từ đề xuất để xử lý thu cọc theo LT03 trước hạn giữ. Phiếu dùng giá SQL tại thời điểm tạo.
5. Lễ tân có thể hủy đề xuất còn chờ phản hồi theo `proc_HuyDeXuatCapKeo`, kể cả đề xuất đã quá giờ bắt đầu mà chưa tạo phiếu. Yêu cầu còn giờ rảnh có thể xuất hiện lại trong danh sách chờ ghép. Khi đã có phiếu, xử lý hủy qua luồng hủy phiếu.

| API | Kết quả |
| --- | --- |
| `GET /api/matchmaking/sports` | Danh mục môn cho khách và lễ tân. |
| `GET /api/reception/match-requests` | Yêu cầu còn hiệu lực, lọc theo `q`, `maMon`, `ngay` và phân trang. |
| `GET /api/reception/match-requests/{id}` | Chi tiết yêu cầu chờ ghép. |
| `GET /api/reception/match-requests/{id}/compatible` | Các yêu cầu B phù hợp, có phân trang. |
| `GET /api/reception/match-requests/{id}/available-courts` | Giá, cọc và sân trống theo `partnerId`, `batDau`, `ketThuc`. |
| `POST /api/reception/match-proposals` | Gửi đề xuất tới hai bên. |
| `GET /api/reception/match-proposals` | Theo dõi đề xuất, có phân trang. |
| `GET /api/reception/match-proposals/{id}` | Phản hồi từng bên, giờ phản hồi và phiếu liên kết. |
| `POST /api/reception/match-proposals/{id}/cancel` | Hủy đề xuất còn chờ phản hồi. |
| `GET /api/customer/match-requests` | Yêu cầu của khách đang đăng nhập, có phân trang. |
| `POST /api/customer/match-requests` | Tạo yêu cầu của chính khách đang đăng nhập. |
| `POST /api/customer/match-requests/{id}/withdraw` | Rút yêu cầu cá nhân đang chờ ghép. |
| `GET /api/customer/match-proposals` | Danh sách đề xuất khách là bên A hoặc B, có phân trang. |
| `GET /api/customer/match-proposals/count` | Số kèo đã ghép của tài khoản khách. |
| `POST /api/customer/match-proposals/{id}/respond` | Ghi đồng ý hoặc từ chối cho đúng bên của khách. |

Khách nhận đề xuất khi mở hoặc tải lại tab **Đề xuất**. Dữ liệu đọc từ `YEU_CAU_CAP_KEO`, `DE_XUAT_CAP_KEO`, `v_YeuCauCapKeoCho` và `v_DeXuatCapKeo`. LT08 dùng schema BC4 hiện có. [Luồng, quyền truy cập và giao dịch SQL](docs/bao-cao-4.md#tích-hợp-cáp-kèo-qua-lễ-tân)

## Lễ tân và quản lý · Cập nhật vận hành sân

1. Lễ tân mở **Nghiệp vụ → Cập nhật vận hành sân** hoặc chọn sân từ **Tổng quan → Tình trạng sân**. Quản lý mở **Tổng quan → Xem tình trạng sân thực tế**, tìm theo tên hoặc mã, lọc theo môn và trạng thái `SAN_SANG` (sẵn sàng), `BAO_TRI` (bảo trì) hoặc `TAM_DONG` (tạm đóng). Tình trạng sử dụng đọc riêng từ phiếu đặt sân. Một sân sẵn sàng vẫn có thể đang có lịch hoặc có khách sử dụng.
2. Mở chi tiết để xem lịch theo ngày và danh sách phiếu đang chặn đóng sân ở mọi ngày. SQL chặn chuyển sang bảo trì hoặc tạm đóng khi còn phiếu `DA_XAC_NHAN`, `DANG_SU_DUNG`, `CHO_TAT_TOAN` chưa hết khung giờ, phiếu `CHO_COC` còn hạn và chưa hết khung giờ, hoặc bất kỳ lượt đã nhận sân mà chưa trả, kể cả quá giờ. Các phiếu và giao dịch giữ nguyên khi đổi trạng thái sân.
3. Chọn trạng thái khác, nhập lý do tối đa 250 ký tự rồi xác nhận. Backend lấy tài khoản và vai trò từ JWT, kiểm tra nhân viên đang làm việc, khóa dòng sân, đối chiếu trạng thái vừa xem và gọi `proc_DoiTrangThaiSan`. Thủ tục cập nhật `SAN` và ghi một dòng `DOI_TRANG_THAI` trong `NHAT_KY_HE_THONG` cùng giao dịch. Nhật ký gồm tài khoản, mã sân, trạng thái cũ và mới, lý do và giờ SQL. Android chỉ báo thành công sau phản hồi xác nhận, tải lại lịch và phiếu chặn, rồi làm mới danh sách và dashboard khi quay về.
4. Để mở lại sân, chọn **Sẵn sàng** và nhập lý do. `func_TimSanTrong` chỉ trả sân sẵn sàng có khung giờ trống và giá hợp lệ. Luồng giữ sân tại quầy và chốt cáp kèo tiếp tục kiểm tra trạng thái mới bằng SQL trước khi tạo phiếu.
5. Khách mở **Trang chủ → Xem sân và lịch trống thực tế**, quản trị viên mở từ tab **Sân**. Các màn đọc danh sách tải trạng thái mới khi mở hoặc tải lại. Khách và lễ tân có thể đặt sân đã mở lại khi lịch trống và đáp ứng điều kiện đặt sân.

| API | Kết quả |
| --- | --- |
| `GET /api/reception/court-status` | Danh sách sân dùng chung với tổng quan và giữ sân tại quầy. |
| `GET /api/reception/courts/{id}` | Chi tiết sân, lịch theo `ngay`, điều kiện đóng và phiếu chặn có phân trang. |
| `PATCH /api/reception/courts/{id}/operational-status` | Đổi trạng thái với `trangThaiHienTai`, `trangThaiMoi` và `lyDo`. |
| `GET /api/courts` | Trạng thái đọc chung cho các vai trò đăng nhập. Gửi cả `batDau` và `ketThuc` theo `YYYY-MM-DDTHH:mm:ss` để tìm sân trống cùng ngày theo giờ sân. |

QL09 dùng lại `CourtOperationsController` và `CourtOperationsService` của LT09. Policy `COURT_OPERATIONS` cho phép `LE_TAN` hoặc `QUAN_LY` đọc chi tiết và thực hiện cập nhật theo điều kiện trên. Danh sách đọc chung `GET /api/courts` giữ quyền hiện có. QL09 dùng schema BC4 hiện có. [Điều kiện SQL, nguồn dữ liệu và nhật ký](docs/bao-cao-4.md#tích-hợp-cập-nhật-vận-hành-sân)

## Lễ tân · Cá nhân và thông báo

1. **Cá nhân → Thông tin cá nhân** đọc hồ sơ từ `TAI_KHOAN` và `NHAN_VIEN`, gồm mã nhân viên, tên, liên hệ, vai trò, chức vụ, ngày vào làm và trạng thái làm việc. Ca đang trực chỉ xuất hiện khi có phân ca của lễ tân đã công bố và đang trong giờ SQL. Lễ tân tự sửa được email và địa chỉ. Để trống một trường để xóa giá trị liên hệ của trường đó.
2. **Đổi mật khẩu** dùng chung với khách. Backend kiểm tra mật khẩu hiện tại, yêu cầu mật khẩu mới từ 8 đến 64 ký tự, băm bằng `PasswordHasher` rồi gọi `proc_DoiMatKhau`. JWT theo phiên bản mật khẩu, nên JWT cũ hết hiệu lực khi đổi mật khẩu. Android xóa phiên RAM và mở lại đăng nhập. Đăng xuất cũng xóa phiên RAM và lịch sử điều hướng cần xác thực. Sau nâng cấp, JWT phát hành trước LT10 cần đăng nhập lại.
3. **Thông báo** hiển thị đúng tài khoản nhận, có số chưa đọc, bộ lọc và đánh dấu đã đọc một hoặc tất cả. Khi có mã đối tượng và loại sự kiện hợp lệ, app mở lịch, yêu cầu đổi ca hoặc đề xuất cáp kèo qua API được phân quyền. Bản ghi chỉ có nội dung được hiển thị cùng thời gian gửi và đọc.
4. SQL ghi thông báo công bố lịch cho nhân viên được phân ca. Bản cập nhật LT10 ghi kết quả đổi ca cho người gửi và thông báo lịch đổi cho đối tác khi được duyệt. Thông báo chốt, từ chối hoặc hết giờ cáp kèo gửi cho lễ tân lập đề xuất. App đọc thông báo khi mở hoặc tải lại. Quản lý công bố lịch và xử lý yêu cầu trên các màn nghiệp vụ quản lý.

| API | Kết quả |
| --- | --- |
| `GET /api/auth/me` | Tài khoản của JWT hiện tại. |
| `GET /api/employees/me` | Hồ sơ của lễ tân hoặc quản lý đăng nhập. Ca đang trực áp dụng cho lễ tân. |
| `PUT /api/employees/me` | Cập nhật `email` và `diaChi` của chính người đăng nhập. |
| `POST /api/auth/change-password` | Kiểm tra mật khẩu cũ, đổi mật khẩu và vô hiệu JWT cũ. |
| `GET /api/notifications` | Thông báo của tài khoản, hỗ trợ `unread`, `page`, `pageSize`. |
| `GET /api/notifications/unread-count` | Số thông báo chưa đọc. |
| `PATCH /api/notifications/{id}/read` | Đánh dấu một thông báo của tài khoản đã đọc. |
| `PATCH /api/notifications/read-all` | Đánh dấu toàn bộ thông báo của tài khoản đã đọc. |

Android gọi Retrofit và dùng phiên tập trung trong `SessionStore`. API ASP.NET Core kiểm tra JWT và quyền, sau đó truy vấn SQL qua EF Core và các thủ tục BC4. Các màn nghiệp vụ lễ tân dùng SQL Server, gồm cả thông báo. [Nguồn SQL và rà soát LT01–LT10](docs/bao-cao-4.md#tích-hợp-thông-tin-cá-nhân-và-thông-báo)

## Quản lý · Tổng quan hoạt động (QL01)

1. Đăng nhập bằng tài khoản `QUAN_LY` đang hoạt động, có hồ sơ nhân viên `DANG_LAM`. Mở **Tổng quan**, chọn ngày hoặc **Về hôm nay**. Ngày mặc định theo đồng hồ SQL Server.
2. Xem thu chi, lượt đặt có hiệu lực, tỷ lệ lấp đầy chung và từng sân. Tổng thu = thu cọc + thu tất toán. Thu ròng = tổng thu − chi hoàn cọc. `CashFlowReportService` dùng `v_ThuChiTheoNgay`, tổng hợp từ `THANH_TOAN` thành công theo ngày hoàn tất. Nút **Báo cáo thu chi** mở báo cáo của đúng ngày đang xem.
3. Xem tình trạng sân và các mục đang chờ khi chọn hôm nay. `SAN` cho biết sân sẵn sàng, bảo trì hay tạm đóng. Phiếu `DANG_SU_DUNG` chưa trả sân xác định sân đang sử dụng, kể cả quá giờ. Sân trống phải sẵn sàng và chưa có lượt sử dụng hoặc lịch hiệu lực trong khung giờ hiện tại. Các chỉ số sân đếm theo mã sân.

Tỷ lệ lấp đầy = tổng thời lượng đặt có hiệu lực trong khung giá ÷ tổng thời lượng khung giá khai thác × 100%. `ManagementDashboardService` dùng lịch `PHIEU_DAT_SAN` qua `v_LichDatSan` và đồng hồ từ `ReceptionService`. Khung giờ lấy từ `BANG_GIA_SAN` theo loại sân, loại ngày và ngày hiệu lực. Khoảng giao nhau được gộp theo sân. Ngày hiện tại chỉ đưa sân sẵn sàng vào công suất. Với ngày khác, tỷ lệ phản ánh lịch giá và danh mục hiện có. Khi thiếu khung giờ cần thiết, app hiển thị **Không có dữ liệu**.

| Endpoint | Kết quả |
| --- | --- |
| `GET /api/management/dashboard` | Thu chi, lịch đặt, lấp đầy và các chỉ số hiện tại theo ngày SQL Server. |
| `GET /api/management/dashboard?date=YYYY-MM-DD` | Tổng quan theo ngày chọn. Tình trạng hiện tại và danh sách đếm chờ cọc, chờ hoàn, tin pass đang mở chỉ có khi ngày chọn là hôm nay. |
| `GET /api/management/court-occupancy?date=YYYY-MM-DD` | Tỷ lệ lấp đầy chung theo ngày, tỷ lệ và thời lượng từng sân. Có thể bỏ `date` để xem hôm nay. |

`ManagerHomeFragment` dùng Retrofit, OkHttp và JWT để thay số liệu demo về sân, booking, thu chi, hoàn cọc và pass trên Tổng quan. Trạng thái tải, dữ liệu thiếu và lỗi lấy dữ liệu hiển thị ngay trên màn. QL01 dùng schema SQL Server BC4 hiện có và được rà soát tĩnh. [Nguồn SQL và định nghĩa các chỉ số](docs/bao-cao-4.md#tích-hợp-tổng-quan-quản-lý-ql01)

## Quản lý · Lịch đặt sân và tra cứu phiếu (QL02)

1. Mở **Lịch đặt**. **Danh sách phiếu** mặc định tra cứu mọi ngày, ưu tiên mã phiếu trùng chính xác rồi đến phiếu mới lập. **Lịch theo ngày** mặc định dùng ngày của SQL Server và xếp theo giờ bắt đầu.
2. Tìm theo mã phiếu, họ tên, số điện thoại khách hoặc tên sân. Có thể kết hợp ngày sử dụng sân, môn, sân và trạng thái phiếu. Chọn **Chỉ đang đăng pass** để lọc phiếu có tin mở đủ điều kiện. Dùng **Trang trước** và **Trang sau** để xem thêm kết quả.
3. Mở chi tiết để xem mã sân, môn và loại sân, chủ phiếu hiện tại, điện thoại, nhân viên lập và nhận sân, khung giờ, hạn giữ, giờ nhận trả, thông tin hủy, chi phí, hóa đơn, giao dịch và lịch sử pass. Chi phí dùng giá sân đã chốt và đơn giá đã áp dụng khi ghi nhận dịch vụ, sản phẩm.

| Endpoint | Kết quả |
| --- | --- |
| `GET /api/management/bookings` | Danh sách phiếu theo bộ lọc. |
| `GET /api/management/booking-schedule` | Lịch theo ngày với cùng bộ lọc. |
| `GET /api/management/bookings/{id}` | Chi tiết phiếu và lịch sử pass. |
| `GET /api/management/bookings/{id}/payments` | Giao dịch liên quan qua hóa đơn, có phân trang. |
| `GET /api/management/bookings/{id}/invoice` | Hóa đơn và các dòng dịch vụ, sản phẩm. |

Hai API danh sách nhận `q`, `ngay` dạng `YYYY-MM-DD`, `maMon`, `maSan`, `trangThai`, `dangPass`, `page` và `pageSize`. Các tuyến tra cứu QL02 chỉ đọc và yêu cầu JWT `QUAN_LY` với tài khoản hoạt động và hồ sơ nhân viên đang làm việc. `ReceptionLookupService` đọc `v_LichDatSan`, `v_TinPassSanDangMo`, `TIN_PASS_SAN`, `KHACH_HANG`, `NHAN_VIEN`, `HOA_DON` và `THANH_TOAN`. `InvoiceReadService` đọc chi tiết hóa đơn qua logic dùng chung. App lấy danh mục môn và sân từ API `/api/courts`.

`ManagerBookingsFragment` và màn chi tiết dùng Retrofit với SQL Server thay cho phiếu mẫu và `BookingRepository` cục bộ. QL02 dùng schema BC4 hiện có. [Nguồn dữ liệu và rà soát tĩnh QL02](docs/bao-cao-4.md#tích-hợp-lịch-đặt-và-tra-cứu-phiếu-của-quản-lý-ql02)

## Quản lý · Duyệt và xác nhận hoàn cọc (QL03)

1. Khách hủy trước giờ chơi ít nhất 12 tiếng, có khoản cọc thành công và nhập thông tin nhận tiền. API xác định chủ phiếu hiện tại, ghi hủy và tạo yêu cầu `CHO_XU_LY` bằng `proc_YeuCauHoanCoc` trong cùng giao dịch.
2. Quản lý mở **Hoàn cọc** để xem yêu cầu chờ xử lý hoặc chọn trạng thái khác để xem lịch sử. Có thể tìm theo tên khách, mã phiếu, mã giao dịch và lọc khoảng ngày gửi. Chọn yêu cầu để đối chiếu khoản cọc, lý do hủy, thông tin nhận tiền và số tiền còn có thể hoàn.
3. Dùng `proc_DuyetHoanCoc` để duyệt toàn bộ, duyệt một phần hoặc từ chối yêu cầu đang chờ. Khoản duyệt phải dương, trong giới hạn đề nghị và số dư cọc hợp lệ. `DA_DUYET` là chờ chuyển tiền, còn `TU_CHOI` là đã từ chối.
4. Sau khi chuyển tiền thực tế, nhập đúng số tiền duyệt và mã tham chiếu ngân hàng. `proc_XacNhanHoanCoc` ghi `THANH_CONG` và thời điểm hoàn tất. Chỉ mục duy nhất trên mã tham chiếu ngăn dùng lại cho giao dịch khác. Gửi lại đúng số tiền và mã tham chiếu của cùng khoản hoàn trả kết quả đã ghi.

| Endpoint | Kết quả |
| --- | --- |
| `GET /api/management/refunds` | Danh sách với `q`, `trangThai`, `tuNgay`, `denNgay`, `page`, `pageSize`. |
| `GET /api/management/refunds/{id}` | Chi tiết và số dư cọc có thể hoàn. |
| `POST /api/management/refunds/{id}/approve` | Duyệt theo `soTienDuyet`. JSON rỗng dùng toàn bộ số tiền đề nghị. |
| `POST /api/management/refunds/{id}/reject` | Từ chối yêu cầu đang chờ xử lý. |
| `POST /api/management/refunds/{id}/confirm-payment` | Xác nhận với `soTien`, `maThamChieu` và `daHoanTien: true`. |

API dùng JWT `QUAN_LY`, `v_YeuCauHoanCoc`, `PHIEU_DAT_SAN`, `HOA_DON`, `THANH_TOAN` và các thủ tục BC4. Số tiền đề nghị sau duyệt lấy từ bản ghi tương ứng trong `NHAT_KY_HE_THONG` khi đối chiếu được. Kết quả duyệt, từ chối và xác nhận ghi vào `THONG_BAO` cho khách có tài khoản liên kết, cùng giao dịch chuyển trạng thái. QL03 dùng schema hiện có sau [script thông báo 03](docs/03-reception-notifications.sql). [Nguồn dữ liệu và quy tắc QL03](docs/bao-cao-4.md#tích-hợp-duyệt-và-xác-nhận-hoàn-cọc-ql03)

## Quản lý · Lịch làm việc, phân ca và đổi ca (QL04–QL06)

1. Mở **Tổng quan → Lịch làm việc và phân ca** để xem lịch từ thứ Hai đến Chủ nhật, chuyển tuần và phân biệt lịch nháp với lịch đã công bố.
2. Chọn ngày, lễ tân đang làm việc, khung ca đã có và quầy A hoặc B. Tạo hoặc sửa phân ca nháp chưa bắt đầu. SQL chặn trùng giờ của nhân viên hoặc quầy.
3. Chọn **Công bố lịch tuần**. `proc_CongBoLichTuan` ghi giờ công bố, nhật ký và thông báo cho người được phân ca. Lễ tân tải lịch đã công bố qua API cá nhân. Ca đang trực tiếp tục được kiểm tra khi tất toán.
4. Mở **Yêu cầu đổi ca** để lọc, xem hai phân ca và lý do rồi duyệt hoặc từ chối. SQL kiểm tra người giữ ca, giờ bắt đầu và chồng lấn trước khi hoán đổi nhân viên. Kết quả và lịch mới hiển thị trong luồng lễ tân.

| API | Kết quả |
| --- | --- |
| `GET /api/management/shifts?ngay=YYYY-MM-DD` | Lịch tuần, gồm nháp và đã công bố. Mặc định tuần hiện tại theo SQL Server. |
| `GET /api/management/shifts/options` | Danh sách lễ tân đủ điều kiện và khung ca. |
| `POST /api/management/shifts`, `PUT /api/management/shifts/{id}` | Tạo và sửa phân ca nháp. |
| `POST /api/management/shifts/publish` | Công bố lịch nháp của tuần chứa `ngay`. |
| `GET /api/management/shift-swap-requests` | Danh sách theo `trangThai`, `page` và `pageSize`. |
| `GET /api/management/shift-swap-requests/{id}` | Chi tiết yêu cầu đổi ca. |
| `POST /api/management/shift-swap-requests/{id}/decision` | Duyệt hoặc từ chối theo `dongY`. |

Các API dùng JWT `QUAN_LY` và hồ sơ quản lý `DANG_LAM`. Mã người duyệt lấy từ phiên xác thực. Duyệt đổi ca dùng [script 02](docs/02-reception-shift-swap.sql), kết quả gửi lễ tân qua [script 03](docs/03-reception-notifications.sql). [Quy tắc và nguồn SQL](docs/bao-cao-4.md#tích-hợp-lịch-làm-việc-và-đổi-ca-của-quản-lý-ql04ql06)

## Quản lý · Hóa đơn và giao dịch thanh toán (QL07)

1. Mở **Hóa đơn** để tìm theo mã hóa đơn, mã phiếu, tên hoặc số điện thoại khách và tên sân. Kết hợp khoảng **ngày lập**, môn, sân và trạng thái. Kết quả xếp mới nhất trước, theo ngày phát hành nếu có hoặc ngày lập nếu chưa phát hành.
2. Hóa đơn `DA_LAP` dùng số tiền lưu trong `HOA_DON`. Hóa đơn `NHAP` dùng chi phí tạm tính từ `func_TinhCacKhoanTienHoaDon`. Hóa đơn `DA_HUY` hiển thị lịch sử các dòng chi phí và giao dịch. Tổng và số cần thu không áp dụng cho hóa đơn đã hủy. Giá sân đã chốt đã bao gồm gia hạn. Dòng dịch vụ, sản phẩm dùng `DonGiaApDung`.
3. Cọc thực thu, tất toán và cọc đã hoàn chỉ lấy giao dịch `THANH_CONG`. Số còn phải thu của hóa đơn nháp đủ điều kiện bằng tổng tạm tính trừ cọc và tất toán thực thu, tối thiểu bằng 0. Mở phiếu đặt hoặc chọn **Mở yêu cầu hoàn cọc** trên giao dịch hoàn để sang QL03.

| Endpoint | Kết quả |
| --- | --- |
| `GET /api/management/invoices` | Danh sách với `q`, `tuNgay`, `denNgay`, `trangThai`, `maMon`, `maSan`, `page`, `pageSize`. |
| `GET /api/management/invoices/{id}` | Thông tin phiếu, khách, sân, người lập hóa đơn và các khoản tiền. |
| `GET /api/management/invoices/{id}/charges` | Các dòng dịch vụ và sản phẩm theo đơn giá đã áp dụng. |
| `GET /api/management/invoices/{id}/payments` | Giao dịch cọc, tất toán và hoàn cọc của hóa đơn, có phân trang. |
| `GET /api/management/payments` | Tra cứu giao dịch toàn cơ sở với `q`, `loaiThanhToan`, `trangThai`, `page`, `pageSize`. |

Tuyến QL07 chỉ đọc và yêu cầu JWT `QUAN_LY`, tài khoản hoạt động và hồ sơ nhân viên đang làm việc. `InvoiceReadService` dùng truy vấn hóa đơn và giao dịch chung với `ReceptionLookupService`. `HOA_DON` là nguồn cho cả ba trạng thái. `v_HoaDon` tiếp tục cung cấp hóa đơn đã tất toán cho các tuyến hiện có. Cột `HOA_DON.TongTien` do SQL Server tính. [Nguồn SQL và quy tắc QL07](docs/bao-cao-4.md#tích-hợp-tra-cứu-hóa-đơn-và-giao-dịch-quản-lý-ql07)

## Quản lý · Báo cáo thu chi (QL08)

1. Mở **Báo cáo thu chi** trong thẻ Thu chi ở **Tổng quan**. Chọn hôm nay, tuần này, tháng này hoặc khoảng ngày tùy chọn tối đa 366 ngày. Có thể kết hợp lọc theo môn và sân.
2. Biểu đồ cột và bảng số liệu chia theo ngày, tuần bắt đầu thứ Hai hoặc tháng. Bảng có chế độ xem theo môn và theo sân, với thứ tự thu ròng cao hoặc thấp ở bảng sân. Khi có tổng thu ở nhiều môn, màn hình hiển thị tỷ trọng tổng thu theo môn.
3. Thu cọc = tổng `DAT_COC`, thu tất toán = tổng `TAT_TOAN`, chi hoàn cọc = tổng `HOAN_COC`. Chỉ cộng giao dịch `THANH_CONG` theo `ThoiDiemHoanTat`. Tổng thu = thu cọc + thu tất toán. Thu ròng = tổng thu − chi hoàn cọc, trước các chi phí vận hành. Sau khi API trả thành công, các kỳ thiếu giao dịch hiển thị 0.

| Endpoint | Kết quả |
| --- | --- |
| `GET /api/management/reports/cash-flow` | Tổng hợp, biểu đồ thời gian, bảng theo môn và sân trong cùng phản hồi. |
| `GET /api/management/reports/cash-flow/summary` | Tổng thu, thu cọc, thu tất toán, chi hoàn cọc và thu ròng. |
| `GET /api/management/reports/cash-flow/timeline` | Số tiền theo kỳ, gồm các kỳ có giá trị 0. |
| `GET /api/management/reports/cash-flow/by-sport` | Số tiền theo môn. |
| `GET /api/management/reports/cash-flow/by-court` | Số tiền theo sân, sắp theo thu ròng giảm dần. |

API nhận `period=today|week|month|custom`, `fromDate`, `toDate` dạng `YYYY-MM-DD` cho kỳ tùy chọn, `sportId`, `courtId` và `groupBy=day|week|month`. Kỳ đặt sẵn dựa trên ngày địa phương của SQL Server. Báo cáo và dashboard QL01 dùng chung `CashFlowReportService`. Tổng hợp không cần chi tiết sân đọc `v_ThuChiTheoNgay`. Báo cáo có chi tiết sân đọc `THANH_TOAN` qua `HOA_DON`, `PHIEU_DAT_SAN`, `SAN`, `LOAI_SAN`, dùng `MON_THE_THAO` cho tên môn. JWT yêu cầu `QUAN_LY`, tài khoản hoạt động và nhân viên đang làm việc. [Nguồn SQL và quy tắc QL08](docs/bao-cao-4.md#tích-hợp-báo-cáo-thu-chi-quản-lý-ql08)

## Quản lý · Cá nhân và thông báo (QL10)

1. **Cá nhân → Thông tin cá nhân** đọc mã nhân viên, họ tên, điện thoại, email, địa chỉ, vai trò tài khoản, chức vụ, ngày vào làm và trạng thái từ SQL Server. Quản lý sửa email và địa chỉ. Sau khi SQL lưu, Android cập nhật hồ sơ và phiên RAM.
2. **Đổi mật khẩu** dùng chung `PasswordHasher`, vô hiệu JWT cũ và đưa người dùng về đăng nhập. **Đăng xuất** xóa phiên RAM và mở trang khách vãng lai ở gốc điều hướng.
3. **Thông báo** hiện số chưa đọc, thời gian, loại sự kiện và trạng thái đọc. Quản lý có thể đánh dấu một mục hoặc tất cả và mở chi tiết hoàn cọc hoặc đổi ca qua API quản lý. Thông báo thiếu đối tượng hợp lệ hiển thị nội dung.
4. Hai sự kiện mới đến từ SQL khi khách gửi yêu cầu hoàn cọc hoặc lễ tân gửi yêu cầu đổi ca. Script 05 ghi cho quản lý có tài khoản `HOAT_DONG` và hồ sơ `DANG_LAM` của cơ sở trong cùng giao dịch với sự kiện.

| API dùng chung | Kết quả |
| --- | --- |
| `GET /api/auth/me` | Thông tin tài khoản theo JWT. |
| `GET /api/employees/me`, `PUT /api/employees/me` | Đọc hồ sơ và sửa email, địa chỉ của chính nhân viên. Hỗ trợ `LE_TAN` và `QUAN_LY`. |
| `POST /api/auth/change-password` | Kiểm tra và đổi mật khẩu. |
| `GET /api/notifications`, `GET /api/notifications/unread-count` | Danh sách thông báo của tài khoản JWT và số chưa đọc. |
| `PATCH /api/notifications/{id}/read`, `PATCH /api/notifications/read-all` | Cập nhật trạng thái đọc của tài khoản JWT. |

Các màn quản lý lấy dữ liệu nghiệp vụ từ SQL Server qua REST API. `ensureStaffExamples()` còn được tham chiếu trong mã kiểm thử lịch sử, còn `BookingRepository` và `CourtCatalog` vẫn phục vụ các luồng dùng chung ngoài Manager. Áp dụng [script 05](docs/05-management-notifications.sql) sau script 03 để phát sinh thông báo mới cho quản lý. [Tổng hợp QL01–QL10](docs/bao-cao-4.md#rà-soát-tĩnh-ql01ql10)

## Quản trị viên · Quản lý tài khoản (AD01)

1. Mở tab **Người dùng** để xem tổng số tài khoản và số lượng theo trạng thái. Tìm theo mã tài khoản, họ tên, số điện thoại hoặc tên đăng nhập. Có thể kết hợp từ khóa, vai trò và trạng thái. Backend phân trang trên SQL Server.
2. Mở chi tiết để xem thông tin tài khoản và hồ sơ khách hàng hoặc nhân viên đã liên kết. Số đăng nhập lấy từ `TAI_KHOAN.SoDienThoaiDangNhap`, còn số liên hệ lấy từ hồ sơ. Tài khoản thiếu hồ sơ vẫn xuất hiện trong danh sách. Schema hiện chưa lưu ngày tạo tài khoản.
3. Chọn thao tác theo trạng thái và xác nhận. SQL đối chiếu tài khoản quản trị đang hoạt động, đối tượng và trạng thái vừa xem. Sau khi ghi trạng thái và nhật ký, Android hiển thị dữ liệu mới và tải lại danh sách khi quay về.
4. Tài khoản có vai trò `KHACH` (khách hàng), `LE_TAN` (lễ tân), `QUAN_LY` (quản lý) hoặc `QUAN_TRI` (quản trị viên). Khách vãng lai nằm ngoài tập tài khoản. Các thao tác trạng thái áp dụng cho tài khoản ngoài vai trò `QUAN_TRI`.

| Trạng thái hiện tại | Trạng thái mới | Thao tác |
| --- | --- | --- |
| `CHO_DUYET` | `HOAT_DONG` | Duyệt tài khoản |
| `CHO_DUYET` | `TU_CHOI` | Từ chối tài khoản |
| `HOAT_DONG` | `KHOA` | Khóa tài khoản |
| `KHOA` | `HOAT_DONG` | Mở khóa tài khoản |

Khách đăng ký thành công được kích hoạt tự động. Checkout hiện tại đăng ký trực tiếp bằng số điện thoại và mật khẩu. Luồng OTP trong minh chứng BC4 thuộc đợt xác thực trước. Mục **Chờ duyệt** chỉ đọc các tài khoản có sẵn mang trạng thái `CHO_DUYET`.

| API | Kết quả |
| --- | --- |
| `GET /api/admin/accounts` | Danh sách, nhận `q`, `vaiTro`, `trangThai`, `page` và `pageSize`. |
| `GET /api/admin/accounts/summary` | Tổng số tài khoản và đếm theo trạng thái. |
| `GET /api/admin/accounts/{id}` | Chi tiết tài khoản và hồ sơ liên kết. |
| `PATCH /api/admin/accounts/{id}/status` | Nhận `trangThaiHienTai` và `trangThaiMoi`, trả chi tiết sau cập nhật. |

Các tuyến yêu cầu JWT `QUAN_TRI`. `AdminAccountService` truy vấn `TAI_KHOAN`, `KHACH_HANG`, `NHAN_VIEN` và gọi `proc_DoiTrangThaiTaiKhoan`. Thủ tục ghi một dòng `NHAT_KY_HE_THONG` cho mỗi lần đổi thành công. Màn **Người dùng** và số liệu tài khoản mẫu trong tab **Cá nhân** đã bỏ `demoUserDirectory`.

[Script 06](docs/06-admin-account-security.sql) thêm `PhienBaoMat` và trigger tăng phiên bản khi khóa tài khoản. API xác thực đối chiếu phiên bản đó và phiên bản mật khẩu ở mỗi yêu cầu JWT. Mở khóa yêu cầu đăng nhập lại. Khi nhận HTTP 401, app xóa phiên RAM và đưa người dùng về đăng nhập. Áp dụng script 06 sau script 01 và trước khi triển khai Backend AD01. Sau nâng cấp, các JWT đã phát hành trước AD01 cần đăng nhập lại. [Nguồn SQL và quy tắc AD01](docs/bao-cao-4.md#tích-hợp-quản-lý-tài-khoản-người-dùng-ad01)

## Quản trị viên · Phân quyền nhân viên (AD02)

1. Mở **Người dùng → Phân quyền nhân viên**, hoặc chọn **Xem quyền nhân viên** từ chi tiết tài khoản có hồ sơ nhân viên. Danh sách đọc SQL Server, hỗ trợ tìm theo mã, tên, số điện thoại, tên đăng nhập hoặc email, kết hợp bộ lọc vai trò và trạng thái làm việc.
2. Mở chi tiết để xem `TAI_KHOAN.VaiTro` (quyền truy cập), `NHAN_VIEN.ChucVu` (chức vụ nhân sự), `NHAN_VIEN.TrangThaiLamViec` và trạng thái tài khoản riêng biệt.
3. Chỉ chuyển `LE_TAN → QUAN_LY` hoặc `QUAN_LY → LE_TAN` cho nhân viên có tài khoản liên kết và hồ sơ `DANG_LAM`. Thủ tục SQL giữ nguyên trạng thái tài khoản đích, kể cả tài khoản đang khóa. Việc đăng nhập vẫn yêu cầu tài khoản hoạt động.
4. Xem cảnh báo về ca đã công bố, ca đang trong khung giờ và yêu cầu đổi ca chờ duyệt trước khi xác nhận. Đổi vai trò giữ nguyên chức vụ, lịch, yêu cầu đổi ca và hóa đơn. Sau xác nhận, Android tải lại chi tiết. Nhân viên đăng nhập lại để nhận quyền mới theo vai trò từ SQL Server.

| API | Kết quả |
| --- | --- |
| `GET /api/admin/employees` | Danh sách nhân viên, nhận `q`, `vaiTro`, `trangThaiLamViec`, `page`, `pageSize`. |
| `GET /api/admin/employees/{id}` | Hồ sơ, trạng thái tài khoản và vai trò theo mã nhân viên. |
| `GET /api/admin/employees/{id}/role-change-conditions` | Vai trò có thể chuyển hoặc lý do, số ca liên quan và yêu cầu đổi ca đang chờ. |
| `PATCH /api/admin/employees/{id}/role` | Nhận `vaiTroHienTai` và `vaiTroMoi`, trả dữ liệu nhân viên sau cập nhật. |

Các API yêu cầu JWT của quản trị viên đang hoạt động. `proc_PhanVaiTroNhanVien` cập nhật `TAI_KHOAN.VaiTro` và ghi một dòng `PHAN_VAI_TRO` trong `NHAT_KY_HE_THONG`. Cảnh báo đọc từ `PHAN_CA`, `CA_LAM_VIEC` và `YEU_CAU_DOI_CA`. Vai trò lễ tân còn cần ca trực hợp lệ để tất toán. Quyền quản lý lịch và xử lý hoàn cọc thuộc vai trò quản lý.

Áp dụng [script 07](docs/07-admin-employee-role-security.sql) sau script 06 và trước khi triển khai Backend AD02. Trigger hiện có tăng `PhienBaoMat` khi đổi vai trò hoặc khóa tài khoản. JWT cũ vẫn mất hiệu lực nếu nhân viên được chuyển về vai trò trước đó. [Nguồn SQL và quy tắc AD02](docs/bao-cao-4.md#tích-hợp-phân-quyền-nhân-viên-ad02)

## Quản trị viên · Danh mục môn thể thao (AD03)

1. Mở **Sân → Quản lý môn thể thao**. Tìm theo mã hoặc tên, xem chi tiết và số lượng loại sân, sân liên quan.
2. Khi thêm môn, nhập mã từ 1 đến 20 ký tự và tên từ 1 đến 60 ký tự. Tên hỗ trợ tiếng Việt. Khi sửa, chỉ đổi tên. Mã giữ nguyên để các liên kết với loại sân, sân, bảng giá, phiếu đặt, pass sân và cáp kèo tiếp tục dùng cùng định danh.
3. API kiểm tra trùng mã và tên theo collation của SQL Server. Backend giữ khóa mã đến khi ghi xong để lệnh thêm qua `proc_LuuMonTheThao` không ghi đè môn hiện có. Lệnh sửa yêu cầu mã tồn tại. Thay đổi thực tế ghi `THEM_MON_THE_THAO` hoặc `DOI_TEN_MON_THE_THAO` vào `NHAT_KY_HE_THONG` cùng giao dịch.

| API | Kết quả |
| --- | --- |
| `GET /api/sports` | Danh mục chung `maMon`, `tenMon` cho các vai trò và khách vãng lai. |
| `GET /api/admin/sports` | Tìm theo `q`, phân trang bằng `page`, `pageSize`, kèm số loại sân và sân. |
| `GET /api/admin/sports/{id}` | Chi tiết và số lượng liên quan. |
| `POST /api/admin/sports` | Thêm môn với `maMon`, `tenMon`. |
| `PUT /api/admin/sports/{id}` | Sửa `tenMon` của mã trong đường dẫn. |

Tuyến quản trị yêu cầu JWT `QUAN_TRI`. Tuyến cáp kèo đọc cùng danh mục. Android lấy các lựa chọn từ SQL Server, lọc theo `MaMon` và hiển thị `TenMon`. Khách vãng lai và khách hàng tải danh sách rồi mở sân theo mã, kể cả môn mới. Tìm trận lọc theo `maMon` và cho chọn sân từ danh mục khi tạo trận. Pass hiển thị tên môn từ phiếu hoặc tin SQL. Lễ tân và quản lý tiếp tục dùng mã môn từ các API nghiệp vụ. Môn mới có mặt trong danh mục trước khi có sân để đặt. Icon sân dùng chung cho môn chưa có kiểu trình bày riêng.

`MON_THE_THAO` dùng `MaMon varchar(20)` làm khóa chính và `TenMon nvarchar(60)` duy nhất, bắt buộc. AD03 dùng schema BC4 hiện có. AD05 thay thao tác chỉnh sân cục bộ bằng REST API. AD06 ghi bảng giá theo loại sân qua REST API. [Nguồn SQL và quy tắc AD03](docs/bao-cao-4.md#tích-hợp-danh-mục-môn-thể-thao-ad03)

## Quản trị viên · Danh mục loại sân (AD04)

1. Mở **Sân → Quản lý loại sân**. Tìm theo tên hoặc mã và lọc theo môn. Chi tiết hiển thị kích thước, số người mỗi bên, sân và các khung giá liên quan.
2. Khi thêm, chọn môn từ danh mục SQL, nhập tên tối đa 40 ký tự, từ 1 đến 255 người mỗi bên và kích thước tối đa 50 ký tự nếu có. SQL sinh `MaLoaiSan` qua tham số OUTPUT của `proc_LuuLoaiSan`. Tên chỉ cần duy nhất trong từng môn.
3. Khi sửa, giữ mã loại sân và mã môn. Được đổi tên, số người mỗi bên và kích thước. Việc giảm sức chứa bị chặn nếu có sân đang phục vụ khách hoặc đề xuất cáp kèo còn hiệu lực sẽ vượt sức chứa mới.
4. Danh mục dùng `LOAI_SAN.MaMon` nối với `MON_THE_THAO`. `SAN` và `BANG_GIA_SAN` cùng tham chiếu `MaLoaiSan`. `SoNguoi` là số người **mỗi bên**, nên cáp kèo đối chiếu tổng số người hai nhóm với `2 × SoNguoi`.

| API | Kết quả |
| --- | --- |
| `GET /api/court-types` | Danh mục dùng chung, có thể lọc theo `maMon`. |
| `GET /api/admin/court-types` | Tìm theo `q`, lọc theo `maMon`, phân trang qua `page`, `pageSize`. |
| `GET /api/admin/court-types/{id}` | Chi tiết, số sân và số khung giá. |
| `GET /api/admin/court-types/{id}/courts`, `GET /api/admin/court-types/{id}/prices` | Danh sách sân hoặc khung giá liên quan, có phân trang. |
| `POST /api/admin/court-types`, `PUT /api/admin/court-types/{id}` | Thêm hoặc sửa loại sân. |

Tuyến quản trị yêu cầu JWT `QUAN_TRI`. Backend gọi `proc_LuuLoaiSan` và dùng cơ chế nhật ký chung với AD03 để ghi `THEM_LOAI_SAN` hoặc `SUA_LOAI_SAN` trong cùng giao dịch. Danh mục sân của khách trả mã, tên loại và số người mỗi bên. Lễ tân lọc sân giữ hộ theo mã loại. Form sân và bản nháp giá của quản trị viên chọn loại mới ngay cả khi chưa có sân hoặc giá SQL. AD05 ghi sân qua REST API. AD06 thay bản nháp giá cục bộ bằng bảng giá SQL.

Áp dụng [script 08](docs/08-admin-court-type-capacity.sql) sau các script trước khi triển khai AD04 để bảo vệ việc giảm sức chứa và ghi đề xuất đồng thời. [Chi tiết nghiệp vụ và khóa SQL](docs/bao-cao-4.md#tích-hợp-danh-mục-loại-sân-ad04)

## Quản trị viên · Quản lý sân và vận hành (AD05)

1. Mở tab **Sân** để tìm theo mã hoặc tên và lọc theo môn, loại hoặc trạng thái vận hành. Danh sách tách vận hành khỏi tình trạng đang sử dụng, có lịch hoặc trống.
2. Thêm sân bằng tên, môn, loại sân, địa chỉ và mô tả. `proc_LuuSan` sinh mã, SQL mặc định `SAN_SANG`. Khi sửa, sân đã có bất kỳ phiếu đặt nào phải giữ loại sân. Giá thuộc `BANG_GIA_SAN` qua `LOAI_SAN`.
3. Mở **Xem lịch và đổi trạng thái** để xem lịch theo ngày và phiếu đang chặn, chọn `SAN_SANG`, `BAO_TRI` hoặc `TAM_DONG`, nhập lý do tối đa 250 ký tự rồi xác nhận. `proc_DoiTrangThaiSan` kiểm tra lịch hiệu lực, phiếu giữ chỗ chưa hết hạn và khách đã nhận sân chưa trả, kể cả quá giờ.
4. Sau khi lưu, các vai trò đọc sân từ SQL Server. Khi mở lại, `func_TimSanTrong` tiếp tục kiểm tra lịch trống và giá hợp lệ. Form sân ghi SQL qua REST. AD06 quản lý bảng giá theo loại sân ở màn riêng.

| API | Kết quả |
| --- | --- |
| `GET /api/admin/courts`, `GET /api/admin/courts/{id}` | Danh sách và chi tiết sân. |
| `POST /api/admin/courts`, `PUT /api/admin/courts/{id}` | Thêm hoặc sửa thông tin sân. |
| `GET /api/reception/courts/{id}`, `PATCH /api/reception/courts/{id}/operational-status` | Tuyến dùng chung, hỗ trợ thêm `QUAN_TRI`. |

`AdminAuditLog` ghi thêm/sửa sân cùng giao dịch. Thay đổi trạng thái do thủ tục vận hành ghi nhật ký. AD05 dùng SQL BC4 hiện có. [Chi tiết AD05](docs/bao-cao-4.md#tích-hợp-quản-lý-sân-và-vận-hành-ad05)

## Quản trị viên · Bảng giá theo loại sân (AD06)

1. Mở **Bảng giá**, hoặc mở bảng giá từ chi tiết loại sân. Tìm theo mã giá hoặc tên loại sân và kết hợp bộ lọc môn, loại sân, loại ngày, trạng thái và ngày nằm trong khoảng hiệu lực.
2. Thêm khung giá với giờ bắt đầu, giờ kết thúc, đơn giá nguyên dương tối đa 12 chữ số và ngày hiệu lực. `proc_LuuBangGia` sinh `MaGia`. `HieuLucDen` để trống nghĩa là không giới hạn. `LE` bắt buộc có ngày cuối trùng ngày đầu.
3. Sửa trực tiếp khung tương lai. Với giá đã áp dụng, chọn ngày cuối để rút ngắn hiệu lực hoặc chọn ngày thay giá. Thay giá kết thúc khung cũ vào ngày ngay trước giá mới và giữ loại sân, loại ngày, giờ và giới hạn cuối của khung cũ. SQL lưu cả hai thay đổi cùng giao dịch.
4. Chọn **Xem trước tiền thuê** và nhập sân, ngày, giờ. `func_TienSan` chọn `LE` nếu ngày đó có giá lễ cho loại sân, sau đó chọn `CUOI_TUAN` hoặc `THUONG` cho ngày không cấu hình giá lễ. Hàm cộng `đơn giá × số giây giao nhau / 3600` qua các khung rồi làm tròn một lần. Cần đủ giá phủ toàn bộ lượt thuê trong cùng ngày.

| API | Kết quả |
| --- | --- |
| `GET /api/admin/prices`, `GET /api/admin/prices/{id}` | Tìm, lọc và xem chi tiết. Bộ lọc gồm `q`, `maMon`, `maLoaiSan`, `loaiNgay`, `trangThai`, `ngay`, `page`, `pageSize`. |
| `POST /api/admin/prices`, `PUT /api/admin/prices/{id}` | Tạo khung giá từ hôm nay hoặc sửa trực tiếp khung tương lai. |
| `POST /api/admin/prices/{id}/end-effective-rate` | Rút ngắn hiệu lực giá thường hoặc cuối tuần. |
| `POST /api/admin/prices/replace-effective-rate` | Thay giá từ ngày mới trong một giao dịch. |
| `POST /api/admin/prices/preview` | Tính tiền qua hàm SQL cho sân và khung giờ đã chọn. |

Các tuyến yêu cầu `QUAN_TRI`. `BANG_GIA_SAN` liên kết với `LOAI_SAN`; trạng thái hiệu lực tính theo ngày SQL, tách khỏi việc chọn giá cho một ngày thuê. Trigger chặn khi cùng loại sân, cùng loại ngày, giờ giao nhau theo hai bất đẳng thức nghiêm ngặt và ngày hiệu lực giao nhau tính cả hai đầu. Giá lễ thiếu khung không chuyển sang giá thường hoặc cuối tuần. Các thao tác ghi nhật ký cùng giao dịch. Giữ sân của khách và lễ tân đối chiếu lại giá đã chốt trước khi commit. Giá trên phiếu cũ, tin pass, hóa đơn và báo cáo tiếp tục đến từ dữ liệu nghiệp vụ đã ghi. Luồng gia hạn và đổi lịch tiếp tục theo thủ tục hiện có.

Màn quản trị đã bỏ bản nháp và ba mức giá cục bộ. AD06 dùng schema BC4 hiện có. [Chi tiết AD06](docs/bao-cao-4.md#tích-hợp-bảng-giá-theo-loại-sân-ad06)

## Quản trị viên · Nhật ký hệ thống (AD07)

Mở **Cá nhân → Nhật ký hệ thống** để tra cứu theo mã nhật ký, tài khoản, tên đăng nhập, tên người thực hiện, mã hành động, đối tượng hoặc nội dung. Có thể kết hợp mã tài khoản chính xác, vai trò hiện tại, hành động, loại đối tượng và khoảng ngày. Cả ngày đầu và ngày cuối đều được tính theo thời gian SQL Server. Danh sách lấy từ API theo trang, mới nhất trước.

| API | Kết quả |
| --- | --- |
| `GET /api/admin/audit-logs` | Danh sách theo `keyword`, `accountId`, `role`, `action`, `objectType`, `fromDate`, `toDate`, `page` và `pageSize`. |
| `GET /api/admin/audit-logs/actions` | Mã hành động và loại đối tượng từ dữ liệu đã ghi. |
| `GET /api/admin/audit-logs/{id}` | Chi tiết bản ghi và liên kết tới tài khoản, nhân viên hoặc sân còn tồn tại nếu mã hợp lệ. |

Các tuyến chỉ đọc và yêu cầu JWT `QUAN_TRI`. `AdminAuditReadService` đọc bảng `NHAT_KY_HE_THONG` có sẵn gồm `MaNhatKy` (khóa chính), `MaTaiKhoan` (khóa ngoại), `HanhDong`, `DoiTuong`, `NoiDung` và `ThoiDiem`. Tên người thực hiện và vai trò hiện tại lấy từ hồ sơ và tài khoản liên kết. Thông tin ngân hàng và tham chiếu trong nội dung chuyển hoàn cọc cũ được che ở API trước khi tìm hoặc trả kết quả.

- SQL ghi `DOI_TT_TAI_KHOAN`, `PHAN_VAI_TRO`, `DOI_TRANG_THAI`, `CONG_BO_LICH`, `DUYET_HOAN_COC`, `DANG_PASS_SAN`, `RUT_TIN_PASS_SAN`, `NHAN_PASS_SAN`. Các bản ghi chuyển đổi cũ có `CHUYEN_HOA_DON` và `CHUYEN_HOAN_COC`.
- Backend ghi `THEM_MON_THE_THAO`, `DOI_TEN_MON_THE_THAO`, `THEM_LOAI_SAN`, `SUA_LOAI_SAN`, `THEM_SAN`, `SUA_SAN`, `THEM_KHUNG_GIA`, `SUA_KHUNG_GIA`, `KET_THUC_KHUNG_GIA`, `THAY_KHUNG_GIA` và `XAC_NHAN_HOAN_COC` trong giao dịch nghiệp vụ. Nơi stored procedure đã ghi thì Backend chỉ gọi thủ tục.

AD07 bổ sung tra cứu quản trị trên dữ liệu SQL hiện có. [Chi tiết AD07](docs/bao-cao-4.md#tích-hợp-tra-cứu-nhật-ký-hệ-thống-ad07)

## Quản trị viên · Tổng quan, hồ sơ và thông báo (AD08)

- **Sân** mở các danh mục môn, loại sân, danh sách sân và trạng thái vận hành. **Bảng giá** quản lý khung giờ và lịch sử hiệu lực. **Người dùng** tra cứu, duyệt hoặc từ chối, khóa hoặc mở khóa và phân quyền theo AD01–AD07.
- **Cá nhân → Tổng quan hệ thống** đọc thống kê tài khoản theo vai trò và trạng thái, tổng số môn, loại sân, sân theo trạng thái vận hành và số khung giá theo hiệu lực ngày SQL Server. Nhật ký hệ thống mở từ Cá nhân hoặc Tổng quan.
- **Cá nhân → Thông tin cá nhân** dùng hồ sơ tài khoản thật. Chỉ tài khoản có hồ sơ nhân viên mới sửa email và địa chỉ. BC4 không có cột ngày tạo tài khoản. Tài khoản cũ thiếu số điện thoại đăng nhập cần đối soát theo kết quả của `01-auth-phone.sql`.
- **Thông báo** hiển thị số chưa đọc, danh sách và thao tác đánh dấu theo tài khoản nhận. Admin hiển thị nội dung thông báo hiện có. Hiện chưa có loại sự kiện quản trị có liên kết đối tượng được định nghĩa.
- **Đổi mật khẩu** dùng chức năng chung. **Đăng xuất** xóa phiên trong bộ nhớ và mở lại màn khách vãng lai làm màn gốc.

| API | Quyền và dữ liệu |
| --- | --- |
| `GET /api/admin/dashboard` | JWT `QUAN_TRI`. `AdminDashboardService` tổng hợp số đếm SQL Server qua EF Core. Android gọi qua `AdminDashboardRepository`. |
| `GET /api/admin/accounts/{id}` | JWT `QUAN_TRI`. Màn Cá nhân đọc chi tiết ID của phiên hiện tại. |
| `GET /api/employees/me`, `PUT /api/employees/me` | Thêm `QUAN_TRI` có hồ sơ nhân viên, vẫn giới hạn ở hồ sơ chính chủ. |
| `GET /api/auth/me`, `POST /api/auth/change-password` | Dùng cơ chế xác thực chung, áp dụng phiên bản bảo mật hiện có. |
| `GET /api/notifications`, `GET /api/notifications/unread-count`, `PATCH /api/notifications/{id}/read`, `PATCH /api/notifications/read-all` | JWT và quyền sở hữu thông báo. |

Các luồng Admin dùng REST API. Tổng quan thay số đếm cục bộ ở tab Cá nhân bằng SQL Server. AD08 dùng schema BC4 và các bản cập nhật đã liệt kê trong mục SQL Server, gồm `01-auth-phone.sql`, `06-admin-account-security.sql`, `07-admin-employee-role-security.sql` và `08-admin-court-type-capacity.sql` cho các luồng liên quan. [Chi tiết AD08](docs/bao-cao-4.md#tích-hợp-tổng-quan-hồ-sơ-và-thông-báo-quản-trị-ad08)

## Phân công báo cáo 3

| Phần và thời lượng | Người trình bày | Nội dung quay trọn đoạn |
| --- | --- | --- |
| **1 · 0:00–2:30** | **Nguyễn Quốc Trung** | Giới thiệu thành viên, app và chức năng. Demo đặt sân, cọc, lịch sử, đăng và nhận pass, rồi xem bảng giá đa môn. |
| **2 · 2:30–4:30** | **Phan Ngọc Vinh** | Quay khách vãng lai, giữ sân và xử lý phiếu tại quầy, rồi trình bày gửi đề xuất và xác nhận cáp kèo. |
| **3 · 4:30–6:00** | **Lê Hoàng Vũ** | Quay đăng nhập, tài khoản và bộ lọc **Gợi ý** trong **Tìm trận**, rồi dùng phiếu mẫu để trình bày duyệt hoàn cọc. Tổng kết, dựng và xuất MP4. |

Mỗi người tự chuẩn bị dữ liệu, tự nói và chốt phần mình. Vũ dựng theo thứ tự **Trung → Vinh → Vũ**, cắt thẳng giữa các đoạn và hiện tên người trình bày. Nhóm rà lại bản cuối trước khi nhóm trưởng nộp MP4 lên Teams và bình luận vào bài đăng của thầy. [Kịch bản và lời thoại từng cảnh](docs/kich-ban-demo-bc3.md)

## Dữ liệu minh họa BC3

Kịch bản BC3 lưu lại cách trình diễn các luồng nghiệp vụ cục bộ, gồm phiếu mẫu có mã `DS<YYYYMMDD>-MAU…`. Các màn nghiệp vụ quản lý hiện đọc SQL Server qua REST API. Phiếu mẫu cục bộ thuộc kịch bản BC3. [Kịch bản báo cáo 3](docs/kich-ban-demo-bc3.md)

## Bàn giao mã nguồn BC3

| Người | Nhánh | Cách bàn giao |
| --- | --- | --- |
| Trung | `NQTrung` | Đã tạo 9 commit trên ổ D cho 88 file. Xem lịch sử bằng `git log --reverse --oneline 14f1675..NQTrung`. |
| Vinh | `PNVinh` | Tự tạo 9 commit cho 87 file, gồm phần dùng chung, khách vãng lai, lễ tân, thời tiết và kiểm thử. |
| Vũ | `LHVu` | Tự tạo 8 commit cho 87 file, gồm tài khoản, tìm sân, tìm trận, cáp kèo phía khách và quản lý. |

Mỗi commit ghi một dòng giải thích cho từng file. Mỗi người tự push nhánh một lần và gửi link lịch sử vào thẻ Trello của mình. Khi ghép vào `main`, nhóm trưởng chọn **Create a merge commit** để thầy xem được từng phần. Các lệnh add trong hướng dẫn chỉ lấy mã nguồn và tài nguyên app. [Lệnh commit từng chức năng và push cho ba thành viên](docs/huong-dan-push-code-bc3.md)

## Cấu trúc mã nguồn

Mã Kotlin nằm dưới `app/src/main/java/com/nhom10/appquanlysanbong`. Layout XML nằm trong `app/src/main/res/layout`.

| Cần sửa | Mở các package và file này |
| --- | --- |
| Phiên, đăng nhập, đăng ký | `data/session` giữ phiên trong RAM, `data/remote` gọi API và `ui/auth/ActorNavigation.kt` chọn trang gốc theo vai trò |
| Tra cứu sân | `ui/guest` cho khách vãng lai. `ui/courts` và `ui/football/FootballCourtListFragment.kt` cho danh sách và chi tiết sân |
| Đặt sân, cọc và lịch sử của khách | `ui/booking/BookingFragment.kt`, `BookingDetailFragment.kt` và `ui/history` |
| Pass sân | `ui/pass/PassMarketFragment.kt` hiện tin pass. Chi tiết booking của chủ sân có thao tác đăng và gỡ tin |
| Cáp kèo | `ui/matchmaking/CustomerMatchmakingFragment.kt` và `ui/reception/ReceptionMatchmakingFragment.kt` gọi `data/remote/MatchmakingApiRepository.kt`. Hai controller dùng chung `MatchmakingService`. |
| Lễ tân | `ui/reception/ReceptionHomeFragment.kt` hiển thị tổng quan và lịch. `ReceptionBookingsFragment.kt` và `ReceptionDetailsFragment.kt` hiển thị tra cứu, chi tiết và giao dịch. `data/remote/ReceptionRepository.kt` gọi API |
| API lễ tân | `backend/VaoSan.API/Controllers/ReceptionController.cs` gọi các service tổng quan, tra cứu, giữ sân, sử dụng sân và ghi chi phí. `ReceptionHoldService.cs`, `ReceptionUsageService.cs` và `ReceptionChargesService.cs` dùng hàm và thủ tục BC4 |
| Giữ sân tại quầy | `ui/reception/HoldCourtFragment.kt` tìm khách, chọn sân và báo giá. `CounterHoldDetailsFragment.kt` theo dõi hạn giữ, thu cọc và hủy |
| Sử dụng sân tại quầy | `ui/reception/ReceptionDetailsFragment.kt` nhận và trả sân, hiển thị thời gian sử dụng. `ReceptionExtensionFragment.kt` chọn thời gian, báo giá và xác nhận gia hạn |
| Ghi dịch vụ và sản phẩm | `ui/reception/ReceptionChargesFragment.kt` hiển thị danh mục, dòng đã ghi, số lượng và tổng chi phí |
| Lịch làm việc và đổi ca | `ReceptionShiftsController.cs`, `StaffShiftService.cs`, `StaffSwapService.cs` phục vụ API. Các màn `ReceptionShiftsFragment.kt`, `ReceptionSwapFragment.kt` và `ReceptionSwapHistoryFragment.kt` mở từ tab Cá nhân |
| Quản lý | `ui/management/ManagerHomeFragment.kt` điều hướng các màn quản lý. `ManagerWorkScheduleFragment.kt` và `ManagerSwapRequestsFragment.kt` dùng `data/remote/ManagementStaffRepository.kt`. Hồ sơ và thông báo dùng các màn chung của nhân viên. |
| API quản lý | `ManagementController.cs`, `ManagementCashFlowController.cs`, `ManagementStaffController.cs` và `CourtOperationsController.cs` phục vụ nghiệp vụ. `EmployeeProfileController.cs` và `NotificationsController.cs` phục vụ hồ sơ và thông báo dùng chung. |
| Quản trị viên | `AdminHomeFragment.kt`, `AdminUserViews.kt` và `AdminAccountDetailsFragment.kt` dùng `AdminAccountRepository.kt` cho tab Người dùng. Backend dùng `AdminAccountsController.cs` và `AdminAccountService.cs`. Phân quyền dùng `AdminEmployeesFragment.kt`, `AdminEmployeeRepository.kt`, `AdminEmployeesController.cs` và `AdminEmployeeService.cs`. Danh mục môn dùng `AdminSportsFragment.kt`, `SportCatalogRepository.kt`, `SportsController.cs` và `SportCatalogService.cs`. Danh mục loại sân dùng `AdminCourtTypesFragment.kt`, `CourtTypeRepository.kt`, `CourtTypesController.cs` và `CourtTypeCatalogService.cs`. Quản lý sân dùng `AdminCourtsController.cs`, `AdminCourtService.cs`, `AdminCourtRepository.kt` và `EditCourtFragment.kt`. Bảng giá dùng `AdminPricesFragment` và `AdminPriceRepository.kt`. |
| Giao diện dùng chung | `ui/common`, `res/values` và `res/drawable`. `BottomNav.kt` điều hướng tab, `UiExtensions.kt` định dạng và tô trạng thái, `fragment_workspace.xml` là khung màn nghiệp vụ |

## Cách thêm màn hoặc nghiệp vụ

1. Tạo một Fragment trong package của vai trò hoặc tính năng. Màn dùng khung nghiệp vụ có thể kế thừa `WorkspaceFragment` và khai báo `role`. Màn có bố cục riêng dùng XML và View Binding như `CourtListFragment`.
2. Truyền ID sân hoặc mã booking qua `arguments`. Màn đích đọc bản ghi mới nhất từ repository. Ví dụ, `BookingHistoryFragment` mở `BookingDetailFragment` bằng mã booking.
3. Đặt quy tắc tính cọc, kiểm tra giờ trống và chuyển trạng thái trong backend và SQL. Android hiển thị kết quả API. Giữ thao tác trình bày, thông báo và điều hướng trong Fragment.
4. Ghi chú lý do của quy tắc ngay chỗ xử lý. Ví dụ, giờ kết thúc của một lượt có thể là giờ bắt đầu của lượt kế tiếp. Đặt tên file và hàm theo hành động để người khác tìm được bằng Search Everywhere.

Fixture BC3 dùng `LocalRecords.kt` và `CourtSeeds.kt` trong nguồn `androidTest`. Các layout và biểu tượng tham chiếu Figma cùng bản Downloads được đặt trong `res`. `ui/common/DashboardViews.kt` và `ui/common/StaffWorkspaceViews.kt` cung cấp thẻ thống kê, thanh tỷ lệ, bộ lọc và hàng thao tác. Backend xác thực tài khoản, phân quyền truy cập và cung cấp lịch cùng tình trạng sân từ một nguồn SQL Server.

## Kiểm tra

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
.\gradlew.bat :app:connectedDebugAndroidTest
```

Lệnh thứ hai chạy trên emulator hoặc thiết bị kết nối. `ActorWorkflowTest` dùng kho dữ liệu tách riêng cho các tình huống minh họa BC3. Kho cáp kèo cũ nằm trong nguồn kiểm thử; màn cáp kèo hiện tại đọc REST API.