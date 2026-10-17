# Mức độ sẵn sàng và kế hoạch tích hợp OCR

- **Trạng thái:** Bản dự thảo chờ phê duyệt; tài liệu này không phê duyệt việc triển khai hay bật tính năng trên production.
- **Quyết định hiện tại:** **GO** cho proof of concept (PoC) ngoại tuyến/có kiểm soát bằng dữ liệu tổng hợp hoặc dữ liệu đã được cho phép rõ ràng và khử định danh. **NO-GO** cho tích hợp trực tiếp hoặc xử lý đơn thuốc thật của người dùng trên production.
- **Phạm vi:** Đối chiếu OCR trong repo nghiên cứu [NCKH_Mediacare- tại commit 9564318](https://github.com/ken1301/NCKH_Mediacare-/tree/9564318a33dc9cff825c192a9696f3b719926c1d) với ứng dụng và backend MediCare React Native.

## 1. Mục tiêu và ranh giới an toàn

Chỉ tích hợp OCR như một công cụ tạo **bản nháp để người dùng xem lại**. Kết quả OCR không được tự tạo lịch uống thuốc, đưa ra chẩn đoán hay khuyến nghị điều trị, hoặc âm thầm điền thông tin còn thiếu trên đơn. Người dùng phải xác nhận thông tin thuốc; nếu đơn không ghi giờ cụ thể, người dùng phải tự chọn giờ nhắc.

Tài liệu này ghi lại lộ trình đề xuất và các release gate. Tài liệu không cho phép tải đơn thuốc thật lên hệ thống, lưu kết quả OCR, thay đổi nơi xử lý dữ liệu hiện tại của ứng dụng, hoặc bật tính năng trên production.

## 2. Hiện trạng và các điểm đang chặn

### Ứng dụng MediCare

Luồng RN hiện quét ảnh trên thiết bị bằng ML Kit, gửi văn bản nhận dạng đến OCR parse API đã xác thực sau khi người dùng đồng ý, hiển thị các trường thuốc đã phân tích, rồi gọi API tạo thuốc. DTO OCR phía ứng dụng và request tạo thuốc là hai contract riêng; không thể dùng trực tiếp kết quả OCR làm request tạo thuốc. Tham khảo [RN OCR API](apps/mobile-rn/src/api/ocr.ts), [màn hình OCR](apps/mobile-rn/src/screens/OcrScreen.tsx) và [contract OCR của ứng dụng](https://github.com/ken1301/NCKH_Mediacare-/blob/9564318a33dc9cff825c192a9696f3b719926c1d/docs/09_APP_OCR_CONTRACT.md).

Cần sửa luồng lưu thuốc trong RN trước khi kết nối bất kỳ OCR provider nào: hiện chưa thu thập/gửi khung giờ nhắc hoặc liều lượng và đơn vị liều; chưa chặn lưu khi tần suất cần được xem lại; tần suất không xác định bị đổi sang CUSTOM dù bộ lập lịch không hỗ trợ giá trị này; và có nguy cơ tính ngày kết thúc liệu trình lệch một ngày.

### OCR nghiên cứu đang được xem xét

Repo nghiên cứu có endpoint OCR ảnh riêng và chạy trên runtime cục bộ phụ thuộc Windows/GPU. Prototype server không có xác thực của ứng dụng hay phân quyền theo hồ sơ sức khỏe, đọc toàn bộ request body mà không giới hạn kích thước, và lưu trạng thái plan trong bộ nhớ. Không được public server này cho người dùng hoặc nối trực tiếp từ RN. Xem [research server](https://github.com/ken1301/NCKH_Mediacare-/blob/9564318a33dc9cff825c192a9696f3b719926c1d/src/server.mjs).

Pipeline hiểu đơn thuốc của repo nghiên cứu hiện tập trung tạo bản nháp tên thuốc/hàm lượng. Liều, tần suất, thời lượng, đường dùng, thời điểm dùng và giờ nhắc không được tự suy diễn an toàn; bản nháp vẫn cần người dùng xác minh. Đây là cách làm phù hợp cho prototype nhưng chưa đáp ứng đầy đủ luồng từ ảnh đơn thuốc đến nhắc uống thuốc. Xem [pipeline hiểu đơn thuốc](https://github.com/ken1301/NCKH_Mediacare-/blob/9564318a33dc9cff825c192a9696f3b719926c1d/src/pipeline/medication-understanding.mjs).

Repo có báo cáo từ nhiều lần chạy OCR và một đánh giá structured riêng. Các kết quả này không thể thay thế cho nhau; đánh giá structured chỉ bao phủ một số trường thuốc, không đánh giá đầy đủ liều, tần suất, lịch nhắc hay lỗi quan hệ giữa thuốc và hướng dẫn dùng. Cần đối chiếu lại kết quả nhận dạng trên crop test và phương pháp đánh giá với một tập test độc lập, được cố định, trước khi dùng bất kỳ tuyên bố chất lượng nào cho release. Xem [readiness về nhận dạng](https://github.com/ken1301/NCKH_Mediacare-/blob/9564318a33dc9cff825c192a9696f3b719926c1d/reports/vaipe_p_recognition_readiness.md), [baseline](https://github.com/ken1301/NCKH_Mediacare-/blob/9564318a33dc9cff825c192a9696f3b719926c1d/docs/07_VAIPE_BASELINE.md) và [structured evaluator](https://github.com/ken1301/NCKH_Mediacare-/blob/9564318a33dc9cff825c192a9696f3b719926c1d/scripts/evaluate-vaipe-structured.mjs).

Quyền sử dụng dataset cũng cần được làm rõ: tài liệu dự án ghi đã có quyền nghiên cứu, nhưng license vẫn chưa xác định và một báo cáo readiness khác ghi quyền truy cập/provenance chưa được xác minh. Quyền nghiên cứu không đồng nghĩa với quyền dùng trên sản phẩm production. Xem [checklist quyền truy cập VAIPE](https://github.com/ken1301/NCKH_Mediacare-/blob/9564318a33dc9cff825c192a9696f3b719926c1d/dataset/VAIPE_ACCESS_CHECKLIST.md).

## 3. Kiến trúc tích hợp đề xuất

### Lộ trình nên làm trước

1. Giữ ML Kit hiện tại trong RN làm baseline hướng tới người dùng.
2. Đánh giá model nghiên cứu ngoại tuyến, so sánh với ML Kit trên cùng một tập test được phép sử dụng và chia theo prescription.
3. Không gửi ảnh thật của người dùng đến prototype nghiên cứu. Chỉ dùng dữ liệu tổng hợp hoặc dữ liệu đã khử định danh và được cho phép rõ ràng cho PoC.
4. Nếu chọn model nghiên cứu, tích hợp phía sau adapter và feature flag do MediCare quản lý. RN tuyệt đối không gọi trực tiếp research prototype.

### Quyết định nơi xử lý — phương án mặc định được đề xuất

Ưu tiên xử lý trên thiết bị nếu có thể chuyển model sang runtime Android được hỗ trợ và đáp ứng các cổng về kích thước, độ trễ, bộ nhớ và độ chính xác. Prototype GPU/Windows hiện tại chưa chứng minh model sẵn sàng chạy trên Android.

Nếu bắt buộc xử lý OCR trên server, phải coi việc tải ảnh lên là một luồng dữ liệu nhạy cảm mới: gọi qua MediCare API có xác thực, yêu cầu consent riêng cho mục đích tải ảnh trước khi upload, phân quyền theo hồ sơ sức khỏe, mã hóa đường truyền, lưu tạm có mã hóa trong thời gian ngắn, tự động xóa và không ghi ảnh gốc/văn bản OCR vào application log. Không tự ngầm chọn phương án này trong lúc tích hợp model.

## 4. Contract phía ứng dụng và quy tắc lập lịch

Giữ entity, relation, candidate từ drug catalog và điểm số model nội bộ trong research adapter. Adapter nên tạo bản nháp thuốc có phiên bản schema; với mỗi trường nhận dạng được, lưu:

- Giá trị trích xuất và văn bản gốc/bằng chứng trên đơn.
- Vị trí nguồn (dòng/box) nếu có.
- Trạng thái cần xem lại và cảnh báo.
- Phân biệt dữ kiện được kê trên đơn với cài đặt nhắc thuốc do người dùng chọn.

Quy tắc contract:

- Giữ nguyên văn bản gốc; không thay văn bản chưa chắc chắn bằng giá trị chuẩn hóa được đoán.
- Tần suất không xác định hoặc không được hỗ trợ phải giữ trạng thái chưa giải quyết và chặn tạo lịch. Không đổi thành DAILY hay CUSTOM.
- Không tự thêm liều, đường dùng, thời lượng hoặc giờ trong ngày.
- Cụm như “sáng/tối” có thể hỗ trợ đề xuất tần suất, nhưng giờ nhắc cụ thể phải do người dùng chọn, trừ khi đơn ghi rõ giờ.
- Giữ tổng số lượng cấp phát ở mức hiển thị/trích xuất, trừ khi entity medication của app được mở rộng để lưu trường này.
- Tính ngày kết thúc bao gồm ngày bắt đầu: ngày bắt đầu + số ngày dùng − 1.
- Chỉ tạo medication sau khi các trường bắt buộc đã được xem lại và kiểm tra hợp lệ. Tách tạo bản nháp OCR khỏi request tạo medication cuối cùng.
- Yêu cầu người dùng xác nhận rõ trước khi lưu; chỉ giữ lịch sử chỉnh sửa của người dùng ở mức an toàn cho audit, không lưu ảnh nguồn lâu hơn thời hạn lưu trữ đã được duyệt.
- Form RN cần ưu tiên date/time picker khi phù hợp và phân biệt “giờ được kê” với “giờ nhắc do người dùng chọn”.

## 5. Công việc cần làm và release gate

### Gate A — dữ liệu và đánh giá

- [ ] Ghi lại nguồn dataset, phiên bản, điều khoản áp dụng, phạm vi sử dụng được phép và trích dẫn bắt buộc. Giải quyết các ghi chú mâu thuẫn về quyền truy cập/provenance.
- [ ] Cố định train/validation/test split ở cấp prescription, không để cùng đơn thuốc xuất hiện ở nhiều split.
- [ ] Tạo hoặc thu thập annotation tham chiếu được rà soát độc lập cho các trường cần đánh giá; ghi lại năng lực người rà soát và cách adjudication.
- [ ] So sánh model ứng viên với ML Kit trên cùng ảnh, chính sách preprocessing và protocol đánh giá.
- [ ] Báo cáo CER/WER cho OCR; exact accuracy theo trường; precision/recall phát hiện medication; lỗi quan hệ thuốc–hướng dẫn; medication bị thiếu/thừa; hiệu chuẩn confidence hoặc tỷ lệ abstain/coverage; và phân tích lỗi trường quan trọng.
- [ ] Thống nhất ngưỡng định lượng với product owner và người rà soát có chuyên môn phù hợp về thuốc trước khi chạy đánh giá cuối trên test set đã khóa. Không đặt ngưỡng sau khi xem kết quả test.

### Gate B — app contract và an toàn

- [ ] Sửa validation khi lưu trong RN: chặn trường quan trọng chưa được xác nhận, chặn tần suất không hỗ trợ, thu thập đơn vị liều và time slot do người dùng chọn.
- [ ] Áp dụng phép tính ngày kết thúc inclusive và kiểm thử các tình huống biên về ngày/múi giờ.
- [ ] Thêm contract test cho mọi frequency enum được hỗ trợ, giá trị chưa rõ/không xác định, PRN, trường thiếu, request trùng/idempotency và chỉnh sửa một phần của người dùng.
- [ ] Xác minh OCR lỗi, ảnh chất lượng thấp, nhận dạng một phần hoặc thao tác hủy không bao giờ tạo/sửa lịch thuốc.
- [ ] Mặc định giữ AI/OCR tắt trên production bằng server-controlled release flag cho tới khi vượt qua các gate.

### Gate C — bảo mật, riêng tư và vận hành

- [ ] Đưa mọi xử lý inference phía server sau MediCare authentication và phân quyền health profile; loại bỏ truy cập trực tiếp đến research prototype.
- [ ] Yêu cầu consent rõ ràng cho nơi xử lý và mục đích đã chọn; ghi lại phiên bản/thời điểm consent và cho phép hủy trước khi upload.
- [ ] Giới hạn kích thước request/ảnh, kiểm tra MIME bằng nội dung thực, giới hạn tốc độ/quota, concurrency của worker, timeout, retry an toàn và idempotency.
- [ ] Dùng lưu trữ tạm có mã hóa và đảm bảo cleanup; che ảnh, raw text, token và nội dung thuốc khỏi log ứng dụng/báo cáo crash.
- [ ] Xác định retention/deletion, audit truy cập, quy trình sự cố, truy vết model/version, monitoring và rollback/kill switch.
- [ ] Rà soát quyền của bên thứ ba đối với model/dữ liệu cho đúng mục đích sử dụng sản phẩm trước production.

### Gate D — production readiness

- [ ] Đạt backend integration test và API contract test.
- [ ] Đạt RN test cho xem lại/chỉnh sửa/xác nhận, quyền truy cập, hủy, offline/error state và accessibility.
- [ ] Đo end-to-end latency, error rate, memory/CPU/GPU, kích thước upload (nếu chạy server-side) và chi phí vận hành trên thiết bị/hạ tầng mục tiêu.
- [ ] Hoàn tất pilot nội bộ giới hạn bằng dữ liệu được duyệt; rà soát toàn bộ lỗi trước khi mở rộng.
- [ ] Nhận sign-off từ product, security/privacy và người rà soát chuyên môn thuốc. Nếu thiếu bất kỳ sign-off hay ngưỡng bắt buộc nào, tiếp tục giữ trạng thái **NO-GO** cho production.

## 6. Kế hoạch triển khai theo giai đoạn

| Giai đoạn | Công việc | Điều kiện hoàn tất |
|---|---|---|
| 0. Contract và quyền dữ liệu | Làm rõ provenance/quyền model và dataset, chốt nơi xử lý, contract app và người phụ trách | Các quyết định và dữ liệu test được phép sử dụng đã được ghi lại |
| 1. Benchmark ngoại tuyến | So sánh model ứng viên với ML Kit trên test set cố định, được phép; không có traffic app/production | Có báo cáo tái lập được và ngưỡng đánh giá được duyệt |
| 2. Adapter an toàn | Viết adapter, sửa luồng RN xem lại/lập lịch, backend validation và test sau feature flag đang tắt | Contract test và safety test đạt |
| 3. Pilot non-production | Chạy luồng có xác thực bằng dữ liệu tổng hợp/đã khử định danh được duyệt; xác minh xóa dữ liệu và monitoring | Reviewer security/privacy và chuyên môn chấp nhận bằng chứng |
| 4. Quyết định production | Rà soát gate, chi phí vận hành, rollback và mức độ sẵn sàng hỗ trợ | Có phê duyệt go-live rõ ràng; nếu chưa thì tiếp tục giữ tắt |

## 7. Các quyết định đề xuất chờ chủ dự án phê duyệt

1. **Nơi xử lý:** ưu tiên on-device nếu khả thi về kỹ thuật; nếu không, cần phê duyệt riêng luồng tải ảnh lên server.
2. **Mức tự động hóa:** OCR chỉ đưa ra đề xuất; người dùng xác nhận dữ kiện thuốc và giờ nhắc; không tự tạo lịch.
3. **Release đầu tiên:** tiếp tục tắt trên production; bắt đầu bằng benchmark ngoại tuyến và dữ liệu tổng hợp/đã khử định danh.
4. **Cổng chất lượng:** thống nhất ngưỡng định lượng trước khi chạy test set cố định với reviewer có chuyên môn thuốc phù hợp.
5. **Quyền dữ liệu/model:** chưa dùng artifact có nguồn gốc từ dataset cho production cho tới khi phạm vi sử dụng và provenance được ghi nhận đầy đủ.

## 8. Tài liệu tham khảo

- [Contract OCR của ứng dụng trong repo nghiên cứu](https://github.com/ken1301/NCKH_Mediacare-/blob/9564318a33dc9cff825c192a9696f3b719926c1d/docs/09_APP_OCR_CONTRACT.md)
- [Research integration adapter](https://github.com/ken1301/NCKH_Mediacare-/blob/9564318a33dc9cff825c192a9696f3b719926c1d/src/integration/app-ocr-contract.mjs)
- [Schema medication plan](https://github.com/ken1301/NCKH_Mediacare-/blob/9564318a33dc9cff825c192a9696f3b719926c1d/schemas/medication_plan.schema.json)
- Source MediCare: \`apps/mobile-rn/src/api/ocr.ts\`, \`apps/mobile-rn/src/screens/OcrScreen.tsx\`, các OCR backend và medication create DTO/service.
