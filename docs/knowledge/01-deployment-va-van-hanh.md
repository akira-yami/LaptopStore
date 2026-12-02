# 01 — Deployment và vận hành LaptopStore

Tài liệu này mô tả cách đóng gói, triển khai và vận hành LaptopStore: Docker (compose + image), triển khai Railway, pipeline CI, toàn bộ biến môi trường theo nhóm, và khác biệt dev vs prod. Mọi khẳng định đều có tham chiếu file nguồn (đường dẫn tính từ repo root `LaptopStore/`).

Nguồn tham chiếu:

- `backend/docker-compose.yml` — stack local (app + postgres pgvector).
- `backend/Dockerfile` — image multi-stage của API.
- `DEPLOY_RAILWAY.md` — hướng dẫn triển khai Railway (web/api/Postgres + R2/Cloudflare).
- `.github/workflows/ci.yml` — pipeline CI backend + frontend.
- `backend/src/main/resources/application.properties` — nguồn chuẩn của mọi biến môi trường và mặc định.
- `backend/pom.xml` — version thư viện.

---

## 1. Docker Compose (local)

File `backend/docker-compose.yml` định nghĩa hai service trên một network `app-network` (driver bridge).

### Service `app`

- `build: .` — build từ `backend/Dockerfile` trong cùng thư mục.
- Cổng: `"${APP_PORT:-8081}:8081"` — host `APP_PORT` (mặc định 8081) ánh xạ vào container 8081.
- `SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/${DB_NAME:-laptop_store}` — kết nối tới service `postgres` qua tên DNS nội bộ (cổng container **5432**, không phải cổng host).
- `FLYWAY_LOCATIONS: ${FLYWAY_LOCATIONS:-classpath:db/migration,classpath:db/seed}` — **mặc định trong compose bao gồm cả seed**. (Lưu ý: mặc định trong `application.properties` chỉ có `classpath:db/migration`; compose chủ động thêm `db/seed` cho môi trường local.)
- `SPRING_PROFILES_ACTIVE: ${SPRING_PROFILES_ACTIVE:-dev}`.
- `DB_PASSWORD: ${DB_PASSWORD:?Set DB_PASSWORD}` — cú pháp `:?` khiến compose **bắt buộc** biến `DB_PASSWORD`, nếu thiếu sẽ dừng với thông báo lỗi. Đây là biện pháp để không chạy với mật khẩu rỗng.
- `depends_on: postgres: condition: service_healthy` — app chỉ khởi động sau khi postgres báo healthy.
- Các biến VNPay (`VNPAY_TMN_CODE`, `VNPAY_HASH_SECRET`, `VNPAY_PAY_URL`, `VNPAY_RETURN_URL`, `VNPAY_IPN_URL`) được khai báo rỗng để truyền từ môi trường host vào.

### Service `postgres`

- `image: pgvector/pgvector:pg17` — PostgreSQL 17 kèm extension pgvector (cần cho vector store của module `ai`).
- Cổng: `"${DB_HOST_PORT:-5434}:5432"` — host **5434** (mặc định) ánh xạ vào container 5432. Dùng 5434 để tránh đụng Postgres cài sẵn trên máy dev (thường chiếm 5432).
- `volumes: postgres-data:/var/lib/postgresql/data` — dữ liệu bền qua volume named.
- `healthcheck`: `pg_isready -U $$POSTGRES_USER -d $$POSTGRES_DB`, `interval 5s`, `timeout 5s`, `retries 10`, `start_period 30s`.

---

## 2. Dockerfile (image API)

File `backend/Dockerfile` — build multi-stage:

**Stage builder:**
- `FROM eclipse-temurin:25-jdk-alpine AS builder` — JDK Temurin 25.
- `RUN apk add --no-cache maven`; `ENV MAVEN_OPTS="-Djava.net.preferIPv4Stack=true"`.
- Copy `pom.xml` rồi `mvn ... dependency:go-offline` **trước** khi copy `src` — tận dụng layer cache: dependency chỉ tải lại khi `pom.xml` đổi.
- `mvn ... clean package -DskipTests` — bỏ test khi build image (test đã chạy ở CI).

**Stage runtime:**
- `FROM eclipse-temurin:25-jre-alpine` — chỉ JRE 25 (image nhỏ hơn).
- `addgroup -S spring && adduser -S spring` + `USER spring` — chạy **non-root** để giảm bề mặt tấn công.
- Copy artifact `/build/target/app.jar` (khớp `<finalName>app</finalName>` trong `pom.xml`).
- `EXPOSE 8081`.
- `ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]` — `MaxRAMPercentage=75` để JVM dùng 75% RAM container cấp (phù hợp môi trường container có giới hạn bộ nhớ).

---

## 3. Triển khai Railway

Theo `DEPLOY_RAILWAY.md` — ba service:

- **web**: React SPA build bằng Node.js, phục vụ bằng **Caddy** trên cổng **8080**.
- **api**: Spring Boot build từ `backend/Dockerfile`, chạy cổng **8081**.
- **Postgres**: PostgreSQL bền, **không** expose public.
- **Media public**: bucket R2 private `laptopstore-products`, phục vụ qua Cloudflare Worker `laptopstore-media`.

### Proxy và networking

Caddy proxy các đường dẫn `/api/v1`, `/oauth2`, `/login/oauth2` và legacy `/uploads` tới `BACKEND_UPSTREAM` qua mạng private của Railway. VNPay gọi IPN qua domain public của `web` dùng chính proxy này. API redirect media legacy sang CDN; web load ảnh trực tiếp từ CDN.

Biến quan trọng: `BACKEND_UPSTREAM=http://${{api.RAILWAY_PRIVATE_DOMAIN}}:8081` (trên service web).

### Health check

- web: `/healthz`.
- api: `/api/v1/health` — endpoint này **bao gồm kiểm tra database** (xác nhận trong `backend/src/main/java/org/akira/laptopstore/health/controller/HealthController.java`: `@RequestMapping("/api/v1")` + `@GetMapping("/health")`, trả `503 SERVICE_UNAVAILABLE` nếu DB không `UP`).

### Media R2 + Cloudflare Worker

Worker trong thư mục `cloudflare/` đọc bucket private `laptopstore-products`; endpoint `r2.dev` bị tắt. Mặc định `MEDIA_BASE_URL=https://laptopstore-media.ladux-media.workers.dev`. Các biến R2 đặt trên service `api` (xem bảng ở mục 4). Khi lưu ảnh, API gửi file mới tới key `uploads/products/<product-id>/<uuid>.<extension>` hoặc `images/brands/<brand-id>/<uuid>.<extension>`; nếu R2 từ chối thì catalog save rollback. API dọn draft R2 chưa liên kết sau 7 ngày. Rollback nhanh: đặt `MEDIA_R2_ENABLED=false` (vẫn giữ API build có Flyway V27 và Worker phục vụ file đã publish).

---

## 4. Bảng biến môi trường (theo nhóm)

Nguồn chuẩn: `backend/src/main/resources/application.properties` (mỗi property dạng `${ENV_VAR:default}`). Các biến bổ sung cho prod lấy từ `DEPLOY_RAILWAY.md`.

### DB

| Biến | Property / mặc định | Ghi chú |
|---|---|---|
| `DB_HOST` | `spring.datasource.url` host (mặc định `localhost`) | Railway: `${{Postgres.PGHOST}}` |
| `DB_PORT` | mặc định `5432` | Railway: `${{Postgres.PGPORT}}` |
| `DB_NAME` | mặc định `laptop_store` | — |
| `DB_USERNAME` | mặc định `postgres` | — |
| `DB_PASSWORD` | mặc định `postgres` (dev) | Prod: bí mật; compose bắt buộc (`:?`) |
| `DB_HOST_PORT` | compose, mặc định `5434` | Cổng host của postgres container |
| `FLYWAY_LOCATIONS` | `classpath:db/migration` (app.properties) / `classpath:db/migration,classpath:db/seed` (compose) | — |
| `SPRING_JPA_SHOW_SQL` | `spring.jpa.show-sql`, mặc định `false` | Prod đặt `false` |

### JWT

| Biến | Property / mặc định | Ghi chú |
|---|---|---|
| `JWT_SECRET` | `app.jwt.secret` (có default dev) | Prod: secret sinh ngẫu nhiên, giữ private |
| `JWT_ACCESS_EXP_MS` | `app.jwt.access-token-expiration-ms`, **900000** (15 phút) | Access token |
| `JWT_REFRESH_EXP_MS` | `app.jwt.refresh-token-expiration-ms`, **604800000** (7 ngày) | Refresh token |
| — | `app.jwt.refresh-cookie-name=refresh_token` | Tên cookie refresh (cố định) |

### VNPay

| Biến | Property / mặc định | Ghi chú |
|---|---|---|
| `VNPAY_TMN_CODE` | `vnpay.tmn-code`, mặc định `DEMO_TMN_CODE` | Mã merchant |
| `VNPAY_HASH_SECRET` | `vnpay.hash-secret`, mặc định `DEMO_HASH_SECRET_KEY_FOR_SANDBOX` | Secret ký |
| `VNPAY_PAY_URL` | `vnpay.pay-url`, mặc định `https://sandbox.vnpayment.vn/paymentv2/vpcpay.html` | Sandbox |
| `VNPAY_RETURN_URL` | `vnpay.return-url`, mặc định `http://localhost:5173/payment/vnpay-return` | Prod: `https://<web-domain>/payment/vnpay-return` |
| `VNPAY_IPN_URL` | `vnpay.ipn-url`, mặc định `http://localhost:8081/api/v1/payments/vnpay/ipn` | Prod: `https://<web-domain>/api/v1/payments/vnpay/ipn` |

### AI

| Biến | Property / mặc định | Ghi chú |
|---|---|---|
| `AI_ENABLED` | `app.ai.enabled`, mặc định `true` | CI đặt `false` |
| — | `app.ai.provider=deepseek` | Cố định |
| `DEEPSEEK_API_KEY` | `spring.ai.deepseek.api-key`, mặc định rỗng | Secret |
| `DEEPSEEK_CHAT_MODEL` | `spring.ai.deepseek.chat.model`, mặc định **`deepseek-flash`** | Model chat |
| `GOOGLE_GENAI_API_KEY` | `spring.ai.google.genai.embedding.api-key` | Secret (embedding Gemini) |
| `GEMINI_EMBEDDING_MODEL` | `spring.ai.google.genai.embedding.text.model`, mặc định **`gemini-embedding-001`** | Model embedding |
| — | `spring.ai.vectorstore.pgvector.dimensions=3072` | Số chiều vector PgVector |
| `AI_TIMEOUT_MS` | `app.ai.timeout-ms`, mặc định `10000` | — |
| `AI_RATE_LIMIT_*` | guest 10/phút, user 30/phút (mặc định) | Rate limit chat |

### OAuth2 Google

| Biến | Property / mặc định | Ghi chú |
|---|---|---|
| `GOOGLE_CLIENT_ID` | `...google.client-id`, mặc định `disabled-google-client-id` | — |
| `GOOGLE_CLIENT_SECRET` | `...google.client-secret`, mặc định `disabled-google-client-secret` | Secret |
| `GOOGLE_OAUTH_REDIRECT_URI` | `...google.redirect-uri`, mặc định `{baseUrl}/login/oauth2/code/{registrationId}` | Prod phải khớp redirect URI đăng ký ở Google |
| `OAUTH2_SUCCESS_REDIRECT` | `app.oauth2.success-redirect`, mặc định `http://localhost:5173/auth/oauth2/success` | — |
| `OAUTH2_FAILURE_REDIRECT` | `app.oauth2.failure-redirect`, mặc định `http://localhost:5173/login?oauth2Error=true` | — |
| — | scope `openid,profile,email`; grant `authorization_code` | Cố định |

### CORS

| Biến | Property / mặc định | Ghi chú |
|---|---|---|
| `CORS_ALLOWED_ORIGIN_PATTERNS` | `app.cors.allowed-origin-patterns`, mặc định `http://localhost:5173,http://localhost:3000,http://127.0.0.1:*` | Prod thêm domain public web/api |

### Mail (SMTP)

| Biến | Property / mặc định | Ghi chú |
|---|---|---|
| `SPRING_MAIL_HOST` | `spring.mail.host`, mặc định `smtp.gmail.com` | — |
| `SPRING_MAIL_PORT` | `spring.mail.port`, mặc định `587` | STARTTLS |
| `MAIL_USERNAME` | `spring.mail.username`, mặc định `laduxshop@gmail.com` | — |
| `MAIL_PASSWORD` | `spring.mail.password`, mặc định rỗng | Secret (app password) |
| `MAIL_FROM` | `app.mail.from` | Mặc định theo `MAIL_USERNAME` |
| `MAIL_DEFAULT_TO` | `app.mail.default-to` | Mặc định theo `MAIL_USERNAME` |

### Swagger

| Biến | Property / mặc định | Ghi chú |
|---|---|---|
| `SWAGGER_ENABLED` | `app.swagger.enabled` + `springdoc.*.enabled`, mặc định `true` | Prod: `false` để khóa API docs; UI tại `/swagger-ui.html`, docs tại `/v3/api-docs` |

### Upload / R2

| Biến | Property / mặc định | Ghi chú |
|---|---|---|
| `MEDIA_BASE_URL` | `app.media-base-url`, mặc định `https://laptopstore-media.ladux-media.workers.dev` | CDN Cloudflare Worker |
| `MEDIA_R2_ENABLED` | `app.media.r2.enabled`, mặc định `false` | Bật khi API có Flyway V27 |
| `MEDIA_R2_ENDPOINT` | `app.media.r2.endpoint`, mặc định rỗng | `https://<account-id>.r2.cloudflarestorage.com` |
| `MEDIA_R2_BUCKET` | `app.media.r2.bucket`, mặc định `laptopstore-products` | — |
| `MEDIA_R2_ACCESS_KEY_ID` | `app.media.r2.access-key-id`, mặc định rỗng | Secret |
| `MEDIA_R2_SECRET_ACCESS_KEY` | `app.media.r2.secret-access-key`, mặc định rỗng | Secret |
| — | `spring.servlet.multipart.max-file-size=5MB`, `max-request-size=16MB` | Giới hạn upload |

### Khác

| Biến | Property / mặc định | Ghi chú |
|---|---|---|
| `PORT` | `server.port`, mặc định `8081` | Railway api: `8081` |
| `AUTH_COOKIE_SECURE` | `server.servlet.session.cookie.secure`, mặc định `false` | Prod: `true` (cookie Secure qua HTTPS) |
| `SPRING_PROFILES_ACTIVE` | mặc định `dev` (compose) | Prod: `prod` |
| `ORDER_EXPIRE_CHECK_INTERVAL_MS` | `app.order.expire-check-interval-ms`, mặc định `60000` | Job hết hạn đơn |

---

## 5. Pipeline CI

File `.github/workflows/ci.yml` — trigger push `main`/`master` và mọi pull request. Hai job song song.

### Job `backend` (Java)

- `runs-on: ubuntu-latest`, working-directory `backend`.
- Service `postgres: image: postgres:17` (POSTGRES_DB `laptop_store`, user/pass `postgres`), map cổng `5432:5432`, healthcheck `pg_isready`.
- Env job: `DB_HOST=localhost`, `DB_PORT=5432`, `AI_ENABLED="false"`.
- **Java 25 temurin** (`actions/setup-java@v4`, `java-version: "25"`, cache maven).
- Lệnh verify:
  ```
  bash ./mvnw -B verify \
    -Dcart.test.jdbc-url=jdbc:postgresql://localhost:5432/laptop_store \
    -Dcart.test.username=postgres \
    -Dcart.test.password=postgres
  ```
  Các `-Dcart.test.*` truyền thông tin DB cho integration test của cart (Testcontainers/JDBC).
- Upload `backend/target/surefire-reports/` (nếu có).

### Job `frontend` (TypeScript)

- working-directory `frontend`, **Node 22** (`actions/setup-node@v4`, cache npm).
- `npm ci` → `npm test` (Vitest) → `npm run build` → `npx playwright install --with-deps chromium` → `npm run test:e2e` (Playwright).
- Upload `frontend/playwright-report/` khi fail.

Version thư viện (từ `backend/pom.xml` và context): Spring Boot **4.1.1**, Spring AI BOM **2.0.2**, MapStruct **1.5.5.Final**, jjwt **0.12.6**, springdoc **3.2.0**, AWS SDK S3 **2.59.15**, ArchUnit **1.5.0**.

---

## 6. Khác biệt dev vs prod

| Khía cạnh | Dev (mặc định) | Prod (Railway, theo `DEPLOY_RAILWAY.md`) |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | `dev` | `prod` |
| `AUTH_COOKIE_SECURE` | `false` | `true` (cookie refresh Secure qua HTTPS) |
| `SPRING_JPA_SHOW_SQL` | `false` | `false` |
| `SWAGGER_ENABLED` | `true` (xem `/swagger-ui.html`, `/v3/api-docs`) | thường `false` để khóa API docs |
| Seed demo | compose bật `db/seed` | `APP_SEED_DEMO_DATA=false` + `ADMIN_BOOTSTRAP_EMAIL` / `ADMIN_BOOTSTRAP_PASSWORD` cho admin khởi tạo |
| DB | postgres container (host 5434) | Postgres service Railway private |
| Media | mặc định database mode (`MEDIA_R2_ENABLED=false`) | R2 bật khi sẵn sàng |

**Vận hành:** migration Flyway chạy tự động khi API khởi động; **không** bật seed demo ở prod nếu chưa review. Backup Postgres trước thay đổi lớn. Sau deploy phải test thật login/đăng ký/ảnh sản phẩm/checkout/callback — endpoint health `UP` không thay thế kiểm thử end-to-end. Không commit secret/`.env` (Golden Rule #7 trong `backend/AGENTS.md`).

---

## 7. Chênh lệch phiên bản Java 21 vs Java 25 (KHÔNG phải lỗi cần sửa)

Có một **chênh lệch có chủ đích** về phiên bản Java giữa hai nơi:

- `backend/pom.xml` khai báo `<java.version>21</java.version>` — đây là **mức ngôn ngữ / bytecode target** mà Maven compile sang. Nghĩa là mã nguồn chỉ dùng tính năng ngôn ngữ tới Java 21 và sinh bytecode Java 21.
- `backend/Dockerfile` dùng `eclipse-temurin:25-jdk-alpine` (build) và `eclipse-temurin:25-jre-alpine` (runtime); `.github/workflows/ci.yml` cũng `java-version: "25"` — tức **runtime/CI chạy trên JVM 25**.

**Giải thích:** JVM 25 chạy được bytecode biên dịch cho Java 21 (tương thích ngược). Giữ `java.version=21` làm baseline ngôn ngữ (ổn định, nhiều công cụ hỗ trợ) trong khi chạy trên JRE 25 mới hơn (bản LTS mới, cải thiện GC/hiệu năng) là một lựa chọn hợp lệ, phổ biến. **Đây không phải lỗi**: không nên "đồng bộ" bằng cách nâng `java.version` lên 25 hay hạ image xuống 21 nếu không có yêu cầu rõ ràng — chỉ cần ghi nhận và hiểu sự chênh lệch này khi vận hành.
