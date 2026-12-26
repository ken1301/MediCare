# Biểu đồ tăng trưởng: kế hoạch triển khai

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Thay thẻ "Xu hướng" dạng thanh ngang trên màn Tăng trưởng bằng biểu đồ đường có bộ chọn Cân nặng / Chiều cao / BMI.

**Architecture:** Phần tính toán (lọc điểm, tọa độ, nhãn, câu mô tả) là hàm thuần trong `src/screens/growthChartModel.ts`, test bằng Jest. Component `GrowthTrendChart` trong `src/components/GrowthTrendChart.tsx` vẽ bằng `react-native-svg`, giữ trạng thái chỉ số và điểm đang chọn. `GrowthScreen` thay `GrowthChart` cũ bằng component mới.

**Tech Stack:** React Native 0.87, TypeScript, `react-native-svg` 15.15.5, Jest + React Test Renderer.

**Spec:** `docs/superpowers/specs/2026-12-14-growth-chart-design.md`

## Global Constraints

- Không thêm thư viện, không đổi backend/API.
- Màu/chữ/bo góc từ `src/theme/tokens.ts`; thẻ dùng `cardSurface(colors)`; không hard-code màu.
- Font Be Vietnam Pro: family theo `fonts.*` đi kèm `fontWeight` tương ứng.
- Vùng chạm ≥ 48dp; mỗi nút có `accessibilityLabel` tiếng Việt.
- Số hiển thị dạng Việt Nam: dấu phẩy thập phân (`toLocaleString('vi-VN')`).
- Dưới 2 điểm hợp lệ: chữ đúng "Cần ít nhất 2 lần đo để vẽ xu hướng".

## Review Focus

1. Mọi điểm cùng một giá trị (cân nặng không đổi): trục dọc không được chia cho 0, đường nằm giữa → test `buildChartModel` với giá trị bằng nhau.
2. BMI thiếu ở một số điểm: chỉ số BMI bỏ qua điểm thiếu, và nếu còn < 2 điểm thì hiện chữ "Cần ít nhất…" → test.
3. Điểm đến không theo thứ tự ngày từ server: phải sắp theo `recordDate` → test.
4. Đổi chỉ số khi đang chọn một điểm: nhãn chi tiết phải theo chỉ số mới hoặc bị xóa, không hiện giá trị cũ → test component.
5. Chữ 200%: các nút chọn xuống dòng được, không bị cắt → kiểm trên emulator (Task 3).

---

### Task 1: Mô hình dữ liệu biểu đồ

**Files:**
- Create: `apps/mobile-rn/src/screens/growthChartModel.ts`
- Test: `apps/mobile-rn/__tests__/growthChartModel.test.ts`

**Interfaces:**
- Produces:
  - `type GrowthMetric = 'weight' | 'height' | 'bmi'`
  - `const METRIC_LABELS: Record<GrowthMetric, { name: string; unit: string }>` = weight `{name:'Cân nặng', unit:'kg'}`, height `{name:'Chiều cao', unit:'cm'}`, bmi `{name:'BMI', unit:''}`
  - `type ChartPoint = { recordDate: string; value: number; percentile?: number; anomalous: boolean; x: number; y: number }`
  - `buildChartModel(points: GrowthChartPoint[], metric: GrowthMetric, anomalousDates: Set<string>, size: { width: number; height: number; padding: number }): { points: ChartPoint[]; min: number; max: number } | null` — trả `null` khi < 2 điểm có giá trị.
  - `formatMetricValue(value: number, metric: GrowthMetric): string` — vd `14,2 kg`, `170 cm`, `BMI 18,4`.
  - `describePoint(point: ChartPoint, metric: GrowthMetric): string` — `"12/11/2026 · 14,2 kg · P55"`; bỏ phần `· P..` khi không có percentile (làm tròn số nguyên).
  - `describeTrend(model, metric): string` — `"Cân nặng tăng từ 12,1 kg lên 14,2 kg trong 5 lần đo"`; dùng "giảm" khi giảm, "giữ nguyên ở 12,1 kg trong 3 lần đo" khi bằng nhau.

- [ ] **Step 1: Viết test thất bại** với các ca:
  - `sorts by date and maps x left to right`: 3 điểm đưa vào lộn thứ tự → `points.map(p=>p.recordDate)` tăng dần, `x` tăng dần, x đầu = padding, x cuối = width − padding.
  - `higher values sit higher`: y của giá trị lớn nhất < y của giá trị nhỏ nhất.
  - `flat values stay centred`: 2 điểm 12 kg → không có `NaN`, cả hai `y === height/2`.
  - `skips points without the metric`: 3 điểm, chỉ 1 có `bmi` → `buildChartModel(..., 'bmi', ...)` là `null`.
  - `marks anomalous dates`: `anomalousDates = new Set(['2026-10-01'])` → điểm ngày đó `anomalous === true`.
  - `formats Vietnamese numbers`: `formatMetricValue(14.2,'weight') === '14,2 kg'`, `formatMetricValue(18.43,'bmi') === 'BMI 18,4'`.
  - `describes point and trend`: `describePoint` có `P55` khi `weightPercentile: 55.4`; `describeTrend` cho 12.1→14.2 qua 5 điểm đúng câu ở trên.
- [ ] **Step 2:** `npm test -- growthChartModel` → FAIL (module không tồn tại).
- [ ] **Step 3:** Hiện thực các hàm. Ngày hiển thị dùng `displayIsoDate` sẵn có (cùng nguồn với `GrowthScreen`). Số dùng `toLocaleString('vi-VN', { maximumFractionDigits: 1 })`.
- [ ] **Step 4:** `npm test -- growthChartModel` → PASS.

### Task 2: Component `GrowthTrendChart`

**Files:**
- Create: `apps/mobile-rn/src/components/GrowthTrendChart.tsx`
- Test: `apps/mobile-rn/__tests__/GrowthTrendChart.test.tsx`

**Interfaces:**
- Consumes: tất cả export của Task 1.
- Produces: `GrowthTrendChart({ colors, points, anomalousDates }: { colors: MediCareColors; points: GrowthChartPoint[]; anomalousDates: Set<string> })`.

Bố cục: thẻ `cardSurface`, tiêu đề "Xu hướng", hàng 3 nút chọn (`accessibilityRole="button"`, `accessibilityState={{selected}}`, nhãn "Xem biểu đồ Cân nặng"…, `flexWrap: 'wrap'`, minHeight 48), vùng SVG (chiều rộng theo `onLayout`, cao 180) có `accessibilityLabel={describeTrend(...)}`; nhãn min/max trục dọc và ngày đầu/cuối trục ngang bằng `Text` ngoài SVG; đường `Polyline` màu `colors.primary`, điểm `Circle` màu `colors.primary` hoặc `colors.warning` khi `anomalous`. Mỗi điểm có `Pressable` trong suốt 48×48 đặt tuyệt đối tại (x,y), nhãn = `describePoint`. Điểm đang chọn hiện dòng chi tiết bên dưới biểu đồ. Khi `buildChartModel` trả `null`: chỉ hiện chữ "Cần ít nhất 2 lần đo để vẽ xu hướng".

- [ ] **Step 1: Viết test thất bại:**
  - `shows the weight line by default`: 3 điểm → tìm thấy node có `accessibilityLabel` bắt đầu bằng `"Cân nặng tăng từ"`.
  - `switches metric`: bấm nút nhãn "Xem biểu đồ Chiều cao" → label mô tả bắt đầu bằng `"Chiều cao"`, nút đó `accessibilityState.selected === true`.
  - `shows details for a tapped point`: bấm Pressable có nhãn `describePoint` của điểm cuối → Text chứa đúng chuỗi đó.
  - `clears the selection on metric change`: chọn một điểm, đổi sang BMI → không còn Text chứa chuỗi cân nặng cũ.
  - `asks for more measurements`: 1 điểm → có Text "Cần ít nhất 2 lần đo để vẽ xu hướng".
  - Gọi `onLayout` giả lập `{ nativeEvent: { layout: { width: 320 } } }` trước khi kiểm điểm chạm.
- [ ] **Step 2:** `npm test -- GrowthTrendChart` → FAIL.
- [ ] **Step 3:** Hiện thực component.
- [ ] **Step 4:** `npm test -- GrowthTrendChart` → PASS.

### Task 3: Gắn vào `GrowthScreen` và kiểm trên emulator

**Files:**
- Modify: `apps/mobile-rn/src/screens/GrowthScreen.tsx` (xóa `GrowthChart`, `range`, `barPercent` và style chỉ chúng dùng; render `<GrowthTrendChart colors={colors} points={chartPoints} anomalousDates={...} />` với `anomalousDates` = ngày của `records` có `isAnomalous`).
- Modify: `apps/mobile-rn/__tests__/P1Screens.test.tsx` (test cũ "Lần ghi nhận gần nhất" → kỳ vọng chữ "Cần ít nhất 2 lần đo để vẽ xu hướng" khi chỉ 1 điểm).

- [ ] **Step 1:** Sửa test cũ trong `P1Screens.test.tsx` như trên; chạy → FAIL.
- [ ] **Step 2:** Sửa `GrowthScreen`. Vẫn render thẻ khi `chartPoints.length > 0` (để có chữ "Cần ít nhất…" khi 1 điểm).
- [ ] **Step 3:** Toàn bộ: `npm exec -- tsc --noEmit`, `npm run lint`, `npm test -- --runInBand` → tất cả đạt.
- [ ] **Step 4:** Emulator: đăng nhập USER fixture, mở hồ sơ có ≥ 3 lần đo, chụp ảnh ở chữ 100% và 200%, đổi 3 chỉ số, chạm một điểm. Lưu ảnh vào `RN_RUNTIME_EVIDENCE/growth-chart/`.
- [ ] **Step 5:** Chuyển file sửa về LF, kiểm `git diff --ignore-cr-at-eol --stat`. Commit chỉ khi Kiệt yêu cầu.
