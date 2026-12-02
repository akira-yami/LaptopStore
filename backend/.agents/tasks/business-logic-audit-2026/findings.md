# LaptopStore Backend — Business-Logic & Permission Audit (READ-ONLY)

Scope: `org.akira.laptopstore` Spring Boot backend. Compared current implementation against the design docs in `backend/docs/architecture/` (primarily `13-roles-and-functions.md`). Build tool is Maven (`backend/pom.xml`, `mvnw.cmd`). No code was modified.

---

## 1. Summary answer

The implemented business logic is, overall, **substantially more complete and more correct than doc 13 implies**. Doc 13 (dated 2026-10-01) lists several "known gaps" that are **already fixed in source** and describes several flows as "not yet implemented" that **are now fully implemented**. The authoritative design file is therefore stale relative to the code.

Key positives confirmed in source:

- Route RBAC in `SecurityConfig` and method-level `@PreAuthorize` are consistent and match the role matrix for the admin/staff/catalog/procurement/coupon/refund/inventory surfaces.
- Ownership is derived from the authenticated principal (`CustomUserDetails.getId()`) everywhere checked; path/body IDs are validated against the owner (`findByIdAndUserId`, `validateOrderOwner`, order `.filter(userId.equals(...))`).
- Order state machine, checkout atomicity/idempotency, pessimistic stock locking, stock-movement bookkeeping, coupon reserve/release, loyalty, store-credit, VNPay callback verification, and refund approval are all implemented with idempotency and row locks.

The real findings are a small number of **genuine but mostly low/medium issues** plus a large set of **doc-vs-implementation drift** items (the docs under-describe the code). No blocker-level defect was confirmed. The most material concrete issue is that **purchase (checkout) is not restricted to `ROLE_USER`**, contradicting the role matrix row "Mua hàng: USER ✅ / STAFF ❌ / ADMIN ❌".

Migration state: the brief's "README says V1..V13" is **incorrect**. The `db/migration` directory contains **V1 through V27** (including the V19/V20 the docs reference). See §5.

---

## 2. Confirmed defects / concrete issues

### 2.1 Checkout endpoints are not limited to ROLE_USER (medium; contradicts doc 13 §4 matrix)
- Files: `security/SecurityConfig.java` (`/api/v1/me/**` → `.authenticated()`), `order/controller/OrderController.java` (`POST /me/orders`, `POST /me/orders/preview`, `POST /me/orders/{id}/cancel`, `GET /me/orders**` — none carry `@PreAuthorize`), `cart/controller/CartController.java` (all `/me/cart/**`, no role restriction).
- Problem: Any authenticated principal, including a pure `STAFF` or `ADMIN` account that lacks `ROLE_USER`, can add to cart, preview and place orders, and cancel their own orders. Doc 13 §1/§4 states purchasing and cart management are USER-only (STAFF ❌, ADMIN ❌). Note the payment side *is* locked to `ROLE_USER` (`PaymentController` methods use `@PreAuthorize("hasRole('USER')")`), so a non-USER staff/admin could create an order and deduct stock but then be unable to start payment — an inconsistent half-open path.
- Role/field affected: STAFF, ADMIN placing orders; cart/order ownership is still correct (keyed to their own id), so this is a policy-boundary issue, not cross-user data exposure.
- Severity: medium. Contradicts doc 13: yes (matrix row "Mua hàng").
- Direction: if the matrix is authoritative, add `hasRole('USER')` to the cart/checkout `/me` purchasing endpoints (consistent with `PaymentController`/`ReviewController`, which already require `USER`). If multi-role staff are intended to be able to buy, update doc 13 to say so. Decide one; do not leave the cart/order/payment layers disagreeing.

### 2.2 Single-default-address invariant enforced only in application code, no row lock (low)
- File: `user/service/impl/AddressServiceImpl.java` (`resetDefaultAddress`, `createAddress`, `updateAddress`).
- Problem: "at most one default address per user" is maintained by reading all addresses and unsetting the previous default, without a DB unique constraint or row lock. Two concurrent "set default" requests for the same user can interleave and leave two defaults. Doc 11/13 explicitly note this invariant is not enforced by a UQ in the ERD.
- Role/field affected: USER, `addresses.is_default`.
- Severity: low (self-data, cosmetic; checkout picks a default deterministically by ordering). 
- Direction: either accept as documented, or add a partial unique index `(user_id) WHERE is_default` via a new migration and keep the reset logic. Do not change in this read-only pass.

### 2.3 Stale/misleading authorization comments in catalog admin controllers (low; documentation defect in code)
- Files: `catalog/controller/AdminProductController.java`, `catalog/controller/AdminBrandController.java` (header comment blocks).
- Problem: the big comment blocks claim the class is secured with `hasAnyRole('STAFF','ADMIN')` for write operations, but the actual class annotation is `@PreAuthorize("hasRole('ADMIN')")` with only GET methods overridden to `STAFF`+`ADMIN`. The code is correct and matches doc 13 (writes are ADMIN-only; staff read-only); the comments lie about it and will mislead future maintainers.
- Severity: low (comment only; no behavioral effect).
- Direction: correct the comments to describe ADMIN-only writes.

### 2.4 `OrderStatus` enum superset vs documented set — not a bug, but worth noting (low)
- File: `order/entity/enums/OrderStatus.java`, `order/statemachine/OrderStateMachine.java`.
- Observation: the enum now includes `CREATED, PENDING_PAYMENT, WAITING_CONFIRMATION, CONFIRMED, PACKING, SHIPPING, DELIVERED, DELIVERY_FAILED, CANCELLED, RETURNED`. Doc 13 §11 still presents the old mapping table ("`PENDING`→PENDING_PAYMENT", "`PROCESSING`→PACKING", "`EXPIRED` chưa có", "`RETURNED` chốt sau"). The code has resolved all of these: PACKING replaced PROCESSING (migration `V6__normalize_order_packing_status.sql`), RETURNED is wired through refund approval, and expiry reuses `CANCELLED` (there is no `EXPIRED` state — expiry sets `CANCELLED` with an auto-cancel note). This is doc drift, not a defect. `EXPIRED` from the brief does not exist as a status; the "plan the reading under which existing behavior works" is: expiry == auto-`CANCELLED`.

---

## 3. Design-vs-implementation gaps (doc 13 is stale; code is ahead)

These are places where doc 13 claims something is missing or only "authenticated", but the source already enforces the intended rule. Flagged per the brief's instruction to call out spec items whose status differs from reality.

| Doc 13 claim | Actual source state | Evidence |
|---|---|---|
| Catalog write (POST products/brands/categories) is only `authenticated`, no ADMIN annotation | Writes are ADMIN-only; class-level `@PreAuthorize("hasRole('ADMIN')")`, GET overridden to `STAFF`+`ADMIN`. Public catalog read lives in separate `/api/v1/products,brands,categories` controllers | `AdminProductController`, `AdminBrandController`, `AdminCategoryController`; `SecurityConfig` GET `/api/v1/admin/{products,brands,categories}/**` → `hasAnyRole('STAFF','ADMIN')`, then `/api/v1/admin/**` → `hasRole('ADMIN')` |
| Inventory history GET only `authenticated` | Under `/api/v1/staff/inventory/**` → `hasAnyRole('STAFF','ADMIN')`; manual adjust under `/api/v1/admin/...` → `hasRole('ADMIN')` | `InventoryController` all methods `@PreAuthorize`; `SecurityConfig` `/api/v1/staff/**` |
| "OrderController chưa có handler" / order,payment,promotion,review "chưa có API" | All implemented: `OrderController`, `PaymentController`+callbacks, `AdminCouponController`/`MeCouponController`/`PublicCouponController`, `ReviewController`/`StaffReviewController`, `RefundRequestController`, `StoreCreditController`, `PurchaseOrderController` | module controllers listed in §4 of this report |
| RETURNED flow "chốt sau" | Implemented: `DELIVERED → RETURNED` only via admin refund-request decision, with inventory restore (`RETURN` movement) + coupon release + loyalty reversal | `OrderServiceImpl.confirmRefund` / `handleOrderReturnSideEffects`, `RefundRequestServiceImpl.review` |
| COD `collectedByUserId/collectedAt` (V20) pending | Implemented and required; only `PENDING` COD on a `DELIVERED` order can be marked PAID | `PaymentImpl.recordCodPayment` (`validateOrderDelivered`, sets collector + time) |
| Review moderation audit (V20) pending | Implemented: hide/unhide records `moderatedByUserId/At/Note` (≤500 chars); users cannot edit hidden reviews; staff cannot edit review content | `ReviewServiceImpl.setVisibility`, `.update` |

---

## 4. Area-by-area verification (what was checked and the verdict)

### RBAC at route + method level
- `SecurityConfig`: public = auth/ai/ping/health, GET catalog + reviews + discovery + featured coupons, VNPay ipn/return, swagger, static media. Procurement cancel/close POST → ADMIN; `/staff/**` → STAFF+ADMIN; admin catalog GET → STAFF+ADMIN; `/admin/**` → ADMIN; `/me/**` → authenticated; else authenticated. Chatbot index endpoints → ADMIN. **Consistent.**
- Method-level `@PreAuthorize` present and matching on: `AdminUserController` (ADMIN), `OrderController` staff routes (STAFF+ADMIN), `InventoryController`, `PaymentController` (USER for buyer ops, STAFF+ADMIN for COD/`by-orders`), `PaymentTransactionController` (USER), `RefundRequestController` (ADMIN for decision/list/evidence, owner-scoped for `/me`), `ReviewController` (USER create/update), `StaffReviewController` (STAFF+ADMIN), `PurchaseOrderController` (ADMIN class + STAFF+ADMIN on get/create/receive, ADMIN on cancel/close), `SupplierController` (read STAFF+ADMIN, write ADMIN), `AdminCouponController`/`CouponUsageController` (ADMIN), `AdminEmailController` (ADMIN). **No missing annotations found on privileged endpoints.**

### Privilege escalation / role grant
- `UserServiceImpl.authorizeTargetManagement` + `normalizeAndValidateRequestedRoles`: cannot act on self; cannot act on a target whose max rank ≥ actor's; requested roles must rank strictly `< actorMaxRank`. Because `ROLE_ADMIN` is rank 3 and the only actors are ADMIN (rank 3), **no API path can grant or demote `ROLE_ADMIN`** (3 is never `< 3`), and ADMIN↔ADMIN operations are blocked. Status change bumps `tokenVersion` to invalidate sessions. **Matches doc 13 (`rank < actorMaxRank`, admin only via seeder).**

### Ownership (BOLA) checks in services
- Orders: `getOwnOrder`/`cancelOrder` use `findById(...).filter(userId.equals(candidate.getUserId()))`; staff views via explicit staff endpoints. **OK.**
- Cart: all ops keyed to `userDetails.getId()`; checkout locks cart by user. **OK.**
- Addresses: `findByIdAndUserId` on get/update/delete. **OK.**
- Reviews: `validateOwner` via `orderItem.getUserId()`; create requires owner + DELIVERED + not-yet-reviewed. **OK.**
- Refund requests: `validateOrderOwner` on submit/getLatest/getOwnEvidence. **OK.**
- Payments / payment-transactions: `validateOrderOwner` on every USER-facing read/start. **OK.**
- Store credit: wallet read keyed to `user.getId()`. **OK.**

### Order state machine
- `OrderStateMachine.VALID_TRANSITIONS` enforces the documented graph; `DELIVERY_FAILED → SHIPPING` capped at 3 attempts; customers (`isStaff=false`) may only `→ CANCELLED` from `PENDING_PAYMENT`/`WAITING_CONFIRMATION`. `updateOrderStatus` blocks `→ RETURNED` (`RETURN_REQUIRES_REFUND_REVIEW`), blocks when `refundHold` (`409 REFUND_REVIEW_PENDING`), and blocks `PENDING_PAYMENT → CONFIRMED` manually (online must confirm via payment). Repeated same-status is a no-op (no double restore). **Matches doc 13 §2/§11.**

### Inventory & oversell
- `CatalogCheckoutServiceImpl.deductStock`/`adjustStock` use `findByIdForUpdate` (PESSIMISTIC_WRITE), `Propagation.MANDATORY` (must run inside an open tx that also writes movements), reject negative stock. `InventoryServiceImpl` writes a `stock_movements` row for every quantity change in the same tx, sorts lines by variant id to avoid deadlock, and gates every flow on a unique `operationKey` (`order-`, `restore-`, `return-`, `adj-`, `receipt-...<idempotencyKey>...`). Restore-on-cancel/expire and return are idempotent and separated by distinct keys. **Matches doc 13 §11 Inventory.**

### Payment
- COD: only `PENDING` COD on `DELIVERED` order → PAID with collector id/time; cannot be used for online (`method != COD` rejected). STAFF/ADMIN only (`PUT /payments/cod`). 
- Online success only via `VnPayCallbackServiceImpl.processVerifiedCallback`: HMAC-SHA512 (`verifySignature`) + expected TMN code + amount equality, row-locks transaction and payment, idempotent via transaction status, dedupes `providerTransactionId`; a late FAILED callback does **not** overwrite `PAID`/`REFUNDED`; a late success on an already-cancelled order records PAID but leaves order CANCELLED (logged). 
- `createVnpaySession` blocks when PAID/REFUNDED/CANCELLED/expired, reuses a recent pending session, caps attempts at 5, one payment per order (`findByOrderId` + `payments.order_id` UQ). Expiry: `PaymentExpirationScheduler` + `OrderExpirationScheduler` (15-min deadline from order). **Matches doc 13 §11 Payment.**

### Promotion / coupon
- `reserveForOrder` (Propagation.MANDATORY) row-locks the coupon (`findByCodeForUpdate`), enforces one coupon per order (`existsByOrderId`), validates usable/ownership/min-order/usage-limit/usage-per-user against `ACTIVE` counts, computes discount with percent cap, max-discount cap, clamp to subtotal, 2-dp half-up. `releaseForOrder` idempotent (RELEASED short-circuit). Release is driven automatically from cancel/expire/return; no manual release endpoint exists. **Matches doc 13 §6/§3 Promotion.**
- Minor note (low): usage-limit atomicity relies on the per-coupon row lock in `reserveForOrder` (correct). The read-only `evaluateForCheckout` / `getAvailableCouponsForUser` counts are advisory and may momentarily over-report availability under race; harmless because reservation re-checks under lock.

### Checkout atomicity & idempotency
- `OrderServiceImpl.createOrder`: `Idempotency-Key` scoped to `(user_id + key)` (`findByIdempotencyKeyAndUserId` + DB UQ `uq_orders_user_idempotency_key`, migration V8), validates payload + cart + amount match on replay (`sameCheckoutPayload`, `sameCartAndAmountPayload`) else `409 IDEMPOTENCY_CONFLICT`, snapshots price/name/sku into `order_items`, recomputes subtotal/discount/shipping/total server-side, locks cart then variants, deducts stock, and clears only purchased cart items — all in one `@Transactional`. No provider call occurs inside the checkout tx (payment created via event + separate contract). **Matches doc 13 §6.**

### Loyalty / store credit
- `LoyaltyServiceImpl`: earn/redeem/reverse all idempotent via `operationKey` (`EARN_ORDER_`, `REVERSE_ORDER_`, `REDEEM_COUPON_`), account row-locked (`findByUserIdForUpdate`), no negative balance (redeem checks balance; reverse caps at current balance). Loyalty coupon is personal (ownerUserId), single-use. 
- `StoreCreditService`: credit/debit are `Propagation.MANDATORY` delegating to repository; refund credit is idempotent per order/refund and only applied when payment was PAID; debit throws `INSUFFICIENT_STORE_CREDIT` rather than going negative. **Matches doc 13 §8.** (Repository SQL for the wallet ledger was not opened line-by-line; the service contract and call sites are consistent — see §6 follow-up.)

### Review
- Buyer-only, DELIVERED-only, one-per-order-item (DB unique + `saveAndFlush` catch), hidden reviews not editable by owner, staff/admin moderation records actor/at/note and cannot change rating/comment content. Public reads return only visible reviews. **Matches doc 13 §11 Review.**

### Data-field protection & validation
- No response DTO exposes `password_hash`/`token_version`/refresh-token values (grep over `*Response.java` and user/auth DTOs found none; `RefreshTokenResponse` returns the issued token to the client, which is expected).
- `UserProfileResponse` exposes id/username/email/fullName/phone/avatar/status/roles/createdAt only. 
- Status fields constrained: product/variant/supplier use String `ACTIVE`/`INACTIVE` with 400 on invalid (per service validation + doc); brand/category/coupon use boolean `active`. User status limited to `ACTIVE/LOCKED/SUSPENDED`. Role input validated against `ROLE_HIERARCHY`. Avatar/evidence uploads validate size, pixel count, and real image format. Review rating 1..5. Coupon code regex `^[A-Z0-9_-]{3,30}$`. **OK.**

### Bottlenecks / performance
- N+1 avoided in hot read paths via batch fetch: stock-movement actor/variant maps, order summary item-count map, review order-item batch (`getOrderItemsForReview`), order-history actor names. **Good.**
- Unbounded list endpoints (medium-low): several admin/staff "get all" endpoints return `List` without pagination — `AdminCouponController.getAll`, `CouponUsageController.getAll`, `SupplierController.getAllSuppliers`, `PurchaseOrderController.getAllPurchaseOrders`, `ProductController.getAllProducts` / `AdminProductController.getAllProducts`, `BrandController`/`AdminBrandController.getAllBrands`. Fine at current catalog scale; will degrade as rows grow. Direction: paginate the admin list endpoints when data volume warrants.
- Transactions do not hold DB locks across external calls: checkout defers provider calls; VNPay URL building happens after the session row is created but the gateway `createPaymentUrl` is a local URL/signature build, not a network call while holding the payment lock. **OK.**
- DB constraints the code relies on exist via migrations: `payments.order_id` UQ, order idempotency UQ (V8), payment-transaction UQ (V7), one-coupon-per-order (`existsByOrderId` + usage model), `stock_movements.operation_key` UQ. Single-default-address and single-cart-per-user are **not** DB-enforced (app-enforced only) — see §2.2.

---

## 5. Migration / Flyway state (reconciliation)

The brief says "docs mention V19/V20 but README says V1..V13 — resolve which exists." **Resolved: the actual directory `backend/src/main/resources/db/migration` contains V1 through V27**, with no gaps:

```
V1 init, V2 catalog, V3 align catalog cols, V4 product images→uploads,
V5 vnpay tx constraints, V6 normalize order PACKING status, V7 payment tx UQ,
V8 scope order idempotency key to user, V9 order notes, V10 loyalty,
V11 COD cancellation requests, V12 refund requests, V13 store credit,
V14 google oauth identity, V15 smart search/vector store, V16 usernames,
V17 avatar + email verification, V18 otp purpose, V19 unify refund + order hold (orders.refund_hold),
V20 COD collection + review moderation audit, V21 variant discount price,
V22 allow cancellation store credit, V23 queue catalog embedding changes,
V24 brand logos, V25 product media, V26 featured coupons, V27 track r2 product media
```

So V19 (`orders.refund_hold`) and V20 (COD collection + review moderation audit) referenced by doc 13 **do exist and are applied by the code** (`Order.refundHold`, `Payment.collectedByUserId/collectedAt`, `Review.moderatedByUserId/At/Note`). The migration README still narrates V1/V3/V16 history and does not mention V13+; that README is partial, not a statement that only V1..V13 exist. No contradiction in the actual schema; only doc coverage lags.

AGENTS.md rule 6 (never edit applied migrations) and module-boundary rules (2/3: cross-module only via service/DTO/ID) are respected in the code read: inventory↔catalog, order↔inventory/coupon/loyalty/user, review↔order, refund↔order/payment all go through service interfaces and ID/DTO contracts, not foreign repositories/entities.

---

## 6. Uncertainties / recommended follow-up (not verified line-by-line)

1. `StoreCreditRepository` SQL (`creditRefund`, `creditCancellation`, `debitPurchase`, `latestEntries`) was inferred from the service contract, not read. Confirm the ledger write is atomic and idempotent per `(order_id[, refund_request_id])` and that `balance_after` is computed from a locked latest row. Low risk, but it is the one money-moving path not opened.
2. Confirm the frontend never calls the cart/order endpoints from a staff/admin session (relevant to §2.1 severity). If it does, §2.1 rises to a real policy break; if not, it is latent.
3. `product_specifications` / primary-image uniqueness: doc 11 notes no UQ on `product_specifications.product_id` or primary image per product. `upsertProductSpecification` and `updateProductImages` presumably enforce single-spec / single-primary in service code; not audited here. Verify the service dedupes before trusting the app-level invariant.
4. Catalog status validation (`INVALID_PRODUCT_STATUS` / `INVALID_SUPPLIER_STATUS` 400) was confirmed by RBAC/flow but the exact `toggleProductStatus`/`toggleSupplierStatus` string validation was not opened; confirm they reject values outside `ACTIVE`/`INACTIVE`.

---

## 7. Recommendations (priority order; implement nothing here)

1. **Resolve the purchase-role boundary (§2.1).** Either lock cart/checkout `/me` purchasing endpoints to `hasRole('USER')` to match the matrix and the payment/review layers, or amend doc 13 to permit multi-role staff purchasing. The current split (checkout open to any authenticated user, payment USER-only) should not persist.
2. **Refresh doc 13 to match the code (§3).** Remove the stale "known gaps" and "not yet implemented" sections; they misrepresent a working system and will cause future regressions if someone "fixes" code to match the doc.
3. **Fix misleading comments in `AdminProductController`/`AdminBrandController` (§2.3).**
4. Consider a DB-level guard for single default address (§2.2) and pagination on admin list endpoints (§4) as scale grows.
5. Close the store-credit ledger review (§6.1).

### Verification commands (project-real)
- Build/compile: `backend> mvnw.cmd -q -DskipTests compile`
- Full test suite (runs Flyway migrate + Hibernate `ddl-auto=validate` via `LaptopStoreApplicationTests`, per migration README): `backend> mvnw.cmd test`
- Schema fixture (test DB only): `psql -v ON_ERROR_STOP=1 -f src/test/resources/db/verify_init_schema.sql`

These were identified from `backend/pom.xml`, `mvnw.cmd`, and `db/migration/README.md`; they were not executed (read-only audit).
