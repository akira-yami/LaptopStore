# 19 — Nghiệp vụ: Đánh giá sản phẩm (module `review/`)

> Nguồn: `backend/src/main/java/org/akira/laptopstore/review/` (controller/entity/service/impl), migration V20 (kiểm duyệt).

## 1. Trách nhiệm module

Module `review/` quản lý **đánh giá sản phẩm của khách sau khi mua**: khách đã nhận hàng viết đánh giá (rating + comment), xem đánh giá công khai theo sản phẩm, và STAFF kiểm duyệt ẩn/hiện đánh giá. Review dựa vào `order/` để xác thực quyền sở hữu và trạng thái đơn.

## 2. Entity & bảng

| Entity | Bảng | Cột then chốt |
|--------|------|---------------|
| `Review` (`review/entity/Review.java`) | `reviews` | `order_item_id` **UNIQUE** (`uq_reviews_order_item_id`) → mỗi order item chỉ một review; `rating` (1..5); `comment` (TEXT); `visible`; kiểm duyệt (V20): `moderated_by_user_id`, `moderated_at`, `moderation_note` (≤500 ký tự) |

`visible` mặc định `true` khi tạo.

## 3. API chính

### `ReviewController` — prefix `/api/v1`
| Method + path | Phân quyền | Mô tả |
|---------------|------------|-------|
| `POST /me/reviews` | USER | Tạo đánh giá |
| `PUT /me/reviews/{reviewId}` | USER | Sửa đánh giá của mình |
| `GET /me/reviews` | USER | Đánh giá của tôi |
| `GET /reviews/{reviewId}` | public | Chi tiết |
| `GET /products/{productId}/reviews` | **public** | Đánh giá theo sản phẩm |
| `GET /products/{productId}/reviews/summary` | public | Thống kê điểm (phân bố 1..5 sao + trung bình) |

### `StaffReviewController` — prefix `/api/v1/staff/reviews`
`GET /` (lọc `visible`, `rating`), `PATCH /{reviewId}/visibility` (ẩn/hiện + ghi `moderatedByUserId`/`moderatedAt`/`moderationNote`).

## 4. Luồng nghiệp vụ

### Tạo đánh giá (`ReviewServiceImpl.create`)
1. Lấy thông tin order item qua `orderQueryService.getOrderItemForReview(orderItemId)` → `OrderItemReviewInfo`.
2. `validateOwner`: `orderItem.getUserId()` phải bằng `userId` của người đăng → nếu khác, chặn.
3. `validateDelivered`: `orderItem.getOrderStatus()` phải là `OrderStatus.DELIVERED`.
4. `repository.existsByOrderItemId` chặn trùng (song song với UQ DB).
5. Lưu `Review` (`visible = true`).

### Tổng hợp điểm (`getProductReviewSummary`)
Đếm số review theo từng mức 1..5 sao (`ratingCounts`) và tính điểm trung bình (`BigDecimal`, scale 1, `HALF_UP`).

## 5. Bất biến & ràng buộc

- Chỉ tạo review khi **order item thuộc actor** (`validateOwner`) và **đơn đã `DELIVERED`** (`validateDelivered`).
- `order_item_id` UNIQUE (DB) + `existsByOrderItemId` (service) → chống tạo trùng kể cả khi đồng thời.
- `rating` phải trong khoảng 1..5 (`validateRating`, "Rating must be between 1 and 5").
- `moderation_note` không quá 500 ký tự.

## 6. Tích hợp cross-module

- **review → order**: `OrderQueryService.getOrderItemForReview` / `getOrderItemsForReview` (tránh N+1), `getOrderItemIdsByProduct`, `getOrderItemIdsByUser` — tất cả trả DTO `OrderItemReviewInfo` (có `userId`, `orderStatus`), không chạm entity/repository của `order/`.
- **review → catalog** (gián tiếp qua order item snapshot): hiển thị theo `productId`.
- Review không bị module khác phụ thuộc ngược.
