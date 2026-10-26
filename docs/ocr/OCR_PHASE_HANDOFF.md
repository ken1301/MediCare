# HANDOFF — Phase OCR on-device cho MediCare RN

**Trạng thái (2026-10-26):** Đã đóng phase theo quyết định **NO-GO tích hợp**. Hai model ONNX có trong repo và đã qua smoke CPU; chưa đạt cổng dữ liệu/parity, detector-to-recognizer, Android/device, license và ngưỡng được duyệt. App vẫn dùng ML Kit; chưa có ONNX Runtime hay fallback giữa hai engine. Xem [báo cáo đóng phase](OCR_PHASE_CLOSEOUT.md).
**Người nhận:** Co-dev phụ trách phase OCR — tên chưa được chỉ định.
**Product approver:** Chủ dự án MediCare.
**Phạm vi repo:** `apps/mobile-rn` và các tài liệu/script OCR liên quan.
**Ngày lập handoff:** 2026-10-23.

## 1. Mục tiêu bàn giao

Co-dev tiếp quản toàn bộ phase từ kiểm chứng model nghiên cứu đến quyết định go/no-go và, chỉ khi đạt các cổng chất lượng, tích hợp vào MediCare RN Android. Hướng đã thống nhất cho spike là chạy OCR trên thiết bị, giữ ML Kit làm fallback trong giai đoạn chuyển tiếp. Đây **không** phải chấp thuận bật OCR/AI trong bản phát hành hoặc thay đổi luồng xử lý y tế.

Phase được xem là hoàn tất khi có một trong hai kết quả có bằng chứng:

1. Tích hợp model đạt các cổng parity, an toàn, quyền riêng tư và hiệu năng; hoặc
2. Kết luận no-go có báo cáo tái lập được, nguyên nhân rõ và đề xuất bước tiếp theo.

Không coi việc “export ra được file ONNX” là hoàn thành phase.

## 2. Bối cảnh sản phẩm và ranh giới

- MediCare là ứng dụng React Native Android; mục tiêu hiện tại là hoàn thiện đồ án/local trước, chưa triển khai OCR lên production.
- Dữ liệu mục tiêu về sau có thể là hồ sơ sức khỏe thật. Trong phase này chỉ dùng dữ liệu nghiên cứu được phép, ảnh tổng hợp hoặc dữ liệu đã được phê duyệt; không dùng ảnh toa bệnh nhân thật.
- Việc nhận dạng ảnh cần chạy cục bộ. Không tải ảnh/toa thuốc lên cloud và không gửi ảnh hoặc văn bản OCR cho agent/dịch vụ ngoài.
- Hiện luồng app có thể gửi **văn bản OCR** tới API phân tích sau khi người dùng đồng ý. Không bỏ consent, không tự bật AI/backend parse và không đổi contract này trong spike chuyển engine.
- Kết quả cần tiếp tục được người dùng xem lại/chỉnh sửa trước khi lưu lịch thuốc. Không đưa ra chẩn đoán, khuyến nghị điều trị hay tự động quyết định lịch dùng thuốc.
- Giao diện và trải nghiệm hiện tại không nằm trong phạm vi redesign của phase này.

## 3. Hiện trạng đã xác minh

### App

- [ocrScanner.ts](../../apps/mobile-rn/src/native/ocrScanner.ts): bridge JS gọi `NativeModules.MedicareOcrScanner.scan('camera' | 'gallery')`; kết quả là `string | null`, text được trim.
- [MedicareOcrModule.kt](../../apps/mobile-rn/android/app/src/main/java/com/com.example.medicare.rn/MedicareOcrModule.kt): Kotlin module sở hữu camera/gallery picker, nhận URI ảnh, chạy ML Kit và dọn camera file tạm. Cùng module còn có `pickDocument` cho luồng chọn tài liệu khác; không làm hỏng nhánh này.
- [MedicareOcrPackage.kt](../../apps/mobile-rn/android/app/src/main/java/com/com.example.medicare.rn/MedicareOcrPackage.kt): đăng ký native module.
- [app/build.gradle](../../apps/mobile-rn/android/app/build.gradle): đang có `play-services-mlkit-text-recognition:19.0.1`; chưa có ONNX Runtime.
- [OcrScreen.tsx](../../apps/mobile-rn/src/screens/OcrScreen.tsx): nhận text thuần, cho người dùng kiểm tra/chỉnh sửa và chỉ gọi parse khi đã đồng ý. Không đổi giao diện/API/lưu thuốc khi chỉ làm chuyển engine.
- [ocrScanner.test.ts](../../apps/mobile-rn/__tests__/ocrScanner.test.ts): đã có test cho từ chối/cấp quyền camera, trim kết quả, hủy camera, và gallery không đòi camera permission. Chưa test Kotlin engine/fallback thực tế.
- `minSdkVersion` hiện là **24** tại `apps/mobile-rn/android/build.gradle`.

### Model nghiên cứu

- Repo: `https://github.com/ken1301/NCKH_Mediacare-`
- Revision đã rà soát: `9564318a33dc9cff825c192a9696f3b719926c1d`
- Candidate: `dataset/processed/vaipe-ocr-crops/paddleocr/fine-tune-rec64/inference-best/`
- Có `inference.json`, `inference.pdiparams`, `inference.yml`; cần đúng character dictionary đã dùng để train/giải mã.
- Đây là **recognizer-only**, đầu vào crop một dòng (khai báo khoảng `NCHW 3x48x320`, cần xác minh từ graph/config khi export). Model không tự tìm dòng chữ trong toàn ảnh toa.
- Vì vậy muốn loại ML Kit khỏi pipeline cần thêm detector tương thích và ghép dòng. Có thể dùng pipeline hybrid để so sánh từng bước, nhưng phải ghi rõ hybrid chưa phải thay ML Kit hoàn toàn.
- Báo cáo đánh giá ở revision này trước đây ghi nhận kết quả tốt hơn trên tập dòng ngắn và suy giảm rõ trên tập đầy đủ/chuỗi dài. Co-dev phải đọc lại `rec64_test_evaluation.json` ở đúng commit và tái lập số liệu trước khi dùng làm căn cứ. Không diễn giải điểm benchmark nghiên cứu thành độ an toàn khi lập lịch thuốc.

### Bộ spike hiện có

- [ON_DEVICE_OCR_CONVERSION_SPIKE.md](ON_DEVICE_OCR_CONVERSION_SPIKE.md): quy trình export, privacy boundary, cổng nghiệm thu và command mẫu.
- [convert_rec64_to_onnx.py](../../scripts/ocr/convert_rec64_to_onnx.py): yêu cầu model/dictionary/output-dir rõ ràng; không cài package/tải model; chặn output nằm trong repo; chạy ONNX Runtime CPU zero-tensor smoke; ghi SHA-256 manifest.
- Xác minh ngày 2026-10-26: Python 3.12.10 và ONNX Runtime 1.20.1 có sẵn; PaddlePaddle/Paddle2ONNX không được cài trong môi trường hiện tại.
- Repo hiện có `artifacts/ocr/vaipe_rec64.onnx`, `artifacts/ocr/vaipe_rec64_wide.onnx` và dictionary. Cả hai graph load/chạy zero-tensor trên ONNX Runtime CPU; việc export từ Paddle checkpoint chưa được tái lập ở lượt này.
- Chưa tích hợp ONNX Runtime vào Android và chưa đo trên thiết bị. `adb devices -l` không có thiết bị tại thời điểm closeout.
- Chưa có crop images/detector corpus và patch `wide_rec` trong các repo đã ghim; provenance/license của model/dữ liệu chưa được xác nhận. Chi tiết và lệnh kiểm tra ở [báo cáo đóng phase](OCR_PHASE_CLOSEOUT.md).

Paddle2ONNX chính thức nhận cặp `.json` + `.pdiparams`, nhưng đó không đảm bảo graph PIR cụ thể của VAIPe-P chuyển đổi/chạy đúng. Mẫu Android PaddleOCR hiện yêu cầu `minSdk 26` trong khi MediCare là 24; không đưa nguyên SDK mẫu vào app hoặc nâng minSdk nếu chưa có phê duyệt. Tham khảo [Paddle2ONNX](https://github.com/PaddlePaddle/Paddle2ONNX/blob/develop/README_en.md), [PaddleOCR Android](https://github.com/PaddlePaddle/PaddleOCR/blob/main/docs/version3.x/inference_deployment/cross_platform/android_deployment.md), và [ONNX Runtime Mobile](https://onnxruntime.ai/docs/get-started/with-mobile.html).

## 4. Kế hoạch công việc và cổng nghiệm thu

| Gói việc | Việc cần làm | Điều kiện qua cổng |
|---|---|---|
| A. Nguồn và môi trường | Lấy đúng model, config, dictionary từ commit đã ghim; xác minh license/provenance; dựng Python venv riêng ngoài repo; lock phiên bản toolchain sau khi chọn được bộ chạy được | Có checksum nguồn, phiên bản Python/Paddle/Paddle2ONNX/ONNX/ORT/NumPy và lệnh dựng lại; không đưa dataset ảnh vào app |
| B. Export + CPU smoke | Chạy script spike, kiểm tra ONNX graph/input/output/opset và tải/chạy bằng ORT CPU | Export thành công, graph load và inference không lỗi; artifact + manifest chỉ ở thư mục spike ngoài repo |
| C. Numerical/text parity | Dùng chính preprocessing, resize/normalize, dictionary và CTC decoder của nghiên cứu; so Paddle với ONNX trên tập crop kiểm thử cố định | Có báo cáo CER/WER/exact-match và token thuốc/liều lượng; chốt ngưỡng với chủ dự án **trước** khi kết luận pass; phân tích riêng dòng dài, tiếng Việt và lỗi nghiêm trọng |
| D. Detector/end-to-end | Chọn và kiểm chứng detector có license phù hợp; đánh giá detector riêng và pipeline detector→crop→recognizer→order/merge | Không tuyên bố thay ML Kit đầy đủ nếu chỉ kiểm tra Rec64 hoặc pipeline còn dùng ML Kit detector |
| E. Android spike | Tạo nhánh/spike nhỏ; đánh giá ONNX Runtime trực tiếp so với SDK; giữ `minSdk 24`; giữ ML Kit khả dụng để fallback | Build/install thành công trên target Android; offline inference; test camera/gallery/cancel/error/rapid requests/cleanup; `pickDocument` vẫn hoạt động |
| F. Gắn vào app | Chỉ sau các cổng trước: đặt engine sau native OCR boundary; giữ module name/method/input/output/error semantics, consent, editable text và màn hình | Regression Jest + Android tests pass; explicit fallback triggers; không log OCR text; không đổi UI/API/nghiệp vụ medication |
| G. Device & release decision | Đo cold/warm latency p50/p95, peak memory, APK delta, offline, và so baseline ML Kit; ghi model checksum/build | Có report trên thiết bị mục tiêu; chủ dự án phê duyệt ngưỡng và quyết định bật/tắt; OCR/AI vẫn tắt nếu chưa phê duyệt |

**Ngưỡng định lượng chưa được chốt.** Co-dev cần đề xuất ngưỡng cùng lý do và xin product approver duyệt trước khi dùng làm tiêu chí pass/fail; không tự bịa ngưỡng hoặc tự nâng `minSdk`.

## 5. Contract cần bảo toàn khi tích hợp

- Giữ `MedicareOcrScanner.scan(source)` và bridge JS `Promise<string | null>` cho vòng tích hợp đầu.
- Giữ `camera` / `gallery`, quyền camera, hành vi cancel=`null`, error mapping, trạng thái in-flight và dọn file tạm.
- Không sửa `pickDocument`/luồng eKYC ngoài phạm vi OCR.
- Giữ ML Kit là fallback; quy định rõ điều kiện fallback (không load model, inference error, kết quả rỗng/không hợp lệ) và test từng nhánh. Nếu cả hai engine lỗi, trả lỗi rõ, không trả text cũ.
- Không ghi text, ảnh, tên thuốc hoặc liều lượng vào log/analytics.
- Không đổi `OcrScreen`, consent, `/ocr/parse`, hoặc cách tạo medication trong PR chỉ nhằm thay engine.

## 6. Quy tắc làm việc trên checkout

Checkout hiện có nhiều thay đổi RN/BE/infra chưa liên quan OCR, cả tracked lẫn untracked; không được reset, checkout, dọn, hoặc stage toàn bộ workspace. Trước khi làm:

1. Chạy `git status --short` và ghi nhận thay đổi có sẵn.
2. Chỉ sửa file OCR nằm trong allowlist; kiểm tra diff theo từng file.
3. Không dùng `git add -A` hoặc commit/push thay đổi ngoài OCR. Việc commit/push cần chủ dự án quyết định riêng.
4. Nếu dùng Antigravity, tuân thủ workflow bắt buộc trong `AGENTS.md`; không gửi ảnh/dữ liệu y tế thật.

Lệnh baseline hiện có:

```powershell
cd apps/mobile-rn
npm test -- --runInBand __tests__/ocrScanner.test.ts
```

Lệnh kiểm tra bộ chuyển đổi từ repo root:

```powershell
python scripts/ocr/convert_rec64_to_onnx.py --help
```

Sau khi có model và môi trường riêng, dùng command đầy đủ trong [ON_DEVICE_OCR_CONVERSION_SPIKE.md](ON_DEVICE_OCR_CONVERSION_SPIKE.md). Không output model vào `apps/mobile-rn/android/app/src/main/assets` trước khi tất cả cổng được duyệt.

## 7. Rủi ro và quyết định cần xin

| ID | Rủi ro/điểm chưa quyết | Cách xử lý / người quyết |
|---|---|---|
| R1 | Model Rec64 là recognizer, thiếu detector để thay OCR toàn ảnh | Co-dev đánh giá detector/research license; product approver duyệt phạm vi model |
| R2 | Export PIR có thể lỗi operator hoặc chạy lệch số học | Giữ model gốc; thử opset/toolchain cô lập; báo cáo no-go nếu không đạt parity |
| R3 | Kết quả nghiên cứu trên dòng dài có thể yếu | Tái lập metrics trên đúng commit; đề xuất ngưỡng và corpus đại diện trước tích hợp |
| R4 | SDK PaddleOCR mẫu yêu cầu minSdk26 so với app minSdk24 | Ưu tiên thử ORT trực tiếp; mọi thay đổi minSdk cần product approver duyệt |
| R5 | Runtime/model tăng APK, RAM, latency | Đo trên điện thoại mục tiêu trước khi chọn phương án đóng gói |
| R6 | Bật OCR có thể dẫn đến dữ liệu y tế đi vào AI/backend | Giữ feature gate/consent; không bật sản phẩm hoặc bỏ consent trong phase kỹ thuật |
| D1 | Ngưỡng CER/WER/token safety/performance | Co-dev đề xuất; chủ dự án phê duyệt trước acceptance |
| D2 | Model/detector license và quyền phân phối trong APK | Co-dev xác minh nguồn/license; chủ dự án duyệt trước commit/package |
| D3 | Có bật OCR sau khi tích hợp hay không | Chủ dự án quyết định riêng; pass kỹ thuật không đồng nghĩa được bật |

## 8. Prompt nhận việc cho co-dev

> Tiếp quản toàn bộ phase OCR on-device của MediCare RN theo `docs/ocr/OCR_PHASE_HANDOFF.md`. Trước tiên đọc handoff và spike doc, xác minh `git status` để bảo toàn thay đổi đang có. Bắt đầu bằng dựng môi trường chuyển đổi cô lập và kiểm chứng model VAIPe-P Rec64 tại commit đã ghim; chưa sửa app/Gradle, chưa bật feature và chưa dùng dữ liệu bệnh nhân. Sau đó thực hiện các cổng parity, detector/end-to-end, Android fallback và đo thiết bị theo thứ tự. Chỉ tích hợp trong allowlist OCR sau khi có bằng chứng đạt cổng và được duyệt ngưỡng; nếu không đạt thì trả no-go report tái lập được. Không stage/commit/push ngoài phạm vi OCR.
