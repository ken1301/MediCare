# Báo cáo đóng phase OCR on-device

> Cập nhật 2026-11-02: đã thêm [pilot VAIPe trên server](VAIPE_SERVER_PILOT.md)
> và sửa luồng xác nhận/lưu thuốc RN. Phần dưới là kết luận lịch sử cho
> **on-device**, không phải trạng thái của pilot server mới. ONNX Android vẫn
> chưa tích hợp; tất cả cờ OCR tiếp tục mặc định tắt.

**Ngày đánh giá:** 2026-10-26  
**Repo ứng dụng:** `ken1301/MediCare`, commit `a5ad928e9449a22ca76f6f9a1f911c4290e43a1a`  
**Nguồn nghiên cứu đã ghim:** `ken1301/NCKH_Mediacare-`, commit `9564318a33dc9cff825c192a9696f3b719926c1d`  
**Kết luận phase:** **ĐÓNG VỚI NO-GO TÍCH HỢP**  
**Phạm vi:** chuyển hướng nhận dạng toa thuốc sang model nghiên cứu chạy on-device trong MediCare RN Android.

## Quyết định

Phase OCR này được đóng theo nhánh NO-GO mà handoff cho phép. Đây là kết luận rằng **chưa đủ bằng chứng để tích hợp model vào app**, không phải kết luận rằng model nghiên cứu không có giá trị.

Giữ nguyên luồng hiện tại: Android dùng ML Kit; chưa thêm ONNX Runtime, chưa thay đổi UI/API/luồng lưu thuốc và chưa bật pipeline model nghiên cứu. Hiện chưa có triển khai fallback kép; ML Kit là engine đang hoạt động duy nhất.

Kết quả OCR vẫn phải được người dùng xem và chỉnh trước khi lưu lịch thuốc. Smoke model hoặc benchmark nghiên cứu không được hiểu là xác minh y khoa hay đảm bảo liều dùng.

## Bằng chứng đã xác minh

### Model ONNX

Hai artifact nằm trong `artifacts/ocr/` và được quản lý bằng Git LFS. Đã tải về thư mục tạm ngoài repo và chạy bằng ONNX Runtime CPU:

| Artifact | Kích thước | SHA-256 | Input smoke | Output | Kết quả |
|---|---:|---|---|---|---|
| `vaipe_rec64.onnx` | 7,739,195 bytes | `8d1834dede5eaa09c7b318e14dd3485ec321d1ad67d0d7c83fec92fa08bc9f17` | `[1,3,48,320]` | `[1,40,178]` | graph load, output hữu hạn |
| `vaipe_rec64_wide.onnx` | 7,739,195 bytes | `0de343cba6710b94de38ace1cbd90453f63e5f0764507887c3f7a9783be8a9a1` | `[1,3,48,640]` | `[1,80,178]` | graph load, output hữu hạn |

Môi trường smoke: Python 3.12.10, ONNX Runtime 1.20.1, `CPUExecutionProvider`. Hai input có chiều rộng động trong graph. Kết quả này **không** xác minh nội dung chữ, độ chính xác, parity với Paddle hoặc khả năng chạy Android.

Lệnh tái chạy từ root MediCare trên máy đã có Python, NumPy và ONNX Runtime:

```powershell
git lfs pull --include="artifacts/ocr/*.onnx"
@'
from pathlib import Path
import hashlib
import numpy as np
import onnxruntime as ort

for filename, width in [
    ("vaipe_rec64.onnx", 320),
    ("vaipe_rec64_wide.onnx", 640),
]:
    path = Path("artifacts/ocr") / filename
    session = ort.InferenceSession(str(path), providers=["CPUExecutionProvider"])
    input_info = session.get_inputs()[0]
    result = session.run(
        None,
        {input_info.name: np.zeros((1, 3, 48, width), dtype=np.float32)},
    )[0]
    print(
        filename,
        "sha256=" + hashlib.sha256(path.read_bytes()).hexdigest(),
        "input_width=" + str(width),
        "output_shape=" + str(list(result.shape)),
        "finite=" + str(bool(np.isfinite(result).all())),
    )
'@ | python -
```

### Ứng dụng hiện tại

- `apps/mobile-rn/android/app/build.gradle` chỉ khai báo `play-services-mlkit-text-recognition:19.0.1`; chưa có dependency ONNX Runtime.
- `MedicareOcrModule.kt` gọi ML Kit trực tiếp. `ocrScanner.ts` giữ contract `Promise<string | null>`.
- Android `minSdkVersion` là 24.
- Không có thiết bị trong kết quả `adb devices -l` khi kiểm tra closeout.
- Test JS hiện có được chạy ở lượt kiểm tra phase trước: `ocrScanner.test.ts` pass 1 suite / 4 tests. Test mock native bridge, không kiểm tra Kotlin/ML Kit/ONNX trên thiết bị.
- `python scripts/ocr/convert_rec64_to_onnx.py --help` pass; đây chỉ là kiểm tra CLI, không tái chạy conversion.

## Vì sao chưa tích hợp

1. **Recognizer không xử lý ảnh toa nguyên trang.** Rec64 nhận crop một dòng; pipeline đầy đủ vẫn cần detector, crop, sắp xếp/ghép dòng và cách xử lý dòng dài.
2. **Không tái lập được chất lượng text từ repo hiện có.** Repo nghiên cứu có manifest, cấu hình, checkpoint và báo cáo, nhưng các thư mục ảnh cần để chạy các manifest/evaluator không có trong cây đã ghim. `dataset/public_train` không tồn tại tại revision đó. Vì vậy các số liệu trong [báo cáo spike lịch sử](OCR_SPIKE_NO_GO_REPORT.md) được giữ làm thông tin lịch sử, không được coi là đã tái xác nhận.
3. **Model wide chưa tái lập được quy trình huấn luyện.** Báo cáo yêu cầu patch PaddleOCR `wide_rec`, nhưng patch và revision nguồn đã sửa không được pin/commit trong các repo hiện có. YAML một mình không đủ để dựng lại đúng model.
4. **Provenance/license chưa đạt.** GitHub trả `license: null` cho repo nghiên cứu; chưa có quyết định hoặc hồ sơ quyền phân phối model, dictionary, detector và dữ liệu trong ứng dụng.
5. **Chưa có tiêu chí chất lượng được chủ dự án duyệt.** Chưa phê duyệt ngưỡng cho CER/WER, exact-match, trường thuốc/liều lượng và hiệu năng. Không tự suy ra ngưỡng pass từ benchmark nghiên cứu.
6. **Chưa có kiểm chứng Android.** Không có thiết bị ADB trong lượt này; chưa tích hợp/build ONNX Runtime Android, đo latency/RAM/APK delta, kiểm tra offline, preprocessing, camera/gallery/cancel/error, hoặc fallback.
7. **Chưa đạt cổng tích hợp sản phẩm.** Chưa xác minh không rò rỉ OCR text vào log/analytics, và chưa chạy regression app với engine mới. Không được bỏ consent hay bước người dùng review/edit.

## Trạng thái acceptance gates

| Gate | Trạng thái | Bằng chứng / điều còn thiếu |
|---|---|---|
| A. Nguồn, license, toolchain | **BLOCKED** | Model ONNX có checksum; license/provenance đầy đủ, ảnh dữ liệu, patch wide và lock toolchain chưa đủ. |
| B. Export và CPU runtime | **PARTIAL PASS** | Hai graph load và chạy zero-tensor trên CPU; chưa tái lập conversion từ Paddle source/checkpoint. |
| C. Parity và chất lượng crop | **BLOCKED** | Chưa có ảnh crop sẵn dùng để chạy lại; chưa so Paddle/ONNX trên cùng tập và chưa được duyệt ngưỡng. |
| D. Detector → recognizer → ghép dòng | **BLOCKED** | Thiếu ảnh/checkpoint detector và kết quả routing/long-line có thể tái lập. |
| E. Android runtime/device | **BLOCKED** | Chưa có ONNX Runtime Android integration, thiết bị đo và kết quả latency/RAM/APK/offline. |
| F. Tích hợp vào MediCare RN | **NOT STARTED** | Cố ý giữ app nguyên trạng vì các gate trước chưa đạt. |
| G. Quyết định phát hành | **NO-GO** | Chưa có phê duyệt ngưỡng, provenance/license và device evidence. |

## Điều kiện mở lại phase tích hợp

1. Cung cấp hoặc xác định nguồn ảnh/corpus test được phép dùng, cùng manifest/split/hash và license/quyền sử dụng rõ ràng. Không dùng ảnh toa bệnh nhân thật trong spike.
2. Lưu patch PaddleOCR `wide_rec` và pin revision nguồn/toolchain để người khác dựng lại được; hoặc bỏ model wide khỏi phạm vi.
3. Tái lập export, crop-level Paddle↔ONNX parity và detector-to-recognizer/routing trên tập cố định; lưu command, checksum, output machine-readable và phân tích lỗi nhãn thuốc/liều/tần suất.
4. Chủ dự án duyệt ngưỡng acceptance trước khi chạy vòng pass/fail.
5. Có Android device mục tiêu; tích hợp ONNX Runtime Android sau native boundary trong branch spike, giữ `minSdk 24`, đo offline inference, preprocessing parity, p50/p95 latency, peak RAM, APK delta và luồng lỗi.
6. Chỉ sau khi các gate trên pass mới đề xuất tích hợp/fallback; giữ ML Kit hoạt động tới khi có quyết định riêng. Không tự bật tính năng.
7. Giữ consent và bắt buộc người dùng rà soát/chỉnh nội dung trước khi lưu; không tự tạo quyết định điều trị/lịch thuốc.

## Phạm vi thay đổi của closeout

- Chỉ cập nhật tài liệu OCR để đồng bộ trạng thái, không sửa app, API, Gradle, model, dữ liệu hay cấu hình release.
- Không cài package, không dùng ảnh/toa bệnh nhân, không chạy deployment.
- Không sửa hoặc stage các thay đổi ngoài scope đang có trong checkout local.

