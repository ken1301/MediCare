# MediCare

[![MediCare CI](https://github.com/ken1301/MediCare/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/ken1301/MediCare/actions/workflows/ci.yml)
[![Spring Boot 3.5.16](https://img.shields.io/badge/Spring_Boot-3.5.16-6DB33F?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Kotlin 2.3.20](https://img.shields.io/badge/Kotlin-2.3.20-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![FastAPI 0.141.1](https://img.shields.io/badge/FastAPI-0.141.1-009688?logo=fastapi&logoColor=white)](https://fastapi.tiangolo.com/)

MediCare là ứng dụng quản lý sức khỏe gia đình đa người dùng. Hệ thống gồm ứng dụng Android, REST API Spring Boot và dịch vụ AI/OCR độc lập; dữ liệu giữa các gia đình được kiểm soát theo quyền thành viên và quyền chia sẻ hồ sơ.

## Chức năng chính

- Đăng ký, đăng nhập, refresh token và quản lý hồ sơ cá nhân.
- Một người dùng có thể tham gia nhiều gia đình và chuyển ngữ cảnh gia đình đang hoạt động.
- Quản lý hồ sơ sức khỏe, thuốc, lịch uống, tiêm chủng, tăng trưởng và lịch khám.
- Đặt lịch tư vấn, không gian làm việc bác sĩ và phòng tư vấn.
- Chat gia đình, hội nhóm, bài viết cộng đồng và thông báo thời gian thực.
- AI chat và OCR được bảo vệ bằng feature flag và token dịch vụ nội bộ.

## Cấu trúc repository

```text
MediCare/
|-- apps/
|   |-- ai/                  FastAPI AI/OCR service
|   |-- android-legacy/       Android app; đây là Gradle root
|   `-- backend/              Spring Boot REST API
|-- infra/
|   `-- compose/
|       |-- docker-compose.yml        Base stack
|       `-- docker-compose.local.yml  Local host-port overrides
|-- .env.example              Mẫu biến môi trường không chứa secret thật
`-- .github/workflows/ci.yml  CI, secret scan và image scan
```

## Công nghệ đã xác minh

| Thành phần | Phiên bản / công nghệ |
| --- | --- |
| Backend | Java 17, Spring Boot 3.5.16, Maven Wrapper |
| Android | Kotlin 2.3.20, Jetpack Compose BOM 2026.03.01, Android SDK 36 |
| AI service | FastAPI 0.141.1, Python 3.11 trong CI và 3.12 trong container |
| Dữ liệu | PostgreSQL 16, Redis 7 |
| Kiểm thử và bảo mật | JUnit, Python unittest, Gitleaks, Dependency Review, Docker Scout |

## Khởi động local bằng Docker

### Yêu cầu

- Git.
- Docker Desktop hoặc Docker Engine có Docker Compose.
- Android Studio và Android SDK nếu chạy ứng dụng Android.
- JDK 17 và Python 3.11+ chỉ cần khi chạy/test trực tiếp từ source.

### 1. Clone repository

```bash
git clone https://github.com/ken1301/MediCare.git
cd MediCare
```

### 2. Tạo cấu hình local

Windows PowerShell:

```powershell
Copy-Item .env.example .env
```

Linux/macOS:

```bash
cp .env.example .env
```

Trong `.env`, thay toàn bộ giá trị `change-me-*` bằng giá trị ngẫu nhiên chỉ dùng cho máy local. Tối thiểu cần cấu hình:

- `POSTGRES_PASSWORD`
- `REDIS_PASSWORD`
- `JWT_SECRET` dài ít nhất 32 byte
- `AI_SERVICE_TOKEN` là token nội bộ ngẫu nhiên

Không commit, gửi cho người khác hoặc dùng chung file `.env`. Giữ `AI_ENABLED=false`, `OCR_ENABLED=false`, `APP_FEATURE_AI_CHAT_ENABLED=false` và `APP_FEATURE_OCR_ENABLED=false` nếu chưa cấu hình provider AI thật.

### 3. Khởi động stack

```bash
docker compose --env-file .env -f infra/compose/docker-compose.yml -f infra/compose/docker-compose.local.yml up -d --build
```

Local override công khai các cổng sau:

| Dịch vụ | Địa chỉ local |
| --- | --- |
| Backend | `http://localhost:8080` |
| PostgreSQL | `localhost:5433` |
| Redis | `localhost:6379` |
| AI service | Chỉ truy cập trong Docker network, không mở cổng host |

### 4. Kiểm tra trạng thái

```bash
docker compose --env-file .env -f infra/compose/docker-compose.yml -f infra/compose/docker-compose.local.yml ps
docker compose --env-file .env -f infra/compose/docker-compose.yml -f infra/compose/docker-compose.local.yml logs -f carenest-backend
```

- Health: [http://localhost:8080/api/v1/actuator/health](http://localhost:8080/api/v1/actuator/health)
- Swagger UI: [http://localhost:8080/api/v1/swagger-ui/index.html](http://localhost:8080/api/v1/swagger-ui/index.html)

## Chạy ứng dụng Android

Android Studio dùng thư mục `apps/android-legacy` làm Gradle root. Cấu hình máy local nằm trong `apps/android-legacy/local.properties`; file này bị Git ignore.

### Android Emulator

Nếu không khai báo `HOST_IP`, debug build mặc định dùng `10.0.2.2` để truy cập backend trên máy host. Có thể khai báo rõ:

```properties
HOST_IP=10.0.2.2
AI_CHAT_ENABLED=false
```

### Máy thật qua USB và ADB reverse

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" reverse tcp:8080 tcp:8080
```

```properties
HOST_IP=127.0.0.1
AI_CHAT_ENABLED=false
```

Nếu `adb` đã có trong `PATH`, có thể dùng `adb reverse tcp:8080 tcp:8080` trên mọi hệ điều hành.

### Máy thật qua LAN

```properties
HOST_IP=192.168.1.100
AI_CHAT_ENABLED=false
```

Thay IP ví dụ bằng IPv4 của máy chạy backend và cho phép cổng `8080` qua firewall local. Chỉ bật `AI_CHAT_ENABLED=true` khi backend, AI service, provider và các feature flag tương ứng đều đã được cấu hình.

Mở `apps/android-legacy` bằng Android Studio và chạy cấu hình `app`, hoặc build debug bằng Gradle Wrapper.

## Kiểm thử local

Chạy từng nhóm lệnh từ repository root.

Windows PowerShell:

```powershell
cd apps\backend
.\mvnw.cmd test

cd ..\..\apps\ai
python -m pip install -r requirements.txt
python -m unittest discover -s tests

cd ..\android-legacy
.\gradlew.bat testDebugUnitTest assembleDebug
```

Linux/macOS:

```bash
cd apps/backend
./mvnw test

cd ../../apps/ai
python -m pip install -r requirements.txt
python -m unittest discover -s tests

cd ../android-legacy
./gradlew testDebugUnitTest assembleDebug
```

CI trên GitHub chạy backend tests, AI tests, Android build, Gitleaks, dependency review cho pull request và Docker Scout cho cả backend lẫn AI image.

## Dừng stack

```bash
docker compose --env-file .env -f infra/compose/docker-compose.yml -f infra/compose/docker-compose.local.yml down
```

Lệnh trên giữ nguyên named volumes PostgreSQL và Redis. Chỉ xóa volume khi bạn chủ động muốn xóa toàn bộ dữ liệu local.

## Bảo mật cấu hình

- Chỉ commit `.env.example`; không commit `.env`, `.env.prod`, token, mật khẩu hoặc khóa API.
- Dùng secret khác nhau cho local, staging và production.
- Không bật QA seed hoặc AI/OCR trong production nếu chưa cung cấp đầy đủ credential và kiểm soát truy cập.
- Android release build yêu cầu `RELEASE_BACKEND_URL` dùng HTTPS; không dùng endpoint HTTP local cho bản release.

Hướng dẫn chạy backend trực tiếp từ source nằm tại [apps/backend/README.md](apps/backend/README.md).
