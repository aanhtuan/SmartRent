# CS2028 A3 — Dấu vết AI hỗ trợ phát triển

CLO2 được đánh giá qua cách nhóm đặt yêu cầu, phát hiện thiếu sót và kiểm tra lại. Gemini trong sản phẩm được báo cáo riêng. Các mục **prompt tóm tắt** và **đầu ra lưu lại** dưới đây không phải transcript nguyên văn. Không dùng mẫu trong `prompts/` để thay chứng cứ một lần chạy.

## 1. C6-03: đưa PostgreSQL vào nền tảng

Nguồn: [hồ sơ C6-03](../ai-evidence/c6-03-database-foundation.md) · [PR #10](https://github.com/aanhtuan/SmartRent/pull/10).

| Bước | Nội dung có đối chiếu |
| --- | --- |
| Ngữ cảnh và prompt | Theo hồ sơ: yêu cầu Codex lập kế hoạch trước rồi thực hiện C6-03 với PostgreSQL, Flyway, bảng định danh và phân quyền DB; chưa triển khai đăng nhập hay nghiệp vụ khác. Chủ dự án duyệt kế hoạch. **Chỉ còn bản tóm tắt prompt; thiếu prompt đầy đủ.** |
| Đầu ra AI | Đề xuất cấu hình Compose, migration V1, quyền bootstrap/migrate/runtime và test JPA/Testcontainers. Đầu ra cuối truy được qua PR và hồ sơ; **không còn phản hồi AI thô hoặc diff riêng của lần thử lỗi**. |
| Vấn đề được phát hiện | Lượt verify đầu thất bại: Testcontainers chưa nhận hình ảnh PostgreSQL được ghim bằng digest là tương thích; binding datasource chưa từ chối tất cả giá trị chưa được cấu hình. Hồ sơ nêu kết quả kiểm tra, không ghi người phát hiện riêng. |
| Sửa và xác nhận | Khai báo tương thích cho đúng ảnh PostgreSQL và kiểm tra biến cấu hình thiếu/rỗng, không in giá trị. Hồ sơ ghi lần `mvnw verify` sau **22 test qua**, trong đó 6 test PostgreSQL kiểm tra migration, mapping, ràng buộc và quyền. Đây là kết quả lịch sử theo revision C6-03, không cộng vào số mới. |

## 2. Trợ lý theo hồ sơ: kết quả cũ phải hết hiệu lực

Nguồn: [hồ sơ contextual AI](../ai-evidence/contextual-ai.md#context--implementation--review) · [mã kiểm thử giao diện](../../frontend/src/tests/unit/contextual-ai.test.tsx).

| Bước | Nội dung có đối chiếu |
| --- | --- |
| Ngữ cảnh và prompt | Theo hồ sơ: chủ dự án chọn trợ lý nằm trong từng màn hình nghiệp vụ, dùng dữ kiện từ hồ sơ được phép và chỉ tạo bản nháp có thể chỉnh trước khi gửi. **Thiếu prompt nguyên văn của phiên phát triển.** |
| Đầu ra AI | Bản triển khai có gợi ý theo dữ kiện, dẫn nguồn, bản nháp và xử lý phiên bản dữ liệu. **Thiếu đầu ra AI thô ban đầu;** bản mã đã tinh chỉnh còn trong repo. |
| Vấn đề được phát hiện | Hai kiểm tra tái hiện lỗi: kết quả đến muộn vẫn có thể quay lại khi đổi hồ sơ rồi mở lại; phiên bản hộp công việc có thể bỏ sót thay đổi nằm ngoài 20 mục đầu. Hồ sơ ghi review phát hiện lỗi, không suy ra nhóm đã duyệt từng dòng. |
| Sửa và xác nhận | Vô hiệu kết quả cũ khi đổi phạm vi và tính dấu vết phiên bản từ toàn bộ nguồn thuộc quyền người dùng. Hồ sơ ghi test từng thất bại trước khi sửa. Đợt A3 chạy lại hai bộ Vitest contextual/inbox: **12 test qua**; thêm **6 hành trình Chromium với API mô phỏng**. Những kết quả này kiểm tra hành vi ứng dụng, không đo chất lượng câu trả lời Gemini. |

## 3. Bản phát hành sửa chữa: chọn đúng phần được duyệt và kiểm tra lại trên DB tạm

Nguồn: [hồ sơ release](../ai-evidence/selected-release.md#ai-usage-and-refinement) · [PR #33](https://github.com/aanhtuan/SmartRent/pull/33) · [commit kiểm chứng](https://github.com/aanhtuan/SmartRent/commit/bf43334).

| Bước | Nội dung có đối chiếu |
| --- | --- |
| Ngữ cảnh và prompt | Theo hồ sơ: chủ dự án chọn phương án 1, đưa sáu nhóm thay đổi đã thống nhất cùng phụ thuộc cần thiết lên nhánh riêng, giữ nguyên công việc khác. **Chỉ còn tóm tắt yêu cầu; thiếu toàn bộ prompt gốc.** |
| Đầu ra AI | Tách các phần được chọn trong worktree; diff cuối và bằng chứng còn trong PR. **Không có đầu ra AI thô**; log lần lỗi được ghi là chỉ lưu local ở thời điểm đó. |
| Vấn đề được phát hiện | Kiểm chứng phát hiện mock thiếu API tiền cọc, runtime chưa có thông tin nhận diện nguồn đầy đủ, và lần chạy Tomcat 10.1.61 có lỗi thu hồi request và dừng chậm. Chủ dự án xác nhận phạm vi, không thay thế bước test hay review kỹ thuật. |
| Sửa và xác nhận | Thêm mock tối thiểu và trường đối chiếu nguồn, nâng Tomcat lên 10.1.62 và kiểm tra ngắt kết nối. Hồ sơ ghi **6 hành trình HTTP/Chromium** và **4 lượt khôi phục** qua ở release. Đợt A3 chạy lại luồng phí trên bản GitHub đang xét, gồm thao tác báo hỏng trên UI, và khôi phục media sau lượt ghi. Đây không phải chứng minh mọi sự cố SSE đã được loại bỏ. |

**Dấu vết mới trong đợt nộp:** yêu cầu A3 ghi rõ “Người thuê báo hỏng → chủ trọ tiếp nhận và giao việc → kỹ thuật viên gửi báo cáo, chi phí và QR mẫu”. Spec gốc tạo yêu cầu qua API. Bản ghi đầu tiên bổ sung form nhưng dùng bộ chọn mô tả quá rộng; lỗi Playwright cho thấy hai điểm khớp sau khi API trả `201`. Bản ghi cuối giới hạn bộ chọn vào vùng chi tiết, rồi kiểm tra lại cả bảy bước và khôi phục dữ liệu. [Xem bằng chứng và giới hạn](repair-demo.md#nhật-ký-kiểm-chứng-và-giới-hạn). Đây là kiểm chứng tự động, chưa có nhận xét của cả nhóm về video cuối.

## Gemini trong sản phẩm

| Loại bằng chứng | Kết quả và giới hạn |
| --- | --- |
| Mô phỏng — kiểm tra mới | **30 test backend** dùng server giả cục bộ hoặc test doubles: schema, dữ kiện, giới hạn gọi, lỗi 429/503/timeout và đường đi an toàn. **12 test Vitest** và **6 Chromium** dùng fixture: giải thích/dự thảo theo hồ sơ cho hai vai trò, preview không tự tạo yêu cầu, chọn phòng, giữ input, thông báo lỗi dịch vụ, không tự gửi và hiển thị ở màn hình hẹp. |
| Gọi thật — 29/11/2026 | [Tenant utility insights](../ai-evidence/tenant-utility-insights.md#fresh-verification): một lần gọi `gemma-4-26b-a4b-it` qua adapter với số liệu mẫu, HTTP 503, không có câu trả lời hợp lệ. |
| Gọi thật — 03/12/2026 | [Contextual smoke](../ai-evidence/contextual-ai-live-smoke.json) qua adapter với dữ liệu mẫu: timeout, `PROVIDER_UNAVAILABLE`. [Probe riêng](../ai-evidence/contextual-ai-provider-availability.json): `generateContent` trả 503; metadata hoặc HTTP 200 của endpoint liệt kê model không chứng minh sinh nội dung thành công. |
| Gọi thật — lượt A3 này | **NOT RUN.** Không nạp khóa Gemini; lượt demo xác nhận `ai_enabled=false`. 100 trường hợp đánh giá ghi trong hồ sơ contextual là ứng viên giả lập, chưa được chủ dự án duyệt nhãn ngữ nghĩa hoặc chạy thật đầy đủ. Không báo độ chính xác, chất lượng tiếng Việt hay độ sẵn sàng từ chúng. |

Khi Gemini không có kết quả, báo lỗi theo trạng thái thích hợp, giữ mô tả/dữ kiện hiện có và cho nhập, gửi hoặc kiểm tra thủ công. Tiện ích điện nước vẫn có bước kiểm tra có sẵn. Kết quả AI hợp lệ chỉ hiện như gợi ý; người dùng xác nhận nghiệp vụ. Backend kiểm tra vai trò và phạm vi hồ sơ trước khi tạo ngữ cảnh. Video sửa chữa không cần AI để hoàn thành.

**Bổ sung khi bảo vệ:** nếu nhóm còn lịch sử gốc, chọn một prompt đã lọc dữ liệu và một đoạn đầu ra trước sửa cho mỗi case, đối chiếu với PR rồi bổ sung nhận xét có tên người thực sự review. Không dựng lại dữ liệu lịch sử.
