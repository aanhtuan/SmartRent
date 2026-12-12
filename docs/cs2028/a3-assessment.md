# CS2028 — Hồ sơ nộp và tự đánh giá A3

**SmartRent · AI Product Development: End to End**

**Ngày kiểm chứng:** 12/12/2026 (UTC+7) · **Căn cứ GitHub:** [`ed24e6960757735b5ef7ee796ef6fd2128a8b67b`](https://github.com/aanhtuan/SmartRent/tree/ed24e6960757735b5ef7ee796ef6fd2128a8b67b)

**Phạm vi:** tài liệu, demo và kiểm chứng. Không thay đổi tính năng, dữ liệu đang dùng, cấu hình hay khóa. Không push, merge hoặc deploy trong đợt này.

## Người chấm nên mở gì?

| Phần | Tài liệu và bằng chứng | Dùng để chứng minh |
| --- | --- | --- |
| Giới thiệu và tái lập | [README tiếng Anh](../../README.md) | Phạm vi GitHub, cách chạy từ clone sạch, cách mở ba vai trò và thư viện 37 ảnh. |
| Sản phẩm | [Video khoảng 32 giây](demo-assets/smartrent-repair-demo.mp4) · [Kịch bản, checkpoint và giới hạn](repair-demo.md) | Cùng một yêu cầu đi qua bảy bước, ba phiên đăng nhập và một bản ghi chuyển khoản mẫu được đọc lại sau đăng nhập. |
| Phân tích, thiết kế, kiểm chứng | [Yêu cầu](../chapter-03-requirement-analysis/03-requirement-analysis.md) · [Kiến trúc](../chapter-05-software-architecture/01-architecture-design.md) · [API phí sửa chữa](../../design/api/repair-payments-api.md) · [PR #33](https://github.com/aanhtuan/SmartRent/pull/33) | Đối chiếu yêu cầu với luồng UI, điều kiện nghiệm thu, kiểm tra quyền backend và khôi phục DB/media. |
| AI trong quy trình làm việc | [Ba ví dụ có nguồn và giới hạn](ai-development-evidence.md) | Ngữ cảnh, prompt còn lưu, đầu ra, lỗi phát hiện, sửa đổi và test. |
| Gemini trong sản phẩm | [Bằng chứng mô phỏng và lịch sử probe](ai-development-evidence.md#gemini-trong-sản-phẩm) | Phân biệt test với provider thật, gợi ý với hành động nghiệp vụ, fallback với độ chính xác. |

Ảnh được đối chiếu theo thứ tự và nội dung trên ảnh với mã nguồn của revision: 37 tệp ảnh giữ nguyên; hai ảnh (thống kê chủ trọ và quản trị tài khoản người thuê) được ghi là ảnh lưu từ bản local khác. Bản GitHub có quản lý hồ sơ và cấp tài khoản thuê cơ bản; bộ ảnh đó không được dùng để chứng minh có màn hình thống kê riêng hoặc luồng khóa/đặt lại mật khẩu người thuê.

Điểm đối chiếu nhanh: [cổng vào và ba vai trò](../../frontend/src/app/routes.tsx), [hồ sơ người thuê](../../frontend/src/features/tenants/TenantList.tsx), [phân công và hồ sơ sửa chữa](../../frontend/src/features/coordination/MaintenanceCase.tsx), [báo cáo và lịch sử của thợ](../../frontend/src/features/technicians/TechnicianJobsPage.tsx), [phần ghi nhận phí của chủ trọ](../../frontend/src/features/payments/RepairPaymentPanel.tsx), [fixture AI cho ảnh theo hồ sơ](../../frontend/tests/e2e/contextual-ai.spec.ts). Ảnh AI ở mục **Screenshot gallery** là minh họa; checkpoint của lượt sửa chữa có thư mục riêng.

## Kết quả có thể báo cáo

| Kiểm tra | Kết quả |
| --- | --- |
| Clone/worktree sạch ở revision căn cứ, `npm ci`, `npm run build` | **PASS** · Java 21, Node 22, Docker và Chromium. Build có cảnh báo kích thước bundle, không có lỗi build. |
| `python3 scripts/verify-synthetic.py repair-payments-live.spec.ts` | **PASS** · 1 Chromium/backend/PostgreSQL; khôi phục 47 bảng, 78 dòng, 1 tệp media. |
| Lượt video có bước người thuê gửi qua form | **PASS** · 1 hành trình, đủ 7 bước/9 checkpoint, cùng số liệu khôi phục. Một lần thử trước đó lỗi bộ chọn của công cụ quay; nhóm có thể xem cách phân biệt lỗi test với lỗi sản phẩm trong [nhật ký demo](repair-demo.md). |
| `npm run test:e2e -- contextual-ai.spec.ts` sau khi build | **PASS** · 6 Chromium với fixture. Lần thử trên clone chưa build dừng ở timeout Vite preview; chạy bước build giải quyết, không đổi cấu hình. |
| Vitest contextual AI và inbox | **PASS** · 12 test trên hai tệp. |
| Maven bộ test adapter/contextual/utility/inbox với doubles | **PASS** · 30 test, không skip; không gọi Gemini. Lệnh: `./mvnw -o --batch-mode --no-transfer-progress -Dtest=GeminiAdapterContractTests,ContextAssistantTests,ContextualAiFactsTests,UtilityInsightAssistantTests,WorkInboxAssistantTests test` (trong `backend/`). |
| GitHub Actions đúng SHA căn cứ | **PASS** · [Frontend CI](https://github.com/aanhtuan/SmartRent/actions/runs/48995784785) và [Synthetic pilot acceptance](https://github.com/aanhtuan/SmartRent/actions/runs/48995784757). [Backend CI](https://github.com/aanhtuan/SmartRent/actions/runs/48540910260) qua ở `6779b6c` (merge mã sản phẩm); thay đổi riêng README không kích hoạt workflow backend. |
| Chạy CI trước đó ở `1c989a1` | [**FAIL** ở bước synthetic acceptance/recovery](https://github.com/aanhtuan/SmartRent/actions/runs/48994754531/job/150697231873). Lượt hiện tại đã qua; chưa xác định nguyên nhân của lần cũ, không suy ra CI luôn ổn định. |
| Chạy toàn bộ test backend tại máy trong đợt A3; Gemini thật; giao dịch ngân hàng; nghiệm thu production/field test | **NOT RUN.** Các kết quả toàn suite cũ có trong [hồ sơ release](../ai-evidence/selected-release.md); không trình bày như lượt chạy mới. |

Không tái hiện lỗi sản phẩm trong hành trình chính. Hồ sơ release trước có ghi lỗi SSE/thu hồi request khi trích bản phát hành và cách kiểm tra sau sửa; đợt A3 không thử mọi tình huống ngắt mạng. Hai lần vướng ở bộ chọn ghi hình và bước build là vấn đề của quy trình kiểm chứng, có cách tái hiện và kết quả chạy lại ở trên.

## Tự chấm tham khảo

Mốc ban đầu **8,4/10** là điểm tham khảo do nhóm cung cấp; không có điểm tách theo CLO ban đầu. Các mức dưới đây là ước lượng theo chất lượng minh chứng hiện có, không phải điểm do giảng viên duyệt.

| CLO | Trọng số | Ước lượng /10 | Quy đổi /10 | Bằng chứng mới và phần còn thiếu |
| --- | ---: | ---: | ---: | --- |
| **CLO2 — Sử dụng AI** | 30% | 8,5 | 2,550 | Ba case truy được hồ sơ/PR và có mô tả lỗi → sửa → test; tách riêng kiểm tra mô phỏng, probe thật từng thất bại và fallback. Thiếu prompt/đầu ra nguyên văn của các case cũ, nhận xét có tên người review và đánh giá ngữ nghĩa do người thực hiện. |
| **CLO3 — Phân tích, thiết kế, kiểm chứng** | 35% | 8,9 | 3,115 | Điều kiện bàn giao giữa ba vai trò được đối chiếu API/UI; cùng một hồ sơ được kiểm tra tới lịch sử và khôi phục PostgreSQL/media. Chưa chứng minh độ bao phủ mọi nhánh, mạng/thiết bị thật hoặc mức sẵn sàng production. |
| **CLO4 — Sản phẩm, báo cáo, bảo vệ, nhóm** | 35% | 8,8 | 3,080 | Tăng rõ nhất: README tái lập từ clone sạch, video ba vai trò, ảnh theo bước và kịch bản 90 giây. Phần bảo vệ trực tiếp, khả năng từng thành viên giải thích quyết định và đóng góp thực tế của từng người chưa chấm được từ video hay commit. |
| **Tổng** | **100%** | | **8,745 ≈ 8,75** | Tăng khoảng 0,35 so với mốc tham khảo, theo cách tự chấm này. Không bảo đảm 9+. |

## Chuẩn bị phần bảo vệ và teamwork

1. Nhóm chạy lại demo trên máy sẽ trình chiếu. Mở ba hồ sơ trình duyệt trước; giữ MP4 và ảnh checkpoint ở máy để dùng nếu mạng hoặc Docker có vấn đề.
2. Phân công vai dẫn luồng, vai giải thích quyền/xử lý giao dịch và vai phân tích AI/fallback. Mỗi thành viên bổ sung một đóng góp thực tế kèm PR, issue, commit hoặc tài liệu và phản hồi review nếu có. PR là bằng chứng tích hợp; nó không tự chứng minh phân công hay mức đóng góp.
3. Khi giảng viên hỏi “Vì sao chưa gọi là thanh toán?”, chỉ trạng thái và mã mẫu: SmartRent lưu xác nhận của chủ trọ; ngân hàng không tham gia demo. Khi hỏi “AI làm gì nếu lỗi?”, mở fixture unavailable: người dùng giữ input và tiếp tục thao tác thủ công. Khi hỏi “Ai kiểm soát dữ liệu?”, chỉ chỗ backend kiểm tra vai trò và hồ sơ, không dựa vào việc ẩn nút ở UI.
