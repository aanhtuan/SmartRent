# Vận hành nội bộ và AI — 17/11/2026

## Quyết định mới: bật AI trên dữ liệu thật — 17/11/2026

Chủ dự án yêu cầu trực tiếp: “bật”, “t cần thật và đọc được db”. Quyết định này thay giới hạn chỉ dùng dữ liệu giả lập của bản trước: cho phép runtime dữ liệu thật gọi model `gemma-4-26b-a4b-it` qua Gemini API với `SMARTRENT_GEMINI_ENABLED=true` và `SMARTRENT_AI_REAL_DATA_APPROVED=true`. `SMARTRENT_DATA_MODE=real` được giữ nguyên. Mặc định hai cờ vẫn tắt cho môi trường chưa cấu hình.

Backend đọc database qua các use case hiện có, kiểm tra quyền trên đúng hồ sơ trước khi tạo ngữ cảnh. AI không nhận quyền SQL, mật khẩu database, token hoặc API key. Chỉ chuyển thông tin hồ sơ cần thiết; hóa đơn loại chứng từ, tham chiếu giao dịch và định danh cá nhân khỏi ngữ cảnh provider; mô tả/điều khoản/tin nhắn được giảm thông tin liên hệ. AI chỉ xem trước và đề xuất, mọi gửi tin và thay đổi nghiệp vụ do người dùng duyệt. Giữ timeout10s, không tự retry/đổi model/bật billing. Môi trường synthetic vẫn phải dùng database `_synthetic` riêng.

Các mô tả “synthetic-only” bên dưới ghi lại phạm vi trước quyết định này. Chất lượng/độ sẵn sàng provider cần bằng chứng gọi thật riêng; bật cấu hình không phải nghiệm thu chất lượng.

Model decision update, 17/11/2026: the owner authorized choosing a useful model with the largest free daily quota instead of requiring 3.8 Flash. Selected **Gemma 4 26B A4B IT** (`gemma-4-26b-a4b-it`) hosted by the same Google Gemini API. The project's AI Studio shows 14,400 requests/day, 30 requests/minute and 16,000 input tokens/minute; these are ceilings, not guaranteed capacity. A synthetic schema probe returned HTTP200 in1,874ms. The31B candidate returned503 high demand. Gemini3.5/3.1 Flash-Lite show500/day, while3.8 Flash shows20/day. Keep the local5/minute caller limit and the10s timeout. Gemma thinking is disabled with `thinkingLevel: MINIMAL`; no automatic model fallback. Live measurement completed5early cases before provider503; overall quality and stability remain unverified. This supersedes the earlier3.8 model pin only; synthetic-only data, human approval and free-only boundaries remain.

User-approved implementation: keep the modular monolith; contextual conversations and appointments; maintenance awaits tenant acceptance (24h reminder, 48h owner follow-up), reopen with reason; actual-calendar-day inclusive rent with HALF_UP VND rounding; successor contract and agreed deposit transfer after old debt is cleared; bilateral checkout; immutable invoice adjustments and actual refunds. AI model `gemma-4-26b-a4b-it`, REST v1beta, 10s timeout, no automatic retries or paid fallback. Live AI only in a separate synthetic database/runtime. Real-data runtime must reject provider egress. All inter-party messages and business actions require explicit human confirmation.

Implementation order: coordination and maintenance; finance and contract operations; contextual AI; two-role integrated verification. Preserve pre-existing work and migrations V1–V25. Implementation began on `codex/internal-baseline`; checkout observed on `main` at handoff, same base `1bb81bf83d897f0b7d315b4a25bba6be964989c4`. No publication/deployment authorization.

Acceptance: role/ownership isolation, retry idempotency and stale-version conflict; durable in-app notifications; full rental journeys repeated three times without HTTP mocks; independent live-provider evidence on synthetic data and 100 reviewed Vietnamese cases (90% classification target). Do not claim live quality from fake adapters.

## Approved tenant utility insights task — 29/11/2026

The owner approved and requested implementation of tenant personal utility analysis: same-contract issued-bill history, 50% increase over the prior three valid periods' weighted daily consumption, durable in-app alert on invoice issue, and Gemini explanation only after a tenant click. Unknown/partial measurement periods do not produce invented comparisons; rate changes and financial adjustments are distinguished from consumption. No personal budget or automatic financial/maintenance action is added. See the [additive API contract](../design/api/tenant-utility-insights-api.md) and [actual implementation/verification evidence](ai-evidence/tenant-utility-insights.md). The new task does not expand publication/deployment authorization; the live-provider quality gate remains open after HTTP503 on its synthetic smoke call.

## Approved contextual AI implementation — 3 December 2026

The owner explicitly approved implementation of the four-stage contextual AI plan:
whole-invoice explanation, maintenance assistance, landlord work summaries, and
contract/renewal/checkout explanation. Entry points stay on the respective screens;
editable drafts require an explicit copy and existing send action. Financial facts
come from the current invoice ledger and authorized backend use cases. No general
chat, provider/model switch, image analysis, migration or automatic business action
is included. The additive API is documented in
[internal operations API](../design/api/internal-operations-api.md#contextual-ai-revision--owner-approved-plan-3-december-2026).
Implementation does not itself close the live Gemini quality gate or grant
push/merge/deployment authorization; see [actual evidence](ai-evidence/contextual-ai.md).
