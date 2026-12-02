# 00 — Kiến trúc tổng thể LaptopStore

Tài liệu này mô tả kiến trúc toàn hệ thống LaptopStore: kiểu kiến trúc, cách chia module, ai sở hữu dữ liệu nào, module nào được phép gọi module nào, và những quy tắc được công cụ (ArchUnit) tự động ép buộc. Mỗi quyết định đều kèm lý do "tại sao", để người đọc hiểu được ràng buộc chứ không chỉ ghi nhớ.

Nguồn tham chiếu (đường dẫn tính từ repo root `LaptopStore/`):

- `backend/AGENTS.md` — 5 quy tắc vàng (Golden Rules).
- `backend/docs/architecture/03-ownership.md` — ownership nhóm A/B/C/D và quyền sở hữu dữ liệu.
- `backend/docs/architecture/04-dependencies.md` — allowlist phụ thuộc và hợp đồng giữa module.
- `backend/docs/architecture/05-data-and-consistency.md` — quy ước dữ liệu, tồn kho, transaction.
- `backend/src/test/java/org/akira/laptopstore/architecture/ModuleArchitectureTest.java` — nguồn thật của allowlist (`ALLOWED_BUSINESS_DEPENDENCIES`) và 4 ArchUnit test.
- `backend/src/test/java/org/akira/laptopstore/cart/CartArchitectureTest.java` — ArchUnit test riêng cho cart.
- `backend/pom.xml` — version thư viện.

---

## 1. Kiểu kiến trúc: Modular Monolith, feature-first

LaptopStore là **Modular Monolith** (một tiến trình triển khai duy nhất), tổ chức mã nguồn theo **feature-first**: mỗi nghiệp vụ là một package con dưới base package `org.akira.laptopstore`, và trong mỗi module lại chia theo tầng (`controller`, `service`, `repository`, `entity`, `dto`, `mapper`).

Base package: `org.akira.laptopstore` (xem `backend/src/main/java/org/akira/laptopstore/LaptopStoreApplication.java` và hằng `BASE_PACKAGE` trong `ModuleArchitectureTest.java`).

**Tại sao Modular Monolith thay vì microservices?** Quy tắc 9 trong `backend/AGENTS.md` nêu rõ: "Không thêm microservice, broker hoặc abstraction lớn nếu chưa có use case rõ ràng". Hệ thống dùng **một PostgreSQL dùng chung**, nên ranh giới module được giữ bằng kỷ luật mã nguồn (contract service + DTO) và kiểm tra tự động ArchUnit, thay vì bằng ranh giới mạng và nhiều database. Lợi ích: transaction cross-module vẫn là transaction DB cục bộ (ví dụ checkout khóa cart → variant → coupon trong một transaction), tránh được complexity của saga/eventual consistency khi dự án chưa cần tới.

### 16 module

Liệt kê đầy đủ 16 package con dưới `org.akira.laptopstore` (xác nhận bằng `dir /b backend/src/main/java/org/akira/laptopstore`):

| Nhóm | Module | Vai trò |
|---|---|---|
| Nghiệp vụ | `auth` | Đăng ký/đăng nhập, cấp và xoay refresh token, OAuth2 Google |
| Nghiệp vụ | `user` | Người dùng, role, địa chỉ (nguồn chuẩn về danh tính) |
| Nghiệp vụ | `catalog` | Sản phẩm, biến thể (variant), ảnh, thông số, brand, category, giá |
| Nghiệp vụ | `cart` | Giỏ hàng và cart item |
| Nghiệp vụ | `order` | Đơn hàng, order item, lịch sử trạng thái, điều phối checkout/hủy |
| Nghiệp vụ | `payment` | Thanh toán, giao dịch provider (VNPay), store credit, refund |
| Nghiệp vụ | `promotion` | Coupon và lượt dùng coupon |
| Nghiệp vụ | `inventory` | Chủ sở hữu nghiệp vụ của tồn kho (`product_variants.quantity`) + ledger `stock_movements` |
| Nghiệp vụ | `procurement` | Nhà cung cấp, phiếu nhập, nhận hàng |
| Nghiệp vụ | `review` | Đánh giá sản phẩm sau mua |
| Nghiệp vụ | `ai` | Chatbot DeepSeek, RAG PgVector, SmartFit, Tool Calling |
| Hạ tầng | `common` | Kiểu dùng chung (`common.dto.PageResponse<T>`) |
| Hạ tầng | `config` | Wiring/cấu hình, không chứa nghiệp vụ |
| Hạ tầng | `exception` | Exception cơ sở và `GlobalExceptionHandler` |
| Hạ tầng | `security` | Xác thực JWT, nạp principal/role qua `user.service`, OAuth2 handler |
| Hạ tầng | `mail` | Gửi email SMTP, listener sự kiện `AFTER_COMMIT` |
| Hạ tầng | `health` | Endpoint `/api/v1/health` (kèm kiểm tra DB) và `/api/v1/ping` |

> Lưu ý: `ModuleArchitectureTest.BUSINESS_MODULES` liệt kê 11 module **nghiệp vụ** (auth, user, catalog, cart, order, payment, promotion, inventory, procurement, review, ai). 5 module còn lại (`common`, `config`, `exception`, `security`, `mail`) — cùng với `health` — là hạ tầng chung, có quy tắc riêng chứ không nằm trong allowlist nghiệp vụ.

**Quy ước API** (nền tảng chung, xem `backend/docs/architecture`): prefix REST `/api/v1`; nhóm quyền `/me` (chính chủ qua principal), `/staff` (STAFF + ADMIN), `/admin` (ADMIN). Danh sách trả `common.dto.PageResponse<T>` (page bắt đầu từ 0, size mặc định 20, tối đa 100).

---

## 2. Ownership nhóm A/B/C/D

Tổng hợp từ `backend/docs/architecture/03-ownership.md`. A/B/C/D là **vị trí phân công**, chưa phải tên thành viên thật (leader điền tên/GitHub trước khi nhận việc). Owner chịu trách nhiệm toàn bộ API, service, dữ liệu, migration, test và tài liệu của module mình — không chia theo tầng kiểu "một người chỉ viết controller".

| Vị trí | Module/phần chính | Reviewer phối hợp | Kết quả bàn giao |
|---|---|---|---|
| A | auth, user, security, config, exception, common; điều phối docs/build | C; đổi auth/security thêm D | Đăng nhập/role/ownership, chuẩn lỗi, môi trường chung |
| B | catalog, inventory, procurement | C cho checkout/tồn; A cho migration | Catalog hoạt động, tồn và ledger nhất quán, nhập hàng tăng tồn một lần |
| C | cart, order | B cho tồn; D cho thanh toán/coupon | Giỏ → checkout → giao/hủy; rollback và idempotency |
| D | payment, promotion, review | C cho contract đơn; A cho callback bảo mật | COD/mô phỏng, coupon cạnh tranh, đánh giá sau mua |

**Tại sao chia như vậy?** Mỗi vị trí gom các module có ranh giới contract gần nhau để giảm số lần phải thương lượng chéo: B giữ toàn bộ chuỗi catalog → inventory → procurement (dữ liệu sản phẩm và tồn kho); C giữ cart → order (luồng mua hàng cốt lõi); D giữ payment/promotion/review (các việc gắn vào sau khi có đơn); A giữ danh tính và hạ tầng chung mà mọi module phụ thuộc.

### Bảng quyền sở hữu dữ liệu

Nguyên tắc: **quyền ghi phải bám sát ERD và đi qua một use case owner rõ ràng**. Bảng dưới trích nguyên từ `03-ownership.md`.

| Module | Dữ liệu sở hữu | Quy tắc ghi |
|---|---|---|
| auth | `refresh_tokens` | Chỉ auth ghi |
| user | `users`, `roles`, `user_roles`, `addresses` | Chỉ user ghi; auth/security đọc qua service |
| catalog | `products`, `product_variants`, `product_images`, `product_specifications`, `brands`, `categories` | Catalog ghi metadata, SKU, giá, thông số; **không** tự đổi `product_variants.quantity` |
| cart | `carts`, `cart_items` | Cart ghi; order gọi cart service trong transaction checkout |
| order | `orders`, `order_items`, `order_status_history` | Order ghi; payment chỉ thông báo qua order service |
| payment | `payments`, `payment_transactions` | Chỉ payment ghi |
| promotion | `coupons`, `coupon_usages` | Promotion ghi; order gọi reserve/release |
| inventory | `product_variants.quantity` (quyền ghi nghiệp vụ), `stock_movements` | Inventory là nơi **duy nhất** tăng/giảm quantity và phải ghi ledger cùng transaction |
| procurement | `suppliers`, `purchase_orders`, `purchase_order_items` | Chỉ procurement ghi; nhận hàng gọi inventory |
| review | `reviews` | Chỉ review ghi |

**Điểm tinh tế về quyền sở hữu tồn kho:** cột `product_variants.quantity` thuộc bảng mà **catalog** sở hữu về mặt schema, nhưng **inventory** là owner nghiệp vụ duy nhất được thay đổi giá trị cột đó. Catalog ghi metadata/giá của variant; mọi thay đổi `quantity` phải đi qua contract của inventory để luôn ghi kèm `stock_movements` trong cùng transaction. Đây chính là nội dung Golden Rule #4 (xem phần 4).

---

## 3. Allowlist phụ thuộc giữa các module

Đây là phần quan trọng nhất của kiến trúc: **module nào được phép gọi module nào**. Mũi tên `A → B` nghĩa là service A gọi contract service/DTO của B; "Không" nghĩa là module đó không gọi module nghiệp vụ nào khác.

### Nguồn thật: `ALLOWED_BUSINESS_DEPENDENCIES`

Allowlist được định nghĩa bằng mã trong `ModuleArchitectureTest.java` (hằng `ALLOWED_BUSINESS_DEPENDENCIES`). Tài liệu mô tả `04-dependencies.md` phải khớp với map này. Dưới đây là bản **đối chiếu**: cột giữa trích nguyên từ `ALLOWED_BUSINESS_DEPENDENCIES`, cột phải là mục đích lấy từ `04-dependencies.md`.

| Module gọi (source) | Được phép gọi (theo `ALLOWED_BUSINESS_DEPENDENCIES`) | Mục đích (theo `04-dependencies.md`) |
|---|---|---|
| `auth` | `user` | Tạo tài khoản, lấy credential/profile |
| `user` | (không) | Nguồn người dùng và địa chỉ |
| `catalog` | (không) | Nguồn sản phẩm, variant, giá, thông số |
| `cart` | `catalog` | Xác minh variant, dữ liệu hiển thị |
| `order` | `user`, `cart`, `catalog`, `inventory`, `promotion` | Điều phối checkout/hủy |
| `payment` | `order` | Đọc payable order, cập nhật kết quả đã xác minh |
| `promotion` | (không) | Nhận các giá trị server truyền vào |
| `inventory` | `catalog`, `user` | Khóa variant, đọc/cập nhật `product_variants.quantity` qua contract; tra cứu tên người thực hiện biến động kho |
| `procurement` | `catalog`, `inventory` | Kiểm tra SKU/variant và nhận hàng |
| `review` | `order`, `catalog` | Kiểm tra đã mua/giao và thông tin public |
| `ai` | `catalog`, `order`, `promotion` | Spring AI RAG (PgVector), SmartFit, Tool Calling chỉ-đọc |

Bản trích trên khớp từng dòng với `Map.ofEntries(...)` trong `ModuleArchitectureTest.ALLOWED_BUSINESS_DEPENDENCIES`.

**Những cạnh KHÔNG tồn tại** (ghi rõ trong `04-dependencies.md` để tránh nhầm): không có `catalog → inventory`, không có `order → payment`, không có `cart → order`, không có `catalog → review`. Lý do: phụ thuộc chỉ đi một chiều để tránh vòng (cycle). Ví dụ `payment → order` được phép, nên `order` tuyệt đối không được import DTO/enum của `payment`; order khai báo type contract của chính nó (như `VerifiedPaymentCommand`) và payment chuyển dữ liệu provider vào type đó.

### Hạ tầng chung (ngoài allowlist nghiệp vụ)

- `security → user.service`: nạp principal/role/trạng thái; không gọi `auth`.
- `auth → security`: chỉ dùng `JwtService`/`PasswordEncoder` và các marker handler OAuth2 (`security.oauth2.OAuth2LoginSuccessHandler`, `OAuth2LoginFailureHandler`) — một chiều nên không tạo vòng.
- Controller của mọi module được phép dùng principal/annotation từ `security`; nhưng **service** chỉ nhận `actorId`/actor context rõ ràng, không nhận `HttpServletRequest`. Rule kiểm tra vòng phụ thuộc cố ý bỏ qua cạnh `controller → security` (xem phần 4).
- `common` không import module/exception/config/security — vì `common.dto.PageResponse<T>` phải dùng được ở `user`, `order`... mà không tạo vòng. `exception` không gọi service/repository. `config` chỉ wiring.
- `mail` là dịch vụ hạ tầng độc lập, cung cấp `EmailService`; các listener (`OrderEmailNotificationListener`, `AccountEmailNotificationListener`) nghe sự kiện ở pha `AFTER_COMMIT` và truy vấn người nhận qua `UserService`, nên `order`/`auth` **không** phụ thuộc ngược sang `mail`.

---

## 4. Năm Golden Rules và cách ArchUnit ép buộc

### 4.1. Năm Golden Rules (tinh thần từ `backend/AGENTS.md`)

1. **Không gọi repository/entity của module khác.** Giao tiếp chỉ qua service/DTO contract. (AGENTS.md #2)
2. **Quan hệ JPA chỉ trong cùng module.** Cross-module chỉ giữ ID (`Long userId`, `Long variantId`) dù DB vẫn có foreign key. (AGENTS.md #3)
3. **Inventory là owner nghiệp vụ duy nhất đổi `product_variants.quantity`**, và phải ghi `stock_movements` trong **cùng transaction**. Catalog không tự đổi quantity. (AGENTS.md #4)
4. **Controller không gọi repository trực tiếp;** transaction đặt ở service/use case. (AGENTS.md #5)
5. **Không sửa migration Flyway đã chạy/merge;** schema mới luôn tạo migration version mới. (AGENTS.md #6)

Ngoài 5 quy tắc trên, `AGENTS.md` còn yêu cầu: không commit `.env`/secret/`target/`/`.idea/` (#7); trước PR chạy test phù hợp và cập nhật tài liệu khi đổi API/schema/contract (#8); không thêm microservice/broker nếu chưa có use case (#9); nếu đổi dependency module thì cập nhật `04-dependencies.md` và ArchUnit rule trong **cùng PR** (#10).

**Tại sao giữ ID thay vì quan hệ JPA xuyên module (Rule #2)?** Nếu `OrderItem` có `@ManyToOne ProductVariant`, thì `order` buộc phải import entity của `catalog`, tạo coupling cứng và nguy cơ lazy-load/transaction xuyên module. Giữ `Long variantId` cộng với snapshot (tên/SKU/giá tại thời điểm mua) giúp đơn hàng bất biến theo lịch sử và module độc lập được.

### 4.2. Bốn ArchUnit test trong `ModuleArchitectureTest.java`

Các test này chạy trên mã production trong `org.akira.laptopstore` (bỏ qua test) và là cơ chế **tự động ép** ranh giới module trong mỗi lần `mvnw verify`.

1. **`controllersMustNotDependDirectlyOnRepositories`** — không class nào trong `..controller..` được phụ thuộc class trong `..repository..`. Ép Golden Rule #4 (controller → service, không → repository).

2. **`cartSecurityDependenciesMustStayInControllers`** — trong `..cart..`, mọi class **ngoài** `..controller..` không được phụ thuộc `..security..`. Nghĩa là chỉ cart controller mới được giải principal và truyền user ID xuống `CartService`; các tầng service/repository của cart không được chạm security.

3. **`modulesMustNotImportPersistenceTypesFromOtherModules`** — với mọi cặp module nghiệp vụ `(source, target)` khác nhau, `source` không được phụ thuộc `target.repository..` hay `target.entity..`, **trừ** các type là `enum` (predicate "non-enum persistence types"). Ép Golden Rule #1 và #2, nhưng cho phép chia sẻ enum trong DTO contract (ví dụ `OrderStatus`).

4. **`businessModulesMustFollowDependencyAllowlist`** — với mọi `source`, nếu `target` không nằm trong `ALLOWED_BUSINESS_DEPENDENCIES.get(source)` thì `source` không được phụ thuộc bất kỳ class nào trong `target..`. Đây là test ép **đúng allowlist ở phần 3**.

5. **`topLevelPackagesShouldBeFreeOfCycles`** — các package top-level dưới base package phải tự do khỏi vòng (`slices().beFreeOfCycles()`), **cố ý bỏ qua** cạnh từ controller sang `..security..` (vì controller dùng principal, còn security nạp credential qua `user.service` — nếu không bỏ qua sẽ báo vòng giả).

> Có thể gọi đây là "4 rule nghiệp vụ + 1 rule chống vòng" = 5 test. Tính thêm `CartArchitectureTest` thì tổng là 6 phương thức `@Test` ép kiến trúc.

### 4.3. `CartArchitectureTest.java` (test riêng cho cart)

- **`cartMustUseCatalogContractsInsteadOfWebOrPersistenceLayers`** — không class nào trong `..cart..` được phụ thuộc `..catalog.controller..`, `..catalog.entity..` hoặc `..catalog.repository..`. Nghĩa là cart chỉ được dùng **contract service + DTO** của catalog (ví dụ `CatalogCartQueryService.getVariant(id)` trả `CartVariantSnapshot` bất biến), không chạm thẳng vào web/persistence của catalog.

**Tại sao cart có test riêng?** Cart là ví dụ điển hình của cạnh `cart → catalog` trong allowlist; test này làm "bằng chứng sống" rằng một module nghiệp vụ tiêu thụ module khác đúng cách (qua contract chỉ-đọc), dùng làm khuôn mẫu cho các cạnh khác.

---

## 5. Quy ước Flyway (migration schema)

- **28 migration version** `V1__init_schema.sql` … `V28__enforce_one_default_address_per_user.sql` dưới `backend/src/main/resources/db/migration/` (xác nhận bằng `dir /b`). `V1` khởi tạo baseline; mỗi thay đổi schema sau đó là một version mới.
- **Seed lặp lại (repeatable)** đặt ở `backend/src/main/resources/db/seed/`: `R__seed_demo_catalog.sql`, `R__seed_product_gallery.sql`, `R__seed_product_story.sql`, `R__seed_verified_laptop_catalog.sql`. Tiền tố `R__` nghĩa là Flyway chạy lại khi checksum đổi.
- **`spring.jpa.hibernate.ddl-auto=validate`** (xem `application.properties`): Hibernate **không** tự tạo/sửa schema — chỉ kiểm tra entity khớp schema mà Flyway đã tạo. Đây là lý do mọi thay đổi schema **bắt buộc** đi qua migration.
- **Không sửa migration đã merge** (Golden Rule #5). Trên DB dùng chung, một migration đã áp dụng là lịch sử bất biến; sửa nó sẽ làm lệch checksum và vỡ môi trường của người khác. Cấu hình `spring.flyway.ignore-migration-patterns=*:future,repeatable:missing` cho phép bỏ qua version "tương lai" và repeatable đã biến mất mà không fail khởi động.

---

## 6. Quy ước tiền tệ và thời gian

Từ `backend/docs/architecture/05-data-and-consistency.md`:

- **Tiền tệ: `BigDecimal` ↔ `NUMERIC(19,2)`.** Baseline `V1__init_schema.sql` chọn `NUMERIC(19,2)` để giữ scale 2 của schema nguồn. Không dùng `float`/`double` cho tiền. (Tài liệu 05 ghi đề xuất lý tưởng là VND scale 0 `NUMERIC(19,0)`, nhưng **quyết định triển khai hiện tại là scale 2** để tương thích entity — đây là điểm cần biết, không phải lỗi.)
- **Thời gian: `Instant` ↔ `TIMESTAMPTZ`, lưu UTC.** `LocalDateTime` ánh xạ `TIMESTAMP`. Lưu UTC để tránh nhập nhằng múi giờ; chuyển đổi hiển thị ở tầng client.
- **Enum lưu STRING** và kiểm soát tập giá trị ở migration (không lưu ordinal, tránh vỡ khi thêm giá trị).

**Tại sao các quyết định này quan trọng cho kiến trúc?** Vì DTO contract xuyên module truyền các giá trị này (giá biến thể trong `CartVariantSnapshot`/`CheckoutVariantSnapshot` của `catalog`, số tiền hoàn trong `RefundEligibility` của `order`, thời điểm `Instant`). Thống nhất kiểu dữ liệu ở mọi contract giúp không mất độ chính xác tiền tệ khi dữ liệu đi qua ranh giới module, và so sánh/sắp xếp thời gian luôn nhất quán theo UTC.

---

## 7. Tóm tắt "tại sao" của kiến trúc

| Quyết định | Lý do |
|---|---|
| Modular Monolith, một DB dùng chung | Chưa có use case cho microservice; giữ transaction cục bộ đơn giản (AGENTS.md #9) |
| Feature-first + contract service/DTO | Ranh giới module rõ mà không cần ranh giới mạng; đổi nội bộ module không lan ra ngoài |
| Chỉ giữ ID xuyên module, JPA trong module | Tránh coupling entity, giữ đơn hàng bất biến theo snapshot |
| Inventory owner duy nhất đổi quantity | Mọi biến động tồn luôn có ledger `stock_movements` khớp, kiểm toán được |
| Controller → service → repository | Transaction và nghiệp vụ tập trung ở service; controller mỏng |
| Không sửa migration đã merge | DB dùng chung; lịch sử migration là bất biến |
| ArchUnit ép allowlist + chống vòng | Ranh giới kiến trúc được kiểm tra tự động mỗi `verify`, không trông chờ review thủ công |
