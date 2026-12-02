# 35 — ArchUnit

ArchUnit ép buộc các ràng buộc module (Golden Rules) tự động trong CI. Golden Rules đầy đủ ở `backend/AGENTS.md`.

## Phụ thuộc

`com.tngtech.archunit:archunit` **1.5.0** (test scope, `backend/pom.xml`).

## Các test

- `backend/src/test/java/org/akira/laptopstore/architecture/ModuleArchitectureTest.java`
- `backend/src/test/java/org/akira/laptopstore/cart/CartArchitectureTest.java`

Cả hai chạy khi `mvnw verify` (giai đoạn test) trong `.github/workflows/ci.yml`. Import dùng `ImportOption.Predefined.DO_NOT_INCLUDE_TESTS` để chỉ soi code production.

## `ModuleArchitectureTest` — 5 rule

Danh sách `BUSINESS_MODULES`: auth, user, catalog, cart, order, payment, promotion, inventory, procurement, review, ai.

### 1. `controllersMustNotDependDirectlyOnRepositories`

`noClasses()` trong `..controller..` được phụ thuộc `..repository..`.
→ Ánh xạ **Golden Rule 5** (controller không gọi repository; transaction ở service).

### 2. `cartSecurityDependenciesMustStayInControllers`

Trong `..cart..`, chỉ class ở `..controller..` được phụ thuộc `..security..`. Lý do ghi trong test: cart controller phân giải principal rồi truyền userId xuống service — service cart không được dính security.

### 3. `modulesMustNotImportPersistenceTypesFromOtherModules`

Với mọi cặp module khác nhau, cấm phụ thuộc vào `<target>.repository..` và `<target>.entity..` — **trừ** type là enum (`DescribedPredicate` "non-enum persistence types").
→ Ánh xạ **Golden Rule 2 & 3** (không gọi repository/entity module khác; chỉ dùng service/DTO contract; enum chia sẻ được phép, ví dụ `OrderStatus`).

### 4. `businessModulesMustFollowDependencyAllowlist`

Mỗi module chỉ được phụ thuộc các module nằm trong `ALLOWED_BUSINESS_DEPENDENCIES`:

| Module | Được phụ thuộc |
|--------|----------------|
| auth | user |
| user | (không) |
| catalog | (không) |
| cart | catalog |
| order | user, cart, catalog, inventory, promotion |
| payment | order |
| promotion | (không) |
| inventory | catalog, user |
| procurement | catalog, inventory |
| review | order, catalog |
| ai | catalog, order, promotion |

→ Ánh xạ **Golden Rule 10** (đổi allowlist phụ thuộc phải cập nhật cùng PR với `04-dependencies.md` và rule ArchUnit).

### 5. `topLevelPackagesShouldBeFreeOfCycles`

`slices().matching("org.akira.laptopstore.(*)..").should().beFreeOfCycles()`, với một ngoại lệ: bỏ qua phụ thuộc từ `..controller..` → `..security..` (controller dùng principal; security nạp credential qua `user.service`, nếu không sẽ tạo chu trình giả).

## `CartArchitectureTest` — 1 rule

`cartMustUseCatalogContractsInsteadOfWebOrPersistenceLayers`: class trong `..cart..` không được phụ thuộc `..catalog.controller..`, `..catalog.entity..`, `..catalog.repository..`. Đây là ràng buộc chi tiết cho quan hệ cart→catalog: cart chỉ dùng service/DTO contract của catalog.
