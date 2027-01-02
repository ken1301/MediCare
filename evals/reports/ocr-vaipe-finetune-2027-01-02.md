# Huấn luyện tiếp mô hình OCR của nhóm, 2027-01-02

> Bản hiện dùng là **vòng 3**, xem mục cuối. Các mục trước đó ghi kết quả của vòng 1 và 2.

Tiếp theo `ocr-vaipe-routing-2027-01-02.md`. Đo ngoài app; app vẫn dùng ML Kit. ML Kit chạy trên emulator, mô hình của nhóm chạy trên máy tính.

## Cách làm

- Xuất phát từ `vaipe_rec64.onnx`, đổi sang PyTorch (lệch tối đa 0,000004), học trên RTX 4050 Laptop. Kích thước vẫn 7,7 MB.
- Dữ liệu: 28.777 dòng của 821 đơn trong tập học VAIPE-P, không đơn nào thuộc tập kiểm định hay tập test. Khoảng 28% mẫu là dòng chữ tự tạo.
- Đọc dòng theo đúng tỉ lệ ngang/cao, không ép về 320 hay 640 px. Một mô hình thay cho cặp thường/wide.
- **Vòng 1:** 16.000 bước, lấy bản ở bước 12.000 theo tập kiểm định.
- **Vòng 2:** 6.000 bước. 1.447 dòng học là ô bị che xám nhưng nhãn ghi dãy số, nên mô hình bịa ra chữ ở ô trống. Nhãn các ô này được đổi thành "không có chữ".
- **Nắn thẳng từng dòng** theo bốn góc của bộ phát hiện chữ, không lề.

Ô bị che trên tập kiểm định (308 ô) mà mô hình vẫn đọc ra chữ: vòng 1 là 308, vòng 2 là 0.

## Tập test VAIPE-P, cả trang (176 đơn)

| Chỉ số | Trước khi học thêm | Bản khóa | ML Kit | Bản khóa trừ ML Kit, KTC 95% |
| --- | --- | --- | --- | --- |
| Tên thuốc nguyên vẹn | 85,68% | **100%** | 68,97% | +26,7 đến +35,1 điểm |
| Cách dùng nguyên vẹn | 89,20% | **99,84%** | 78,56% | +17,3 đến +25,6 điểm |
| Số lượng nguyên vẹn | 100% | **100%** | 86,87% | +9,9 đến +16,7 điểm |
| Từ: F1 | 78,85% | **92,77%** | 82,76% | +9,6 đến +10,4 điểm |

Tập test được chấm hai lần trong lượt này: sau vòng 1 (F1 92,17%) và ở bản khóa. Lỗi ô che xám được nhận ra khi xem dòng sai của tập test sau vòng 1; các thiết lập thì chọn trên tập kiểm định.

**Không nên đọc số này là "đúng 100% ngoài thực tế".** 400/419 dòng tên thuốc của tập test có nội dung trùng với tập học. Dòng chưa từng thấy đúng 75,46%, tính cả các ô bị che không thể đọc.

## Ngoài VAIPE-P

Chấm bằng bộ tách đơn của app. "Đúng cả ba" là đúng tên, liều và số lần. Ảnh do máy dựng; bản "chụp" có nghiêng, mờ, bóng và nhiễu.

**Bộ 30 đơn giả (48 thuốc), đã dùng để chọn cách nắn dòng nên không còn khách quan:**

| Đúng cả ba | Mô hình cũ | Bản khóa | ML Kit |
| --- | --- | --- | --- |
| Ảnh rõ | 6,2% | 91,7% | 81,2% |
| Ảnh chụp | 4,2% | 83,3% | 77,1% |

**Bộ 40 đơn mới (86 thuốc), chỉ chấm sau khi khóa.** Phông và tên thuốc không có khi học.

| Chỉ số | Ảnh rõ: nhóm | Ảnh rõ: ML Kit | Ảnh chụp: nhóm | Ảnh chụp: ML Kit |
| --- | --- | --- | --- | --- |
| Tên thuốc, sau khi tách đơn | 90,7% | 88,4% | 54,7% | 59,3% |
| Tên thuốc có đúng trong văn bản | 67,4% | 68,6% | 55,8% | **66,3%** |
| Liều | 98,8% | 96,5% | 69,8% | 64,0% |
| Số lần | 97,7% | 93,0% | 70,9% | 64,0% |
| Đúng cả ba | 88,4% | 81,4% | 53,5% | 53,5% |
| Từ: F1 | 90,7% | 89,4% | 85,5% | 82,5% |

Sau khi tách đơn, chênh lệch về tên, liều, số lần đều có khoảng tin cậy 95% chứa 0: chưa phân được hơn kém. Riêng tên thuốc có đúng trong văn bản ở ảnh chụp, mô hình của nhóm **kém ML Kit** (−20 đến −2 điểm). Lỗi hay gặp là rơi chữ trong tên lạ ("Duspatalin" thành "Duspatain"). Văn bản gốc qua bộ tách đơn đạt 100%, nên phần sai là do đọc ảnh.

## Đối chiếu điều kiện thay ML Kit

1. Tên thuốc và cách dùng hơn ML Kit trên VAIPE-P: **đạt**.
2. F1 cả trang không thấp hơn: **đạt**.
3. Ngoài VAIPE-P không kém ML Kit: **chưa đạt**. Liều và số lần không kém, nhưng tên thuốc lạ trên ảnh chụp còn kém.

Còn thiếu: thời gian chạy trên Android, và ảnh chụp bằng camera thật.

# Vòng 3: tên thuốc lạ và ảnh chụp

## Sửa lại nhận định ở trên

Lỗi tên thuốc nhiều nhất của bản vòng 2 là đọc số `0` thành chữ `o` ("400mg" thành "4oomg"), không phải rơi chữ. Một số phông của bộ 40 đơn dùng kiểu số cổ, số 0 thấp bằng chữ o. Bộ tách đơn của app đã tự sửa lỗi này, nên chỉ số "tên có đúng trong văn bản" phạt nặng hơn thực tế. Từ đây ghi thêm chỉ số sau khi đổi `o` thành `0` như app.

## Cách làm

- Học tiếp từ bản khóa vòng 2, 10.000 bước, lr 1,5e-4. Một nửa mẫu là dòng tự tạo: tên thuốc ghép từ âm tiết, thêm phông số cổ, dòng giả ảnh chụp (mờ, lệch sáng, nghiêng nhẹ, nhiễu).
- Chọn bản ở bước 4.000 theo điểm gộp của tập kiểm định VAIPE-P và bộ 40 đơn cũ. Bộ 40 đơn từ đây là bộ dùng để chọn, không còn khách quan. Trên bộ này, tên thuốc ở ảnh chụp tăng từ 82,6% lên 95,3%.
- Bộ kiểm tra mới, 80 đơn giả với 164 thuốc, dựng trước khi học và chỉ chấm sau khi khóa. Tên thuốc không có trong dữ liệu học và bị cấm khi sinh chữ. 8 phông không dùng khi học.

## Bộ 80 đơn mới

Trong ngoặc là khoảng tin cậy 95% của vòng 3 trừ ML Kit, tính theo điểm phần trăm.

| Chỉ số | Ảnh rõ: vòng 2 | Ảnh rõ: vòng 3 | Ảnh rõ: ML Kit | Ảnh chụp: vòng 2 | Ảnh chụp: vòng 3 | Ảnh chụp: ML Kit |
| --- | --- | --- | --- | --- | --- | --- |
| Tên đúng trong văn bản | 74,4% | 95,1% (+6..+21) | 82,3% | 70,1% | 91,5% (+5..+20) | 79,9% |
| Như trên, đã đổi o thành 0 | 92,1% | 95,7% (−4..+3) | 96,3% | 87,8% | 93,3% (−2..+5) | 92,1% |
| Tên, sau khi tách đơn | 84,1% | 95,1% (−2..+9) | 92,1% | 65,9% | 75,6% (−5..+4) | 76,2% |
| Liều | 96,3% | 100% (+3..+13) | 92,1% | 84,8% | 87,2% (+5..+17) | 76,2% |
| Số lần | 96,3% | 100% (+5..+16) | 90,2% | 83,5% | 87,2% (+2..+11) | 81,1% |
| Đúng cả ba | 84,1% | **95,1%** (+7..+21) | 81,1% | 64,0% | **74,4%** (+2..+15) | 65,9% |
| Từ: F1 | 92,0% | 95,0% | 89,8% | 87,9% | 91,1% | 82,3% |

Về riêng tên thuốc, hai bên chưa phân được hơn kém.

## Bộ 30 đơn trong `evals/ocr`

Bộ này từng dùng để chọn cách nắn dòng. Đúng cả ba: ảnh rõ 97,9% (ML Kit 81,2%), ảnh chụp 93,8% (ML Kit 77,1%).

## Tập test VAIPE-P, 176 đơn

| Chỉ số | Vòng 2 | Vòng 3 | ML Kit |
| --- | --- | --- | --- |
| Tên thuốc nguyên vẹn | 100% | 100% | 68,97% |
| Cách dùng nguyên vẹn | 99,84% | 99,84% | 78,56% |
| Số lượng nguyên vẹn | 100% | 100% | 86,87% |
| Từ: F1 | 92,77% | 92,19% | 82,76% |

Đây là lần thứ ba tập test được chấm; không có lựa chọn nào dựa vào lần này.

## Lỗi ghép dòng khi ảnh nghiêng

Ở đơn nghiêng, cách ghép cột của app ghép phần bên phải với dòng kế: "Diovan 80mg" dính với "Tuổi: 46". Đo thử ghép theo độ nghiêng của trang: đúng cả ba trên 80 ảnh chụp tăng từ 74,4% lên 81,7%. Cách này được thử sau khi đã xem lỗi của bộ 80 đơn, nên cần đo lại trên bộ khác. App chưa sửa. ML Kit dùng chung cách ghép này nên nhiều khả năng cũng hưởng lợi; chưa đo.

## Đối chiếu điều kiện thay ML Kit

1. **Đạt.** 2. **Đạt.** 3. **Đạt** trên ảnh do máy dựng: không chỉ số nào kém có ý nghĩa.

Vẫn giữ ML Kit làm mặc định cho tới khi có thời gian chạy trên Android và kết quả với ảnh camera thật.
