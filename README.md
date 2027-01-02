# MediCare

[![React Native 0.87](https://img.shields.io/badge/React_Native-0.87-61DAFB?logo=react&logoColor=black)](https://reactnative.dev/)
[![Spring Boot 3.5](https://img.shields.io/badge/Spring_Boot-3.5-6DB33F?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![FastAPI](https://img.shields.io/badge/FastAPI-0.141-009688?logo=fastapi&logoColor=white)](https://fastapi.tiangolo.com/)
[![PostgreSQL 16](https://img.shields.io/badge/PostgreSQL-16-4169E1?logo=postgresql&logoColor=white)](https://www.postgresql.org/)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

MediCare là ứng dụng di động quản lý sức khỏe cho cả gia đình. Một người có thể theo dõi hồ sơ sức khỏe của mình và của người thân, nhắc uống thuốc, theo dõi tiêm chủng và tăng trưởng của trẻ, đặt lịch tư vấn với bác sĩ và tham gia cộng đồng có kiểm duyệt.

> [!IMPORTANT]
> Đây là **đồ án học tập** và chỉ chạy với **dữ liệu giả lập**. Ứng dụng chưa sẵn sàng cho dữ liệu sức khỏe thật hay phát hành công khai. MediCare là công cụ hỗ trợ ghi chép và phối hợp chăm sóc, **không thay thế** chẩn đoán, chỉ định hay tư vấn của nhân viên y tế.

## Tính năng

### Người dùng (`USER`)

- **Gia đình và người phụ thuộc:** tạo gia đình, mời thành viên bằng mã hoặc QR, phân quyền chủ hộ, thành viên và hồ sơ "Chỉ xem". Một tài khoản có thể thuộc nhiều gia đình và chuyển nhanh giữa các hồ sơ đang chăm sóc.
- **Hồ sơ sức khỏe:** thông tin cơ bản, dị ứng, bệnh nền, kết quả khám.
- **Thuốc:** lịch uống theo tần suất, danh sách liều cần uống trong ngày, ghi nhận đã uống hoặc bỏ liều. Điện thoại tự nhắc khi đến giờ uống, và Trang chủ báo khi có liều quá giờ từ 2 tiếng mà chưa ghi nhận. Lịch khám có thông báo nhắc trước.
- **Tiêm chủng và tăng trưởng:** kế hoạch tiêm, các mũi đã tiêm, biểu đồ cân nặng và chiều cao.
- **Đặt khám và tư vấn:** chọn bác sĩ theo chuyên khoa, đặt lịch cho chính mình hoặc cho người thân, nhắn tin trong phòng tư vấn khi bác sĩ đã nhận ca.
- **Cộng đồng:** nhóm theo chủ đề, bài viết, bình luận, báo cáo vi phạm, và Cẩm nang gồm các bài viết sức khỏe do bác sĩ đăng.
- **OCR đơn thuốc** (bật bằng cờ tính năng): mô hình nhận dạng chữ của nhóm đọc đơn ngay trên điện thoại Android, ảnh không rời máy. App chỉ mở những ô chưa chắc để người dùng rà, rồi đối chiếu với dị ứng thuốc đã khai và thuốc đang uống trước khi lưu lịch.
- **AI chat** (bật bằng cờ tính năng) có ba mức đồng ý: không đồng ý (chỉ dùng câu hỏi thường gặp), GENERAL và PROFILE. Ở mức PROFILE, ứng dụng chỉ gửi thuốc, dị ứng, tiêm chủng và tăng trưởng, không gửi họ tên. Máy chủ luôn kiểm tra triệu chứng khẩn cấp và gợi ý đặt khám. AI không chẩn đoán và không kê liều.
- **Trợ lý chăm sóc** (bật bằng cờ tính năng): trả lời về lịch thuốc và liều chưa ghi nhận, tìm bác sĩ còn chỗ, soạn sẵn phiếu khám hoặc lịch thuốc. Trợ lý chỉ xem những mục người dùng cho phép với từng hồ sơ, và app chỉ lưu hoặc gửi sau khi người dùng bấm xác nhận.

### Bác sĩ (`DOCTOR`)

- Gửi hồ sơ xác minh hành nghề (eKYC) để quản trị viên duyệt.
- Nhận hoặc từ chối yêu cầu đặt khám, tư vấn trong phòng chat, ghi kết quả khám.
- Viết, sửa và xóa bài Cẩm nang của mình; quản lý nhóm chuyên khoa.

### Quản trị viên (`ADMIN`)

- Duyệt hồ sơ xác minh bác sĩ, quản lý người dùng và quyền quản trị.
- Duyệt và tạm khóa nhóm, kiểm duyệt bài viết và bình luận bị báo cáo, ghim bài Cẩm nang. Lịch sử xử lý được lưu lại.

Quyền trong gia đình và trong nhóm tách riêng khỏi vai trò hệ thống. Máy chủ kiểm tra quyền ở mọi request, không tin `profileId` hay quyền do ứng dụng gửi lên.

## Kiến trúc

```text
 React Native app ──REST /api/v1 + WebSocket/STOMP──▶ Spring Boot API ──▶ PostgreSQL 16
 (Android)                                                 │           └──▶ Redis 7
                                                           └──service token──▶ FastAPI AI service ──▶ OpenAI
```

Dịch vụ AI không kết nối cơ sở dữ liệu. Nó chỉ nhận đúng phần dữ liệu mà backend đã lọc theo mức đồng ý của người dùng.

| Thư mục | Nội dung |
| --- | --- |
| [`apps/mobile-rn`](apps/mobile-rn) | Ứng dụng chính: React Native 0.87, React 19, TypeScript |
| [`apps/backend`](apps/backend) | REST API: Spring Boot 3.5, Java 17, Flyway, WebSocket/STOMP |
| [`apps/ai`](apps/ai) | Dịch vụ AI cho chat, trợ lý chăm sóc và tách đơn thuốc: FastAPI, Python 3.12 |
| [`apps/android-legacy`](apps/android-legacy) | Ứng dụng Kotlin bản cũ, chỉ giữ lại để đối chiếu, không phát triển thêm |
| [`infra/compose`](infra/compose) | Docker Compose cho môi trường local |
| [`scripts`](scripts) | Script PowerShell khởi tạo môi trường, chạy migration và smoke test |
| [`artifacts/ocr`](artifacts/ocr) | Mô hình OCR của nhóm (Git LFS) |
| [`evals`](evals) | Bộ đo chất lượng OCR, AI chat và trợ lý, kèm báo cáo từng lượt |
| [`docs`](docs) | Tài liệu thiết kế, số liệu Đồ án 2 và báo cáo kiểm thử |

## Chạy trên máy local

Hướng dẫn dưới đây dùng Windows và PowerShell, chạy từ thư mục gốc repo.

### Yêu cầu

- Docker Desktop (Linux containers) có Docker Compose
- Node.js 22 (đã kiểm với 22.22.1; Node 25 có thể làm Jest hoặc Metro lỗi)
- JDK 17
- Android SDK Platform 37, NDK 27.1.12297006, một emulator hoặc điện thoại Android

### 1. Khởi động backend với dữ liệu giả lập

```powershell
.\scripts\Initialize-RnLocal.ps1
$rnCompose = @('--env-file', '.env.rn-local',
  '-f', 'infra/compose/docker-compose.yml',
  '-f', 'infra/compose/docker-compose.local.yml',
  '-f', 'infra/compose/docker-compose.rn-local.yml')
docker compose @rnCompose build medicare-backend
docker compose @rnCompose up -d medicare-db medicare-redis
.\scripts\Run-RnLocalMigrations.ps1
curl.exe -fsS http://127.0.0.1:8080/api/v1/actuator/health/readiness
```

`Initialize-RnLocal.ps1` sinh mật khẩu và token ngẫu nhiên vào `.env.rn-local`. File này đã nằm trong `.gitignore`. Script tắt sẵn AI và OCR. `Run-RnLocalMigrations.ps1` chạy Flyway rồi khởi động API ở `127.0.0.1:8080`.

Có thể kiểm tra nhanh bằng `.\scripts\Test-RnLocal.ps1` (đăng nhập, phân quyền) và `.\scripts\Test-RnLocalFeatures.ps1` (các luồng chỉ đọc).

### 2. Chạy ứng dụng Android

```powershell
# Terminal 1
Set-Location apps/mobile-rn
npm ci
$env:RN_API_BASE_URL = 'http://127.0.0.1:8080/api/v1'
$env:RN_WS_URL = 'ws://127.0.0.1:8080/api/v1/ws'
npm start
```

```powershell
# Terminal 2
adb reverse tcp:8080 tcp:8080
adb reverse tcp:8081 tcp:8081
Set-Location apps/mobile-rn
git lfs pull   # mô hình OCR nằm trong Git LFS
npm run android
```

OCR, AI chat và trợ lý chăm sóc mặc định tắt. Cách bật cả app lẫn máy chủ: [RN_LOCAL_RUNBOOK.md, mục "Turning on OCR, AI chat and the care assistant"](RN_LOCAL_RUNBOOK.md#turning-on-ocr-ai-chat-and-the-care-assistant).

### Tài khoản demo

Seed tạo sẵn các tài khoản giả lập dùng chung một mật khẩu, lấy ở biến `APP_SEED_QA_DEMO_DEFAULT_PASSWORD` trong `.env.rn-local`:

| Vai trò | Email |
| --- | --- |
| USER | `patient@rn-local.example.test`, `family@rn-local.example.test` |
| DOCTOR | `doctor@rn-local.example.test`, `pediatric@rn-local.example.test` |
| ADMIN | `admin@rn-local.example.test` |

Hướng dẫn chi tiết và cách xử lý sự cố Docker nằm trong [`RN_LOCAL_RUNBOOK.md`](RN_LOCAL_RUNBOOK.md).

## Kiểm thử

```powershell
# Ứng dụng RN, chạy trong apps/mobile-rn
npm exec -- tsc --noEmit
npm run lint
npm test -- --runInBand

# Backend, chạy trong apps/backend
.\mvnw.cmd test

# Dịch vụ AI, chạy trong apps/ai
python -m pip install -r requirements.txt
python -m unittest discover -s tests

# Bộ đo, chạy từ thư mục gốc repo; không gọi AI thật
python -I -m unittest discover -s evals/tests
```

GitHub Actions đang tắt: các workflow giữ đuôi `.disabled` trong `.github/workflows`. Hiện mọi thay đổi được kiểm bằng test local và kiểm thử thủ công trên emulator. Kết quả lượt kiểm thử đầy đủ gần nhất cho cả ba vai trò, ở cỡ chữ 100% và 200%, nằm trong [`docs/RN_FULL_REGRESSION_2026-12-07.md`](docs/RN_FULL_REGRESSION_2026-12-07.md). Chất lượng OCR, AI chat và trợ lý được đo riêng, xem [số liệu Đồ án 2](docs/DA2_RESULTS_2027-01-02.md).

## Tài liệu

- [Thiết kế quyền riêng tư của AI chat](docs/AI_CHAT_PRIVACY_DESIGN.md) và [tài liệu triển khai AI chat](docs/ai-chat/README.md)
- [Số liệu Đồ án 2: OCR, trợ lý, AI chat](docs/DA2_RESULTS_2027-01-02.md) và [cách chạy bộ đo](evals/README.md)
- [Thiết kế trợ lý chăm sóc](docs/superpowers/specs/2026-12-29-care-agent-design.md)
- [Backend: chạy trực tiếp từ source](apps/backend/README.md)
- [Ứng dụng RN](apps/mobile-rn/README.md)
- [Runbook môi trường local](RN_LOCAL_RUNBOOK.md)

## Bảo mật

- Không commit `.env*` (trừ `.env.example`), `.secrets/`, token, mật khẩu hay khóa API. Ứng dụng di động chỉ chứa Google OAuth client ID, vốn là thông tin công khai, không chứa client secret.
- Báo lỗi bảo mật theo [SECURITY.md](SECURITY.md); đừng đăng chi tiết lỗi trong issue công khai.

## Giấy phép

Mã nguồn phát hành theo giấy phép [MIT](LICENSE).
