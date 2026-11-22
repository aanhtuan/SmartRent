# SmartRent — vận hành quản lý thuê trọ

## Phạm vi được yêu cầu 2026-11-17

Người dùng yêu cầu đưa vòng đời phòng → người thuê → hợp đồng → thu tiền →
chăm sóc/sửa chữa → trả phòng vào bản local và nhập dữ liệu đã thu thập.
Giữ React/Vite + Spring Boot + PostgreSQL. Không chuyển React Native, không
publish/deploy, không gọi Gemini thật hoặc xử lý giao dịch ngân hàng thật.
Base 1bb81bf, nhánh codex/fix-main-startup; giữ các sửa đăng ký và startup trước đó.

## Luồng sử dụng

1. Chủ trọ được cấp riêng; người dùng đăng ký luôn TENANT.
2. Chủ trọ quản lý nhà/phòng, ảnh, giá thuê tham khảo, diện tích và nội thất.
3. Người thuê đăng nhập, bấm Tạo mã tiếp nhận và cung cấp riêng mã cho chủ trọ
   đã thỏa thuận. Chủ trọ nhập mã + họ tên ở Quản lý khách thuê. Mã ngẫu nhiên
   192-bit, chỉ lưu SHA-256; hiệu lực 15 phút, dùng một lần, tạo mới hủy mã cũ.
   Cấp mã không tự tạo hồ sơ/hợp đồng; tiếp nhận và tạo hồ sơ trong một transaction.
   Đã có chủ quản lý thì không tự chuyển chủ khác; không gán dựa vào UUID/email
   hoặc role do client gửi. Đây là bước tiếp nhận khách, không phải đặt phòng.
4. Lập hợp đồng: khách đứng tên, phòng, thời hạn, giá thuê/tháng và cọc thỏa thuận.
   Giao diện yêu cầu tiền thuê/cọc; API giữ tương thích hợp đồng cũ chưa có giá
   (NULL nghĩa chưa ghi nhận, không tự gán bằng 0). Giá phòng đổi không đổi hợp đồng.
5. Ghi nhận thu cọc riêng khi thực thu. Hóa đơn theo hợp đồng + kỳ tháng; gợi ý
   tiền thuê từ hợp đồng, có thể nhập tổng phải thu sau khi đối chiếu phí/chỉ số.
   Chỉ xác nhận PAID khi thực thu; không coi việc mở QR là thanh toán.
6. Khách có hợp đồng hiệu lực được gửi báo hỏng; chủ trọ cập nhật tiến độ.
7. Bàn giao phòng/tài sản, kiểm tra công nợ và hoàn/trừ cọc, kết thúc hợp đồng.
   Hóa đơn/cọc/lịch sử được giữ, phòng tính trạng thái theo hợp đồng hiệu lực.
   Hệ thống chưa tự động cưỡng chế hoàn tất bàn giao/công nợ trước chấm dứt.

## Tổng quan vận hành

Mục Vận hành thuê trọ: số phòng trống/đang thuê, tổng còn phải thu, yêu cầu
đang xử lý; hợp đồng sắp kết thúc trong 30 ngày; bảng nhà/phòng ↔ người đứng tên
↔ thời hạn ↔ giá thuê ↔ công nợ của hợp đồng hiện tại. Tổng công nợ vẫn bao gồm
hợp đồng đã kết thúc. API thống kê và bảng này duyệt đủ các trang giới hạn 100,
không dùng page_size=1000/2000 hoặc tính hợp đồng tương lai là đang ở.

## Dữ liệu demo

Nguồn công khai https://roovea.com/timphongtro: 7 tin, 27 ảnh; không phải bằng
chứng người dùng sở hữu những phòng thật. Dữ liệu gắn [DEMO], giữ nguồn; mỗi địa
chỉ là một nhà mẫu riêng. Sáu diện tích nguồn bằng 0 lưu NULL; không bịa số nhà
bị che hoặc tài khoản/người thuê thực. Ảnh chỉ ở local, không đưa vào Git.
Các người thuê và giao dịch demo là giả lập, tên bắt đầu [DEMO], mật khẩu ngẫu
nhiên chỉ lưu file local quyền 0600. Import qua API theo quyền của chủ trọ, lưu
ledger để chạy lại không trùng. Không sửa role/password hoặc xóa dữ liệu có sẵn.

Ba tình huống: hai hợp đồng đang thuê (hóa đơn cần thu, một hóa đơn đã thu giả
lập, một báo hỏng); một hợp đồng đã kết thúc và hoàn cọc giả lập; các phòng còn
lại trống. Nguồn Roovea không cung cấp những tình huống thuê hay người thuê này.

## API/schema bổ sung

- POST /api/users/me/intake-code: TENANT đang hoạt động, chưa có manager.
- POST /api/tenant-profiles/intake: LANDLORD + {code,full_name,phone_number?}.
  Mã sai/hết hạn/đã dùng trả 404; đã gán manager xung đột 409.
- PATCH /api/rooms/{id}/details: owner-only; monthly_rent, area_m2, description,
  source_url, image_urls (đường dẫn local demo). Giá/diện tích/mô tả trả cùng room.
- Contract create/view thêm monthly_rent, deposit_amount; view trả chữ ký đã lưu.
- V16 chỉ thêm cột/bảng, không sửa V1–V15; khóa user đảm bảo chỉ một chủ trọ nhận
  mã khi chạy đồng thời. Cọc/tài sản phòng kiểm tra ownership ở backend.

## Giới hạn

Chưa hỗ trợ hồ sơ không có tài khoản, đồng thuê nhiều người, chuyển manager,
tự động gia hạn/thu tiền, chữ ký được chứng thực hay phát hành hợp đồng pháp lý.
Bản hợp đồng in cần các bên đối chiếu thông tin; dữ liệu demo không có giá trị
xác nhận sở hữu, danh tính hoặc thanh toán. Live AI và email delivery không được
kiểm chứng trong tác vụ này.

## Kết quả thực thi và bàn giao — 2026-11-17

- Yêu cầu trực tiếp: “đưa nghiệp vụ business vào vận hành như m đã trình bày đưa data lên”.
- Nhánh `codex/fix-main-startup`, base `1bb81bf83d897f0b7d315b4a25bba6be964989c4`.
  Giữ các sửa đăng ký TENANT-only và PaymentService startup có sẵn trong working tree.
  Chưa commit/push/merge; chỉ vận hành local.
- Java 21 Maven `verify`: **141 tests, 0 failures, 0 errors, 0 skipped**, BUILD SUCCESS.
  Dùng `JAVA_HOME=.local/toolchains/jdk-21.0.12.1+1`, Maven Wrapper và settings local.
  Log `.local/logs/operations-backend-verify.log`.
- Frontend `npm run build`, `npm run test:run` (**51/51**), `npm run lint`
  (**0 errors**, một warning có sẵn ở MeterReadingModal), `npm run test:e2e`
  (**10/10 Chromium**) đều PASS. Browser suite dùng mock; tách biệt kiểm tra thật dưới đây.
- PostgreSQL Testcontainers: tiếp nhận qua mã, hủy mã cũ, hết hạn, một lần,
  rollback khi tên không hợp lệ, hai chủ trọ nhận cùng mã đồng thời (201/404),
  cross-owner profile/room/contract/deposit/asset denial, hợp đồng lưu giá/cọc,
  kết thúc thuê + hoàn cọc + phòng trống, giới hạn số tiền hóa đơn và migration
  giữ dữ liệu cũ. Không bỏ qua rate limit ứng dụng: test reuse token để không
  làm cạn quota login của các kịch bản độc lập.
- Flyway local hiện **16 migration thành công**, chỉ thêm V16, không đổi V1–V15.
  Backup trước nâng cấp `.local/backups/pre-rental-operations.VRCw7Cfv/database.dump`;
  đã kiểm tra archive listing/checksum, chưa thử phục hồi sang một database khác.
- Import API local: **7 properties, 7 rooms, 27 ảnh, 3 profiles, 3 contracts,
  3 invoices, 3 deposits và 1 maintenance request**. Hai hợp đồng hiệu lực,
  một đã kết thúc/hoàn cọc. Chạy importer hai lần giữ nguyên số bản ghi.
  Ledger `.local/demo/rental-operations-state.json`, script
  `.local/demo/import_rental_operations.py`. Ảnh source được giữ local và loại khỏi Git.
- Đối chiếu trực tiếp với dump trước migration: **5 tài khoản ban đầu** giữ nguyên
  UUID, email, password hash, role, active status và manager; chỉ thêm 3 tài khoản
  demo. Credentials chỉ ở `.local/access/`, quyền file 0600; không đưa vào tài liệu.
- Kiểm tra HTTP thật: owner có 7 phòng, 2 occupied/5 available; landlord khác không
  thấy danh mục; tenant chỉ thấy 1 hợp đồng và 2 hóa đơn của mình; cross-owner
  contract 404, tenant truy cập phòng khác 404, tenant analytics 403.
  Tổng đã thu giả lập 5.500.000 VNĐ; quá hạn 5.500.000 VNĐ; chờ thu 5.600.000 VNĐ.
- Trình duyệt thật không mock: đăng nhập owner/tenant, 7 hàng phòng, gallery 4 ảnh
  cho PT000007; desktop/mobile không overflow main. Ảnh kiểm tra ở
  `.local/logs/operations-desktop.png`, `operations-mobile.png`, `operations-room-gallery.png`.
- Kiểm tra thật phát hiện stream thông báo cũ đưa JWT trong URL và nhận 401.
  Đã chuyển sang fetch SSE với Authorization header, abort khi unmount, bounded
  retry và không nối lại khi session đổi. Test kiểm tra header/không query token,
  split event, anonymous no-connect, authentication rejection. Kiểm tra live
  xác nhận stream 200 và tenant nhận thông báo sau business commit; kết quả
  `.local/logs/operations-live-browser.json`.
- Review do cùng agent thực hiện: ownership server-side, module public use cases,
  code consent/hash/expiry/locking, không sửa migration đã áp dụng, không xóa
  dữ liệu, không tự nâng role, không gọi AI thật hoặc ngân hàng. Chưa có review
  độc lập/human acceptance; không suy ra production readiness từ kết quả local.

## RP2-20261117 — catalogue, activation and itemised ledger

This section supersedes earlier absence/limitation statements for the features implemented here. Full requested scope is tracked in `rental-platform-plan.md`; **the 13-section specification is not entirely complete**.

Implemented and running locally:

- `/tim-phong`: explicit publication, public filters/details, isolated from private rental data; 5 available demo rooms published. Rates/rules/contact supplied for these demonstrations are marked synthetic and require verification for real rentals.
- `/rental-enquiries`: viewing proposals, rental applications, scoped owner decisions, applicant cancellation, optimistic revisions, deduplication and event history. Acceptance does not activate tenancy. No automatic accepted-enquiry-to-contract conversion yet; existing explicit intake flow remains.
- New contracts: DRAFT → PENDING_CONFIRMATION → CONFIRMED → ACTIVE with both signatures, full agreed deposit, both handover acknowledgements and current date checks. Existing active/terminated records remain `legacy_activation=true`.
- `/invoices`: itemised frozen issuance, manual full/partial receipt allocations, received-date cash reports, per-category debt, receipt reversal history, pending textual transfer reports and review. Total-only historical invoices remain separately labelled. Simulated bank confirmation disabled server-side and removed from UI.
- New utility readings: stored rate/recorder snapshots, duplicate-period protection and previous-index continuity. Historical unknown rates remain NULL.

Local data: PT000006 invoice for 2026-10 totals 6,050,000; confirmed synthetic cash 5,700,000 is allocated to room rent and water, leaving 350,000 electricity debt. PT000007 has a separate future 2026-12 invoice, clearly a demonstration. Seed script `.local/demo/import_rental_platform.py` uses business APIs, retained UUIDs and durable submission keys; rerun does not create duplicate receipts or enquiries. No real financial transaction or live provider call occurred.

Preservation: pre-migration custom dump `.local/backups/pre-rental-platform.20261117-013251/database.dump`, SHA256 and readable archive list. All fields of all 8 pre-existing accounts were compared against its users COPY data and remain unchanged (`.local/logs/platform-data-preservation.json`). Applied V1–V16 were not rewritten in this revision. V17–V21 are forward migrations. Restore rehearsal NOT RUN.

Verification evidence:

- Maven `verify`: 143 tests, zero failures/errors/skips (`.local/logs/platform-final-backend.log`); final scoped API changes additionally passed all 17 BackendJourneyTests (`platform-scoping.log`). PostgreSQL Testcontainers covers upgrade, overlap, onboarding, before-contract request scope, owner/tenant denial, receipt idempotency, overpayment/digest rejection and reversal debt.
- Frontend build and lint: PASS, existing MeterReadingModal hook warning only. Vitest: 51 PASS. Playwright: 12 PASS on mock-isolated preview, including public catalogue and transfer reports that do not pay invoices. Final logs retain exact outputs.
- Real API + Vite port 5173: 5 public rooms, no mobile main overflow, tenant item-level debt 350,000, owner received cash 5,700,000 and incoming enquiry visible; no page errors/API error responses. Evidence `.local/logs/platform-live-verification.json`, screenshots `platform-public-desktop.png`, `platform-public-mobile.png`, `platform-tenant-ledger.png`, `platform-owner-ledger.png`, `platform-owner-enquiries.png`.
- Runtime inspection caught and fixed a dev-only lazy import order error that preview did not reproduce; live smoke was rerun after the fix.

Remaining specification work (not advertised as implemented): server favourites/profile updates; reschedule acceptance and needs-information reply; enquiry conversion; occupant permissions/capacity enforcement; contract tariff/terms amendments and renewal agreement; room reserved/maintenance/suspended lifecycle and checkout inspection blocking; final invoice/deposit/handover settlement; invoice editing/void/replacement/negative adjustments; image proof upload; meter replacement/per-person/fixed water/photos; expanded maintenance assignment/work/cost/tenant acknowledgement/reopen; private complaints; configurable reminder schedules/general broadcasts; combined property/period reports and all required dashboard queues. Existing termination is retained from the earlier baseline and is **not** a completed checkout settlement workflow.

Handoff: branch codex/fix-main-startup, base 1bb81bf83d897f0b7d315b4a25bba6be964989c4; prior dirty operations work retained plus RP2 files. User supplied the specification, approved implementation and the three activation/allocation/partial-month policies. No unrelated policy review, push, merge, production deploy, credential rotation or external message was performed/approved. Next development scope is the remaining contract occupancy/checkout and care workflows; use the same forward-migration/data-preservation discipline.
