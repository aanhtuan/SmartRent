# SmartRent — phạm vi nội bộ, ngày 17/11/2026

## Quyết định mới: bật AI trên dữ liệu thật — 17/11/2026

Chủ dự án yêu cầu trực tiếp: “bật”, “t cần thật và đọc được db”. Quyết định này thay giới hạn chỉ dùng dữ liệu giả lập của bản trước: cho phép runtime dữ liệu thật gọi model `gemma-4-26b-a4b-it` qua Gemini API với `SMARTRENT_GEMINI_ENABLED=true` và `SMARTRENT_AI_REAL_DATA_APPROVED=true`. `SMARTRENT_DATA_MODE=real` được giữ nguyên. Mặc định hai cờ vẫn tắt cho môi trường chưa cấu hình.

Backend đọc database qua các use case hiện có, kiểm tra quyền trên đúng hồ sơ trước khi tạo ngữ cảnh. AI không nhận quyền SQL, mật khẩu database, token hoặc API key. Chỉ chuyển thông tin hồ sơ cần thiết; hóa đơn loại chứng từ, tham chiếu giao dịch và định danh cá nhân khỏi ngữ cảnh provider; mô tả/điều khoản/tin nhắn được giảm thông tin liên hệ. AI chỉ xem trước và đề xuất, mọi gửi tin và thay đổi nghiệp vụ do người dùng duyệt. Giữ timeout10s, không tự retry/đổi model/bật billing. Môi trường synthetic vẫn phải dùng database `_synthetic` riêng.

Các mô tả “synthetic-only” bên dưới ghi lại phạm vi trước quyết định này. Chất lượng/độ sẵn sàng provider cần bằng chứng gọi thật riêng; bật cấu hình không phải nghiệm thu chất lượng.

Nguồn quyết định: yêu cầu trực tiếp của chủ dự án ngày 17/11/2026 và bản yêu cầu
[hệ thống quản lý phòng trọ nội bộ](internal-requirements.md). Đây là phạm vi hiện hành;
các tài liệu marketplace, tự đăng ký và các báo cáo trước bản duyệt này là lịch sử.
Bản [vận hành và AI](internal-operations-plan.md) được chủ dự án duyệt sau bản nội bộ ban đầu
và có ưu tiên khi khác nhau: trao đổi/lịch hẹn theo hồ sơ, vòng xác nhận sửa chữa,
thuê theo ngày thực tế, gia hạn/chuyển cọc và trả phòng hai bên.
Không tự mở rộng lại những luồng đó.

## Mục tiêu và kiến trúc

Một chủ trọ quản lý một hoặc nhiều khu trọ và người đang thuê thực tế.
Giữ Modular Monolith + Layered Architecture + REST API + PostgreSQL.
React/TypeScript/Vite/Tailwind; Java 21/Spring Boot 3/Security/JWT/JPA; Flyway.
Không thay stack, không tách microservice. AI dùng Gemma4 qua backend adapter Gemini API `gemma-4-26b-a4b-it`,
chỉ chạy trong môi trường riêng chứa dữ liệu giả lập. Backend dữ liệu thật chặn provider.
Không tự retry, đổi model, bật tính phí hay để AI xác nhận nghiệp vụ.

```mermaid
flowchart LR
  UI[React: Chủ trọ / Người thuê] --> HTTP[REST + JWT + kiểm tra quyền]
  HTTP --> APP[Application services]
  APP --> DOMAIN[Quy tắc nghiệp vụ]
  APP --> PORT[Repository ports / public use cases]
  PORT --> PG[(PostgreSQL + Flyway)]
```

Sáu luồng chính: khu trọ/phòng → chủ trọ cấp tài khoản và hồ sơ → hợp đồng →
điện nước/hóa đơn → xác nhận tiền thực thu và phân bổ từng khoản → sửa chữa/phản ánh.
Thông báo nội bộ và dashboard hỗ trợ sáu luồng trên.

- Chủ trọ tạo tài khoản người thuê qua `POST /api/tenant-profiles/provision`:
  `email`, `password` (12–1024 ký tự), `full_name`, `phone_number` tùy chọn.
  Role luôn là TENANT; chủ quản lấy từ JWT. Account và profile cùng transaction.
  Không trả password, hash hoặc token. Người thuê không gọi được luồng cấp tài khoản.
- Không đăng ký công khai, tìm phòng, tin đăng, đặt lịch, đặt phòng hoặc khách tìm thuê.
  Không có SMS/Zalo/email tự động, cổng thanh toán, chat tổng quát hoặc nhân viên bảo trì riêng.
  Trao đổi và lịch hẹn được gắn vào hợp đồng/hóa đơn/yêu cầu sửa chữa.
- `/invoices` là màn hình hóa đơn/công nợ hiện hành cho hai vai trò.
  `/landlord/payments` và `/tenant/payments` chuyển hướng về đó.
  Tiền thực thu dựa trên phiếu thu đã xác nhận và phân bổ từng khoản;
  gửi thông tin chuyển khoản không tự làm giảm công nợ.
- Điện nước có màn hình riêng `/landlord/utilities`; đơn giá ở mục Nhà trọ.
- Yêu cầu sửa chữa gửi trực tiếp, giữ nguyên mô tả, không gọi preview hoặc classify.
- Dashboard chủ trọ dùng invoice ledger cho thực thu và công nợ, không trộn sổ tổng cũ.
  Hệ thống hiển thị trạng thái trống và hướng dẫn thiết lập, không thêm dữ liệu mẫu.

## Dữ liệu và khôi phục local

Người dùng đã yêu cầu loại bỏ dữ liệu để chờ ổn định. Đã dừng backend trước reset,
sao lưu dump PostgreSQL định dạng custom và kiểm tra mục lục bằng `pg_restore --list`.
Reset tất cả bảng nghiệp vụ trong một transaction; giữ schema và Flyway history.
Giữ duy nhất tài khoản kỹ thuật chủ trọ `landlord.one@smartrent.test` và mật khẩu hiện có
để đăng nhập thiết lập. Không giữ hồ sơ/người thuê/phòng/hợp đồng/hóa đơn/thông báo mẫu.

Sao lưu nằm ngoài Git tại `/home/atuna/SmartRent-backups/internal-reset-20261117-153122/`.
Gồm snapshot source trước chỉnh, binary diff, dump trước reset và media/demo/import đã
chuyển khỏi thư mục chạy. Thư mục được giới hạn quyền 0700; không đưa dữ liệu này lên Git.
Không tự khôi phục dữ liệu trong giai đoạn ổn định; restore cần yêu cầu rõ ràng của chủ dự án.

Đã đặt `SMARTRENT_DEV_ACCOUNTS_ENABLED=false`, `SMARTRENT_DEV_ASSIGNMENTS_ENABLED=false`,
`SMARTRENT_GEMINI_ENABLED=false` trong cấu hình local và tiến trình backend đang chạy.
Không sửa migration V1–V21 đã áp dụng. Các bảng ngoài MVP rỗng vẫn được giữ để bảo toàn
lịch sử migration; không coi việc giữ bảng là cho phép mở lại tính năng.

## Hoàn thiện giao diện và nghiệp vụ — 17/11/2026

Đã triển khai trong checkout `codex/internal-baseline`:

- Sơ đồ phòng có tìm kiếm/lọc khu, trạng thái và số người đang ở; navigation theo
  công việc, giao diện máy tính và menu thu gọn cho điện thoại/tablet.
- Điện nước theo tháng: lưu chỉ số, lịch sử và snapshot đơn giá. Tạo hóa đơn nháp
  từ chỉ số đã lưu qua `POST /api/invoices/from-meter-reading` với `contract_id`,
  `billing_period`, `due_date`, `adjustment_reason` tùy chọn. Chỉ chủ trọ sở hữu
  được thao tác; chống trùng kỳ, không tự suy đoán cách chia tiền tháng lẻ.
- Ledger lọc theo kỳ/trạng thái/khoản nợ, chi tiết từng khoản, phát hành, thu một
  phần, kiểm tra thông tin thanh toán và đảo phiếu có lý do. Sau thu thành công,
  xóa phân bổ cũ; thử lại yêu cầu lỗi không thay submission key khi dữ liệu giữ nguyên.
- Thông báo nội bộ nhắc trước hạn 7 ngày, đúng hạn và quá hạn theo lựa chọn trực
  tiếp của chủ dự án; chống trùng từng giai đoạn. Nhắc hợp đồng trong 30 ngày.
- Sửa chữa/phản ánh cho phép chọn loại và ưu tiên thủ công, xem lịch sử trạng thái
  qua `GET /api/maintenance-requests/{id}/history`, thêm ảnh sau khi tạo yêu cầu.
  Mọi đọc/ghi/xóa media kiểm tra quyền trên tài nguyên liên quan ở backend.
- `max_occupants` của phòng và danh sách người ở cùng tại
  `/api/contracts/{id}/residents`: GET xem, POST thêm `full_name`, `phone_number`,
  `move_in`; PATCH `/{resident}` ghi `move_out`. Chủ trọ quản lý danh sách;
  người đại diện trong hợp đồng được xem. Không tự cấp tài khoản cho người ở cùng.
- Hợp đồng lưu `payment_day` và `terms`; kiểm tra nợ đã phát hành và tiền cọc
  chưa giải quyết trước khi kết thúc. Giữ nguyên enum và các bước xác nhận/bàn giao
  của hợp đồng hiện hữu; chưa coi đề xuất đơn giản hóa vòng đời là quyết định mới.

Schema local đã nâng từ V21 lên V25 bằng migration bổ sung sau khi sao lưu.
V1–V21 được giữ nguyên. Kiểm tra lại: không có dòng nghiệp vụ, một tài khoản
kỹ thuật, 25 migration thành công. Dữ liệu thử chỉ ở Testcontainers hoặc browser
fixtures; media của journey test dùng thư mục tạm riêng.

Chứng cứ đợt giao diện: [internal-ui-verification](ai-evidence/internal-ui-verification.md).
Thiết kế hiện hành: [DESIGN.md](../DESIGN.md). Tham khảo vận hành:
[Simple House](simple-house-reference.md).

## Giới hạn và bàn giao

Chủ dự án chưa nghiệm thu giao diện/nghiệp vụ và chưa yêu cầu nhập dữ liệu sử dụng.
Không tự nạp demo vào database đã reset. Chỉ cho người ở cùng tài khoản riêng khi
có yêu cầu và hợp đồng phân quyền tương ứng. Bộ Playwright lịch sử cho marketplace,
AI và tự đăng ký chưa được hợp nhất toàn bộ; kết quả hiện tại chỉ áp dụng các spec
nội bộ nêu trong báo cáo. Chưa xác minh CI hosted, triển khai hay production readiness.
Thông báo dùng scheduler/event nội bộ, không hứa đảm bảo giao nhận bền vững.

## Internal operations revision — user approved 2026-11-17

[Approved operations plan](internal-operations-plan.md) supersedes the AI exclusion for a separate synthetic-only runtime, unilateral maintenance completion, and manually agreed partial-month rent. New maintenance closure needs tenant acceptance; calendar-day rent includes both endpoints. Contextual discussion, appointments, bilateral checkout and successor-contract deposit transfer are approved in this task. Public registration/marketplace remain excluded. G4 model: Gemini `gemma-4-26b-a4b-it`, REST v1beta; human approval of writes and inter-party messages, no confidence threshold. Actual provider quality and quota remain verification outcomes, not assumed approvals.
