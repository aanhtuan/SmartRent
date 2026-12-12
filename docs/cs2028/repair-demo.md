# CS2028 A3 — Demo sửa chữa qua ba vai trò

**Bản kiểm chứng:** [`ed24e6960757735b5ef7ee796ef6fd2128a8b67b`](https://github.com/aanhtuan/SmartRent/tree/ed24e6960757735b5ef7ee796ef6fd2128a8b67b), chạy ngày 12/12/2026 (UTC+7). **[Video demo](demo-assets/smartrent-repair-demo.mp4)** · [Đối chiếu rubric](a3-assessment.md).

Đây là cùng một yêu cầu sửa vòi nước qua ba phiên đăng nhập độc lập trên Chromium, nối với Spring Boot và PostgreSQL 17 dùng một lần. Dữ liệu và mã QR là mẫu. Mục “Đã thanh toán” chỉ xác nhận SmartRent đã lưu bản ghi do chủ trọ khai báo; không kết nối ngân hàng hoặc chuyển tiền. Backend báo `ai_enabled=false` trong lượt ghi.

## Kịch bản trình bày (90 giây)

| Bước | Thao tác và dấu hiệu cần chỉ ra | Bằng chứng của lượt ghi |
| --- | --- | --- |
| 1. Người thuê báo hỏng | Mở **Báo sự cố mới**, nhập mô tả, chọn loại sự cố và bấm **Gửi yêu cầu**. API trả `201`; hồ sơ giữ nguyên mô tả. | <a href="demo-assets/01a-tenant-report-form.png"><img src="demo-assets/01a-tenant-report-form.png" width="360" alt="Biểu mẫu"></a><br><a href="demo-assets/01b-tenant-request-created.png"><img src="demo-assets/01b-tenant-request-created.png" width="360" alt="Hồ sơ đã tạo"></a> |
| 2. Chủ trọ giao việc | **Tiếp nhận** → **Phân công thợ & báo cáo** → chọn thợ, ghi hướng dẫn, bấm **Giao việc**. Nhìn tên thợ trong nhãn **Đang giao**; hồ sơ ở `PROCESSING`. | <a href="demo-assets/02-landlord-assigned.png"><img src="demo-assets/02-landlord-assigned.png" width="360" alt="Đã phân công"></a> |
| 3. Kỹ thuật viên báo kết quả | **Việc của tôi** → **Mở công việc** → **Báo kết quả sửa chữa**. Nhập nội dung, chi phí **250.000 đ**, đính kèm ảnh QR mẫu rồi gửi báo cáo. Nút gửi bị khóa khi thiếu chi phí hoặc QR trong trường hợp có phí; báo cáo thành công có thông báo gửi chủ trọ. | <a href="demo-assets/03a-technician-cost-and-qr.png"><img src="demo-assets/03a-technician-cost-and-qr.png" width="360" alt="Chi phí và QR"></a><br><a href="demo-assets/03b-technician-report-sent.png"><img src="demo-assets/03b-technician-report-sent.png" width="360" alt="Đã gửi báo cáo"></a> |
| 4. Chủ trọ duyệt | Xem báo cáo, nhập nhận xét, bấm **Duyệt, gửi người thuê xác nhận**. Hồ sơ hiện **Chờ nghiệm thu** (`AWAITING_CONFIRMATION`); chưa được ghi nhận phí trước nghiệm thu. | <a href="demo-assets/04-landlord-approved.png"><img src="demo-assets/04-landlord-approved.png" width="360" alt="Chờ nghiệm thu"></a> |
| 5. Người thuê nghiệm thu | Đọc nhật ký, nhập phản hồi sau sửa, chọn **Xác nhận đã giải quyết**. API đọc lại trả `COMPLETED`. Ở phía chủ trọ, khoản phí chuyển sang **Chờ thanh toán** và hiển thị phản hồi từ người thuê. | <a href="demo-assets/05-tenant-accepted.png"><img src="demo-assets/05-tenant-accepted.png" width="360" alt="Người thuê đã xác nhận"></a><br><a href="demo-assets/06a-landlord-ready-to-pay.png"><img src="demo-assets/06a-landlord-ready-to-pay.png" width="360" alt="Khoản phí đủ điều kiện"></a> |
| 6. Chủ trọ ghi nhận chuyển khoản | Nhập mã mẫu `SYNTHETIC-BANK-TX-250000`, đánh dấu xác nhận rồi bấm **Xác nhận đã thanh toán**. API trả `200`; màn hình hiện **Đã thanh toán**. | <a href="demo-assets/06-landlord-transfer-recorded.png"><img src="demo-assets/06-landlord-transfer-recorded.png" width="360" alt="Bản ghi chuyển khoản"></a> |
| 7. Kỹ thuật viên tra lại | Mở **Chi phí & thanh toán**. Tải lại trang, đăng nhập lại và kiểm tra vẫn thấy khoản **250.000 đ**, trạng thái **Đã thanh toán** và cùng mã giao dịch. | <a href="demo-assets/07-technician-history-after-reload.png"><img src="demo-assets/07-technician-history-after-reload.png" width="360" alt="Lịch sử sau khi tải lại"></a> |

**Câu chốt khi bảo vệ:** “Ba vai trò bàn giao trên cùng một hồ sơ. Sau khi người thuê nghiệm thu, chủ trọ mới có thể ghi nhận khoản chuyển; kỹ thuật viên xem lại được bản ghi đó. QR và mã trong video đều là dữ liệu mẫu.”

## Chạy lại từ clone sạch

Dùng JDK 21, Node.js 22, Python 3 và Docker. Chuẩn bị Chromium và thư viện hệ điều hành theo [workflow CI](../../.github/workflows/synthetic-acceptance.yml). Từ thư mục repo:

```sh
(cd frontend && npm ci && npx playwright install chromium)
python3 scripts/verify-synthetic.py repair-payments-live.spec.ts
```

[Spec gốc](../../frontend/tests/e2e/repair-payments-live.spec.ts) chạy các màn hình từ lúc chủ trọ tiếp nhận đến lịch sử của thợ; bước tạo yêu cầu ban đầu của spec gốc là API setup. Lượt ghi A3 dùng cùng spec, thay đoạn tạo yêu cầu bằng thao tác trên form người thuê và thêm checkpoint, ảnh, video cùng kiểm tra trạng thái. Bản ghi dùng luồng nghiệp vụ thật, không chặn hoặc thay phản hồi HTTP. Phần bổ sung chỉ dùng để ghi hình trong worktree và đã được gỡ sau khi chạy; mã sản phẩm, cấu hình và spec gốc giữ nguyên. Tài khoản thuê, thợ, phòng và hợp đồng đang hiệu lực được chuẩn bị qua API của runtime dùng một lần, không phải các bước quay.

## Open three browser sessions

Sau khi cài dependencies như trên, dùng **checkout riêng không có runtime đang chạy**. Không sao chép `.env`, khóa hoặc dữ liệu của môi trường đang dùng. Mở terminal thứ nhất từ thư mục repo:

```sh
test ! -e .local/operations-runtime.json && test ! -e .local/operations-runtime.stop &&
(cd backend && env -u GEMINI_API_KEY SMARTRENT_RUNTIME_HARNESS=1 SMARTRENT_LIVE_EVAL=false \
  ./mvnw --batch-mode --no-transfer-progress -Dtest=InternalRuntimeHarness test)
```

Khi terminal báo “Synthetic operations runtime ready”, mở terminal thứ hai ở gốc repo. Lệnh sau chỉ lấy địa chỉ backend từ tệp runtime riêng tư và chỉ chấp nhận chế độ synthetic trên loopback:

```sh
(
  set -e
  VITE_API_BASE_URL="$(python3 -c 'import json,re; d=json.load(open(".local/operations-runtime.json")); assert d["data_mode"]=="synthetic" and re.fullmatch(r"http://127\.0\.0\.1:\d+", d["base_url"]); print(d["base_url"])')"
  export VITE_API_BASE_URL
  cd frontend
  npm run dev -- --host 127.0.0.1 --port 5174 --strictPort
)
```

1. **Chủ trọ:** mở [trang đăng nhập](http://127.0.0.1:5174/login). Lấy thông tin của `LANDLORD_ONE` trong tệp local `.local/operations-runtime.json`; không đưa tệp đó vào báo cáo hay video. Tạo một khu trọ và phòng mẫu trong **Nhà trọ**.
2. **Người thuê:** chủ trọ vào **Khách thuê → Thêm hồ sơ khách thuê** và cấp một tài khoản mới dùng riêng cho bản demo. Tạo hợp đồng bắt đầu hôm nay, có ngày kết thúc trong tương lai và tiền cọc 0. Chủ trọ gửi hai bên xác nhận. Mở cửa sổ/hồ sơ trình duyệt riêng, đăng nhập với tài khoản thuê; hai bên ký và xác nhận bàn giao/nhận phòng, sau đó chủ trọ kích hoạt hợp đồng. Khi hợp đồng đã hiệu lực, người thuê mở **Hồ sơ sửa chữa → Báo sự cố mới**.
3. **Kỹ thuật viên:** chủ trọ vào **Thợ sửa chữa → Cấp tài khoản thợ**. Dùng hồ sơ trình duyệt thứ ba cho tài khoản này. Mở **Việc của tôi** và đợi chủ trọ giao yêu cầu. Khi đóng vai thợ, có thể dùng [ảnh QR fixture của repo](../../frontend/tests/fixtures/synthetic-repair-qr.png); không quét hoặc dùng để chuyển tiền.
4. **Dừng:** nhấn **Ctrl+C** ở terminal Vite, rồi tạo tệp báo dừng bằng `touch .local/operations-runtime.stop` từ gốc repo. Chờ Maven thoát; harness dọn PostgreSQL, media tạm và tệp tài khoản do chính nó tạo.

Đây là hướng dẫn thao tác tay; lượt ghi kiểm chứng dùng Chromium điều khiển từ Playwright và chuẩn bị hợp đồng qua API để tập trung vào luồng sửa chữa.

## Nhật ký kiểm chứng và giới hạn

| Kiểm tra | Kết quả |
| --- | --- |
| Spec gốc, backend thật và Chromium | **PASS** — 1 hành trình, 13,7 giây trong test; khôi phục 47 bảng, 78 dòng, 1 tệp media. |
| Lượt ghi A3, cùng runtime dùng một lần mới | **PASS** — 1 hành trình, 36,7 giây trong test; 9 checkpoint, khôi phục 47 bảng, 78 dòng, 1 tệp media. Không còn tệp runtime/stop hoặc container dùng một lần sau khi kết thúc. |
| Lượt ghi thử đầu tiên | **FAIL ở công cụ quay** — sau HTTP `201`, cả thẻ danh sách lẫn khung chi tiết đều hiện mô tả, nên bộ chọn Playwright khớp hai phần tử. Lượt cuối chọn đúng vùng **Nội dung và hình ảnh**. Không sửa sản phẩm. |
| Thao tác tay từ đầu ở ba hồ sơ trình duyệt, trình chiếu trực tiếp, điện thoại thật và mạng thực tế | **NOT RUN** trong lượt ghi. |
| Ngân hàng thật, dữ liệu đang dùng, Gemini thật | **NOT RUN**; nằm ngoài phạm vi. |

Video cắt từ ba phiên Chromium của lượt chạy qua; các đoạn dừng hình ngắn và tiêu đề giúp người xem đọc trạng thái. Ảnh là checkpoint của lượt chạy. [Trích log và SHA-256 của tệp demo](verification-results.txt).
