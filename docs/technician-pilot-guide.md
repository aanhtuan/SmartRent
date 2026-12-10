# Chạy thử ba vai trò và tài khoản thợ

## Báo phí và thanh toán sửa chữa — bổ sung 10/12/2026

1. **Thợ:** vào **Việc của tôi → Mở công việc → Báo kết quả sửa chữa**. Ghi nội dung đã làm,
   nhập tổng phí; nếu có phí thì thêm ảnh QR tài khoản nhận tiền rồi gửi. Nhập0 cho việc không tính phí.
2. **Chủ trọ:** mở hồ sơ sửa chữa, xem báo cáo và chi phí. Chọn **Duyệt, gửi người thuê xác nhận**,
   hoặc **Yêu cầu thợ bổ sung** nếu kết quả chưa đủ.
3. **Người thuê:** mở hồ sơ, điền **Phản hồi sau sửa chữa**, chọn **Xác nhận đã giải quyết**.
   Nếu chưa đạt thì chọn **Chưa đạt, yêu cầu xử lý tiếp**; báo cáo cũ chưa được phép thanh toán.
4. **Chủ trọ:** ở **Thanh toán phí sửa chữa**, xem phản hồi người thuê, quét QR bằng ứng dụng ngân hàng,
   kiểm tra người nhận/số tiền và chuyển khoản. Khi ngân hàng báo thành công, nhập mã giao dịch,
   đánh dấu đã kiểm tra/chuyển tiền rồi chọn **Xác nhận đã thanh toán**.
5. **Thợ:** mở **Chi phí & thanh toán** để xem khoản đã được chủ trọ ghi nhận, kể cả khi việc đã đóng;
   đối chiếu tiền thực nhận trong tài khoản ngân hàng.

Hệ thống lưu xác nhận chuyển khoản của chủ trọ. Đây không phải tự động chuyển tiền hay đối soát ngân hàng.
Báo cáo cũ chưa có số tiền/QR được giữ nguyên, không tự tạo phí. [Hợp đồng API](../design/api/repair-payments-api.md)
và [kiểm chứng/cách bật bản mới](ai-evidence/selected-release.md) ghi rõ trạng thái triển khai.

Phạm vi được chủ dự án duyệt ngày 08/12/2026: thợ cộng tác thuộc một chủ trọ, chỉ làm việc đang được giao. Giữ vận hành nội bộ, luồng thủ công, kiến trúc và Gemini hiện tại. [API](../design/api/technician-api.md) · [Bằng chứng và bàn giao](ai-evidence/selected-release.md).

## Sử dụng

1. Chủ trọ mở **Thợ sửa chữa → Cấp tài khoản thợ**, nhập tên, email và mật khẩu ban đầu ít nhất12 ký tự. Chuyển thông tin đăng nhập trực tiếp cho thợ; thợ đổi mật khẩu trong Hồ sơ. Không gửi mật khẩu qua hồ sơ sửa chữa hoặc ghi vào tài liệu Git.
2. Người thuê chọn tab **Hồ sơ sửa chữa** trong menu (trên điện thoại, bấm **Mở menu**), rồi **Báo sự cố mới**. Mỗi yêu cầu có **Xem nhanh** để xem mô tả/ảnh/nhật ký và **Mở hồ sơ →** để vào lịch sửa, trao đổi, xác nhận kết quả. Chủ trọ tiếp nhận rồi mở **Phân công thợ & báo cáo**, chọn thợ, nhập hướng dẫn/lịch và giao việc. Có thể chuyển người hoặc thu hồi. Chủ trọ vẫn tự xử lý/ghi nhật ký cho thợ ngoài hệ thống được.
3. Thợ đăng nhập trên điện thoại → **Việc của tôi → Mở công việc**. Xem vị trí, mô tả, ảnh liên quan và hướng dẫn. Gửi **Cập nhật tiến độ** hoặc **Báo kết quả sửa chữa**, có thể đính kèm tối đa10 ảnh/báo cáo. Lỗi gửi giữ nội dung; gửi lại dùng cùng mã lệnh. Lỗi xung đột tải lại phiên bản rồi cho thử tiếp.
4. Chủ trọ kiểm tra từng báo cáo kết quả. **Yêu cầu thợ bổ sung** giữ lịch sử và việc đang xử lý; **Duyệt, gửi người thuê xác nhận** ghi nhật ký đã xác minh và chuyển sang chờ người thuê. Ảnh của thợ chỉ xuất hiện cho người thuê sau khi báo cáo được duyệt.
5. Người thuê mở hồ sơ, xác nhận đã giải quyết hoặc nhập lý do cần sửa tiếp. Sửa tiếp/mở lại kết thúc phân công cũ; chủ trọ phải giao lại. Thợ không tự đóng yêu cầu, duyệt tiền, xem hợp đồng/công nợ hay dùng AI theo hồ sơ.
6. **Khóa tài khoản** kết thúc các phân công. Token cũ bị từ chối, kết nối thông báo bị ngắt; dữ liệu lịch sử được giữ. Bản đầu chưa có mở khóa/chuyển chủ quản; cấp/khóa đúng người trước khi xác nhận.

### Thống nhất lịch đến sửa

Trong **Hồ sơ sửa chữa & phản ánh**, tổng quan luôn hiển thị mô tả gốc, trạng thái, ngày báo, loại/ưu tiên và kết quả. **Lịch đến sửa chữa**, **Phân công thợ & báo cáo** (chủ trọ), **Trao đổi & hình ảnh**, **Nhật ký sửa chữa** và **Lịch sử xử lý** được gấp gọn; bấm tiêu đề để mở phần cần dùng. Khi đã hoàn thành, người thuê mở **Yêu cầu sửa lại** để nhập lý do và mở lại yêu cầu.

Phần **Lịch đến sửa chữa** vẫn hiện giờ và trạng thái lịch ngay khi gấp. Mở mục này, chủ trọ hoặc người thuê chọn ngày, giờ bắt đầu/kết thúc trong ngày và ghi địa điểm/nội dung, rồi bấm **Gửi đề xuất lịch**. Giờ nhập và hiển thị theo Việt Nam (UTC+7). Bên còn lại có thể **Đồng ý lịch này**, chọn **Không phù hợp** hoặc đề xuất thời gian khác. Người đề xuất không tự duyệt lịch của mình.

**Xem nhanh** trên danh sách của người thuê mở popup co giãn theo màn hình: tối đa1.024px trên máy tính lớn, nội dung/ảnh và nhật ký nằm hai cột; điện thoại xếp một cột, cuộn khi cần. Dùng **Mở hồ sơ để phản hồi kết quả và trao đổi** để vào hồ sơ đầy đủ.

Trạng thái chờ phản hồi, đã thống nhất và lịch sử các đề xuất được giữ trong hồ sơ. Gửi đề xuất mới thay thế lịch đang chờ; gửi lỗi giữ nội dung để thử lại. Đây là lịch hẹn giữa chủ trọ và người thuê theo luồng hiện hành; sau khi thống nhất, chủ trọ ghi lịch và hướng dẫn cho thợ trong **Phân công thợ & báo cáo**. Thao tác đặt lịch không tự giao việc hoặc xác nhận hoàn thành sửa chữa.

## Kiểm chứng bằng database riêng

Yêu cầu JDK21, Node22.12+ thuộc nhánh22 (hoặc Node24+), Docker khả dụng và Chromium Playwright đã cài. Dùng Maven Wrapper của repository. Không dùng `.env` hoặc cấu hình runtime thật cho các kiểm thử.

```sh
export JAVA_HOME=/usr/lib/jvm/java-21-temurin-jdk
# Chỉ trên máy dùng Docker Desktop này; CI/Linux Docker thường dùng socket mặc định.
export DOCKER_HOST=unix:///home/atuna/.docker/desktop/docker.sock
python3 scripts/verify-synthetic.py
```

Script khởi tạo PostgreSQL17 Testcontainer, backend cổng ngẫu nhiên và Vite5174 riêng, kiểm tra `data_mode=synthetic` cùng revision/fingerprint trước mọi ghi dữ liệu. Chạy3 vòng thuê, sửa chữa ba bên và điện nước/AI fallback; sau đó `pg_dump`→database phục hồi mới trong container tạm, so sánh mọi hàng của mọi bảng (gồm Flyway), sao chép/so sánh byte các ảnh. Tệp cấu hình tài khoản ở `.local/operations-runtime.json` mode0600 chỉ sống trong lượt chạy; harness không bổ sung ACCOUNT.md. Dừng bằng stop file, xóa cấu hình/upload tạm, Testcontainers dọn database/container. Nếu tiến trình bị giết cứng, kiểm tra đúng process/container và tệp còn sót trước khi dọn, không reset volume đang giữ.

Mỗi spec có một runtime/database riêng để không cộng dồn giới hạn đăng nhập giữa các bộ kiểm thử. Log runtime ở `.local/synthetic-<spec>-runtime.log`; ảnh ở `frontend/test-results-synthetic/<spec>/`. Các suite thợ/phí sửa chữa bắt buộc có báo cáo và ảnh trong diễn tập phục hồi; các suite khác vẫn so sánh toàn bộ bảng và mọi ảnh hiện có. Tệp cấu hình và upload tạm được dọn khi kết thúc. Bộ UI mock dùng `frontend/test-results/` và không chứng minh backend thật.

## Nâng cấp runtime có dữ liệu thật

Bản tích hợp này chỉ xuất bản mã nguồn. Cập nhật runtime hoặc áp dụng migration lên dữ liệu đang giữ cần quyền riêng. Không sửa migration đã áp dụng hoặc hạ schema bằng JAR cũ.

V32 bổ sung tài khoản thợ và báo cáo; V34 bổ sung phí sửa chữa/biên nhận. V33 được giữ nguyên byte để tương thích lịch sử migration đã dùng local; các endpoint và giao diện quản lý khóa/mở khóa/đặt lại mật khẩu tài khoản người thuê chưa nằm trong bản tích hợp này.

Trước một lần nâng cấp đã được cho phép, xác nhận đúng runtime/volume/media, sao lưu và phục hồi bản sao sang môi trường riêng, kiểm tra migration và dữ liệu lịch sử, rồi kiểm tra ba vai trò trên bản mới. Không reset volume, đổi khóa JWT hoặc tự xóa dữ liệu. Health200 và kiểm thử synthetic không thay thế nghiệm thu dữ liệu đang giữ.

## Nghiệm thu với người sử dụng

Người phụ trách sản phẩm ghi kết quả/thời điểm/người thử cho từng mục; hiện chưa có ký nghiệm thu thực địa.

| Hạng mục | Điều kiện | Người xử lý khi lỗi |
|---|---|---|
| Vòng thuê | Cấp tài khoản → ký/bàn giao → điện nước → phát hành/thu/phân bổ → gia hạn/chuyển cọc → trả phòng/hoàn tiền; lịch sử người thuê còn đọc được | Chủ dự án + phát triển |
| Sửa chữa | Ba người thật dùng3 phiên, ảnh đúng quyền, từ chối/mở lại/giao lại và khóa tài khoản | Chủ trọ + thợ + phát triển |
| Điện thoại/mạng chậm | Nhập liệu, ảnh, mất mạng/gửi lại, nội dung không mất; không tràn màn hình | Người dùng thử + phát triển |
| Sao lưu | Bản sao dữ liệu đang giữ phục hồi được, ảnh đi cùng database | Vận hành |
| Hiệu năng | Thử với quy mô nhà trọ thực tế, thời gian tải và ảnh trên mạng di động | Vận hành + phát triển |
| AI riêng | Tiếng Việt, dẫn chứng, thiếu dữ liệu, độ trễ/lỗi provider; luồng thủ công luôn chạy | Chủ dự án + phát triển |

Kết quả kiểm tra và giới hạn của đúng bản tích hợp được ghi trong [bằng chứng](ai-evidence/selected-release.md). Không dùng kết quả synthetic để tuyên bố sẵn sàng production hoặc AI thật đã đạt nghiệm thu.
