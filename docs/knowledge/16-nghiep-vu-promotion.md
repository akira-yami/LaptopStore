# 16 — Nghiệp vụ: Khuyến mãi & tích điểm (module `promotion/`)

> Nguồn: `backend/src/main/java/org/akira/laptopstore/promotion/` (controller/entity/enums/service/exception), migration V10/V26.

## 1. Trách nhiệm module

Module `promotion/` quản lý **coupon giảm giá** và **chương trình tích điểm (loyalty)**. Nó cung cấp API xem/đổi coupon cho khách, API quản trị coupon, và contract cho `order/` để đánh giá/giữ/giải phóng lượt coupon cũng như cộng/hoàn điểm theo vòng đời đơn.

## 2. Entity & bảng

| Entity | Bảng | Ràng buộc |
|--------|------|-----------|
| `Coupon` (`promotion/entity/Coupon.java`) | `coupons` | `code` UNIQUE; `featured` (V26) |
| `CouponUsage` (`promotion/entity/CouponUsage.java`) | `coupon_usages` | `order_id` UNIQUE → một coupon usage / đơn |
| `LoyaltyAccount` (`promotion/entity/LoyaltyAccount.java`) | `loyalty_accounts` | `user_id` UNIQUE (V10) |
| `LoyaltyTransaction` (`promotion/entity/LoyaltyTransaction.java`) | `loyalty_transactions` | `operation_key` UNIQUE (chống ghi trùng, V10) |

Enum (`promotion/enums/`): `CouponUsageStatus` (ACTIVE/RELEASED), `DiscountType`, `LoyaltyRewardTier`, `LoyaltyTransactionType` (gồm `REVERSE_ORDER`).

## 3. API chính

| Controller | Prefix / endpoint | Ghi chú |
|------------|-------------------|---------|
| `AdminCouponController` | `/admin/...` | CRUD coupon (ADMIN) |
| `PublicCouponController` | `/api/v1/coupons`: `GET /featured` | coupon nổi bật (public) |
| `MeCouponController` | `/api/v1/me/coupons`: `POST /preview`, `GET /usages`, `GET /available` | xem trước + coupon của tôi |
| `CouponUsageController` | lịch sử dùng coupon | — |
| `MeLoyaltyController` | `/api/v1/me/loyalty` (`GET`) | tổng quan điểm của tôi |

## 4. Luồng nghiệp vụ

### Coupon trong checkout (`CouponService`)
- `evaluateForCheckout(code, userId, subtotal)` → `CouponEvaluation`: chỉ **kiểm tra và tính số tiền giảm, KHÔNG giữ lượt**. Dùng cho `POST /me/coupons/preview`.
- `reserveForOrder(code, userId, orderId, subtotal)`: **chính thức giữ một lượt** (tạo `CouponUsage = ACTIVE`), gọi trong transaction tạo đơn để không vượt usage limit.
- `releaseForOrder(orderId)`: khi đơn bị hủy, `CouponUsage` chuyển `ACTIVE → RELEASED`.

### Loyalty (`LoyaltyService`)
- `awardPointsForDeliveredOrder(...)`: cộng điểm khi đơn DELIVERED, khóa idempotent qua `operation_key = "EARN_ORDER_" + orderId`.
- `reversePointsForReturnedOrder(userId, orderId, orderCode)`: hoàn (trừ lại) điểm khi đơn `RETURNED`; key `"REVERSE_ORDER_" + orderId`, loại `LoyaltyTransactionType.REVERSE_ORDER`; số trừ **clamp** `Math.min(currentBalance, earnTx.getPointsDelta())` để không trừ quá số dư/số đã cộng.
- `redeemPointsForCoupon(...)`: đổi điểm lấy coupon (key `"REDEEM_COUPON_" + code`).

## 5. Bất biến & ràng buộc

- `coupons.code` UNIQUE; `coupon_usages.order_id` UNIQUE.
- `loyalty_transactions.operation_key` UNIQUE: mọi giao dịch điểm đều idempotent theo key (`EARN_ORDER_*`, `REVERSE_ORDER_*`, `REDEEM_COUPON_*`).
- Preview **không giữ lượt** coupon; chỉ `reserveForOrder` mới tạo usage.
- Hoàn điểm clamp theo `Math.min(số dư hiện tại, số điểm đã cộng)`.
- Coupon không áp dụng được → `422 COUPON_NOT_APPLICABLE` (`promotion/exception/CouponNotApplicableException`, `HttpStatus.UNPROCESSABLE_ENTITY`).
- Xóa coupon đã từng dùng → chỉ vô hiệu hóa (giữ lịch sử `CouponUsage`), không xóa khỏi DB.

## 6. Tích hợp cross-module

- **order → promotion**: `reserveForOrder` / `releaseForOrder` (giữ/trả lượt coupon theo vòng đời đơn); `awardPointsForDeliveredOrder` / `reversePointsForReturnedOrder` (điểm theo trạng thái DELIVERED/RETURNED).
- Theo allowlist ArchUnit, `promotion/` **không phụ thuộc module nghiệp vụ nào khác** — nó chỉ nhận ID + số tiền từ `order/` qua contract, trả DTO (`CouponEvaluation`).
