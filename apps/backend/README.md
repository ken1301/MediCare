# MediCare Backend

Backend REST API của MediCare được xây dựng bằng Java 17 và Spring Boot 3.5.16. Entrypoint kỹ thuật hiện tại là `MediCareBackendApplication`; package và artifact `medicare-*` được giữ để tương thích với code, database và hạ tầng hiện có.

## Công nghệ

- Java 17 và Spring Boot 3.5.16.
- Maven Wrapper.
- Spring Security và JWT.
- Spring Data JPA, Hibernate và Flyway.
- PostgreSQL 16 và Redis 7.
- WebSocket/STOMP.
- Springdoc OpenAPI.

## Hai chế độ chạy

### Full stack bằng Docker

Đây là cách khuyến nghị để chạy toàn bộ PostgreSQL, Redis, backend và AI service. Làm theo hướng dẫn tại [README root](../../README.md).

### Backend từ source

Chế độ này chạy PostgreSQL và Redis bằng Docker, còn Spring Boot chạy bằng Maven Wrapper hoặc IDE.

#### 1. Tạo cấu hình local

Từ repository root, sao chép `.env.example` thành `.env`, thay toàn bộ giá trị `change-me-*` bằng secret local và không commit file này.

Windows PowerShell:

```powershell
Copy-Item .env.example .env
```

Linux/macOS:

```bash
cp .env.example .env
```

#### 2. Khởi động PostgreSQL và Redis

Chạy từ repository root:

```bash
docker compose --env-file .env -f infra/compose/docker-compose.yml -f infra/compose/docker-compose.local.yml up -d medicare-db medicare-redis
```

PostgreSQL được mở tại `localhost:5433`; Redis được mở tại `localhost:6379`.

#### 3. Export biến môi trường cho Maven/IDE

Maven Wrapper và IDE không tự động đọc `.env` ở repository root. Các giá trị dưới đây phải khớp với secret local trong `.env`.

Windows PowerShell:

```powershell
$env:SPRING_DATASOURCE_PASSWORD="<POSTGRES_PASSWORD local>"
$env:SPRING_DATA_REDIS_PASSWORD="<REDIS_PASSWORD local>"
$env:JWT_SECRET="<JWT_SECRET local dài ít nhất 32 byte>"
$env:APP_FEATURE_AI_CHAT_ENABLED="false"
$env:APP_FEATURE_OCR_ENABLED="false"
$env:AI_ENABLED="false"
$env:OCR_ENABLED="false"
```

Linux/macOS:

```bash
export SPRING_DATASOURCE_PASSWORD="<POSTGRES_PASSWORD local>"
export SPRING_DATA_REDIS_PASSWORD="<REDIS_PASSWORD local>"
export JWT_SECRET="<JWT_SECRET local dài ít nhất 32 byte>"
export APP_FEATURE_AI_CHAT_ENABLED=false
export APP_FEATURE_OCR_ENABLED=false
export AI_ENABLED=false
export OCR_ENABLED=false
```

Có thể đặt các biến tương tự trong IDE Run Configuration. Không lưu secret vào source hoặc file được Git theo dõi.

#### 4. Chạy backend

Từ thư mục `apps/backend`:

Windows PowerShell:

```powershell
.\mvnw.cmd spring-boot:run
```

Linux/macOS:

```bash
./mvnw spring-boot:run
```

## Kiểm thử

Từ thư mục `apps/backend`:

Windows PowerShell:

```powershell
.\mvnw.cmd test
```

Linux/macOS:

```bash
./mvnw test
```

## Chạy migration một lần

Production app replicas hard-force Flyway tắt và Hibernate `ddl-auto=validate`.
Backend artifact có chế độ
migration-only; chế độ này yêu cầu xác nhận tường minh và chỉ nhận bộ credential
PostgreSQL riêng dành cho migration, không dùng credential runtime của API. Phải
đặt `SPRING_DATASOURCE_USERNAME` tường minh để runner xác nhận hai identity khác
nhau; nếu thiếu, runner dừng trước khi kết nối.
Ví dụ (chỉ dùng với database local/disposable có dữ liệu tổng hợp; không chạy
vào shared, staging hoặc production khi chưa có phê duyệt và diễn tập):

```powershell
$env:MIGRATION_DATASOURCE_URL="jdbc:postgresql://localhost:5433/medicare"
$env:MIGRATION_DATASOURCE_USERNAME="<migration-only user>"
$env:MIGRATION_DATASOURCE_PASSWORD="<local secret>"
$env:SPRING_DATASOURCE_USERNAME="<runtime app user>"
java -jar .\target\medicare-backend-0.0.1-SNAPSHOT.jar --spring.profiles.active=prod --run-database-migrations --confirm-migration-run
```

Chế độ này không khởi động HTTP, JPA/Hibernate hoặc Redis; nó bắt buộc
Flyway validation, baseline tắt và `clean` bị cấm. Cần backup, review lịch sử
migration và diễn tập V42/V43 trên PostgreSQL disposable trước khi nối vào bất kỳ
database dùng chung nào.

## Kiểm tra runtime

- Health: [http://localhost:8080/api/v1/actuator/health](http://localhost:8080/api/v1/actuator/health)
- Swagger UI: [http://localhost:8080/api/v1/swagger-ui/index.html](http://localhost:8080/api/v1/swagger-ui/index.html)

PowerShell health check:

```powershell
Invoke-RestMethod -Uri "http://localhost:8080/api/v1/actuator/health"
```

Linux/macOS health check:

```bash
curl -fsS http://localhost:8080/api/v1/actuator/health
```

## Dừng dependency containers

Từ repository root:

```bash
docker compose --env-file .env -f infra/compose/docker-compose.yml -f infra/compose/docker-compose.local.yml down
```

Named volumes được giữ lại. Không dùng tùy chọn xóa volume nếu bạn cần giữ dữ liệu local.
