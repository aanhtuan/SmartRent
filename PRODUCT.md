# SmartRent

<!-- impeccable:product-schema 1 -->

## Platform
web

## Users
Một chủ trọ quản lý một hoặc nhiều khu trọ; người thuê chỉ truy cập dữ liệu liên quan
đến nơi thuê. Chủ dự án xác nhận ưu tiên chủ trọ thao tác trên máy tính, vẫn dùng tốt
trên điện thoại (17/11/2026).

## Product Purpose
Quản lý phòng, người thuê, hợp đồng, điện nước/hóa đơn, tiền thu/công nợ và sự cố
trong một hệ thống nội bộ. Thành công là chủ trọ biết phòng nào đang ở, khoản nào
đã thu và việc nào cần xử lý; người thuê thấy thông tin của mình rõ ràng.

## Operating Context
Thiết lập khu/phòng/đơn giá → chủ trọ cấp tài khoản và hồ sơ → hợp đồng/bàn giao →
nhập điện nước hàng tháng → kiểm tra và phát hành hóa đơn → xác nhận tiền thực nhận
và phân bổ từng khoản → xử lý sự cố → quyết toán/trả phòng.

## Capabilities and Constraints
Stack React/TypeScript/Vite/Tailwind và Java 21/Spring Boot/PostgreSQL/Flyway;
Modular Monolith, REST, JWT và quyền quan hệ tài nguyên ở backend.
Không đăng ký công khai, marketplace, đặt phòng, cổng thanh toán hoặc SMS/Zalo.
Trao đổi theo hồ sơ; AI Gemini chỉ trong runtime dữ liệu giả lập riêng theo docs/internal-operations-plan.md.
Minh chứng chuyển khoản không phải tiền đã nhận. Cần thu một phần và giữ lịch sử.
Tiền thuê tháng lẻ theo ngày thực tế gồm ngày nhận/trả, HALF_UP đến đồng. Chuyển cọc và trả phòng cần xác nhận hai bên.
Giữ nguyên dữ liệu local và tài khoản hiện có. Dữ liệu kiểm thử được tách biệt.

## Brand Commitments
Tên SmartRent, giao diện tiếng Việt. Theo yêu cầu chủ dự án (05/12/2026), dùng Momo Trust Sans cho nội dung và điều khiển, Momo Trust Display cho tiêu đề chính; lưu phông có đủ dấu tiếng Việt trong dự án. Dùng hướng “Hồng sen nhẹ” theo ảnh chủ dự án chọn: nền gần trắng và nút hồng sen đậm, chữ trắng.
Simple House là nguồn tham khảo vận hành, không phải yêu cầu sao chép giao diện.

## Evidence on Hand
Yêu cầu chủ dự án tại docs/internal-requirements.md; phạm vi hiện hành tại
 docs/internal-baseline.md; nguồn tham khảo tại docs/simple-house-reference.md.
Không có dữ liệu sử dụng thực để minh họa; dữ liệu kiểm thử phải được tách biệt.

## Product Principles
- Phòng và công việc hàng tháng là điểm bắt đầu của thao tác.
- Tiền thực thu, từng khoản và công nợ phải đối chiếu được.
- Quyền truy cập do backend quyết định.
- Không đưa tính năng ngoài sáu nghiệp vụ vào để lấp khoảng trống.
