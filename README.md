# MediCare


[![Spring Boot 3.5.16](https://img.shields.io/badge/Spring_Boot-3.5.16-6DB33F?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Kotlin 2.3.20](https://img.shields.io/badge/Kotlin-2.3.20-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![FastAPI 0.141.1](https://img.shields.io/badge/FastAPI-0.141.1-009688?logo=fastapi&logoColor=white)](https://fastapi.tiangolo.com/)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

MediCare là ứng dụng quản lý sức khỏe gia đình đa người dùng. Hệ thống gồm ứng dụng Android, REST API Spring Boot và dịch vụ AI/OCR độc lập; dữ liệu giữa các gia đình được kiểm soát theo quyền thành viên và quyền chia sẻ hồ sơ.

## MediCare là gì?

MediCare giúp một cá nhân và các thành viên trong gia đình cùng tổ chức thông tin chăm sóc sức khỏe trong một không gian có kiểm soát. Thay vì lưu rời rạc lịch uống thuốc, lịch tiêm, hồ sơ khám và ghi chú sức khỏe, người dùng có thể quản lý chúng theo từng hồ sơ và từng gia đình, đồng thời theo dõi các hoạt động cần thực hiện trong ngày.

Sản phẩm được xây dựng xoay quanh ba nhu cầu nghiệp vụ:

1. **Quản lý sức khỏe gia đình:** lưu hồ sơ sức khỏe, thuốc, lịch uống thuốc, lịch sử dùng thuốc, tiêm chủng, chỉ số tăng trưởng và lịch khám.
2. **Phối hợp chăm sóc:** nhiều người dùng có thể cùng tham gia một gia đình; một tài khoản cũng có thể tham gia nhiều gia đình và chuyển đổi gia đình đang làm việc.
3. **Kết nối và hỗ trợ:** trao đổi trong gia đình, tham gia nhóm cộng đồng, đặt lịch tư vấn với bác sĩ và sử dụng AI/OCR như công cụ hỗ trợ khi các tính năng này được bật và cấu hình đầy đủ.

MediCare là công cụ hỗ trợ quản lý và phối hợp chăm sóc sức khỏe, không thay thế chẩn đoán, chỉ định hoặc quyết định điều trị của nhân viên y tế.

## Người dùng và quyền nghiệp vụ

- **Người dùng cá nhân (`USER`):** quản lý tài khoản, hồ sơ của mình, tham gia gia đình và sử dụng các chức năng được cấp quyền.
- **Bác sĩ (`DOCTOR`):** sử dụng các luồng dành cho bác sĩ; hồ sơ bác sĩ có thể đi qua quy trình gửi và xét duyệt xác minh trước khi được sử dụng cho các nghiệp vụ liên quan.
- **Quản trị viên (`ADMIN`):** quản lý người dùng, kiểm duyệt nội dung và xử lý các nghiệp vụ quản trị hoặc xác minh theo quyền hệ thống.
- **Thành viên gia đình:** mỗi thành viên có vai trò trong từng gia đình, gồm chủ gia đình, quản trị viên, thành viên và các vai trò quan hệ như cha, mẹ, anh/chị hoặc em. Quyền đọc và ghi dữ liệu sức khỏe được kiểm tra theo gia đình, hồ sơ và quyền chia sẻ tương ứng.
- **Thành viên nhóm cộng đồng:** có thể giữ vai trò thành viên, điều phối viên hoặc chủ nhóm; các vai trò này được dùng để kiểm soát hoạt động trong nhóm và xử lý nội dung bị báo cáo.

Một tài khoản không bị gắn cứng với duy nhất một gia đình. Khi thực hiện thao tác liên quan đến dữ liệu gia đình, hệ thống phải xác định đúng gia đình đang hoạt động và kiểm tra quyền của người dùng trong chính phạm vi đó.

## Các luồng sử dụng chính

### 1. Thiết lập tài khoản và gia đình

Người dùng đăng ký hoặc đăng nhập, hoàn thiện hồ sơ cá nhân, tạo gia đình hoặc tham gia gia đình bằng lời mời, mã tham gia hoặc QR. Chủ gia đình có thể mời thành viên, phân quyền, thay đổi mã tham gia, chuyển quyền sở hữu và quản lý việc rời hoặc xóa thành viên.

### 2. Quản lý hồ sơ sức khỏe

Mỗi hồ sơ sức khỏe thuộc về một đối tượng cụ thể và có thể được các thành viên được cấp quyền cùng theo dõi. Các dữ liệu liên quan như thông tin cơ bản, thuốc, lịch dùng thuốc, tiêm chủng, tăng trưởng và lịch khám được tổ chức theo hồ sơ thay vì theo tài khoản đăng nhập, giúp một gia đình chăm sóc nhiều đối tượng mà không trộn dữ liệu.

### 3. Theo dõi thuốc, tiêm chủng và lịch khám

Người dùng có thể lập kế hoạch dùng thuốc, ghi nhận trạng thái từng lần dùng, theo dõi các mũi tiêm và quản lý lịch khám. Hệ thống hỗ trợ nhắc lịch và bảo vệ các thao tác cập nhật đồng thời để tránh tạo bản ghi trùng hoặc ghi đè sai dữ liệu.

### 4. Tư vấn và trao đổi

Người dùng có thể gửi yêu cầu đặt lịch, theo dõi trạng thái tư vấn và trao đổi trong phiên tư vấn khi được chấp thuận. Chat gia đình và thông báo thời gian thực hỗ trợ phối hợp giữa các thành viên trong quá trình chăm sóc.

### 5. Cộng đồng và nội dung sức khỏe

Người dùng có thể tham gia nhóm, xem và tương tác với bài viết, bình luận hoặc báo cáo nội dung vi phạm. Các luồng quản trị và kiểm duyệt được tách khỏi quyền thành viên thông thường để hạn chế việc thao tác vượt phạm vi.

### 6. AI và OCR có kiểm soát

AI chat và OCR là các dịch vụ hỗ trợ độc lập, được gọi qua backend và xác thực bằng token nội bộ giữa các service. Tính năng được tắt mặc định trong môi trường local nếu chưa cấu hình provider. Dữ liệu gửi tới AI cần được tối thiểu hóa, tuân thủ quyền truy cập và không được xem là nguồn chẩn đoán y khoa duy nhất.

## Nguyên tắc dữ liệu và an toàn nghiệp vụ

- Dữ liệu sức khỏe được phân quyền theo ngữ cảnh gia đình và hồ sơ; không suy ra quyền truy cập chỉ từ việc người dùng đã đăng nhập.
- Một người có thể tham gia nhiều gia đình, nhưng thành viên của gia đình này không mặc nhiên có quyền xem dữ liệu thuộc gia đình khác.
- Các thao tác nhạy cảm như cập nhật hồ sơ, ghi nhận thuốc, cập nhật tiêm chủng, đặt lịch và xử lý nội dung đều phải đi qua kiểm tra quyền ở backend.
- Dữ liệu có tính cạnh tranh được bảo vệ bằng ràng buộc cơ sở dữ liệu, phiên bản bản ghi hoặc khóa nghiệp vụ phù hợp để hạn chế trùng lặp và cập nhật mất mát.
- Token, mật khẩu, khóa API, file `.env`, dữ liệu upload và dữ liệu production không thuộc source tree công khai.
- Các tính năng AI/OCR và QA seed phải được bật có chủ đích theo môi trường; mặc định không mở rộng quyền hoặc tự động bật provider thật.

## Phạm vi hiện tại

MediCare hiện cung cấp client Android, backend REST Spring Boot, kết nối WebSocket/STOMP cho các luồng thời gian thực và AI/OCR service độc lập. Repository đang được hoàn thiện theo hướng sản phẩm có thể vận hành thật: ưu tiên tính đúng đắn của dữ liệu, phân quyền, khả năng phục hồi, kiểm thử và bảo mật trước khi mở rộng thêm nền tảng client hoặc tính năng mới.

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
`-- .github/workflows/ci.yml.disabled  Workflow GitHub Actions đang tạm dừng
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
- `METRICS_SCRAPE_TOKEN_FILE` trỏ tới một file token nội bộ ngẫu nhiên; cùng
  file này được dùng cho backend và Prometheus khi bật monitoring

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
| Redis | `localhost:6380` mặc định, hoặc giá trị `REDIS_HOST_PORT` |
| AI service | Chỉ truy cập trong Docker network, không mở cổng host |

### 4. Kiểm tra trạng thái

```bash
docker compose --env-file .env -f infra/compose/docker-compose.yml -f infra/compose/docker-compose.local.yml ps
docker compose --env-file .env -f infra/compose/docker-compose.yml -f infra/compose/docker-compose.local.yml logs -f medicare-backend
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

Theo quyết định của chủ dự án ngày 2026-10-28, GitHub Actions đang tạm dừng cho giai đoạn demo nội bộ. Workflow hiện tại được giữ tại `.github/workflows/ci.yml.disabled`; bản workflow cũ được lưu riêng tại `.github/workflows/ci-legacy.yml.disabled`. Muốn bật lại, đổi tên `ci.yml.disabled` thành `ci.yml`, rồi kiểm tra lại secret repository, dependency review và Docker Scout. Trong thời gian tạm dừng, các lệnh kiểm thử local vẫn cần chạy trước khi phát hành bản demo.

## Dừng stack

```bash
docker compose --env-file .env -f infra/compose/docker-compose.yml -f infra/compose/docker-compose.local.yml down
```

Lệnh trên giữ nguyên named volumes PostgreSQL và Redis. Chỉ xóa volume khi bạn chủ động muốn xóa toàn bộ dữ liệu local.

## Bảo mật cấu hình

- Chỉ commit `.env.example`; không commit `.env`, `.env.prod`, token, mật khẩu hoặc khóa API.
- Dùng secret khác nhau cho local, staging và production.
- Không bật QA seed hoặc AI/OCR trong production nếu chưa cung cấp đầy đủ credential và kiểm soát truy cập.
- Android release build yêu cầu `RELEASE_BACKEND_URL` dùng HTTPS; không dùng endpoint HTTP local cho bản release. Bản release còn yêu cầu `RELEASE_KEYSTORE_PATH`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS` và `RELEASE_KEY_PASSWORD` qua process environment; Gradle sẽ fail-closed nếu thiếu keystore hoặc cấu hình ký. Configuration cache bị tắt mặc định để signing state không bị lưu; không override bằng `--configuration-cache` cho release.

## Phát hành và đóng góp

- Khi CI/CD được kích hoạt lại, thay đổi phát hành phải đi qua pull request, review và toàn bộ kiểm tra bắt buộc; trong thời gian tạm vô hiệu hóa, phải chạy và lưu kết quả kiểm thử local trước khi cập nhật `main`.
- Release candidate được kiểm tra trên môi trường staging tách biệt trước khi tạo tag theo dạng `vMAJOR.MINOR.PATCH`.
- Rollback chỉ dùng `infra/release/rollback.sh` với image digest bất biến, `CONFIRM_ROLLBACK=YES` và `ROLLBACK_SCHEMA_VERSION` đúng với migration Flyway cao nhất có trong backend artifact; script sẽ chặn rollback nếu database mới hơn artifact.
- Chỉ công bố artifact được tạo từ commit/tag đã xác định; không đưa secret, dữ liệu người dùng, database dump, file build hoặc tài liệu vận hành nội bộ vào release.
- Báo cáo lỗi bảo mật đi theo [SECURITY.md](SECURITY.md); không đăng thông tin nhạy cảm trong issue công khai.
- Đóng góp mới phải giữ nguyên các contract API, phân quyền, kiểm soát dữ liệu và cảnh báo y tế đã mô tả trong README.

Hướng dẫn chạy backend trực tiếp từ source nằm tại [apps/backend/README.md](apps/backend/README.md).

## Giấy phép

Mã nguồn phát hành theo giấy phép [MIT](LICENSE). MediCare là đồ án học tập, chỉ dùng với dữ liệu giả lập; ứng dụng không thay thế chẩn đoán hay tư vấn của nhân viên y tế.
