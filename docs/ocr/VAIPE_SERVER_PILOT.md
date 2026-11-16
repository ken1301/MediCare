# Thử nghiệm VAIPe trên server

Cập nhật: 2026-11-02. Đây là tích hợp thử nghiệm có cờ bật riêng, không phải
triển khai production và không phải ONNX trên Android.

## Luồng hiện tại

```text
RN Android chọn camera/gallery
  -> người dùng đồng ý gửi ảnh
  -> ảnh JPEG đã xoay đúng hướng, cạnh lớn nhất <= 2048 px, <= 1 MiB
  -> POST /api/v1/ocr/image (JWT, consent, quota)
  -> POST /ai/ocr/image (internal service token)
  -> research scripts/ocr-single-image.py, checkpoint Rec64 hiện có
  -> văn bản để người dùng kiểm tra
  -> /ocr/parse -> AI provider trích xuất thông tin thuốc
  -> xác nhận tần suất, giờ uống, ngày bắt đầu, số ngày dùng
  -> tạo lịch thuốc trong đúng hồ sơ/gia đình đang chọn
```

ML Kit vẫn là lựa chọn mặc định. Khi VAIPe lỗi, app báo lỗi; không âm thầm
chuyển engine. Ảnh không được gửi cho AI provider: provider chỉ nhận văn bản
qua luồng parse hiện có, sau consent. Bộ ghép tên thuốc với catalog trong
repo nghiên cứu chưa được đưa vào luồng này.

## Chuẩn bị runtime

Repo nghiên cứu đã kiểm tra trên máy này: `D:\HocTap\Projects\NCKH-Medicare`,
revision `9564318`. Không sửa hoặc train lại repo đó.

AI service dùng môi trường Python nhẹ của MediCare; worker dùng Python của
repo nghiên cứu, có Paddle/PaddleOCR, OpenCV và Pillow. Cần giữ các thành phần:

- `scripts/ocr-single-image.py` với hàm `main` và lớp `TextDetection` được import.
- `runtime/PaddleOCR-src` và môi trường Python tương thích.
- `dataset/processed/vaipe-ocr-crops/paddleocr/fine-tune-rec64/inference-best`.
- Dictionary tại `dataset/processed/vaipe-ocr-crops/paddleocr/fine-tune/vaipe_vietnamese_dict.txt`.
- Detector đã cache tại `runtime/paddlex-cache/official_models/PP-OCRv5_mobile_det`.

Worker kiểm tra định dạng JPEG/PNG, số pixel tối đa 16 triệu và chạy trong
process riêng với timeout 90 giây. Chỉ một worker được nhận ảnh tại một thời
điểm cho mỗi process AI service; cấu hình pilot dùng một Uvicorn worker.
Ảnh/output tạm được xóa khi request kết thúc hoặc lỗi. Không log ảnh, text hay
stderr của model vào log dịch vụ. Không cache kết quả ảnh hoặc ghi ảnh vào DB.

CPU trên Paddle 3.3.1 Windows gặp lỗi PIR/oneDNN của detector. Adapter đặt
`enable_mkldnn=False` riêng cho detector khi chọn CPU, không sửa trọng số hoặc
source nghiên cứu. Đây là [tùy chọn chính thức của TextDetection](https://www.paddleocr.ai/latest/en/version3.x/module_usage/text_detection.html).

## Chạy thử model

Từ root MediCare, cài dependencies theo requirements hiện có rồi chạy ảnh tổng
hợp. Lệnh này không gọi AI provider, không dùng hồ sơ bệnh nhân và không lưu thuốc.

```powershell
py -3.12 -m venv apps/ai/.venv
apps/ai/.venv/Scripts/python.exe -m pip install -r apps/ai/requirements.txt
apps/ai/.venv/Scripts/python.exe scripts/ocr/smoke_vaipe_server.py --research-root D:/HocTap/Projects/NCKH-Medicare --python D:/HocTap/Projects/NCKH-Medicare/runtime/vaipe-paddle-gpu-venv/Scripts/python.exe --device cpu
```

`--diagnostics` chỉ dùng cho ảnh tổng hợp của script để xem lỗi môi trường;
endpoint thật luôn ẩn stderr. Không cần tải hoặc train lại model để chạy smoke.

## Bật pilot

Không thay cờ trong môi trường production. Backend profile `prod` vẫn cưỡng
chế tắt OCR. Không đổi profile của stack đang phục vụ dữ liệu để thử nghiệm;
dùng backend dev riêng với cấu hình DB/Redis/xác thực phù hợp.

Trong terminal chạy AI service, đặt internal token giống backend qua môi trường
cục bộ, không commit token. Thiết lập thêm:

```powershell
$env:OCR_ENABLED='true'
$env:VAIPE_ENABLED='true'
$env:VAIPE_RESEARCH_ROOT='D:/HocTap/Projects/NCKH-Medicare'
$env:VAIPE_PYTHON='D:/HocTap/Projects/NCKH-Medicare/runtime/vaipe-paddle-gpu-venv/Scripts/python.exe'
$env:VAIPE_DEVICE='cpu'
apps/ai/.venv/Scripts/python.exe -m uvicorn main:app --app-dir apps/ai --host 127.0.0.1 --port 8000
```

Backend dev cùng máy cần `APP_FEATURE_OCR_ENABLED=true`, `VAIPE_ENABLED=true`,
`AI_SERVICE_BASE_URL=http://127.0.0.1:8000`, và `AI_SERVICE_TOKEN` giống AI service.
Trích xuất thuốc còn cần cấu hình provider/key và chính sách retention hiện có;
nhận dạng ảnh VAIPe riêng không cần provider key. Một lần nhận dạng ảnh và một
lần parse văn bản là hai lần tính quota OCR.

Docker Compose đã nhận các biến mới nhưng image AI hiện tại **không chứa**
Paddle/checkpoint. Không đưa đường dẫn Windows hoặc Windows venv vào container
Linux. Pilot đầu tiên chạy AI service và backend dev trên host; triển khai
container cần đóng gói runtime/model Linux riêng, không chỉ bật cờ.

Trong terminal Metro, tại `apps/mobile-rn`:

```powershell
$env:RN_FEATURE_OCR_ENABLED='true'
$env:RN_FEATURE_VAIPE_SERVER_ENABLED='true'
npm.cmd start -- --reset-cache
```

Build/install lại Android để có native method `scanImage`. Babel đọc biến môi
trường lúc bundling; chỉ chỉnh `.env` không tự nạp các biến này. Với điện thoại
USB dùng cấu hình `adb reverse` của dự án để truy cập backend localhost.

Trong màn OCR, chọn **VAIPe trên máy chủ**, đồng ý gửi ảnh rồi chọn camera/gallery.
Kiểm tra văn bản trước khi phân tích; kiểm tra từng thuốc, chọn tần suất và giờ
uống, rồi xác nhận trước khi lưu. App không tự đoán giờ hoặc liều lượng bị thiếu.
Thuốc đã lưu bị khóa trên màn này; sửa tiếp trong màn lịch thuốc. Khi mất kết nối
và chưa biết request lưu đã commit hay chưa, app khóa thử lại và yêu cầu kiểm tra
lịch thuốc. Đây không phải cơ chế idempotency lưu thuốc xuyên phiên.

## Bằng chứng và giới hạn

- Compile Kotlin Android thành công; TypeScript và các test OCR/schedule pass.
- Test AI gồm xác thực route, giới hạn request kể cả chunked, worker timeout,
  khóa đồng thời, xóa file tạm và lỗi được ẩn chi tiết.
- Test backend kiểm tra cờ, consent, quota, request limit; chính sách production
  giữ nguyên. Xem kết quả chạy cụ thể trong báo cáo của phiên triển khai.
- Smoke CPU chạy model thật với ảnh tổng hợp `Paracetamol 500mg`, trả
  `ParacoetamgOl 500mg`: đường xử lý hoạt động nhưng **chưa đạt exact-match**.
  Không dùng smoke này để tuyên bố chất lượng nhận dạng hoặc chuẩn hóa thuốc.
- Chưa đo CER/WER lại; chưa dùng wide ONNX/router trong server pilot này.
- Chưa kiểm thử camera/gallery trên thiết bị thật, chưa chạy quy trình từ điện
  thoại qua provider tới DB. Chưa bật cờ thật, deploy hay thay môi trường người dùng.

Trước buổi demo cần kiểm tra trên điện thoại: camera, gallery, hủy chọn, từ chối
quyền, consent, ảnh xoay, chữ nhỏ/dòng dài, server lỗi, profile chỉ đọc, hồ sơ
gia đình, thiếu/trùng giờ, sửa kết quả và mất mạng khi lưu.
