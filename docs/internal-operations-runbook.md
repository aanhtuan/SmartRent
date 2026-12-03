# Chạy và kiểm tra vận hành nội bộ

## Quyết định mới: bật AI trên dữ liệu thật — 17/11/2026

Chủ dự án yêu cầu trực tiếp: “bật”, “t cần thật và đọc được db”. Quyết định này thay giới hạn chỉ dùng dữ liệu giả lập của bản trước: cho phép runtime dữ liệu thật gọi model `gemma-4-26b-a4b-it` qua Gemini API với `SMARTRENT_GEMINI_ENABLED=true` và `SMARTRENT_AI_REAL_DATA_APPROVED=true`. `SMARTRENT_DATA_MODE=real` được giữ nguyên. Mặc định hai cờ vẫn tắt cho môi trường chưa cấu hình.

Backend đọc database qua các use case hiện có, kiểm tra quyền trên đúng hồ sơ trước khi tạo ngữ cảnh. AI không nhận quyền SQL, mật khẩu database, token hoặc API key. Chỉ chuyển thông tin hồ sơ cần thiết; hóa đơn loại chứng từ, tham chiếu giao dịch và định danh cá nhân khỏi ngữ cảnh provider; mô tả/điều khoản/tin nhắn được giảm thông tin liên hệ. AI chỉ xem trước và đề xuất, mọi gửi tin và thay đổi nghiệp vụ do người dùng duyệt. Giữ timeout10s, không tự retry/đổi model/bật billing. Môi trường synthetic vẫn phải dùng database `_synthetic` riêng.

Các mô tả “synthetic-only” bên dưới ghi lại phạm vi trước quyết định này. Chất lượng/độ sẵn sàng provider cần bằng chứng gọi thật riêng; bật cấu hình không phải nghiệm thu chất lượng.

Nguồn phạm vi: [kế hoạch đã duyệt](internal-operations-plan.md), [API](../design/api/internal-operations-api.md), [kết quả thực tế](ai-evidence/internal-operations-verification.md).

## Khởi động runtime thật đã được cho phép

Runtime hiện hành dùng frontend5173/backend8080, database đang giữ, `data_mode=real`, `ai_enabled=true`. Cấu hình bí mật runtime nằm trong `.local/real-ai-runtime.json` mode0600, khóa không đưa vào frontend/Git. Sau khi backend đã dừng an toàn, khởi động lại bằng:

```sh
python3 scripts/start-real-ai.py
```

Launcher từ chối khởi động trùng khi cổng backend đang hoạt động, build checkout hiện tại bằng Maven Wrapper offline rồi chạy `backend/target/smartrent-backend-0.0.1-SNAPSHOT.jar`. Build lỗi thì dừng; không dùng lại JAR cũ trong `.local/runtime/`. Cần JDK21 theo `JAVA_HOME` trong cấu hình local và Maven cache đã có dependencies. Lệnh package bỏ qua tests; chạy verification riêng trước nâng cấp và sao lưu database theo hướng dẫn bên dưới khi có migration mới. PID `.local/internal-backend.pid`, log `.local/logs/real-ai-runtime.log`. Kiểm tra health200, đăng nhập hai vai trò và `/api/runtime-capabilities` trả `data_mode:real,ai_enabled:true`. Hai cờ provider/approval phải cùng được cấu hình; không đổi database thật sang synthetic. Không bật seed hoặc thêm hồ sơ mẫu khi database trống. AI nằm trong hồ sơ hợp đồng/hóa đơn/sửa chữa; form báo sửa chữa có preview phân loại. Màn chat tổng quát cũ vẫn không được mở lại.

Bằng chứng bật thật: [real-data-ai-enablement](ai-evidence/real-data-ai-enablement.md). Phần dưới là hướng dẫn và kết quả của giai đoạn trước, khi dữ liệu thật còn tắt AI.

## Dữ liệu đang giữ (lịch sử trước khi bật AI)

Ứng dụng local dùng frontend `127.0.0.1:5173`, backend `127.0.0.1:8080`, PostgreSQL Compose. Đây là runtime `real`: giữ `SMARTRENT_DATA_MODE=real`, `SMARTRENT_GEMINI_ENABLED=false`; không đưa GEMINI_API_KEY vào runtime này. AI egress bị chặn từ backend, kể cả khi UI/request tự sửa. Không đặt database thật thành synthetic để vượt chặn.

Tài khoản nằm trong file local `ACCOUNT.md`, được bỏ qua Git và chmod600. Mọi tài khoản mới phải ghi ngay vào đó, không có tiền tố demo. Khóa provider nằm trong cấu hình bí mật riêng, không ghi vào tài liệu, ACCOUNT.md, log, Git hoặc frontend.

Trước mỗi nâng cấp có migration: xác nhận Docker context/container/volume, sao lưu bằng pg_dump, kiểm tra pg_restore --list và checksum, ghi số hồ sơ. Không reset volume hoặc sửa migration đã áp dụng. Hướng dẫn nền: [backend backup](../backend/README.md#back-up-a-retained-database-before-applying-pending-migrations). V26–V29 của đợt này đã kiểm thử trên DB mới và nâng cấp trước khi dùng local. Sao lưu và logs nằm trong `.local/`, không đưa lên Git.

Khởi động theo README/backend guide bằng JDK21 và cấu hình local hiện có; không ghi đè `.env`, không bật seed để sửa lỗi đăng nhập. Sau restart kiểm tra health200, protected anonymous401, đăng nhập cả hai vai trò, `/api/runtime-capabilities` phải trả `data_mode:real,ai_enabled:false`, và số hồ sơ giữ nguyên. Health một mình chưa đủ nghiệm thu.

## Runtime kiểm thử riêng với PostgreSQL thật

`InternalRuntimeHarness` là JUnit opt-in, tạo PostgreSQL17 Testcontainer database `smartrent_operations_synthetic`, JWT key tạm, account giả lập và upload directory riêng. Không kết nối database Compose đang giữ. Chạy từ `backend/`:

```sh
SMARTRENT_RUNTIME_HARNESS=1 ./mvnw -q -Dtest=InternalRuntimeHarness test
```

Giữ tiến trình đó chạy. Nó ghi URL backend cổng ngẫu nhiên và tài khoản vào `.local/operations-runtime.json` (chmod600, không in file này) đồng thời bổ sung ACCOUNT.md. Chỉ dùng thông tin trong file này ở môi trường thử nghiệm. Mặc định provider tắt, dùng để chứng minh toàn bộ nghiệp vụ vẫn hoạt động khi không có AI. Test timeout hai giờ; dừng qua:

```sh
touch .local/operations-runtime.stop
```

File stop ở thư mục gốc. Harness tự dọn database/container tạm khi dừng; không xóa Docker volume dữ liệu thật. Account thử nghiệm chỉ có hiệu lực trong lượt harness đó. Nếu IDE ghi đè backend/target trong khi Maven chạy, sao chép backend + infra sang thư mục kiểm chứng riêng (loại target/.env), chạy Maven ở bản sao; không dùng kết quả build bị IDE thay class.

Trong terminal thứ hai, đặt `VITE_API_BASE_URL` bằng base_url của runtime tạm (đọc cục bộ, không copy tài khoản vào command), rồi chạy frontend riêng:

```sh
cd frontend
VITE_API_BASE_URL=http://127.0.0.1:PORT npm run dev -- --host 127.0.0.1 --port 5174 --strictPort
```

Thay PORT bằng cổng harness. Trong terminal thứ ba:

```sh
cd frontend
npx --no-install playwright test -c playwright.operations.config.ts --max-failures=1
```

Spec không mock HTTP: hai browser contexts chủ trọ/tenant, tenant viewport390px, ba lượt cấp tài khoản → ký/bàn giao → trao đổi/lịch → sửa chữa chưa đạt/mở lại → biên bản trả phòng có bất đồng → chỉ số/hóa đơn cuối → chứng từ từ chối → thu hai phần → điều chỉnh/hoàn tiền → hoàn cọc/trả phòng. Dữ liệu và mật khẩu đều giả lập. Ảnh và report trong frontend/test-results; sao chép bằng chứng cần giữ trước lượt chạy tiếp theo.

## Bật Gemini chỉ cho runtime giả lập

Chủ dự án đã cho phép gọi thật trong hạn mức miễn phí, không bật billing hoặc tự đổi model. Lưu khóa riêng vào `.local/gemini-synthetic.env` chmod600, dòng `GEMINI_API_KEY=...`; không dùng file này cho backend8080. Không nhập key vào frontend hoặc ACCOUNT.md.

Dừng harness cũ trước; từ `backend/` nạp khóa mà không in nội dung rồi chạy:

```sh
set -a
. ../.local/gemini-synthetic.env
set +a
SMARTRENT_LIVE_EVAL=true SMARTRENT_RUNTIME_HARNESS=1 ./mvnw -q -Dtest=InternalRuntimeHarness test
```

Model cố định `gemma-4-26b-a4b-it`, API RESTv1beta, prompt `maintenance-v2` và `case-v2`. Không transaction DB trong lúc provider gọi. Timeout10s, không retry, model failover hoặc paid fallback. 429 mở cooldown60s; người dùng vẫn dùng nghiệp vụ thủ công. Nếu Google yêu cầu nâng cấp/billing hoặc model không có quyền truy cập, báo kết quả thực tế và dừng, không đổi provider/model.

Lựa chọn mới đã được chủ dự án cho phép: Gemma4 26B A4B IT qua cùng Gemini API, thinkingLevel MINIMAL. AI Studio của dự án SmartRent Synthetic hiện ghi14.400request/ngày,30request/phút,16.000input token/phút; giới hạn tính theo project và có thể thay đổi. Giữ giới hạn nội bộ5request/phút/người. Ngữ cảnh dài vẫn có thể chạm TPM dù còn lượt/ngày. Không tự chuyển model khi lỗi. Xem quyết định và kết quả đo trong kế hoạch/evidence.

Bộ `tools/ai-eval/vietnamese-cases.json` có 100 input tiếng Việt riêng biệt; nhãn do tác giả đặt, còn chờ chủ dự án rà soát. Runner chỉ gọi backend đã xác thực, kiểm tra synthetic/model trước. Nạp token của account tạm vào biến `SMARTRENT_EVAL_TOKEN` qua script local, không in token hoặc đưa vào command line. Chạy từ root:

```sh
python3 tools/ai-eval/evaluate.py --base-url http://127.0.0.1:PORT --run-live --output .local/ai-eval-results.json
```

Không có `--run-live` thì không gọi gì. Tối đa5 request/phút với khoảng nghỉ13s; gặp quota/provider lỗi thì lưu kết quả dở dang và dừng, không retry. 100 lượt có thể cần ít nhất22phút và phụ thuộc quota. Report giữ model, prompt, hash bộ dữ liệu, độ đúng từng trường và latency; không chứa token/key. Chỉ đánh giá được mục tiêu90% nếu đủ100 trường hợp và nhãn được rà soát. Phân loại không chứng minh chất lượng trợ lý hồ sơ: phải kiểm tra riêng citations, số tiền khớp nguồn, thiếu dữ liệu và yêu cầu vượt quyền trên hợp đồng/hóa đơn/trao đổi giả lập.

## Các lệnh kiểm tra khác

```sh
cd backend
./mvnw verify
cd ../frontend
npm run build
npm run lint
npm run test:run
```

JUnit/PostgreSQL kiểm tra quyền chéo, idempotency/concurrency, rollback thông báo, tính ngày, sửa chữa, gia hạn/chuyển cọc, biên bản và tài chính. Vitest kiểm tra tương tác/giữ nội dung lỗi/quyền nút. Dùng logs và test reports của đúng source revision. Phân biệt PASS, FAIL, NOT RUN và BLOCKED; không suy ra độ chính xác Gemini từ fake provider.

## Kết quả gọi thật gần nhất — 17/11/2026

Khóa đã được cấu hình ở file local riêng; Free tier. Model hiện chọn Gemma4 26B (`gemma-4-26b-a4b-it`),14.400RPD/30RPM/16kinputTPM theo quota của project. Bộ100case mới chạy được5case, khớp nhãn5/5 rồi dừng do provider503 ởcase6; đây chưa phải kết quả đạt90%. Preview hợp đồng trả UNAVAILABLE, không thay dữ liệu, vẫn hiển thị tiền từ nguồn. Không gọi tiếp invoice sau lỗi. Đã dừng harness; không có tác vụ retry theo lịch. Xem evidence để biết sample/latency và phần chưa nghiệm thu.

Backend thật hiện chạy JAR đã kiểm chứng tại `.local/runtime/smartrent-gemma-backend.jar`; PID trong `.local/internal-backend.pid`. Không lấy PID cũ từ báo cáo. Log `.local/logs/gemma-retained-runtime.log`. Frontend5173/backend8080 đã kiểm tra lại cả hai vai trò,real/AIoff. Mật khẩu đăng nhập hiện hành lấy ở phần Đăng nhập của ACCOUNT.md, không suy ra từ biến seed cũ; không bật seed để sửa mật khẩu.
