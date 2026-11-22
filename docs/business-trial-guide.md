# Chạy thử SmartRent với dữ liệu đã chuẩn bị

Ứng dụng: http://127.0.0.1:5173. Dữ liệu nằm trong database local đang dùng, được giữ lại để thao tác tiếp. Chủ dự án đã yêu cầu thêm dữ liệu và cho phép AI đọc ngữ cảnh dữ liệu thật qua backend. Các hồ sơ mới là dữ liệu chạy thử, tên hiển thị bình thường. Không có giao dịch ngân hàng bên ngoài hệ thống.

## Đăng nhập

Mật khẩu hiện hành nằm trong file local [ACCOUNT.md](../ACCOUNT.md), không công bố trong tài liệu này. Mỗi vai trò nên mở một phiên trình duyệt riêng. Không đổi/reset tài khoản cũ.

| Tài khoản | Vai trò / hồ sơ |
|---|---|
| landlord.one@smartrent.test | Chủ trọ; quản lý Nhà trọ An Bình |
| minh.hoang@smartrent.test | Nguyễn Minh Hoàng; phòng101; hóa đơn trả một phần; lịch kiểm tra vòi nước; hợp đồng gia hạn chờ ký |
| thu.ha@smartrent.test | Trần Thu Hà; phòng102; sửa chữa chờ xác nhận; quyết toán có phản hồi |
| quoc.bao@smartrent.test | Lê Quốc Bảo; đã hoàn tất trả phòng104; hợp đồng phòng103 chờ ký |

## Những hồ sơ có thể thử tiếp

| Hồ sơ | Trạng thái chuẩn bị | Thao tác tiếp theo |
|---|---|---|
| Phòng101 / hóa đơn tháng11 | Tổng3.682.000đ; thực thu1.500.000đ; còn2.182.000đ. Có thông tin chuyển thêm500.000đ đang chờ đối soát | Chủ trọ kiểm tra thông tin, chỉ ghi phiếu thu khi xác nhận tiền trong tình huống đang thử. Gửi minh chứng không tự giảm nợ. |
| Phòng101 / vòi nước | Chờ tiếp nhận; lịch đề xuất15–16h ngày18/11/2026 | Người thuê chấp nhận hoặc đề xuất lịch khác; chủ trọ tiếp nhận và xử lý. |
| Phòng102 / hóa đơn tháng11 | Tổng1.974.333đ, chưa thanh toán; thuê từ17/11, tiền phòng1.633.333đ | Xem từng khoản, gửi thắc mắc/chứng từ, thử thu một phần. |
| Phòng102 / máy lạnh | Chủ trọ báo xử lý xong, chờ người thuê xác nhận | Thu Hà xác nhận hoặc báo chưa đạt để tiếp tục xử lý. |
| Phòng102 / quyết toán | Có bất đồng về khấu trừ100.000đ; ngày trả dự kiến30/11 | Chủ trọ lập lại phương án; người thuê phản hồi. Chưa giải quyết công nợ/cọc và chưa đủ điều kiện thì không thể hoàn tất. |
| Phòng101 / gia hạn | Hợp đồng kế tiếp bắt đầu01/12/2026; giá/cọc3.300.000đ; chủ trọ đã ký | Minh Hoàng xem, ký rồi xác nhận chuyển cọc riêng. Chuyển cọc chỉ thực hiện khi kỳ cũ kết thúc và hết các khoản phải xử lý. |
| Phòng103 / hợp đồng mới | Bắt đầu18/11/2026, giá/cọc3.800.000đ; chủ trọ đã ký | Quốc Bảo ký; tiếp tục ghi nhận cọc, bàn giao và kích hoạt khi đến ngày. |
| Phòng104 / hồ sơ đã hoàn tất | Hợp đồng kết thúc; công nợ và hoàn tiền đã xử lý | Xem lịch sử sửa chữa mở lại, chứng từ bị từ chối, hai phiếu thu, điều chỉnh và hoàn50.000đ. |
| Phòng201,202 | Chưa có hợp đồng | Có thể thử tiếp nhận người thuê mới. Tài khoản mới phải ghi vào ACCOUNT.md. |

## Dùng AI

Mở hồ sơ hợp đồng/hóa đơn/yêu cầu sửa chữa → “Trợ lý AI trên hồ sơ” → chọn mục đích → “Xem gợi ý AI”. Form báo sự cố cũng có gợi ý loại vấn đề và thông tin cần bổ sung.

AI đọc hồ sơ trong PostgreSQL qua backend kiểm tra quyền; không nhận quyền SQL. Model `gemma-4-26b-a4b-it` qua Gemini API. Backend cung cấp số tiền từ sổ nghiệp vụ, người dùng kiểm tra rồi mới gửi/chấp nhận hành động. AI không xác nhận tiền hoặc chốt quyết toán.

Lượt kiểm tra hiện tại: phân loại thật HTTP200; preview hợp đồng AVAILABLE có trích nguồn; preview hóa đơn UNAVAILABLE do provider503. Nút AI đã bật nhưng khả năng phục vụ/chất lượng model chưa được nghiệm thu đầy đủ. Khi lỗi, nội dung và các thao tác thủ công vẫn còn.

## Kiểm tra đã chạy

- Một hành trình Playwright hai vai trò trên chính database local: cấp tài khoản/soạn hợp đồng → ký và bàn giao → trao đổi/lịch hẹn → AI preview → sửa chữa chưa đạt, xác nhận, mở lại → trả phòng có bất đồng → chốt chỉ số và hóa đơn tháng lẻ → từ chối chứng từ → thu hai phần → điều chỉnh và hoàn tiền → hoàn cọc/trả phòng. PASS, không mock HTTP.
- 16 kiểm tra nghiệp vụ bổ sung: tiền thuê và điện nước, minh chứng không tự ghi thu, lịch sử hoàn tiền/sửa chữa, trạng thái chờ xác nhận, tranh chấp, ngày gia hạn, điều kiện chuyển cọc, phân quyền tenant, chống gửi trùng/phiên bản cũ và preview không gửi tin. PASS.
- Giao diện chủ trọ1440px, người thuê390px: dashboard, AI controls và xác nhận sửa chữa hiển thị; không tràn ngang. PASS.
- Không có chuyển cọc gia hạn thành công trong trình duyệt tại dữ liệu đang giữ: ngày kỳ cũ chưa kết thúc. Nghiệp vụ chuyển cọc đã có kiểm thử PostgreSQL/fake provider riêng.

Spec `frontend/tests/e2e/retained-operations.spec.ts` chỉ chạy khi chủ động đặt `SMARTRENT_RETAINED_OPERATIONS=true`, không tự chạy lên dữ liệu đang giữ trong CI. Đây là scenario đã tiêu thụ; không chạy lại nguyên bộ trên hợp đồng đã kết thúc. Tạo fixture mới hoặc thao tác tiếp trên các hồ sơ đang mở.

Sao lưu trước khi thêm dữ liệu: `.local/backups/pre-business-scenarios-*`; archive đã kiểm tra đọc được. Manifest tài khoản/tài nguyên nằm trong `.local/business-scenarios.json`, mode0600. Bằng chứng đã loại thông tin đăng nhập nằm trong `.local/operations-evidence/{retained-lifecycle-result,business-scenarios-verification,prepared-ui-verification}.json`. Không commit các file local chứa bí mật hoặc dữ liệu riêng.
