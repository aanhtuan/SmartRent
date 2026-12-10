# QR hóa đơn sau khi chuyển sang Docker

Ngày kiểm chứng: 09/12/2026. Yêu cầu: sửa thông báo “Không tải được mã QR.
Thử lại” trên hồ sơ hóa đơn đang mở bằng tài khoản người thuê.

## Phạm vi và nguyên nhân

- Nhánh: `feat/technician-pilot`; HEAD lúc bắt đầu và base `origin/main`:
  `28517ad83533cc72b5937b78d67ee108b28af485`. Checkout có sẵn nhiều thay đổi
  pilot và đóng gói Docker; giữ nguyên, không chuyển nhánh/commit/push/merge.
- Hai bản ghi media cũ lưu đường dẫn tuyệt đối của host. File vẫn có trong bind
  mount, nhưng backend trong container dùng `/app/uploads`; kiểm tra đường dẫn
  cũ trả 404, khiến cả QR hóa đơn và ảnh đính kèm không tải được.
- Chỉ sửa `MediaStorageService` và kiểm thử `MediaStorageTests` cho việc phân giải
  đường dẫn. Giữ kiểm tra quyền trước khi đọc/xóa, không đổi hợp đồng HTTP,
  schema, trạng thái hóa đơn hay quy tắc xác nhận tiền.

## Specify → Plan → Implement

Tiêu chí nghiệm thu: QR và ảnh cũ đọc được từ thư mục upload hiện hành; media
mới lưu khóa file tương đối; chặn traversal/symlink; hóa đơn và ảnh gốc không đổi;
người chưa đăng nhập không đọc được QR/media.

Media mới lưu tên file do backend sinh. Media cũ được tìm theo tên file UUID
trong thư mục upload hiện hành, không đọc từ thư mục tuyệt đối đã lưu. Chỉ nhận
khóa UUID với đuôi file được phép; từ chối đường dẫn có traversal, đường dẫn
tương đối lồng nhau và symlink. Không viết lại metadata cũ hoặc thay ảnh QR.

## Test và review

| Kiểm tra | Kết quả |
| --- | --- |
| Kiểm thử tái hiện trước sửa | FAIL như dự kiến: 8 tests, 3 failures, 1 error |
| Bộ kiểm thử tập trung sau sửa | PASS: 20 tests, 0 failures/errors/skips |
| Build image backend | PASS |
| Cập nhật riêng backend local, giữ PostgreSQL/frontend | PASS; cả 3 dịch vụ healthy |
| Flyway khi khởi động | PASS: schema V33 hiện hành, không có migration cần áp dụng |
| QR qua Nginx bằng tài khoản người thuê | PASS: HTTP 200, READY, PNG hợp lệ; số tiền và revision khớp hóa đơn |
| Media gốc qua Nginx | PASS: HTTP 200, SHA-256 khớp ảnh trước sửa |
| Truy cập QR và media không đăng nhập | PASS: HTTP 401 cho cả hai |
| So sánh toàn bộ JSON hóa đơn trước/sau | PASS: giống nhau |
| So sánh 37 file được bảo vệ | PASS: cấu hình, 2 ảnh gốc và 33 migration không đổi |
| Trang đang mở trong in-app browser | PASS: đúng phiên người thuê, QR tải xong ở 480 × 480; ảnh đính kèm tải lại được |
| Diff theo bản sao trước task và kiểm tra whitespace | PASS; giữ các thay đổi pilot có sẵn |

Lệnh kiểm thử từ `backend`, dùng Java 21 và Testcontainers PostgreSQL tạm:

```sh
./mvnw -o --batch-mode --no-transfer-progress \
  '-Dtest=MediaStorageTests,InvoicePaymentQrServiceTests,InvoiceQrCodecTests,PaymentVietQrTests,BackendJourneyTests#invoiceReceivingQrIsOwnerSuppliedScopedAndDoesNotConfirmMoney' test
```

Các kiểm thử gồm đọc/xóa media cũ sau khi đổi thư mục, lưu khóa tương đối,
thiếu file/khóa không hợp lệ, traversal, symlink, kiểm tra quyền trước truy cập;
luồng HTTP QR trên database tạm kiểm tra phân quyền và việc không tự xác nhận tiền.

```sh
docker compose build backend
docker compose up -d --no-deps --no-build --wait --wait-timeout 120 backend
git diff --check
```

Review bảo mật/kiến trúc: thư mục upload cấu hình là gốc duy nhất; quyền đối với
resource vẫn qua `MediaAccess`; không đưa khóa/token vào bằng chứng, không thêm
provider hoặc gọi Gemini. Trước khi khởi động lại đã đối chiếu đủ 33 migration
với JAR đang chạy, tất cả giống nhau.

## Bằng chứng và bàn giao

Log local ở `.local/qr-storage-fix/`: bản source trước sửa, log red/green,
build/restart, kết quả API đã loại dữ liệu nhạy cảm `live-api-after.json` và
hash file được bảo vệ. Snapshot hóa đơn dùng đối chiếu chỉ giữ local với mode
600. Ảnh giao diện: `.local/logs/thu-ha-qr-fixed.jpg`; không đưa ảnh thanh toán
hoặc snapshot dữ liệu thật vào Git.

Đã cập nhật backend local theo yêu cầu sửa lỗi; trang người thuê vẫn mở tại phần
QR. Không thay dữ liệu nghiệp vụ, thông tin ngân hàng, metadata media cũ, ảnh gốc,
cấu hình hay migration. Testcontainers tự dọn database kiểm thử; PostgreSQL
đang giữ dữ liệu tiếp tục được dùng, không reset/seed/xóa volume.

NOT RUN: toàn bộ regression suite, quét bằng ứng dụng ngân hàng và giao dịch
thanh toán thật. UI được kiểm tra trực tiếp qua browser automation của Codex,
không tuyên bố đã chạy toàn bộ Playwright suite. Chưa commit/push/merge hoặc
cập nhật môi trường ngoài máy local. Không có quyết định nghiệp vụ đang chờ.
