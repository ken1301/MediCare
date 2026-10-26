# Spike chuyển model OCR nghiên cứu sang Android

## Mục tiêu và ranh giới

Chuẩn bị kiểm chứng model nhận dạng VAIPe-P Rec64 trên thiết bị Android trước khi cân nhắc thay ML Kit. Đây là spike độc lập, chưa bật OCR/AI trong sản phẩm, không đổi màn hình, API, luồng xin consent hay dependency của app.

Model Rec64 là **recognizer**: nó nhận crop của một dòng chữ và trả logits/ký tự; nó không tự tìm vùng chữ trong cả ảnh toa. Muốn thay OCR đầu-cuối cần thêm detector tương thích và bước ghép dòng. Trong spike đầu tiên, chỉ xác minh export và nhận dạng crop, không tuyên bố đã thay thế ML Kit.

## Nguồn model đã ghim

- Repository nghiên cứu: `https://github.com/ken1301/NCKH_Mediacare-`
- Commit đã rà soát: `9564318a33dc9cff825c192a9696f3b719926c1d`
- Model: `dataset/processed/vaipe-ocr-crops/paddleocr/fine-tune-rec64/inference-best/`
- Tệp bắt buộc: `inference.json`, `inference.pdiparams`, `inference.yml`; cần thêm đúng character dictionary dùng khi train để giải mã CTC.
- Đầu vào khai báo của model: NCHW, `3x48x320` (chiều rộng có thể động theo export). Cần xác minh lại từ ONNX graph sau chuyển đổi.

Không đưa ảnh toa thuốc hoặc dữ liệu bệnh nhân vào spike. Chỉ dùng crop trong bộ kiểm thử nghiên cứu được phép sử dụng; không gửi ảnh hay văn bản OCR tới agent/dịch vụ ngoài.

## Trạng thái hiện tại (2026-10-26)

- Python 3.12.10 và ONNX Runtime 1.20.1 đã được dùng cho smoke CPU; PaddlePaddle/Paddle2ONNX chưa có trong môi trường hiện tại.
- Repo MediCare tại commit `a5ad928e9449a22ca76f6f9a1f911c4290e43a1a` đã lưu hai model ONNX bằng Git LFS và dictionary tại `artifacts/ocr/`.
- Smoke zero-tensor đã qua trên `CPUExecutionProvider`: Rec64 với input `[1,3,48,320]` trả `[1,40,178]`; model wide với input `[1,3,48,640]` trả `[1,80,178]`; output hữu hạn. Đây chỉ là graph-load/runtime smoke, không phải kiểm tra text accuracy, parity với Paddle, hay Android.
- Ứng dụng hiện vẫn chỉ tích hợp ML Kit. Chưa có ONNX Runtime Android, detector, routing/fallback giữa các engine, hoặc đo thiết bị. `minSdkVersion` vẫn là 24.
- Không có thiết bị ADB kết nối trong lần closeout. Không cài thêm package và không dùng ảnh toa bệnh nhân.
- Quyết định hiện tại là **NO-GO tích hợp** cho tới khi qua đủ các gate trong [báo cáo đóng phase](OCR_PHASE_CLOSEOUT.md). Báo cáo lịch sử có số liệu thử nghiệm, nhưng không xem đó là kết quả được tái lập trong lượt closeout này.

## Chạy export có kiểm soát

Sau khi có model, dictionary và môi trường chuyển đổi, chạy từ thư mục gốc MediCare:

```powershell
python scripts/ocr/convert_rec64_to_onnx.py `
  --model-dir "D:\path\to\fine-tune-rec64\inference-best" `
  --dictionary "D:\path\to\vaipe-character-dictionary.txt" `
  --output-dir "$env:TEMP\medicare-ocr-spike"
```

Script:

1. Kiểm tra đủ model files và dictionary.
2. Chỉ ghi ONNX/manifest vào output directory **ngoài repository**; không tự tải model hay cài package.
3. Gọi Paddle2ONNX với opset 17 (có thể đổi bằng `--opset-version` nếu converter/model yêu cầu).
4. Mở graph và chạy zero-tensor smoke bằng `CPUExecutionProvider` của ONNX Runtime.
5. Ghi SHA-256 đầu vào/đầu ra, cấu hình converter, input/output graph vào `vaipe_rec64.manifest.json`.

Zero-tensor smoke chỉ kiểm tra model load/chạy được, **không** chứng minh độ chính xác OCR hay tương đương Paddle. `--force` chỉ cho phép ghi đè hai output có tên cố định trong output directory.

## Cổng nghiệm thu trước khi tích hợp RN

1. **Export**: ONNX checker/converter thành công; graph load bằng ONNX Runtime CPU; không có op không hỗ trợ.
2. **Parity**: chạy cùng preprocessing, dictionary và decoder của nghiên cứu trên tập crop kiểm thử cố định; lưu CER/WER/exact-match, lỗi theo độ dài dòng, và so từng output Paddle với ONNX. Chưa đạt thì không tích hợp.
3. **Detector**: xác định model/giấy phép/version và chuyển detector riêng; kiểm thử end-to-end trên ảnh toa tổng hợp/được phép. Rec64 một mình không thể xử lý ảnh nguyên toa.
4. **Android**: đóng gói thử trong nhánh spike, giữ `minSdkVersion 24`, đo APK tăng thêm, peak memory, cold-start và p50/p95 latency trên thiết bị mục tiêu; xác minh không gửi ảnh ra mạng.
5. **Fallback/an toàn**: chỉ sau khi parity và thiết bị đạt mới đặt engine sau native OCR boundary; giữ ML Kit làm fallback, và không tự điền/lưu lịch thuốc nếu người dùng chưa rà soát.

## Tích hợp dự kiến sau khi spike pass

Giữ nguyên đầu vào/đầu ra hiện tại của `scanPrescriptionText(source): Promise<string | null>` trong vòng thay đổi đầu tiên. Thay implementation bên trong native Android sau picker/camera; không đổi `OcrScreen`, API phân tích hay backend trong spike này. Bản ONNX, dictionary, checksum và chính sách version phải được quản lý riêng; không commit model trước khi kiểm tra license, kích thước và cổng nghiệm thu.

Việc OCR ảnh đang chạy trên thiết bị không đồng nghĩa toàn bộ luồng là local: app hiện gửi **văn bản OCR** tới API phân tích sau khi người dùng đồng ý. Thay engine nhận dạng không được tự ý bỏ consent hoặc thay đổi luồng gửi dữ liệu đó.

Tham khảo chính thức: [PaddleOCR Android deployment](https://github.com/PaddlePaddle/PaddleOCR/blob/main/docs/version3.x/inference_deployment/cross_platform/android_deployment.md) và [ONNX Runtime Mobile](https://onnxruntime.ai/docs/get-started/with-mobile.html).
