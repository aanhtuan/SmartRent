# PROMPT: XÂY DỰNG HỆ THỐNG QUẢN LÝ PHÒNG TRỌ NỘI BỘ

## 1. Tổng quan dự án

Tôi muốn xây dựng một website quản lý phòng trọ nội bộ dành cho chủ trọ và người đang thuê phòng.

Mục tiêu của hệ thống là số hóa hoạt động quản lý phòng trọ, thay thế việc ghi chép thủ công, sử dụng Excel hoặc trao đổi thông tin rời rạc qua tin nhắn.

Website tập trung vào những nghiệp vụ thiết yếu:

1. Quản lý phòng trọ.
2. Quản lý người thuê.
3. Quản lý hợp đồng.
4. Quản lý điện nước và hóa đơn.
5. Quản lý thanh toán, công nợ.
6. Quản lý yêu cầu sửa chữa và phản ánh.

Hệ thống ban đầu chỉ phục vụ một chủ trọ quản lý một hoặc nhiều khu trọ.

**Đây là hệ thống nội bộ, không phải nền tảng tìm kiếm hoặc đặt phòng trọ.**

## 2. Phân quyền người dùng

Hệ thống có hai vai trò chính.

### A. Chủ trọ (Landlord)

Có toàn quyền quản lý:

- Phòng trọ và khu trọ.
- Danh sách người thuê.
- Hợp đồng và tiền đặt cọc.
- Chỉ số điện nước.
- Hóa đơn hàng tháng.
- Thanh toán và công nợ.
- Yêu cầu sửa chữa, phản ánh.
- Thông báo.
- Báo cáo tổng quan.

### B. Người thuê (Tenant)

Chỉ được truy cập thông tin liên quan đến phòng đang thuê:

- Xem thông tin phòng.
- Xem hợp đồng.
- Xem hóa đơn và số tiền còn nợ.
- Xem lịch sử thanh toán.
- Gửi thông tin hoặc bằng chứng thanh toán.
- Gửi yêu cầu sửa chữa.
- Gửi phản ánh.
- Theo dõi trạng thái xử lý.
- Nhận thông báo.

**Quy định tài khoản:**

- Không có chức năng đăng ký công khai.
- Chủ trọ tạo tài khoản hoặc mời người thuê vào hệ thống.
- Một người thuê có thể ở cùng những người khác trong một phòng.
- Mỗi phòng phải xác định người đại diện chịu trách nhiệm thanh toán.
- Người thuê không được xem dữ liệu phòng khác nếu không có quyền.

## 3. Các nghiệp vụ chính

### Nghiệp vụ 1: Quản lý phòng

Chủ trọ có thể:

- Thêm, sửa và quản lý phòng.
- Thiết lập mã phòng, giá thuê, diện tích và số người tối đa.
- Thiết lập các khoản dịch vụ.
- Xem số người đang ở.
- Xem trạng thái phòng.

Trạng thái phòng:

- Trống.
- Đang thuê.
- Bảo trì.

Khi có người thuê mới, chủ trọ tạo hồ sơ và gắn người thuê vào phòng thông qua hợp đồng.

Khi hợp đồng kết thúc và phòng đã bàn giao, chủ trọ cập nhật trạng thái phòng.

### Nghiệp vụ 2: Quản lý người thuê

Chủ trọ quản lý:

- Họ tên.
- Số điện thoại.
- Email nếu có.
- Thông tin định danh cần thiết theo quy định.
- Phòng hiện tại.
- Ngày bắt đầu ở.
- Danh sách người ở cùng.
- Lịch sử thuê phòng.

Quy trình:

1. Chủ trọ thêm người thuê.
2. Gán người thuê vào hợp đồng và phòng.
3. Cấp tài khoản truy cập.
4. Người thuê đăng nhập để xem thông tin.
5. Khi trả phòng, cập nhật trạng thái cư trú và lưu lịch sử.

### Nghiệp vụ 3: Quản lý hợp đồng

Chủ trọ tạo hợp đồng gồm:

- Mã hợp đồng.
- Người đại diện thuê.
- Phòng thuê.
- Ngày bắt đầu.
- Ngày kết thúc.
- Giá thuê.
- Tiền đặt cọc.
- Ngày thanh toán định kỳ.
- Điều khoản cơ bản.

Trạng thái:

- Chưa có hiệu lực.
- Đang hiệu lực.
- Đã kết thúc.
- Đã hủy.

Chủ trọ có thể gia hạn hoặc kết thúc hợp đồng.

Hệ thống cảnh báo hợp đồng sắp hết hạn.

Khi kết thúc hợp đồng, phải kiểm tra công nợ và tiền cọc trước khi hoàn thành thanh lý.

### Nghiệp vụ 4: Quản lý điện nước và hóa đơn

Đây là một trong những chức năng quan trọng nhất.

Hàng tháng, chủ trọ:

1. Nhập chỉ số điện mới.
2. Nhập chỉ số nước mới.
3. Hệ thống tính lượng tiêu thụ.
4. Áp dụng đơn giá đã thiết lập.
5. Tính tiền phòng và phí dịch vụ.
6. Tạo hóa đơn cho từng phòng.
7. Gửi thông báo đến người thuê.

Công thức:

Điện tiêu thụ = Chỉ số mới - Chỉ số cũ.

Tiền điện = Điện tiêu thụ × Đơn giá.

Tương tự đối với nước sử dụng đồng hồ.

Hóa đơn gồm:

- Tiền phòng.
- Tiền điện.
- Tiền nước.
- Phí dịch vụ nếu có.
- Tổng tiền.
- Số tiền đã thanh toán.
- Số tiền còn nợ.
- Hạn thanh toán.

Hệ thống phải lưu lịch sử chỉ số điện nước và hóa đơn theo từng tháng.

Không được tạo trùng hóa đơn cho cùng hợp đồng và kỳ thanh toán.

### Nghiệp vụ 5: Thanh toán và công nợ

Người thuê xem hóa đơn trên website.

Người thuê có thể:

- Xem số tiền cần thanh toán.
- Thanh toán bên ngoài hệ thống bằng tiền mặt hoặc chuyển khoản.
- Gửi minh chứng thanh toán.
- Theo dõi trạng thái xác nhận.

Chủ trọ:

1. Kiểm tra giao dịch thực tế.
2. Xác nhận số tiền nhận được.
3. Chọn khoản tiền được thanh toán.
4. Hệ thống cập nhật công nợ.

Cần hỗ trợ thanh toán một phần.

Ví dụ:

Phòng P101 có hóa đơn:

- Tiền phòng: 2.500.000đ — Đã thanh toán.
- Tiền điện: 350.000đ — Chưa thanh toán.
- Tiền nước: 100.000đ — Đã thanh toán.

Hệ thống hiển thị số tiền còn nợ là 350.000đ.

**Yêu cầu bắt buộc:** Chủ trọ phải biết chính xác người thuê đã đóng tiền điện, nước và tiền phòng hay chưa, không chỉ biết trạng thái tổng hóa đơn.

Không tích hợp cổng thanh toán trực tuyến trong phiên bản đầu tiên.

Trạng thái thanh toán phải dựa trên giao dịch đã được xác nhận, không chỉ dựa trên ảnh chuyển khoản.

### Nghiệp vụ 6: Sửa chữa và phản ánh

Người thuê có thể gửi yêu cầu:

- Hỏng điện.
- Hỏng nước.
- Hỏng điều hòa.
- Hỏng thiết bị.
- Vấn đề vệ sinh.
- Tiếng ồn.
- An ninh.
- Các vấn đề khác.

Mỗi yêu cầu gồm:

- Mã yêu cầu.
- Phòng.
- Người gửi.
- Loại vấn đề.
- Nội dung.
- Hình ảnh nếu có.
- Ngày gửi.
- Mức độ ưu tiên.
- Trạng thái.

Quy trình:

1. Người thuê gửi yêu cầu.
2. Chủ trọ nhận thông báo.
3. Chủ trọ kiểm tra và tiếp nhận.
4. Chủ trọ cập nhật trạng thái xử lý.
5. Thực hiện sửa chữa hoặc giải quyết phản ánh.
6. Đánh dấu hoàn thành.
7. Lưu lịch sử xử lý.

Trạng thái:

- Chờ tiếp nhận.
- Đang xử lý.
- Hoàn thành.
- Đã hủy hoặc từ chối có lý do.

Phiên bản đầu không cần xây dựng tài khoản nhân viên sửa chữa riêng. Chủ trọ trực tiếp quản lý quá trình xử lý.

## 4. Dashboard

### Dashboard chủ trọ

Hiển thị:

- Tổng số phòng.
- Số phòng đang thuê.
- Số phòng trống.
- Tổng số người thuê.
- Tổng tiền đã thu trong tháng.
- Tổng công nợ.
- Số phòng chưa đóng tiền điện.
- Số phòng chưa đóng tiền nước.
- Số phòng chưa đóng tiền phòng.
- Số yêu cầu sửa chữa chưa hoàn thành.
- Hợp đồng sắp hết hạn.

Chủ trọ có thể nhấn vào từng thống kê để xem danh sách chi tiết.

### Dashboard người thuê

Hiển thị:

- Phòng đang thuê.
- Thời hạn hợp đồng.
- Hóa đơn tháng hiện tại.
- Số tiền chưa thanh toán.
- Lịch sử thanh toán.
- Yêu cầu sửa chữa đang xử lý.
- Thông báo mới.

## 5. Nghiệp vụ thông báo

Chỉ triển khai thông báo nội bộ trong website.

Thông báo phát sinh khi:

- Có hóa đơn mới.
- Sắp đến hạn thanh toán.
- Hóa đơn quá hạn.
- Chủ trọ xác nhận thanh toán.
- Có yêu cầu sửa chữa mới.
- Trạng thái sửa chữa thay đổi.
- Hợp đồng sắp hết hạn.

Hỗ trợ đánh dấu đã đọc hoặc chưa đọc.

Chưa cần tích hợp SMS, Zalo hay email tự động.

## 6. Quy trình vận hành tổng thể

Hệ thống hoạt động theo quy trình:

**Bước 1: Thiết lập khu trọ**

Chủ trọ thêm khu trọ, phòng, đơn giá điện nước và phí dịch vụ.

**Bước 2: Tiếp nhận người thuê**

Khi có người đến thuê thực tế, chủ trọ tạo hồ sơ người thuê, hợp đồng và cấp tài khoản truy cập.

**Bước 3: Quản lý trong thời gian thuê**

Hệ thống lưu thông tin người thuê và hợp đồng.

**Bước 4: Thu tiền hàng tháng**

Chủ trọ nhập điện nước, tạo hóa đơn, gửi thông báo, xác nhận thanh toán và theo dõi công nợ.

**Bước 5: Giải quyết các vấn đề phát sinh**

Người thuê gửi yêu cầu sửa chữa hoặc phản ánh. Chủ trọ tiếp nhận và xử lý.

**Bước 6: Kết thúc thuê**

Chủ trọ kiểm tra phòng, ghi chỉ số điện nước cuối kỳ, quyết toán công nợ, xử lý tiền cọc, kết thúc hợp đồng và cập nhật trạng thái phòng.

## 7. Những chức năng KHÔNG xây dựng ở giai đoạn đầu

Để tránh mở rộng phạm vi không cần thiết, không triển khai:

- Website đăng tin tìm phòng công khai.
- Khách vãng lai tìm kiếm phòng.
- Đặt lịch xem phòng trực tuyến.
- Đặt phòng trực tuyến.
- Marketplace nhiều chủ trọ.
- Đánh giá hoặc bình luận phòng trọ.
- Thanh toán qua cổng thanh toán.
- Tích hợp SMS/Zalo.
- Chat thời gian thực.
- Ứng dụng mobile riêng.
- Phân công nhân viên bảo trì phức tạp.
- AI gợi ý hoặc dự đoán.
- Các chức năng ngoài sáu nghiệp vụ chính nếu chưa thật sự cần thiết.

## 8. Yêu cầu AI thực hiện

Hãy đóng vai Business Analyst và Software Architect.

Dựa trên phạm vi trên, thực hiện theo thứ tự:

1. Phân tích nghiệp vụ tổng thể của hệ thống nội bộ.
2. Xác định vai trò, chức năng và quyền truy cập.
3. Vẽ Business Process Diagram.
4. Vẽ Use Case Diagram.
5. Vẽ Activity Diagram cho quản lý điện nước, thanh toán và sửa chữa.
6. Thiết kế ERD cơ sở dữ liệu tối giản, có khả năng mở rộng.
7. Phân tích các ràng buộc nghiệp vụ và trường hợp ngoại lệ.
8. Đề xuất cấu trúc giao diện website dành cho chủ trọ và người thuê.
9. Đề xuất các API và luồng xử lý cần thiết.
10. Chia kế hoạch phát triển thành các giai đoạn MVP cụ thể.

Yêu cầu quan trọng:

- Không tự ý mở rộng dự án thành nền tảng tìm phòng trọ.
- Ưu tiên tính đơn giản, dễ triển khai và dễ sử dụng.
- Thiết kế dữ liệu chính xác, đặc biệt là hóa đơn và công nợ.
- Đảm bảo phân quyền giữa chủ trọ và người thuê.
- Giữ lịch sử hợp đồng, hóa đơn và thanh toán.
- Giải thích rõ luồng nghiệp vụ trước khi thiết kế cơ sở dữ liệu và lập trình.
- Sử dụng tiếng Việt.
- Chỉ đề xuất chức năng mới nếu thực sự cần để hoàn thiện một trong sáu nghiệp vụ chính.

**Mục tiêu cuối cùng: Tạo một website nội bộ hoàn chỉnh để chủ trọ quản lý phòng, người thuê, tiền bạc và sự cố phát sinh một cách hiệu quả, không xây dựng các chức năng thừa.**