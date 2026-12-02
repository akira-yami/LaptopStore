# 40 — Testing

Chiến lược kiểm thử backend + frontend của LaptopStore. Cả hai được chạy trong CI (`.github/workflows/ci.yml`).

## Backend

### Phụ thuộc (`backend/pom.xml`, test scope)

- `spring-boot-starter-webmvc-test` — JUnit 5 + Mockito + `MockMvc` (test controller).
- `spring-boot-starter-data-jpa-test`, `spring-boot-starter-flyway-test`.
- `archunit` **1.5.0** — test kiến trúc module (xem `docs/knowledge/35-archunit.md`).
- `spring-boot-testcontainers` + `testcontainers-junit-jupiter` + `testcontainers-postgresql` — chạy Postgres thật trong container cho test tích hợp.
- `spring-security-test` — giả lập người dùng/vai trò (`@WithMockUser`...).
- `kotlin-test` (test scope).

### Thư mục (`backend/src/test/java/org/akira/laptopstore/`)

Theo module: `ai`, `auth`, `cart`, `catalog`, `common`, `config`, `exception`, `health`, `inventory`, `order`, `payment`, `procurement`, `promotion`, `review`, `security`, `user`; cộng với `integration/` (test tích hợp) và `architecture/` (ArchUnit). Smoke test ngữ cảnh: `LaptopStoreApplicationTests.java`.

### Chạy

`mvnw verify` (CI dùng Java 25 + service `postgres:17`). Testcontainers tự khởi Postgres cho các test cần DB thật.

## Frontend

### Phụ thuộc (`frontend/package.json`, devDependencies)

- `vitest` **^5.1.1** — unit/component test (`"test": "vitest run"`).
- Testing Library: `@testing-library/react` ^16.3.3, `@testing-library/jest-dom` ^8.0.0, `@testing-library/user-event` ^14.6.13.
- `jsdom` ^31.0.1 — môi trường DOM giả lập.
- `@playwright/test` **^1.65.1** — e2e.

### Cấu trúc

- Unit/component: `frontend/src/test/` (`setup.ts`, `fixtures/`, `mocks/`, `utils/`). Cấu hình `frontend/vitest.config.ts`.
- E2E (Playwright): `frontend/tests/e2e/`:
  - `customer-purchase-flow.spec.ts`
  - `staff-admin-ops.spec.ts`
  - `helpers/`
  - Cấu hình `frontend/playwright.config.ts` và `frontend/playwright.live.config.ts` (chạy trên môi trường live).

### Chạy

- `npm test` → `vitest run`.
- `npm run test:e2e` → `playwright test`.
- `npm run test:e2e:live` → `playwright test --config playwright.live.config.ts`.

## CI

`.github/workflows/ci.yml` chạy cả hai phía:

- Backend: Java 25 + `postgres:17`, lệnh `mvnw verify`.
- Frontend: Node 22, `vitest`, `build`, rồi Playwright (`test:e2e`).
