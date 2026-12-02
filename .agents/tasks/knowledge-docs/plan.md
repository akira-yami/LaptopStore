# Implementation Plan — Bộ tài liệu tri thức LaptopStore (docs/knowledge/)

Mục tiêu: viết bộ tài liệu `.md` tiếng Việt, sâu, grounded vào code thật, vào thư mục
`c:\Users\ADMIN\OneDrive\Desktop\j2ee\LaptopStore\docs\knowledge\`.

Đây là task viết tài liệu — KHÔNG sửa code, KHÔNG build/test chương trình. "Verify" của mỗi
item là: file tồn tại, đúng đường dẫn, và mọi trích dẫn (đường dẫn file, tên entity/bảng, endpoint,
version thư viện) khớp với nguồn trong repo đã khảo sát (liệt kê trong Digest). Grep để kiểm
tra một symbol được trích dẫn có thật trong code là hợp lệ ở đây vì đây là tài liệu, không có
suite test cho prose.

## Sơ đồ đánh số + tên file (CHỐT)

Nhóm A — Tổng thể & vận hành (tiền tố 00–01):
- `docs/knowledge/README.md` — index, phân nhóm A/B/C, liên kết tất cả file
- `docs/knowledge/00-kien-truc-tong-the.md`
- `docs/knowledge/01-deployment-va-van-hanh.md`

Nhóm B — Nghiệp vụ, mỗi module 1 file (tiền tố 10–21):
- `docs/knowledge/10-nghiep-vu-auth.md`
- `docs/knowledge/11-nghiep-vu-user.md`
- `docs/knowledge/12-nghiep-vu-catalog.md`
- `docs/knowledge/13-nghiep-vu-cart.md`
- `docs/knowledge/14-nghiep-vu-order.md`
- `docs/knowledge/15-nghiep-vu-payment.md`
- `docs/knowledge/16-nghiep-vu-promotion.md`
- `docs/knowledge/17-nghiep-vu-inventory.md`
- `docs/knowledge/18-nghiep-vu-procurement.md`
- `docs/knowledge/19-nghiep-vu-review.md`
- `docs/knowledge/20-nghiep-vu-ai.md`
- `docs/knowledge/21-cross-cutting-security-config-exception-common.md`

Nhóm C — Công nghệ, mỗi công nghệ 1 file (tiền tố 30–42):
- `docs/knowledge/30-spring-boot-web-mvc.md`
- `docs/knowledge/31-spring-data-jpa.md`
- `docs/knowledge/32-spring-security-jwt-oauth2.md`
- `docs/knowledge/33-postgresql-flyway.md`
- `docs/knowledge/34-mapstruct-lombok.md`
- `docs/knowledge/35-archunit.md`
- `docs/knowledge/36-vnpay-gateway.md`
- `docs/knowledge/37-react-typescript-vite-router.md`
- `docs/knowledge/38-axios-jwt-interceptor.md`
- `docs/knowledge/39-tailwindcss.md`
- `docs/knowledge/40-testing.md`
- `docs/knowledge/41-spring-ai-deepseek-gemini-pgvector.md`
- `docs/knowledge/42-cloudflare-r2-media.md`

Tổng: 1 index + 2 (A) + 12 (B) + 13 (C) = 28 file.

## Quy ước viết chung (áp dụng mọi file)

- Tiếng Việt, giải thích "tại sao" không chỉ "là gì". Tránh tutorial chung.
- Mỗi khẳng định kỹ thuật phải kèm tham chiếu: đường dẫn file (relative từ repo root), tên
  class/entity/bảng/endpoint hoặc version thư viện.
- Dùng bảng cho endpoint/entity/biến môi trường. Dùng mermaid cho luồng khi cần (giữ cú pháp
  giống các doc trong `backend/docs/architecture/`).
- Không copy nguyên văn tài liệu `backend/docs/architecture/` — tổng hợp lại, đối chiếu code,
  thêm đường dẫn class thật.

---

## Các item (theo thứ tự phụ thuộc)

- [ ] 1. Viết nhóm A: kiến trúc tổng thể + deployment.
      Files: `docs/knowledge/00-kien-truc-tong-the.md`, `docs/knowledge/01-deployment-va-van-hanh.md`
      00: Modular Monolith feature-first (base package `org.akira.laptopstore`, 16 module:
      ai/auth/cart/catalog/common/config/exception/health/inventory/mail/order/payment/
      procurement/promotion/review/security/user); ownership 4 owner (trích `03-ownership.md`);
      allowlist phụ thuộc giữa module (trích `04-dependencies.md` VÀ đối chiếu
      `ALLOWED_BUSINESS_DEPENDENCIES` trong `ModuleArchitectureTest.java`); 5 Golden Rules lấy
      từ `backend/AGENTS.md`; cách ArchUnit ép ranh giới (4 test trong
      `ModuleArchitectureTest.java` + `CartArchitectureTest.java`); quy ước Flyway V1..V28 + seed;
      BigDecimal NUMERIC(19,2)/Instant TIMESTAMPTZ (trích `05-data-and-consistency.md`).
      01: docker-compose.yml (app + `pgvector/pgvector:pg17`, cổng host 5434→5432, healthcheck
      pg_isready, FLYWAY_LOCATIONS gồm db/seed); Dockerfile multi-stage Temurin 25 JDK→JRE
      alpine, finalName `app.jar`, EXPOSE 8081, MaxRAMPercentage=75; Railway (DEPLOY_RAILWAY.md:
      web Caddy :8080, api :8081, Postgres private, R2+Cloudflare Worker, health
      `/api/v1/health`); CI (.github/workflows/ci.yml: backend Java 25 + postgres:17 service +
      `mvnw -B verify`; frontend Node 22 + vitest + build + Playwright chromium); bảng đầy đủ biến
      môi trường từ application.properties (DB, JWT, VNPay, AI/DeepSeek/Gemini/PgVector, Mail,
      Swagger, Upload/R2, OAuth2, CORS) + khác biệt dev vs prod (SPRING_PROFILES_ACTIVE,
      AUTH_COOKIE_SECURE, SWAGGER_ENABLED, APP_SEED_DEMO_DATA).
      Verify: 2 file tồn tại; mọi version (Spring Boot 4.1.1, Java 21 trong pom nhưng Java 25 ở
      Dockerfile/CI — nêu rõ chênh lệch này), cổng và biến môi trường khớp nguồn đã đọc.

- [ ] 2. Viết 12 file nghiệp vụ nhóm B (một pattern lặp cho 11 module + 1 file cross-cutting).
      Files: `docs/knowledge/10-nghiep-vu-auth.md` … `20-nghiep-vu-ai.md`,
      `docs/knowledge/21-cross-cutting-security-config-exception-common.md`
      Mỗi file module: trách nhiệm; entity & bảng (từ `*/entity/*.java` và ERD
      `11/12-*.md`); API chính (từ `*Controller.java` + `07-api-contracts.md`); luồng nghiệp vụ
      (từ `06-business-flows.md` + service impl); bất biến/ràng buộc; điểm tích hợp cross-module
      qua Service Contract/DTO (từ `04-dependencies.md`). Nội dung bắt buộc theo từng module ghi
      trong Digest. Trước khi viết mỗi file, đọc service impl chính của module đó để xác nhận tên
      method/flow (đừng chỉ dựa doc kiến trúc).
      Verify: 12 file tồn tại; entity/bảng/endpoint/mã lỗi trích dẫn khớp code (grep nhanh tên
      class/endpoint trong module tương ứng).

- [ ] 3. Viết 13 file công nghệ nhóm C.
      Files: `docs/knowledge/30-*.md` … `42-*.md`
      Mỗi file: công nghệ đó được dùng CỤ THỂ trong dự án (config, version từ pom.xml/package.json,
      pattern, đường dẫn class). Nội dung bắt buộc theo Digest.
      Verify: 13 file tồn tại; mọi version khớp pom.xml/package.json; mọi class/config trích dẫn
      tồn tại trong repo.

- [ ] 4. Viết index `docs/knowledge/README.md`.
      Files: `docs/knowledge/README.md`
      Bảng phân nhóm A/B/C liên kết tới cả 27 file còn lại theo đúng tên ở trên; mô tả 1 dòng
      mục đích mỗi file; nêu nguồn gốc (đối chiếu `backend/docs/architecture/` + code thật).
      Làm SAU item 1–3 để link không trỏ file thiếu.
      Verify: README tồn tại, chứa link tới đủ 27 file (đếm link = 27), không link gãy.

---

## Digest

Task kiểu tài liệu: không có build/test suite cho nội dung. Lệnh verify thực dụng (Windows cmd):
`dir /b docs\knowledge` để xác nhận 28 file; grep (`findstr /s /i "<symbol>" backend\src ...`) để
xác nhận một symbol được trích dẫn tồn tại. Không chạy `mvn`/`npm` vì không đổi code.

### Nguồn đã đọc và xác minh trong khảo sát (dùng chung cho mọi file)

- Build backend: `backend/pom.xml` — Spring Boot parent **4.1.1**; `<java.version>21`; Spring AI
  BOM **2.0.2** (`spring-ai-starter-model-deepseek`, `spring-ai-starter-model-google-genai-embedding`,
  `spring-ai-starter-vector-store-pgvector`); MapStruct **1.5.5.Final** + `lombok-mapstruct-binding`
  0.2.0; jjwt **0.12.6** (api/impl/jackson); springdoc-openapi **3.2.0**; AWS SDK S3 **2.59.15**;
  ArchUnit **1.5.0**; Testcontainers (postgresql, junit-jupiter); `spring-boot-starter-flyway`,
  `-webmvc`, `-data-jpa`, `-security`, `-security-oauth2-client`, `-validation`, `-mail`; finalName
  `app`. Lưu ý chênh lệch Java 21 (pom) vs Java 25 (Dockerfile/CI) — phải ghi rõ, không "sửa".
- Config: `backend/src/main/resources/application.properties` — DB `${DB_HOST:localhost}:${DB_PORT:5432}`;
  `ddl-auto=validate`; `flyway.locations=classpath:db/migration`; JWT `app.jwt.*`
  (access 900000ms, refresh 604800000ms, cookie `refresh_token`); AI `app.ai.*`, `spring.ai.deepseek.*`
  (`deepseek-flash`), `spring.ai.google.genai.embedding.*` (`gemini-embedding-001`),
  `spring.ai.vectorstore.pgvector.dimensions=3072`; VNPay `vnpay.*` (pay-url sandbox, return-url,
  ipn-url); OAuth2 Google; `server.port=${PORT:8081}`; CORS `app.cors.allowed-origin-patterns`;
  media/R2 `app.media.*`; multipart 5MB/16MB; mail SMTP Gmail; `app.swagger.enabled`,
  `springdoc.swagger-ui.path=/swagger-ui.html`.
- Deploy: `backend/docker-compose.yml` (app + `pgvector/pgvector:pg17`, host port `5434`,
  FLYWAY_LOCATIONS db/migration,db/seed); `backend/Dockerfile` (Temurin 25 JDK builder → 25 JRE
  alpine, user spring, EXPOSE 8081); `DEPLOY_RAILWAY.md`; `.github/workflows/ci.yml`.
- Kiến trúc: `backend/docs/architecture/README.md`, `01-overview.md`, `03-ownership.md`,
  `04-dependencies.md`, `05-data-and-consistency.md`, `06-business-flows.md`, `07-api-contracts.md`,
  `08-security.md`, `11-entity-model.md`, `12-ERD-LaptopStore.md`, `13-roles-and-functions.md`;
  `backend/AGENTS.md` (Golden Rules). ĐÂY LÀ SOURCE, không re-verify line number.
- ArchUnit thật: `backend/src/test/java/org/akira/laptopstore/architecture/ModuleArchitectureTest.java`
  (4 test: controller↛repository; cart security chỉ ở controller; không import entity/repository
  module khác trừ enum; allowlist `ALLOWED_BUSINESS_DEPENDENCIES`; cycle-free bỏ qua controller→security)
  và `cart/CartArchitectureTest.java`.
- Flyway: `backend/src/main/resources/db/migration/V1__…V28__…` (28 file, xem danh sách bên dưới)
  + seed repeatable `db/seed/R__seed_*.sql`.

### Danh sách migration (trích dẫn trong 33-postgresql-flyway.md và các file nghiệp vụ liên quan)

V1 init_schema, V2 create_catalog_schema, V3 align_catalog_entity_columns, V4 update_product_images_to_uploads,
V5 fix_vnpay_transaction_constraints, V6 normalize_order_packing_status, V7 add_payment_transaction_unique_constraints,
V8 scope_order_idempotency_key_to_user, V9 add_order_notes, V10 create_loyalty_schema,
V11 add_cod_cancellation_requests, V12 create_refund_requests, V13 create_store_credit,
V14 add_google_oauth_identity, V15 enable_smart_search_and_vector_store, V16 add_usernames,
V17 add_user_avatar_and_email_verification, V18 add_purpose_to_email_verification_otps,
V19 unify_refund_and_order_hold, V20 add_cod_collection_and_review_moderation_audit,
V21 add_discount_price_to_product_variants, V22 allow_cancellation_store_credit,
V23 queue_catalog_embedding_changes, V24 populate_brand_logos, V25 create_product_media,
V26 add_featured_coupons, V27 track_r2_product_media, V28 enforce_one_default_address_per_user.

### Nhóm B — tham chiếu bắt buộc theo từng file

**10-auth** — `auth/` (16 file). Entity: `RefreshToken` (`refresh_tokens`, `token_hash` UQ, `family_id`,
`expires_at`, `used_at`, `revoked_at`). Controller: `AuthController` (`/api/v1/auth/register|login|refresh|logout`).
Flow: đăng ký/đăng nhập/refresh rotation (`06-business-flows.md`, SD-05, SD-06). Tích hợp: auth→user,
auth→security (JwtService/PasswordEncoder, OAuth2 handler). Cross-ref file 32. Grep đối chiếu service impl
trong `auth/service/impl`.

**11-user** — `user/` (38 file). Entity: `User`, `Role`, `Address`, `UserAvatar`, `EmailVerificationOtp`,
`EmailVerificationPurpose` (bảng users/roles/user_roles/addresses). Controller: `UserController`,
`AdminUserController`, `UserAvatarController`. Bất biến: `normalizeAndValidateRequestedRoles` (`rank < actorMaxRank`,
`403 FORBIDDEN_ROLE_OPERATION`, không gán ROLE_ADMIN qua API); V28 một default address/user;
V16 usernames; V17 avatar+email verification. API `/me`, `/me/addresses`, `/admin/users` (PageResponse).

**12-catalog** — `catalog/` (83 file, lớn nhất). Entity: `Brand`,`Category`,`Product`,`ProductVariant`
(sku UQ, quantity, status, price, discountPrice V21),`ProductImage`,`ProductMedia` (V25/V27 R2),
`ProductSpecification`. Controller: `ProductController`,`AdminProductController`,`BrandController`,
`AdminBrandController`,`CategoryController`,`AdminCategoryController`,`DiscoveryController`,
`ProductMediaController`,`LegacyProductMediaController`. Contract: `CatalogCartQueryService`,
`CatalogCheckoutService` (lockAndGetCheckoutVariants), `changeVariantQuantity` (chỉ inventory gọi).
Bất biến: catalog KHÔNG đổi quantity; `/products/search` + availableConfiguration; embedding job
`ai_catalog_embedding_jobs` (V23) ghi cùng transaction.

**13-cart** — `cart/` (13 file). Entity: `Cart`,`CartItem` (carts.user_id UQ). Controller `CartController`
(`/api/v1/me/cart/**`, `hasRole('USER')`). Contract: `CartVariantSnapshot`, `lockAndGetCheckoutCart`,
`clearPurchasedItems`. ArchUnit đặc biệt: `CartArchitectureTest` + rule cart security chỉ ở controller.

**14-order** — `order/` (37 file). Entity: `Order` (order_code UQ, idempotency_key UQ scope user V8,
refund_hold V19, notes V9, shipping snapshot),`OrderItem`,`OrderStatusHistory`. Enum
`OrderStatus`, `CheckoutPaymentMethod`. State machine: `order/statemachine/OrderStateMachine.java` —
bảng chuyển trạng thái đầy đủ từ `06-business-flows.md`. Contract: `getPayableOrder`,
`recordVerifiedPayment`, `OrderRefundService` (prepare/confirm/releaseRefundHold). Checkout: khóa
cart→variants↑→coupon; idempotency; rollback. `order/scheduler` expire check
(`app.order.expire-check-interval-ms`). Tích hợp order→user,cart,catalog,inventory,promotion.

**15-payment** — `payment/` (43 file). Entity: `Payment` (order_id FK+UQ),`PaymentTransaction`,
`RefundRequest`,`RefundRequestEvidence`, StoreCredit (`StoreCreditService`/`StoreCreditRepository`/
`StoreCreditResponse`, bảng V13/V22). Enum: `PaymentMethod`,`PaymentProvider`,`PaymentStatus`,
`PaymentTransactionStatus`,`RefundRequestStatus`. Controller: `PaymentController`,`PaymentCallbackController`,
`PaymentTransactionController`,`RefundRequestController`,`StoreCreditController`. Integration:
`payment/integration/VnPayGateway.java`. Flow: COD `PUT /payments/cod` (collectedBy V20); online attempt
PENDING + idempotency, callback xác minh ngoài transaction; refund-request hợp nhất → StoreCredit +
PaymentStatus.REFUNDED; SELF_* forbidden. Cross-ref file 36.

**16-promotion** — `promotion/` (38 file). Entity: `Coupon` (code UQ, featured V26),`CouponUsage`
(order_id UQ),`LoyaltyAccount`,`LoyaltyTransaction` (schema V10). Enum `promotion/enums`. Controller:
`AdminCouponController`,`PublicCouponController` (`/coupons/featured`),`MeCouponController` (preview),
`CouponUsageController`,`MeLoyaltyController`. Contract: `lockAndEvaluateForCheckout`,`reserveForOrder`,
`releaseForOrder`; loyalty `reversePointsForReturnedOrder` (REVERSE_ORDER). promotion→Không (allowlist).

**17-inventory** — `inventory/` (13 file). Entity: `StockMovement` (operation_key UQ, before/after/delta,
variant_id/created_by_user_id FK). Controller `InventoryController` (`/admin/inventory/variants/{id}/adjust`
operationKey `adj-{variantId}-{idempotencyKey}`; `/staff/inventory/movements`). Contract: `deductForOrder`,
`restoreForOrder`,`receivePurchase` (List<PurchaseStockReceipt>),`adjustStock`,`restoreForReturnedOrder`.
Bất biến: inventory là owner DUY NHẤT đổi `product_variants.quantity`, luôn ghi `stock_movements` cùng
transaction, khóa variant ID↑, không âm. inventory→catalog,user.

**18-procurement** — `procurement/` (23 file). Entity: `Supplier` (ACTIVE/INACTIVE),`PurchaseOrder`,
`PurchaseOrderItem` (received_quantity). Controller `SupplierController`,`PurchaseOrderController`
(`/staff/purchase-orders`,`/receive`,`/close`). Flow `PurchaseOrderServiceImpl.receivePurchaseOrder`:
khóa phiếu→`receivePurchase`→kiểm OVER_RECEIVE→PARTIALLY_RECEIVED/RECEIVED; CLOSED từ chối receive;
INVALID_PO_STATE. procurement→catalog,inventory.

**19-review** — `review/` (14 file). Entity: `Review` (order_item_id FK+UQ, rating 1..5, visible,
moderation V20). Controller `ReviewController` (`/products/{id}/reviews`,`/me/reviews`),
`StaffReviewController` (`/staff/reviews/{id}/visibility`, moderatedBy/moderatedAt/moderationNote ≤500).
Bất biến: chỉ tạo khi order item thuộc actor + đơn DELIVERED; UQ order_item_id chống đồng thời.
review→order,catalog (`getDeliveredItem`).

**20-ai** — `ai/` (33 file). Controller `ChatbotController` (`/api/v1/chatbot/chat`,`/contextual-chat`),
`SmartFitController`,`AIController`. Client `AIModelClient`/`DeepSeekAIClient`; config `AIProperties`,
`AiRateLimitConfig/Interceptor/Properties` (guest 10/user 30 per min), `ChatBotConfig`,
`BoundedChatMemoryRepository`, `AiEnvironmentPostProcessor`. Service `AIServiceImpl`,`ChatbotService`,
`ChatbotCatalogService`,`ProductEmbeddingService`,`CatalogEmbeddingSyncWorker`,`EmbeddingStartupIndexer`,
`SmartFitService`,`LaduxGuardrails`. Tool `ChatbotTools`,`LaduxToolSession` (≤4 vòng, ≤8 đọc). Hybrid RAG
DiscoveryService + PgVector; chỉ ID từ vector, giá/tồn từ catalog contract. ai→catalog,order,promotion.
Cross-ref file 41.

**21-cross-cutting** — `security/` (10), `config/`, `exception/` (6), `common/` (8), + `mail/` (9).
security: `SecurityConfig`,`JwtAuthenticationFilter`,`JwtTokenProvider`,`JwtProperties`,
`CustomUserDetails(Service)`,`CustomAccessDeniedHandler`,`JwtAuthenticationEntryPoint`,
`oauth2/OAuth2LoginSuccess/FailureHandler`. exception: GlobalExceptionHandler + response lỗi thống nhất
(`07-api-contracts.md` bảng mã lỗi). common: `PageResponse<T>`, util, validation. mail: `EmailService`,
listener AFTER_COMMIT (`OrderEmailNotificationListener`,`AccountEmailNotificationListener`),
`AdminEmailController`. Nêu rõ mail/security/config/exception/common là hạ tầng chung, không là module
nghiệp vụ trong allowlist ArchUnit.

### Nhóm C — tham chiếu bắt buộc theo từng file

- **30 spring-boot-web-mvc**: `spring-boot-starter-webmvc` 4.1.1; `LaptopStoreApplication.java`;
  convention `/api/v1`, PageResponse, phân trang page/size/sort (`07-api-contracts.md`); springdoc 3.2.0
  `/swagger-ui.html`.
- **31 spring-data-jpa**: `spring-boot-starter-data-jpa`; `ddl-auto=validate`; quan hệ JPA trong module,
  cross-module giữ ID (vd `StockMovement.variantId`, `OrderItem` snapshot); pessimistic lock khi checkout;
  `*/repository/*.java`.
- **32 spring-security-jwt-oauth2**: starter-security + oauth2-client; jjwt 0.12.6; `SecurityConfig`,
  `JwtTokenProvider`,`JwtAuthenticationFilter`,`CustomUserDetailsService`; BCrypt; access 15'/refresh 7d
  HttpOnly cookie `refresh_token` rotation; nạp role/status mỗi request; Google OAuth2 handler; `08-security.md`.
- **33 postgresql-flyway**: `pgvector/pgvector:pg17`; flyway 28 version + seed repeatable; NUMERIC(19,2),
  TIMESTAMPTZ; `05-data-and-consistency.md`; `db/migration/README.md`; `db/seed/README.md`.
- **34 mapstruct-lombok**: MapStruct 1.5.5.Final + Lombok + `lombok-mapstruct-binding` 0.2.0; cấu hình
  annotationProcessorPaths trong pom; ví dụ `*/mapper/*.java`.
- **35 archunit**: archunit 1.5.0; `ModuleArchitectureTest.java` (4 rule), `CartArchitectureTest.java`;
  cách map tới 5 Golden Rules; chạy trong `mvn verify`.
- **36 vnpay-gateway**: `payment/integration/VnPayGateway.java`; HMAC-SHA512; return-url + ipn-url
  (`vnpay.*`); `PaymentCallbackController` `/api/v1/payments/vnpay/ipn`; REFUNDED chặn khởi tạo lại; sandbox URL.
- **37 react-ts-vite-router**: `frontend/package.json` (react 18.3.1, react-router-dom 6.28.0, vite 6,
  typescript 5.6.3); `vite.config.ts` (proxy /api→:8081, /oauth2, alias @→src, port 5173);
  `frontend/src/modules/*` (12 module), `app/`, `layouts/`, `store/`.
- **38 axios-jwt-interceptor**: axios 1.21.0; `frontend/src/services/api/apiClient.ts`,`axiosClient.ts`;
  interceptor refresh JWT (đọc file để trích pattern thật trước khi viết).
- **39 tailwindcss**: tailwindcss 3.4.19 + postcss + autoprefixer; `frontend/src/index.css`/`styles/`;
  cấu hình (tailwind.config / postcss.config — xác nhận tồn tại khi viết).
- **40 testing**: JUnit5/Mockito/MockMvc (`spring-boot-starter-webmvc-test`), ArchUnit, Testcontainers
  postgres, `spring-security-test`; test dirs `backend/src/test/java/org/akira/laptopstore/*` + `integration`;
  Vitest 5.1.1 + RTL (`frontend/src/test`), Playwright 1.65.1 (`frontend/tests/e2e/*.spec.ts`); CI chạy cả hai.
- **41 spring-ai**: Spring AI BOM 2.0.2; deepseek `deepseek-flash`, gemini `gemini-embedding-001`,
  pgvector dimensions 3072 index NONE; `app.ai.*`; module ai (file 20) cho chi tiết; V15/V23 migration.
- **42 cloudflare-r2-media**: AWS SDK S3 2.59.15; `app.media.r2.*`; `ProductMedia` V25/V27; Cloudflare Worker
  `cloudflare/`; object key `uploads/products/<id>/<uuid>.<ext>`; MEDIA_R2_ENABLED; `DEPLOY_RAILWAY.md` phần media.
