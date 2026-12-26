# Biểu đồ tăng trưởng (Phase tối ưu UI/UX, màn đầu tiên)

## Mục đích
Thẻ "Xu hướng" trên màn Tăng trưởng đang là danh sách 6 lần đo với thanh ngang, khó thấy xu hướng.
Đổi sang biểu đồ đường để phụ huynh và hội đồng chấm nhìn một lần là thấy con lớn đều hay chững lại.

## Mục tiêu
- Biểu đồ đường thay cho thẻ "Xu hướng" trong `GrowthScreen`.
- Ba nút chọn chỉ số: Cân nặng / Chiều cao / BMI. Mỗi lúc một đường.
- Trục ngang là ngày đo, trục dọc tự co giãn theo dữ liệu, có nhãn min/max.
- Chạm một điểm thì hiện ngày, giá trị, bách phân vị (vd "12/11/2026 · 14,2 kg · P55").
- Điểm của bản ghi bất thường (`isAnomalous` trong danh sách bản ghi, khớp theo ngày đo) tô màu cảnh báo.
- Dưới 2 lần đo: hiện "Cần ít nhất 2 lần đo để vẽ xu hướng".
- TalkBack: biểu đồ có mô tả tóm tắt, vd "Cân nặng tăng từ 12,1 kg lên 14,2 kg trong 5 lần đo".
- Nút chọn và điểm chạm đạt vùng chạm ≥ 48dp, nhãn tiếng Việt.

## Không làm
- Vùng chuẩn WHO (P3/P50/P97): server không trả đường chuẩn.
- Đổi backend hay API.
- Thêm thư viện: dùng `react-native-svg` đã có.

## Ràng buộc
- Màu, chữ, bo góc lấy từ `src/theme/tokens.ts`; thẻ dùng `cardSurface(colors)`.
- Danh sách bản ghi bên dưới giữ nguyên để chữ 200% vẫn đọc đủ số liệu.
- Dữ liệu: `getGrowthChart` (tối đa 100 điểm), không đổi.

## Cách làm đã cân nhắc
1. **SVG tự vẽ với `react-native-svg` (chọn):** không thêm phụ thuộc, kiểm soát được trợ năng và token màu.
2. Thư viện biểu đồ (victory-native, gifted-charts): nhanh hơn ở bước vẽ nhưng thêm phụ thuộc native/Skia, phải build lại APK, khó ép theo token.
3. Giữ thanh ngang, chỉ làm đẹp: không giải quyết việc nhìn xu hướng.

## Để người làm tự quyết
- Phần tính toán (tọa độ, nhãn trục, câu mô tả) tách thành hàm thuần trong file riêng để test bằng Jest.
- Số điểm hiển thị: toàn bộ điểm trả về, sắp theo ngày.
- Điểm có ngày trùng: giữ cả hai, trục ngang theo thứ tự.
