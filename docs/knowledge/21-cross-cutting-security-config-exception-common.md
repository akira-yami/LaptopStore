# 21 — Cross-cutting: Hạ tầng chung (`security/`, `config/`, `exception/`, `common/`, `mail/`)

> Nguồn: `backend/src/main/java/org/akira/laptopstore/{security,config,exception,common,mail,health}/`, `backend/src/test/java/org/akira/laptopstore/architecture/ModuleArchitectureTest.java`.

## 1. Vì sao đây là HẠ TẦNG CHUNG

`ModuleArchitectureTest.BUSINESS_MODULES` chỉ liệt kê **11 module nghiệp vụ**: `auth, user, catalog, cart, order, payment, promotion, inventory, procurement, review, ai`. Các gói `security/`, `config/`, `exception/`, `common/`, `mail/`, `health/` **không nằm trong danh sách này**, nên chúng nằm ngoài ma trận allowlist phụ thuộc (`ALLOWED_BUSINESS_DEPENDENCIES`) và được phép dùng xuyên suốt. Đây là tầng hạ tầng kỹ thuật, không mang logic nghiệp vụ riêng.

## 2. `security/` — xác thực & phân quyền

- `SecurityConfig` (`@EnableWebSecurity`, `@EnableMethodSecurity`): hai `SecurityFilterChain` — `@Order(1)` cho OAuth2 (`/oauth2/**`, `/login/oauth2/**`), `@Order(2)` cho REST stateless (JWT). Khai báo `PasswordEncoder` (`BCryptPasswordEncoder`), `AuthenticationManager`, CORS, `SecureRandom`.
- Filter/JWT: `security/filter/JwtAuthenticationFilter`, `security/jwt/JwtTokenProvider`, `security/jwt/JwtProperties`.
- Principal: `security/principal/CustomUserDetails` + `CustomUserDetailsService` (nạp credential qua `user.service`).
- Xử lý lỗi an ninh: `CustomAccessDeniedHandler` (403), `JwtAuthenticationEntryPoint` (401).
- OAuth2: `security/oauth2/OAuth2LoginSuccessHandler` + `OAuth2LoginFailureHandler`.

**Bản đồ phân quyền URL** (thứ tự khớp trước thắng):
- Public: `/api/v1/auth/**`, `/api/v1/ai/**`, `/api/v1/health`, `/api/v1/ping`; GET `/products/**`,`/brands/**`,`/categories/**`,`/reviews/**`,`/discovery/**`,`/coupons/featured`; POST `/chatbot/chat`,`/chatbot/contextual-chat`,`/smartfit/recommend`; GET/HEAD `/uploads/**`,`/users/*/avatar`,`/products/media/**`; VNPay `/payments/vnpay/ipn|return`.
- ADMIN: `/chatbot/index-*`, `/chatbot/embedding-status`, `POST /staff/purchase-orders/*/cancel|close`, `/api/v1/admin/**`.
- STAFF+ADMIN: `/api/v1/staff/**`, GET `/admin/products|brands|categories/**`.
- USER (mua hàng): `/api/v1/me/cart/**`, `/api/v1/me/orders/**` — đặt **trước** `/api/v1/me/**` (authenticated).

## 3. `exception/` — xử lý lỗi thống nhất

- `GlobalExceptionHandler` ánh xạ mọi exception sang một response lỗi chuẩn `ErrorResponse` (record): `timestamp`, `status`, `code`, `message`, `path`, `traceId`, `fieldErrors`.
- Phân cấp: `BusinessException` (mang `HttpStatus` + `code` ổn định), `ResourceNotFoundException`, `ValidationException`, `UnauthenticatedException`.
- Mã lỗi ổn định do module ném (tham chiếu `backend/docs/architecture/07-api-contracts.md`), ví dụ đã xác minh trong code: `DUPLICATE_RESOURCE`, `INVALID_CREDENTIALS`, `FORBIDDEN_ROLE_OPERATION`, `BRAND_HAS_ACTIVE_PRODUCTS`/`CATEGORY_HAS_ACTIVE_PRODUCTS`, `OUT_OF_STOCK`, `IDEMPOTENCY_CONFLICT`, `SELF_ORDER_OPERATION_FORBIDDEN`, `REFUND_REVIEW_PENDING`, `INSUFFICIENT_STORE_CREDIT`, `COUPON_NOT_APPLICABLE`, `INVALID_PO_STATE`, `OVER_RECEIVE`.

## 4. `common/` — tiện ích dùng chung

- `common/dto/PageResponse<T>` — bao bọc kết quả phân trang (`PageResponse.from(Page)`), page từ 0, size mặc định 20, max 100.
- `common/util/VariantUtils` (định dạng tên biến thể), `common/validation/VietnamPhoneValidator` + `@ValidVietnamPhone`.
- `common/exception/*` — các exception liên quan payment (`PaymentNotFoundException`...).
- `common/` **không import** các gói `module/`, `exception/`, `config/`, `security/` để tránh phụ thuộc vòng (cycle): nó là tầng thấp nhất, chỉ chứa kiểu/tiện ích thuần.

## 5. `config/` & `mail/`

- `config/`: cấu hình kỹ thuật dùng chung (bean hạ tầng).
- `mail/`: gửi email bất đồng bộ tách khỏi nghiệp vụ qua domain event.
  - `OrderEmailNotificationListener`: `@TransactionalEventListener(phase = AFTER_COMMIT)` cho `OrderCreatedEvent` và `OrderStatusChangedEvent` — chỉ gửi khi transaction đã commit (không gửi "thư ảo" nếu rollback).
  - `AccountEmailNotificationListener`: AFTER_COMMIT cho `UserRegisteredEvent` (gói `auth.event`).
  - `AdminEmailController`: gửi email thủ công, chỉ ADMIN.
  - `EmailService`/`EmailServiceImpl`, `MailAsyncConfig` (gửi async), `OrderEmailTemplateBuilder`.

## 6. Ràng buộc kiến trúc liên quan (ArchUnit)

- `controllersMustNotDependDirectlyOnRepositories`: controller không gọi repository (Golden Rule #5).
- `cartSecurityDependenciesMustStayInControllers`: trong `cart/`, chỉ controller được phụ thuộc `security/` (resolve principal rồi truyền userId xuống service).
- Phụ thuộc giữa 11 module nghiệp vụ bị siết theo `ALLOWED_BUSINESS_DEPENDENCIES`; hạ tầng chung ở mục 1 nằm ngoài ràng buộc này.
