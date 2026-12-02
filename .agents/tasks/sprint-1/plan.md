# Implementation Plan — Sprint 1 (three backend fixes)

Worktree: `c:/Users/ADMIN/OneDrive/Desktop/j2ee/LaptopStore/.worktrees/sprint-1` (branch `sprint-1-backend-fixes`).
Backend package: `org.akira.laptopstore`. Build/test: from `backend/`, run `mvnw.cmd -q test` (Maven wrapper; Spring Boot 4.1.1, Java 21). Integration tests extend `AbstractPostgresIT` (Testcontainers pgvector) and auto-skip when Docker is absent via `DockerAvailableCondition`; `@WebMvcTest` security tests always run.

## Open decisions (made here)

- **(a) Staff/admin full variant+quantity path** — Use the **existing `GET /api/v1/admin/products` + `GET /api/v1/admin/products/{id}` endpoints** on `AdminProductController` (already `@PreAuthorize` STAFF/ADMIN, already return the full `ProductResponse` with `VariantSnapshot` incl. `quantity`/`status`). This is the "separate staff/admin endpoint" option, and it already exists and already backs the admin product UI — no new DTO/role-branching on the public path. The public `ProductController` gets new stock-free, ACTIVE-only responses instead.
- **(b) Public variant DTO keeps `status`?** — **No. Drop `status`** from the public variant payload. All public variants are ACTIVE by construction (service filters to ACTIVE), so `status` carries no information; keep the public contract minimal. Also drop `quantity` (internal stock) and `active`. Expose a derived boolean `inStock` so the storefront can still show in/out-of-stock without leaking the count.
- **(c) AI rate-limit defaults** — **guest = 10 requests/minute**, **authenticated user = 30 requests/minute**, per caller, fixed 60s window. Modest guest cap (external LLM cost), higher authenticated cap. Configurable via `app.ai.rate-limit.*`. Limiter is **in-memory, zero new dependency** (a `ConcurrentHashMap` fixed-window counter) rather than bucket4j+caffeine — AGENTS.md rule 9 (no large abstractions without clear need), keeps the change scoped, and avoids new dependency downloads in a possibly offline sandbox. No Redis.

## Key facts grounding the plan (from exploration)

- `ProductController` (public `/api/v1/products`) and `AdminProductController` (`/api/v1/admin/products`, STAFF/ADMIN) both call the same `ProductService.findAllProducts()` / `findProductById()` returning `ProductResponse` which embeds `List<VariantSnapshot>` (with `quantity`, `status`). That shared path is the only coupling to split.
- Inventory/procurement **services** do NOT read variants through the public `/products` path; they use `CatalogVariantQueryService` (`VariantStockSnapshot`) and `CatalogCheckoutService`. So filtering the public `ProductResponse` does not starve backend inventory/procurement.
- **Frontend backoffice does** call the public endpoint: `catalogApi.getAllProducts()` → `GET /api/v1/products` is used by `inventory/pages/admin/InventoryPage.tsx` and `procurement/pages/staff/PurchaseOrderListPage.tsx` for variant+quantity. These must be repointed to `/api/v1/admin/products`.
- Storefront `ProductDetailPage.tsx` reads `variant.quantity` (stock badge "Còn N chiếc", stepper cap) and `variant.status`/`active` (via `isSellableVariant`, `variants.ts`). These need to switch to the new `inStock` boolean. Backend re-validates stock on `addItem`/checkout, so losing the exact client-side cap is safe.
- `@SQLRestriction("active = true")` on `Product`/`ProductVariant` only filters the soft-delete boolean `active`; business `status` (ACTIVE/INACTIVE) is NOT filtered anywhere in the public read path. `ProductSpecs.filterBy` only adds `status = ACTIVE` when the caller passes `status`; it must default to ACTIVE for public search.
- `SecurityConfig` line ~162 `auth.requestMatchers("/api/v1/me/**").authenticated();` is the only guard for buying. Payment buy methods are already `@PreAuthorize("hasRole('USER')")`. Buy paths under `/me`: `/api/v1/me/cart/**` (CartController) and `/api/v1/me/orders/**` (OrderController). General account `/me` paths (profile, addresses, email, password, coupons, loyalty, store-credit) must stay `authenticated()`.
- AI chat endpoints: `POST /api/v1/ai/chat` (AIController), `POST /api/v1/chatbot/chat`, `POST /api/v1/chatbot/contextual-chat` (ChatbotController, also aliased under `/api/v1/admin/chatbot`). Admin indexing (`index-product/**`, `index-all`, `embedding-status`) are ADMIN-only and must NOT be throttled.
- Standard error body is the `ErrorResponse` record `{timestamp,status,code,message,path,traceId,fieldErrors}`; `GlobalExceptionHandler` maps `BusinessException` using its `HttpStatus`. `07-api-contracts.md` already reserves `429 | RATE_LIMITED`.
- Max Flyway migration is **V27**. No schema change is needed for any task — **no new migration**.

---

- [ ] 1. Add a public, stock-free variant DTO and public catalog read methods.
      Create `PublicVariantSnapshot` (`id, sku, ram, storage, color, price, discountPrice, inStock`) and `PublicProductResponse` (same shape as `ProductResponse` but `List<PublicVariantSnapshot> variants`). Add `ProductMapper` methods `toPublicProductResponse(Product)` / `toPublicProductResponseList(List<Product>)` that map ONLY variants where `active == true && "ACTIVE".equalsIgnoreCase(status)`, set `inStock = quantity != null && quantity > 0`, and omit `quantity`/`status`. Add `ProductService` methods `findActiveProducts()` and `findActiveProductById(Long)` (new impl in `ProductServiceImpl`) that reuse existing repository fetches but keep only products with `active && status==ACTIVE` and map via the public mapper; detail throws the existing `PRODUCT_NOT_FOUND` `BusinessException` when the product is missing OR not ACTIVE.
      Files: `backend/src/main/java/org/akira/laptopstore/catalog/dto/response/PublicVariantSnapshot.java`, `.../dto/response/PublicProductResponse.java`, `.../mapper/ProductMapper.java`, `.../service/ProductService.java`, `.../service/impl/ProductServiceImpl.java`
      Verify: `cd backend && mvnw.cmd -q -Dtest=ProductServiceImplTest test` compiles and passes (adjust/extend that unit test if it asserts the old return types).

- [ ] 2. Point the public `ProductController` at the new public methods and default public search to ACTIVE.
      Change `ProductController.getAllProducts()` to return `List<PublicProductResponse>` via `findActiveProducts()`, and `getProductById(id)` to return `PublicProductResponse` via `findActiveProductById(id)`. In `ProductSpecs.filterBy`, always add the `status = 'ACTIVE'` product predicate and the `variant.status = 'ACTIVE'` existence constraint for public search regardless of whether `criteria.getStatus()` is passed (so `searchProducts` returns only ACTIVE products/variants). Leave `AdminProductController` unchanged (keeps full `ProductResponse`+`VariantSnapshot`).
      Files: `backend/src/main/java/org/akira/laptopstore/catalog/controller/ProductController.java`, `.../repository/ProductSpecs.java`
      Verify: `cd backend && mvnw.cmd -q -Dtest=ProductSpecsTest test` passes; full `mvnw.cmd -q test` still compiles.

- [ ] 3. Add Task 1 integration tests.
      New IT extending `AbstractPostgresIT` (MockMvc, anonymous): seed one ACTIVE product with an ACTIVE variant (qty>0), one INACTIVE product, one ACTIVE product with an INACTIVE variant, and one with a soft-deleted (`active=false`) variant. Assert anonymous `GET /api/v1/products`, `GET /api/v1/products/search`, `GET /api/v1/products/{id}` exclude the INACTIVE product, exclude INACTIVE and soft-deleted variants, and that the JSON contains no `quantity` (and no `status`) under `variants`. Assert a STAFF and an ADMIN principal calling `GET /api/v1/admin/products` + `/{id}` still receive variants including `quantity`.
      Files: `backend/src/test/java/org/akira/laptopstore/catalog/integration/PublicCatalogVisibilityIT.java`
      Verify: `cd backend && mvnw.cmd -q -Dtest=PublicCatalogVisibilityIT test` passes (or reports skipped if Docker is unavailable).

- [ ] 4. Repoint frontend backoffice to the admin product endpoint and adapt the storefront to `inStock`.
      In `catalogApi.ts`, change `getAllProducts()` to `GET /api/v1/admin/products` (keep `ProductResponse[]` with full variants for inventory/procurement screens). Update the public `VariantSnapshot` type in `modules/catalog/types/catalog.ts` used by `getProductById` to drop `quantity`/`status`/`active` and add `inStock: boolean`; update `utils/variants.ts` `isSellableVariant` to `variant.inStock === true`, and `ProductDetailPage.tsx` to use `inStock` (replace the "Còn N chiếc" count with a plain in-stock badge and drop the `quantity`-based stepper cap, keeping a sane client max). Keep the admin `VariantSnapshot` type (full, with quantity/status) for admin screens.
      Files: `frontend/src/modules/catalog/api/catalogApi.ts`, `frontend/src/modules/catalog/types/catalog.ts`, `frontend/src/modules/catalog/utils/variants.ts`, `frontend/src/modules/catalog/pages/user/ProductDetailPage.tsx` (and matching test fixtures under `frontend/src/modules/catalog/pages/user/ProductDetailPage.test.tsx` if they assert the dropped fields)
      Verify: `cd frontend && npm run build` type-checks (if deps/network unavailable, document that the build could not run and keep edits minimal and obviously correct).

- [ ] 5. Scope the buy path to ROLE_USER in SecurityConfig (Task 2).
      In `SecurityConfig.securityFilterChain`, BEFORE the general `auth.requestMatchers("/api/v1/me/**").authenticated();` line, add `auth.requestMatchers("/api/v1/me/cart/**", "/api/v1/me/orders/**").hasRole("USER");` (matcher order matters — more specific first). Leave the general `/me/**` matcher as `authenticated()` so profile/addresses/email/password/coupons/loyalty/store-credit stay open to any authenticated account. This aligns cart→checkout→payment all on ROLE_USER.
      Files: `backend/src/main/java/org/akira/laptopstore/security/SecurityConfig.java`
      Verify: builds; covered by step 6.

- [ ] 6. Add Task 2 security tests.
      `@WebMvcTest`-style tests (follow `PaymentControllerSecurityTest` / `ChatbotAndSmartFitControllerTest`: `@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class, CustomAccessDeniedHandler.class})`, `@MockitoBean` the controller's service + `JwtTokenProvider` + `CustomUserDetailsService`). Prove: pure STAFF (ROLE_STAFF only) → 403 on `GET /api/v1/me/cart` and `POST /api/v1/me/orders`; USER+STAFF → passes; plain USER → passes; a general account endpoint (`GET /api/v1/me` or `/me/addresses`) still works for a non-USER authenticated account.
      Files: `backend/src/test/java/org/akira/laptopstore/security/BuyPathRoleSecurityTest.java` (WebMvcTest over `CartController` + `OrderController` + `UserController`)
      Verify: `cd backend && mvnw.cmd -q -Dtest=BuyPathRoleSecurityTest test` passes.

- [ ] 7. Add the in-memory AI rate limiter (Task 3).
      Create `AiRateLimitProperties` (`@ConfigurationProperties("app.ai.rate-limit")`: `enabled` default true, `guestPerMinute` default 10, `userPerMinute` default 30). Create `AiRateLimitInterceptor` (`HandlerInterceptor`): key = authenticated user id from `SecurityContextHolder` principal (`CustomUserDetails.getId()`) when present, else guest HTTP session id, else client IP; fixed 60s window counter in a `ConcurrentHashMap<String, Window>`; when the per-caller count exceeds the applicable cap, throw `new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", <message>)` so `GlobalExceptionHandler` emits the standard `ErrorResponse` with status 429. Create `AiRateLimitConfig` (`@Configuration implements WebMvcConfigurer`, enables the properties) registering the interceptor for `/api/v1/ai/**`, `/api/v1/chatbot/chat`, `/api/v1/chatbot/contextual-chat` and EXCLUDING `/api/v1/chatbot/index-product/**`, `/api/v1/chatbot/index-all`, `/api/v1/chatbot/embedding-status` and the `/api/v1/admin/chatbot/**` aliases.
      Files: `backend/src/main/java/org/akira/laptopstore/ai/config/AiRateLimitProperties.java`, `.../ai/config/AiRateLimitInterceptor.java`, `.../ai/config/AiRateLimitConfig.java`
      Verify: `cd backend && mvnw.cmd -q test` compiles.

- [ ] 8. Add rate-limit config to application.properties and document it.
      Add `app.ai.rate-limit.enabled=${AI_RATE_LIMIT_ENABLED:true}`, `app.ai.rate-limit.guest-per-minute=${AI_RATE_LIMIT_GUEST_PER_MIN:10}`, `app.ai.rate-limit.user-per-minute=${AI_RATE_LIMIT_USER_PER_MIN:30}` alongside the existing `app.ai.*` block.
      Files: `backend/src/main/resources/application.properties`
      Verify: `cd backend && mvnw.cmd -q test` context still loads.

- [ ] 9. Add Task 3 rate-limit tests.
      `@WebMvcTest(ChatbotController.class)` (+ `@Import` SecurityConfig, the three AI rate-limit classes, and set a tiny limit via `@TestPropertySource` e.g. `app.ai.rate-limit.guest-per-minute=2`). Prove: the first N requests to `POST /api/v1/chatbot/chat` return 200 and request N+1 returns 429 with body `code=RATE_LIMITED`; and that `POST /api/v1/admin/chatbot/index-all` / `GET /api/v1/chatbot/embedding-status` (as ADMIN) are NOT throttled regardless of count.
      Files: `backend/src/test/java/org/akira/laptopstore/ai/controller/AiRateLimitTest.java`
      Verify: `cd backend && mvnw.cmd -q -Dtest=AiRateLimitTest test` passes.

- [ ] 10. Update docs.
      In `backend/docs/architecture/07-api-contracts.md`: note the public variant payload is stock-free (`inStock` boolean; no `quantity`/`status`), that public catalog returns only ACTIVE products/variants, that full variant+quantity is served via `/api/v1/admin/products` for STAFF/ADMIN, that cart/checkout/order creation require ROLE_USER, and that `/api/v1/ai/**`, `/api/v1/chatbot/chat`, `/api/v1/chatbot/contextual-chat` are rate-limited (defaults 10/min guest, 30/min user; 429 `RATE_LIMITED`) while admin indexing is exempt. In `13-roles-and-functions.md`: update the "Profile/address/cart" row to reflect cart/order now require ROLE_USER (buying = union of roles; STAFF/ADMIN buy only if also USER). In root `README.md` fix the stale Flyway range note `V1-V13`/`V1 -> V13` to `V1-V27` (badge line 8, line 51, line 99).
      Files: `backend/docs/architecture/07-api-contracts.md`, `backend/docs/architecture/13-roles-and-functions.md`, `README.md`
      Verify: docs-only; no build impact. Final: `cd backend && mvnw.cmd -q test` full suite passes (or ITs skip cleanly without Docker).

## Digest

### `catalog/dto/response/PublicVariantSnapshot.java` (new)
- Record/`@Data` DTO: `Long id; String sku, ram, storage, color; BigDecimal price, discountPrice; boolean inStock;`. No `quantity`, no `status`, no `active`.
- Covered by: `PublicCatalogVisibilityIT` (no `quantity`/`status` in JSON).

### `catalog/dto/response/PublicProductResponse.java` (new)
- Mirror of `ProductResponse` but `List<PublicVariantSnapshot> variants` (fields: `id, name, description, status, brandName, categoryName, specification, images, variants`). Product-level `status` may stay (always "ACTIVE" in public responses).
- Covered by: `PublicCatalogVisibilityIT`.

### `catalog/mapper/ProductMapper.java`
- Change: add `PublicProductResponse toPublicProductResponse(Product)`, `List<PublicProductResponse> toPublicProductResponseList(List<Product>)`, and a `List<PublicVariantSnapshot>` mapping that filters variants to `active && status==ACTIVE` and sets `inStock = quantity>0`. Existing `toResponse`/`toVariantSnapshot`/summary methods unchanged (admin keeps full data).
- Existing block: `@Mapper(componentModel="spring") interface ProductMapper { ... toResponse(Product) ...; VariantSnapshot toVariantSnapshot(ProductVariant); ... }`.
- Covered by: `PublicCatalogVisibilityIT`, `ProductServiceImplTest`.

### `catalog/service/ProductService.java` + `service/impl/ProductServiceImpl.java`
- `ProductService`: add `List<PublicProductResponse> findActiveProducts();` and `PublicProductResponse findActiveProductById(Long id);`.
- `ProductServiceImpl`: `findActiveProducts()` = `findAll()` filtered to `active && status==ACTIVE` then `productMapper.toPublicProductResponseList(...)`; `findActiveProductById(id)` reuses `findProductAndVariantsById`+`findProductImagesById`, throws `PRODUCT_NOT_FOUND` when absent or not ACTIVE, else `toPublicProductResponse`. Existing `findAllProducts()`/`findProductById(id)` (lines ~215 / ~222, returning `ProductResponse`) unchanged.
- Transactions: keep `@Transactional(readOnly = true)` on the new read methods (same as existing).
- Covered by: `ProductServiceImplTest`, `PublicCatalogVisibilityIT`.

### `catalog/controller/ProductController.java`
- Change: `getAllProducts()` → `ResponseEntity<List<PublicProductResponse>>` via `productService.findActiveProducts()`; `getProductById(Long)` → `ResponseEntity<PublicProductResponse>` via `findActiveProductById(id)`. `/search`, `/{id}/images`, `/{id}/specification` unchanged.
- Covered by: `PublicCatalogVisibilityIT`.

### `catalog/repository/ProductSpecs.java`
- Change `filterBy`: always add product predicate `cb.equal(root.get("status"), "ACTIVE")` and constrain the variant existence subquery with `variantRoot.get("status") == "ACTIVE"` for public search (currently only when `criteria.getStatus()` present, ~lines 24-28, 78-79, 110-111). Keep brand/category/price/ram/storage/sort logic intact.
- Covered by: `ProductSpecsTest`, `PublicCatalogVisibilityIT` (search case).

### `security/SecurityConfig.java`
- Change: insert `auth.requestMatchers("/api/v1/me/cart/**", "/api/v1/me/orders/**").hasRole("USER");` immediately BEFORE the existing `auth.requestMatchers("/api/v1/me/**").authenticated();` (~line 162). Everything else unchanged.
- Covered by: `BuyPathRoleSecurityTest`; existing `SecurityCorsTest`, `PaymentControllerSecurityTest` must still pass.

### `ai/config/AiRateLimitProperties.java` / `AiRateLimitInterceptor.java` / `AiRateLimitConfig.java` (new)
- `AiRateLimitProperties`: `@ConfigurationProperties("app.ai.rate-limit")` `boolean enabled=true; int guestPerMinute=10; int userPerMinute=30;`.
- `AiRateLimitInterceptor implements HandlerInterceptor`: `preHandle` computes caller key (user id → session id → remote IP), fixed 60s window counter in `ConcurrentHashMap`, throws `BusinessException(TOO_MANY_REQUESTS,"RATE_LIMITED",msg)` over the cap; no-op when `enabled=false`.
- `AiRateLimitConfig implements WebMvcConfigurer` (`@EnableConfigurationProperties(AiRateLimitProperties.class)`): `addInterceptors` with include patterns `/api/v1/ai/**`, `/api/v1/chatbot/chat`, `/api/v1/chatbot/contextual-chat` and exclude the admin indexing + `/api/v1/admin/chatbot/**` patterns.
- Covered by: `AiRateLimitTest`.

### `backend/src/main/resources/application.properties`
- Add three `app.ai.rate-limit.*` lines near the existing `app.ai.*` block (lines ~20-24, 56-57).
- Covered by: context load in `AiRateLimitTest` / full `mvnw.cmd -q test`.

### Tests (new)
- `catalog/integration/PublicCatalogVisibilityIT.java` extends `AbstractPostgresIT` — Task 1.
- `security/BuyPathRoleSecurityTest.java` `@WebMvcTest` over Cart/Order/User controllers — Task 2.
- `ai/controller/AiRateLimitTest.java` `@WebMvcTest(ChatbotController.class)` + tiny limit — Task 3.

### Docs
- `07-api-contracts.md`, `13-roles-and-functions.md`, root `README.md` (Flyway V1-V13 → V1-V27 at lines 8, 51, 99).

### Verified during exploration
- Build/test command: `mvnw.cmd -q test` from `backend/` (Spring Boot 4.1.1, Java 21). Integration tests use Testcontainers (`AbstractPostgresIT`) and skip without Docker (`DockerAvailableCondition`).
- Tests that pass today and must keep passing: `ProductSpecsTest`, `ProductServiceImplTest`, `PaymentControllerSecurityTest`, `ChatbotAndSmartFitControllerTest`, `SecurityCorsTest`, `ModuleArchitectureTest`.
- No new Flyway migration (max is V27; no schema change). No new backend dependency (in-memory limiter). No Redis.
