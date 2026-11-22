# Tham khảo cách vận hành Simple House — 17/11/2026

Nguồn đọc công khai: [phanmemnhatro.com](https://phanmemnhatro.com/), mục Chức năng,
Chi tiết chức năng và danh sách video hướng dẫn. Trang ứng dụng chuyển đến
[màn hình đăng nhập](https://quanly.phanmemnhatro.com/Login/Index).
Không tạo tài khoản, không đăng nhập, không gửi dữ liệu hoặc kiểm chứng giao dịch ở hệ thống đó.
Những mô tả bên dưới là thông tin công khai của nhà cung cấp và phân tích đề xuất cho SmartRent.
Không coi ảnh giới thiệu hoặc nội dung quảng bá là bằng chứng nghiệp vụ thực tế đã chạy.

## Điều đáng học

Website mô tả chuỗi thao tác quản lý tập trung theo phòng: thiết lập khu/phòng/dịch vụ,
nhận người thuê, nhập điện nước theo tháng, tính tiền theo kỳ, kiểm tra và in hóa đơn.
Trang chính hỗ trợ quan sát trạng thái phòng và các thao tác khách vào/ra.

## Đề xuất áp dụng cho SmartRent

Đây là đề xuất giao diện/vận hành cho bước ổn định tiếp theo, chưa triển khai trong đợt reset.

| Công việc của chủ trọ | Tổ chức đề xuất | Ràng buộc SmartRent |
|---|---|---|
| Theo dõi hàng ngày | Trang chính chọn khu trọ, hiển thị các thẻ phòng và bộ lọc | Chỉ truy cập khu/phòng thuộc chủ trọ đăng nhập |
| Người mới vào ở | Từ phòng mở luồng tạo hồ sơ, cấp tài khoản và lập hợp đồng | Không yêu cầu người thuê đăng ký trước; role TENANT do backend quyết định |
| Ghi điện nước | Một bảng chọn khu + tháng: phòng, chỉ số cũ, chỉ số mới, tiêu thụ, đơn giá | Chỉ số mới không nhỏ hơn cũ; đơn giá của kỳ phải giữ lịch sử |
| Lập hóa đơn | Từ chỉ số đã kiểm tra tạo nháp từng phòng, xem tổng trước khi phát hành | Không trùng hợp đồng/kỳ; từng khoản và số nợ phải đối chiếu được |
| Thu tiền | Mở hóa đơn và chọn phân bổ tiền thực nhận theo khoản | Chỉ xác nhận của chủ trọ giảm nợ; hỗ trợ thu một phần |
| Sự cố/phản ánh | Danh sách theo phòng và trạng thái, gửi thủ công | Không AI; quyền và mô tả gốc do backend bảo vệ |
| Trả phòng | Một quy trình kiểm tra chỉ số cuối, công nợ, tiền cọc và bàn giao | Không mất lịch sử hợp đồng, hóa đơn hoặc phiếu thu |

Chuỗi mục tiêu:

```mermaid
flowchart LR
  A[Thiết lập khu / phòng / đơn giá] --> B[Chủ trọ tiếp nhận người thuê]
  B --> C[Hợp đồng và bàn giao]
  C --> D[Nhập điện nước theo tháng]
  D --> E[Kiểm tra và phát hành hóa đơn]
  E --> F[Xác nhận tiền và phân bổ từng khoản]
  F --> G[Theo dõi công nợ]
  G --> D
  G --> H[Quyết toán và trả phòng]
```

Website tham khảo có các tính năng thương mại khác. Phạm vi SmartRent vẫn theo
[baseline nội bộ](internal-baseline.md); không tự đưa SMS/email, gói thuê bao,
nhân viên riêng hay đăng ký công khai vào dự án.

## Những điểm chưa đủ nguồn để kết luận

Trang giới thiệu chưa chứng minh cách phân bổ thu một phần theo từng khoản,
quy tắc sửa/hủy phiếu thu, chống trùng hóa đơn, khóa số liệu kỳ cũ hoặc phân quyền
người thuê. Các điểm này phải theo yêu cầu SmartRent và kiểm thử riêng.
Không sao chép database/API hoặc suy đoán kiến trúc bên trong của website.
