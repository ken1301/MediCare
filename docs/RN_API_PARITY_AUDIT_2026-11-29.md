# Đối chiếu API backend và React Native · 29/11/2026

## Cập nhật sau audit · Chat nhóm và kiểm duyệt

- Người dùng vào **Cộng đồng → Hội nhóm → nhóm đã tham gia → Trò chuyện** hoặc mở thông báo nhóm. Quay lại từ Hội nhóm giữ bảng tin đang xem. Nếu nhóm từ thông báo nằm ngoài trang đầu, RN kiểm quyền thành viên và mở đúng nhóm.
- RN chuẩn hóa `_id` thành ID thống nhất cho REST và STOMP. Tin nhắn được xác nhận bằng HTTP sau khi lưu. Backend phát sự kiện STOMP để tài khoản còn lại nhận ngay. RN khử trùng tín hiệu HTTP và STOMP bằng ID, giữ bản nháp khi gửi lỗi, tải trang tin cũ và đối chiếu tin mới nhất khi kết nối lại.
- Báo cáo tin đi tới đúng ID. ADMIN có **Chờ xử lý**, **Đã xử lý**, **Đã bỏ qua**. Lịch sử hiển thị quyết định dưới dạng chỉ đọc và vẫn giữ lý do khi nội dung gốc đã được gỡ.
- Chạy `node scripts/Test-RnGroupChatE2E.mjs` trên Compose synthetic ở localhost. Script thực hiện đủ 5 kiểm tra qua API và WebSocket: xác nhận gửi/nhận cùng ID giữa hai tài khoản, tìm tin bị lỡ và trang trước, báo cáo đúng tin, ADMIN gỡ và người đọc tải lại, tìm cùng báo cáo trong lịch sử đã xử lý. Script dọn hai tin nhắn do lượt kiểm thử tự tạo.
- Gate RN đạt **225/225 test trong 53 suite**, gồm đường vào từ Hội nhóm, quay lại bảng tin, mở nhóm từ thông báo ngoài trang đầu, tải lại tin cũ, giữ bản nháp, khử trùng và lịch sử ADMIN. TypeScript, lint, kiểm nhãn truy cập, Metro, Android lint và build debug đạt. Log local nằm ở `RN_RUNTIME_EVIDENCE/group-chat-e2e.log` và `RN_RUNTIME_EVIDENCE/group-chat-rn-source.log`.
- **Còn mở trên Android.** Cần chạy bằng hai phiên app thật, kiểm đường vào bằng nhóm và thông báo, mất mạng khi gõ, khôi phục kết nối khi ở nền, neo vị trí cuộn khi tải tin cũ, báo cáo và quay lại sau khi ADMIN gỡ. Bấm gửi lại sau khi yêu cầu HTTP hết hạn có thể tạo bản sao nếu server đã lưu nhưng mất phản hồi. Lượt này giữ bản nháp và không tự phát lại yêu cầu.

Ma trận và phần bên dưới lưu lại kết quả đối chiếu **trước** các sửa chat nhóm và lịch sử kiểm duyệt nêu trên.

Đối chiếu **181 cặp HTTP method và đường dẫn** khai báo trong Spring Boot với client TypeScript, màn RN, nhánh điều hướng theo role và DTO trả về. Bảng [chi tiết từng endpoint](RN_API_PARITY_MATRIX_2026-11-29.csv) có controller, dòng khai báo, hàm client và nơi gọi. Đường dẫn trong báo cáo được viết sau tiền tố `/api/v1`.

| Kết quả | Số route |
| --- | ---: |
| Có điểm gọi trong code RN, gồm 12 route có ghi chú về độ đầy đủ hoặc contract | 141 |
| Có hàm client, chưa thấy màn hoặc luồng RN gọi | 2 |
| Dùng URL trực tiếp để tải ảnh eKYC | 1 |
| Đã có luồng tương đương qua phiên bản khác, dữ liệu nhúng hoặc route hợp nhất | 28 |
| Cần quyết định hoặc triển khai thêm, gồm route cũ của hai nghiệp vụ chưa dùng, biến thể phân trang và lịch sử AI đang hoãn | 9 |

Ba đích STOMP gửi tin gia đình, nhóm và tư vấn có client riêng. Chúng nằm ngoài số HTTP trên. Bước kiểm chứng runtime trong lượt này đọc payload tổng hợp của chat nhóm; các mục còn lại là đối chiếu source.

## Ưu tiên trước buổi báo cáo

| Ưu tiên | Luồng | API có sẵn | Khoảng trống trong RN |
| --- | --- | --- | --- |
| P1 | Chat nhóm · USER/DOCTOR | `GET /communities/{groupId}/messages`, `POST /communities/{groupId}/messages`, `POST /communities/messages/{messageId}/report` | Backend trả `_id` cho tin nhắn và người gửi. Client chat nhóm dùng `id` cho danh sách, gửi REST và STOMP, không chuẩn hóa như chat gia đình. Khi ID bị thiếu, nhận diện tin của mình và khử trùng theo ID sai; báo cáo có thể gửi ID không hợp lệ. **Đã xác nhận tên trường trên backend local.** |
| P1 | Lịch hẹn · PATIENT | `GET /appointments/upcoming/v2?profileId=…` | RN có khu vực Sắp tới nhưng chỉ lọc trên các trang danh sách chung đã tải. API riêng trả lịch `SCHEDULED` trong tương lai theo thứ tự ngày tăng dần. Nên dùng cho nhóm Sắp tới để lịch gần nhất xuất hiện trước. |
| P1 | Lịch sử chat nhóm · USER/DOCTOR | `GET /communities/{groupId}/messages?page=…&size=…` | Client cố định trang đầu 50 tin và màn chưa có tải thêm. Backend đã trả metadata phân trang. Chat gia đình và tư vấn đã có mẫu tải tin cũ. |
| P2 | Lịch sử kiểm duyệt · ADMIN | `GET /admin/reports/v2?status=…` | API và client hỗ trợ `PENDING`, `RESOLVED`, `DISMISSED`. Màn RN chỉ tải chờ xử lý. Sau thao tác, ADMIN chưa có đường xem lại báo cáo đã gỡ hoặc đã bỏ qua. Màn Hội nhóm hiện đã có lịch sử duyệt riêng. |
| P2 | Cẩm nang · ADMIN | `POST /articles` | Backend cho DOCTOR và ADMIN đăng. Component soạn bài cũng cho hai role, nhưng điều hướng ADMIN hiện không mở Cộng đồng/Cẩm nang. DOCTOR có đường vào. |

Bằng chứng chat nhóm nằm ở [DTO backend](../apps/backend/src/main/java/com/medicare/backend/features/chat/dto/response/ChatMessageResponse.java#L13), [client RN](../apps/mobile-rn/src/api/groupChat.ts#L20) và [màn chat](../apps/mobile-rn/src/screens/GroupChatScreen.tsx#L375). Lượt đọc local chỉ ghi tên trường: tin nhắn có `text, createdAt, user, _id`, người gửi có `name, avatar, role, _id`.

## Các khả năng BE hỗ trợ mà RN còn thiếu

| Luồng | API | Hiện trạng và cách xác định phần cần làm |
| --- | --- | --- |
| Xóa hồ sơ sức khỏe | `DELETE /health-profiles/{id}` | API có, RN chưa có wrapper và thao tác. Backend xóa mềm, thu hồi quyền riêng tư và cập nhật trạng thái lịch/booking liên quan. Cần UI nêu hậu quả, xác nhận đúng hồ sơ, rồi dọn context khi xóa thành công. Xóa tài khoản qua `DELETE /auth/me` là luồng khác và đã có trong Profile. |
| Yêu cầu xóa tài liệu eKYC | `DELETE /media/files/**` | Endpoint nhận yêu cầu purge cho tài liệu xác minh bác sĩ theo quyền và trạng thái; RN chưa có thao tác riêng. ADMIN đã đọc ảnh tài liệu bằng URL riêng tư và bearer token. Cần xác định điểm vào theo quyền chủ sở hữu/quản trị trước khi gắn nút. |
| Ảnh bài Cẩm nang · DOCTOR/ADMIN | `POST /media/upload?category=articles` và `POST /articles` với `imageUrl` | RN chỉ dùng upload cho giấy tờ bác sĩ. Form Cẩm nang gửi tiêu đề, nội dung và thẻ. UI danh sách và chi tiết chưa hiển thị `imageUrl`. |
| Danh sách hồ sơ của gia đình | `GET /families/{familyId}/health-profiles/v2` | RN hiện chọn hồ sơ từ danh sách thành viên của `GET /families/{id}`, rồi tải từng hồ sơ. Luồng chọn người được chăm sóc đã có; khả năng tải danh sách hồ sơ theo trang chưa dùng. |
| Danh sách gia đình và lời mời nhận | `GET /families/my-list/v2`, `GET /invitations/received/v2` | Hai danh sách đã có UI qua route trả danh sách đầy đủ. Biến thể phân trang chưa dùng ở RN. Lời mời **đã gửi** đã dùng v2. |
| Lịch sử và biểu đồ tăng trưởng | `GET /health-profiles/{id}/growth-records?page=…`, `GET /health-profiles/{id}/growth-chart/v2?page=…` | RN khóa trang đầu: 50 bản ghi và 100 điểm biểu đồ. Có thêm chỉ số và đọc biểu đồ, chưa xem được các trang sau. |
| Trung tâm thông báo | `GET /notifications?type=…`, `GET /notifications/unread-count` | Danh sách có phân trang, đánh dấu đã đọc; chưa có lọc theo loại. Client đếm chưa đọc chưa được gọi. PATIENT vẫn thấy số chưa đọc từ `/dashboard/today`. |
| Lịch sử chat AI và tri thức từ BE | `GET /chat/sessions/{sessionId}/messages`, `GET /chat/knowledge` | Lịch sử chưa có client. Knowledge có client nhưng màn dùng FAQ local. Cả hai thuộc phase AI riêng, cùng với việc duy trì cờ OCR theo phạm vi demo. |

### Trường hợp cần phối hợp backend

**Ảnh đại diện.** Kotlin có nút chọn và upload ảnh với category `avatar`. Backend hiện chỉ chấp nhận `articles` và `doctor-verifications`. RN có thể gửi `avatarUrl` trong cập nhật hồ sơ nhưng đang giữ lại giá trị cũ. Khôi phục ảnh đại diện cần chốt contract upload và quyền đọc ảnh trước khi nối lại picker. [MediaServiceImpl](../apps/backend/src/main/java/com/medicare/backend/features/media/service/impl/MediaServiceImpl.java#L82) · [ProfileScreen RN](../apps/mobile-rn/src/screens/ProfileScreen.tsx#L107)

**Monitor hạ tầng.** Dashboard ADMIN đã dùng `GET /admin/dashboard-stats` để hiển thị số liệu và xu hướng 7 ngày. Metrics, health và Grafana thuộc lớp vận hành; không có một endpoint nghiệp vụ ADMIN bị bỏ sót để khôi phục nguyên một màn monitor hạ tầng trong app. [AdminController](../apps/backend/src/main/java/com/medicare/backend/features/admin/controller/AdminController.java#L36) · [Compose monitoring](../infra/compose/docker-compose.monitoring.yml)

### Các luồng đã có đường vào

- **Duyệt nhóm**, xem lại lịch sử yêu cầu, vào danh sách nhóm, khóa/mở khóa và quản trị thành viên. Bản hiện tại dùng API v2 và có tab Hội nhóm.
- **Lịch hẹn** đã xem và ghi kết quả qua `resultNotes` trong DTO danh sách và `PUT /appointments/{id}/notes`. `GET /appointments/{id}/notes` là đường đọc riêng, không phải một màn còn thiếu.
- **Sửa thông tin y tế** qua `PUT /health-profiles/{id}/full`, bao gồm các trường y tế trong form. Hai endpoint PUT hẹp hơn không tạo thêm chức năng cần khôi phục.
- **Tiêm chủng** đã có đổi ngày mũi đang chờ dùng `PUT /vaccination-doses/{doseId}`; lịch sử dùng route v2.

Thứ tự đề xuất cho demo là sửa ID và tải tin cũ của chat nhóm, đưa lịch hẹn sắp tới lên API chuyên biệt, rồi bổ sung lịch sử báo cáo cho ADMIN. Sau đó mở Cẩm nang cho ADMIN và hoàn thiện ảnh bài viết. Xóa hồ sơ và tài liệu eKYC cần thiết kế xác nhận riêng vì thao tác làm thay đổi dữ liệu.
