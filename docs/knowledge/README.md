# Bộ tài liệu tri thức LaptopStore

Đây là chỉ mục của bộ tài liệu tri thức cho dự án **LaptopStore** — một modular monolith gồm backend Spring Boot 4 (Java, base package `org.akira.laptopstore`, kiến trúc feature-first 16 module) và frontend React/TypeScript/Vite, dùng chung một PostgreSQL. Toàn bộ tài liệu được viết bằng tiếng Việt, grounded trực tiếp vào mã nguồn thật (`backend/src`, `frontend/src`, cấu hình, migration Flyway) và tài liệu kiến trúc nền tại `backend/docs/architecture/`. Mọi khẳng định kỹ thuật trong các file bên dưới đều kèm tham chiếu đường dẫn file, tên class/entity, bảng, endpoint hoặc version.

Tài liệu được chia thành ba nhóm:

- **Nhóm A — Kiến trúc & vận hành:** cái nhìn toàn hệ thống và cách đưa hệ thống lên chạy.
- **Nhóm B — Nghiệp vụ theo module:** mỗi module nghiệp vụ của backend, cộng một file hạ tầng chung (cross-cutting).
- **Nhóm C — Công nghệ & nền tảng:** từng công nghệ, framework, thư viện và tích hợp bên ngoài được dùng trong dự án.

Đường dẫn trong các liên kết dưới đây là tương đối trong thư mục `docs/knowledge/`.

## Nhóm A — Kiến trúc & vận hành

| File | Mục đích |
| --- | --- |
| [00-kien-truc-tong-the.md](00-kien-truc-tong-the.md) | Kiến trúc toàn hệ thống: kiểu kiến trúc modular monolith, cách chia 16 module, quyền sở hữu dữ liệu, allowlist phụ thuộc giữa module và các quy tắc được ArchUnit ép buộc. |
| [01-deployment-va-van-hanh.md](01-deployment-va-van-hanh.md) | Đóng gói và vận hành: Docker (compose + image multi-stage), triển khai Railway, pipeline CI, toàn bộ biến môi trường theo nhóm, và khác biệt dev vs prod. |

## Nhóm B — Nghiệp vụ theo module

| File | Mục đích |
| --- | --- |
| [10-nghiep-vu-auth.md](10-nghiep-vu-auth.md) | Nghiệp vụ xác thực: đăng ký, đăng nhập, cấp/làm mới JWT, OAuth2 Google và luồng bảo mật của module `auth`. |
| [11-nghiep-vu-user.md](11-nghiep-vu-user.md) | Nghiệp vụ người dùng: hồ sơ, vai trò, địa chỉ và quản trị tài khoản trong module `user`. |
| [12-nghiep-vu-catalog.md](12-nghiep-vu-catalog.md) | Nghiệp vụ danh mục sản phẩm: product, variant, thuộc tính và truy vấn danh mục của module `catalog`. |
| [13-nghiep-vu-cart.md](13-nghiep-vu-cart.md) | Nghiệp vụ giỏ hàng: thêm/sửa dòng hàng, snapshot biến thể (`CartVariantSnapshot`) và ràng buộc của module `cart`. |
| [14-nghiep-vu-order.md](14-nghiep-vu-order.md) | Nghiệp vụ đơn hàng: luồng checkout, máy trạng thái `OrderStateMachine`, khóa cart→variants→coupon và idempotency của module `order`. |
| [15-nghiep-vu-payment.md](15-nghiep-vu-payment.md) | Nghiệp vụ thanh toán: trạng thái thanh toán, luồng refund hợp nhất thành StoreCredit và phối hợp với `order` qua contract `OrderPaymentService`/`OrderRefundService` của module `payment`. |
| [16-nghiep-vu-promotion.md](16-nghiep-vu-promotion.md) | Nghiệp vụ khuyến mãi: coupon, điều kiện áp dụng và mã lỗi `COUPON_NOT_APPLICABLE` của module `promotion`. |
| [17-nghiep-vu-inventory.md](17-nghiep-vu-inventory.md) | Nghiệp vụ tồn kho: inventory là owner duy nhất thay đổi `product_variants.quantity` và ghi `stock_movements` trong cùng transaction. |
| [18-nghiep-vu-procurement.md](18-nghiep-vu-procurement.md) | Nghiệp vụ mua hàng: nhà cung cấp, phiếu nhập và luồng bổ sung tồn kho của module `procurement`. |
| [19-nghiep-vu-review.md](19-nghiep-vu-review.md) | Nghiệp vụ đánh giá: review và rating sản phẩm của module `review`. |
| [20-nghiep-vu-ai.md](20-nghiep-vu-ai.md) | Nghiệp vụ AI: trợ lý/tư vấn dựa trên Spring AI và tìm kiếm ngữ nghĩa của module `ai`. |
| [21-cross-cutting-security-config-exception-common.md](21-cross-cutting-security-config-exception-common.md) | Hạ tầng chung xuyên suốt: `security/`, `config/`, `exception/`, `common/`, `mail/`, `health/` — phần dùng chung cho mọi module nghiệp vụ. |

## Nhóm C — Công nghệ & nền tảng

| File | Mục đích |
| --- | --- |
| [30-spring-boot-web-mvc.md](30-spring-boot-web-mvc.md) | Spring Boot Web MVC: lớp controller, REST prefix `/api/v1`, quy ước `/me` `/staff` `/admin` và `PageResponse<T>`. |
| [31-spring-data-jpa.md](31-spring-data-jpa.md) | Spring Data JPA: entity, repository, ràng buộc JPA chỉ trong module và quy ước cross-module giữ ID. |
| [32-spring-security-jwt-oauth2.md](32-spring-security-jwt-oauth2.md) | Spring Security: xác thực JWT (jjwt), OAuth2 Google, phân quyền theo vai trò và cấu hình bảo mật. |
| [33-postgresql-flyway.md](33-postgresql-flyway.md) | PostgreSQL và Flyway: schema, migration `V1..V28`, seed `R__seed_*`, kiểu `NUMERIC(19,2)` và `TIMESTAMPTZ`. |
| [34-mapstruct-lombok.md](34-mapstruct-lombok.md) | MapStruct và Lombok: ánh xạ entity↔DTO và giảm boilerplate trong tầng mapper/model. |
| [35-archunit.md](35-archunit.md) | ArchUnit: các bài test kiến trúc ép allowlist phụ thuộc và các Golden Rule giữa module. |
| [36-vnpay-gateway.md](36-vnpay-gateway.md) | Cổng thanh toán VNPay: `VnPayGateway`, cấu hình `vnpay.*` và luồng tích hợp thanh toán. |
| [37-react-typescript-vite-router.md](37-react-typescript-vite-router.md) | Frontend React + TypeScript + Vite + React Router: cấu trúc app, module UI và cấu hình build/proxy. |
| [38-axios-jwt-interceptor.md](38-axios-jwt-interceptor.md) | Tầng gọi API frontend: axios client và interceptor gắn/làm mới JWT trong `services/api`. |
| [39-tailwindcss.md](39-tailwindcss.md) | Tailwind CSS: hệ thống styling và quy ước giao diện của frontend. |
| [40-testing.md](40-testing.md) | Chiến lược kiểm thử: backend (JUnit5/Mockito/MockMvc, Testcontainers) và frontend (Vitest, Playwright e2e). |
| [41-spring-ai-deepseek-gemini-pgvector.md](41-spring-ai-deepseek-gemini-pgvector.md) | Spring AI với DeepSeek/Gemini và pgvector: cấu hình `spring.ai.*`, embedding và lưu trữ vector trong PostgreSQL. |
| [42-cloudflare-r2-media.md](42-cloudflare-r2-media.md) | Lưu trữ media trên Cloudflare R2: AWS SDK S3, cấu hình `app.media.*` và phân phối qua Cloudflare Worker. |
