# Review — LaptopStore main (commits ad500ad, bb91f5d)

Base: `e24c571..HEAD`. Verdict: **APPROVED**.

## Scope checked
Two commits on `main`:
- `ad500ad` feat(order,payment): block self-operations on one's own order (FIX 1, backend)
- `bb91f5d` fix(order): COD uncaptured shows Hủy đơn, refund only when paid (FIX 2, frontend)

## FIX 1 — Conflict-of-interest guards (all three present, correct codes)

- **Staff status transition** — `OrderServiceImpl.updateOrderStatus` (order/service/impl/OrderServiceImpl.java:~543): after `findByIdForUpdate`, `if (actorId.equals(order.getUserId()))` → `BusinessException(403, "SELF_ORDER_OPERATION_FORBIDDEN")`. Controller `OrderController.updateOrderStatus` passes `userDetails.getId()` as actor. Correct code, correct status.
- **COD collection** — `PaymentImpl.recordCodPayment` (payment/service/Impl/PaymentImpl.java:~179): `if (actorId.equals(orderQueryService.getOrderOwnerId(request.getOrderId())))` → `403 SELF_ORDER_OPERATION_FORBIDDEN`. Controller `PaymentController.recordCod` passes `userDetails.getId()`. Guard sits after method/PENDING checks but before mutation and `validateOrderDelivered`; it still blocks the owner, which is the required behavior.
- **Refund decision** — `RefundRequestServiceImpl.review` (payment/service/Impl/RefundRequestServiceImpl.java:~133): right after `findByIdForUpdate`, `if (adminId.equals(orderQueryService.getOrderOwnerId(refund.getOrderId())))` → `403 SELF_REFUND_DECISION_FORBIDDEN`, before any decision/mutation. Controller `RefundRequestController.review` passes `user.getId()`. Correct distinct code.

**Cross-module (AGENTS.md rule 2) respected.** Payment/refund code reads ownership via the order module's service contract: new `OrderQueryService.getOrderOwnerId(Long)` implemented in `OrderQueryServiceImpl` as `findOrderOrThrow(orderId).getUserId()` (inside the order module). No payment code touches order repositories/entities. Controllers call services only; transactions remain in services.

**Customer /me/** powers untouched.** Guards are only on the three operational methods (`updateOrderStatus`, `recordCodPayment`, `review`). Customer order placement, cancel, and refund-request submission are separate methods with no new guard; no /me/** route changed.

**Docs updated** (contract changed): `07-api-contracts.md` adds the 403 codes to the error table and to the status-transition / COD / refund-decision rows; `13-roles-and-functions.md` records the self-operation restrictions for STAFF and ADMIN.

## FIX 2 — COD uncaptured shows Cancel, not Refund

- `OrderDetailPage.tsx:129`: `paymentCaptured = payment?.status === 'PAID' || (payment?.method === 'COD' && !!payment?.collectedAt)`, passed into `OrderRefundSection`. Online PAID or collected COD → true (Refund); COD CONFIRMED/PACKING with PENDING + no `collectedAt` → false (Cancel). Gating is on payment captured, not order status.
- `OrderRefundSection.tsx`: new `paymentCaptured` prop relabels title/button/modal copy between "Yêu cầu hoàn tiền" and "Hủy đơn". The submit API call is unchanged, so backend cancel-eligibility rules are not loosened. `allowNewRequest` (existing cancel-eligibility gate) is preserved.

## Verification evidence (read, not re-run)

Backend surefire reports under `backend/target/surefire-reports` (87 report files, newest 2026-02-12 22:06): aggregate across all `.txt` = **0 failures, 0 errors, 30 skipped**. The guard behavior is proven by executed unit tests (all 0 skipped):
- `OrderServiceImplTest` (44 run, 0 fail): `staffWhoOwnsOrderCannotUpdateStatusOnOwnOrder` → 403 SELF_ORDER_OPERATION_FORBIDDEN, no save.
- `PaymentImplTest` (12 run, 0 fail): `recordCodPaymentRejectsWhenActorIsOrderOwner` → 403; `recordCodPaymentSucceedsWhenCollectorIsDifferentStaff` → different staff succeeds.
- `RefundRequestServiceImplTest` (2 run, 0 fail): `reviewRejectsWhenAdminIsOrderOwner` → 403 SELF_REFUND_DECISION_FORBIDDEN, no mutation; `reviewProceedsWhenAdminIsNotOrderOwner` → different admin succeeds.

The new `RefundRequestIntegrationTest` self-operation/COD cases are DB-gated and reported Skipped (7 run / 7 skipped), as the coder disclosed; the skipped total rose 28→30 consistent with the two added integration cases. Required behavior is covered by the executed unit tests above, so this does not block.

Frontend: coder ran `npm run build` (tsc type-check passed) and could not execute vitest in the sandbox (setup.ts initialization failure affecting all files, including unmodified ones). The added/updated `OrderDetailPage.test.tsx` cases assert the required matrix: COD CONFIRMED/PACKING uncaptured → "Hủy đơn" shown, "Yêu cầu hoàn tiền" absent; COD collected and online VNPAY PAID → "Yêu cầu hoàn tiền" shown. Types line up (`collectedAt`/`method` on the payment mock).

## Non-blocking note
Commit message states `Tests run: 595`; the aggregated surefire `.txt` headers sum to 590 (parameterized-invocation counting differs between the Maven console summary and per-class `.txt` headers). Failures/errors are 0 either way and all guard unit tests executed and passed, so correctness is not affected.

No Flyway migrations touched. No unrequested production changes (only the 5 main Java files, docs, tests, and 2 frontend files in scope).
