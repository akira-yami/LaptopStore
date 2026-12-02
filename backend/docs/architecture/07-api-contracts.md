# Quy ước API và lỗi

> **Cập nhật (2026-11-21):** Các REST endpoint nghiệp vụ đã được triển khai và tích hợp tài liệu tương tác **OpenAPI 3 / Swagger UI** (`springdoc-openapi-starter-webmvc-ui`):
> - Swagger UI: `/swagger-ui.html` (hỗ trợ JWT Bearer `bearerAuth` qua nút **Authorize**)
> - OpenAPI JSON: `/v3/api-docs`
> - Biến môi trường điều khiển công khai docs khi demo: `SWAGGER_ENABLED=true` (mặc định bật cho dev/demo, đặt `false` để tắt và yêu cầu xác thực trên production).
> - Bộ collection kiểm thử thủ công nằm tại [`postman/LaptopStore.postman_collection.json`](../../../postman/LaptopStore.postman_collection.json).

## Quy ước HTTP

Prefix `/api/v1`; public GET catalog; `/me` lấy actor từ token; `/staff` cho STAFF hoặc ADMIN; `/admin` chỉ ADMIN. Resource id không phải cơ chế phân quyền. POST tạo mới trả 201 và Location nếu thích hợp; GET/PATCH thành công trả 200; DELETE không có body trả 204.

Response thành công dùng DTO trực tiếp, danh sách dùng `PageResponse<T>`. Chưa tạo `ApiResponse<T>` wrapper chỉ vì bản tài liệu cũ có tên này; nếu đổi cần thống nhất thiết kế API đồng bộ với frontend. Phân trang page từ 0, size mặc định 20, tối đa 100; sort whitelist theo endpoint. Lỗi trang/size không hợp lệ trả 400; không truyền tùy ý tên cột vào SQL.

## Endpoint nền tảng đề xuất

| Method và path | Owner | Quyền/điều kiện |
|---|---|---|
| POST `/auth/register`, `/auth/login` | auth | Public; có rate limit |
| POST `/auth/refresh` | auth | Refresh cookie và bảo vệ CSRF phù hợp. Trả `accessToken` và `googleLogin` để giao diện nhận biết phiên đăng nhập Google OAuth 2.0. |
| POST `/auth/logout` | auth | Refresh cookie và bảo vệ CSRF phù hợp |
| GET/PATCH `/me` | user | Đã xác thực, tài khoản hoạt động |
| GET/POST `/me/addresses` | user | Đã xác thực; ownership |
| PATCH/DELETE `/me/addresses/{id}` | user | Đã xác thực; ownership |
| GET `/products`, `/products/{id}`, `/brands`, `/categories` | catalog | Public; chỉ dữ liệu đang bán |
| GET `/admin/products`, `/admin/brands`, `/admin/categories` | catalog | STAFF/ADMIN. Gửi `page` bắt đầu từ 0 để nhận `PageResponse`, `size` mặc định 20 và tối đa 100. Sản phẩm hỗ trợ `keyword` theo tên hoặc SKU. Yêu cầu không có `page` trả mảng theo hợp đồng cũ. |
| POST `/admin/products`; PUT `/admin/products/{id}`; PATCH `/admin/products/{id}/status` | catalog | ADMIN. `UpdateProductRequest` có `id` tùy chọn và phải khớp path nếu gửi. Trạng thái nhận `ACTIVE` hoặc `INACTIVE`. Chặn tắt/xóa Brand/Category còn sản phẩm active (`409 BRAND_HAS_ACTIVE_PRODUCTS`/`CATEGORY_HAS_ACTIVE_PRODUCTS`). |
| POST `/admin/products/with-variant` | catalog | ADMIN. Tạo sản phẩm, biến thể đầu tiên, thông số và bộ ảnh trong cùng transaction. Trả `201 ProductResponse`. |
| GET `/me/cart`; POST `/me/cart/items`; PATCH/DELETE `/me/cart/items/{id}` | cart | `hasRole('USER')` (SecurityConfig chặn `/api/v1/me/cart/**`); ownership |
| POST `/me/orders` | order | `hasRole('USER')` (SecurityConfig chặn `/api/v1/me/orders/**`); Idempotency-Key bắt buộc |
| GET `/me/orders`, `/me/orders/{id}` | order | `hasRole('USER')`; ownership |
| POST `/me/orders/{id}/cancel` | order | Chủ đơn ở `CREATED`, `PENDING_PAYMENT`, `WAITING_CONFIRMATION` (`reason` tùy chọn); chặn nếu `refundHold = true` (`409 REFUND_REVIEW_PENDING`) |
| GET `/staff/orders`; PUT `/staff/orders/{id}/status` | order | STAFF/ADMIN; chuyển trạng thái (chặn nếu `refundHold = true` với `409 REFUND_REVIEW_PENDING`; chặn nếu actor là chủ đơn với `403 SELF_ORDER_OPERATION_FORBIDDEN`) |
| POST `/me/orders/{id}/payment-session` | payment | USER; ownership; online payable (chặn nếu payment `REFUNDED`) |
| PUT `/payments/cod` | payment | STAFF/ADMIN; DELIVERED; chống lặp; ghi nhận `collectedByUserId` & `collectedAt` (chặn nếu actor là chủ đơn với `403 SELF_ORDER_OPERATION_FORBIDDEN`) |
| Provider callback path theo adapter được chốt | payment | Xác minh provider; không dựa JWT khách |
| POST `/admin/inventory/variants/{variantId}/adjust` | inventory | ADMIN; lý do và `idempotencyKey` (`@NotBlank`) bắt buộc (`operationKey = adj-{variantId}-{idempotencyKey}`) |
| GET `/staff/inventory/movements` | inventory | STAFF/ADMIN; phân trang |
| GET `/staff/suppliers`; POST/PUT/PATCH `/admin/suppliers` | procurement | STAFF/ADMIN đọc. ADMIN tạo, sửa và đổi trạng thái. Số điện thoại tùy chọn, nhận 8–15 chữ số và tối đa 20 ký tự, gồm dấu cộng đầu, khoảng trắng, dấu chấm hoặc gạch ngang. |
| POST `/staff/purchase-orders`; POST `/staff/purchase-orders/{id}/receive`; POST `/staff/purchase-orders/{id}/close` | procurement | STAFF/ADMIN; state/idempotency; `close` chuyển `PARTIALLY_RECEIVED` → `CLOSED` |
| CRUD `/admin/coupons`; POST `/me/coupons/preview` | promotion | ADMIN quản lý, dùng `featured` để chọn Hot hoặc Normal. USER xem trước ưu đãi khi đặt hàng. |
| GET `/coupons/featured` | promotion | Công khai. Chỉ trả mã Hot dành cho mọi khách, đang hoạt động, trong thời gian áp dụng và còn tổng lượt dùng. |
| GET `/products/{id}/reviews`; POST `/me/reviews` | review | Public GET; USER đã mua cho POST |
| PATCH `/staff/reviews/{reviewId}/visibility` | review | STAFF/ADMIN; `visible` và `note` tùy chọn (≤ 500 ký tự), lưu `moderatedByUserId`, `moderatedAt`, `moderationNote` |
| GET `/admin/users`; PATCH `/admin/users/{id}/status`, `/roles` | user | ADMIN; `GET /admin/users` phân trang (`PageResponse<UserProfileResponse>`); đổi role tuân thủ `rank < actorMaxRank` (`403 FORBIDDEN_ROLE_OPERATION`), không gán `ROLE_ADMIN` qua API |

Các path trong bảng đều nối với `/api/v1`; `{id}` của user roles là `/admin/users/{id}/roles`. Đây là danh sách khởi đầu, không tuyên bố đầy đủ tất cả CRUD.

Toàn bộ buy path (`/api/v1/me/cart/**`, `/api/v1/me/orders/**`, kể cả `POST /me/orders/preview` và `POST /me/orders/{id}/cancel`) cùng tầng payment USER-only yêu cầu `hasRole('USER')` tại SecurityConfig; matcher cụ thể đặt trước `/api/v1/me/**` authenticated. Role mang tính cộng gộp: account STAFF/ADMIN chỉ mua được khi đồng thời có `USER`; tài khoản không có `USER` nhận `403`. Các endpoint `/me/**` còn lại (profile, address, email, password, coupon preview, loyalty, store-credit) vẫn chỉ cần đã xác thực.

Form thêm sản phẩm gửi `product` với `name`, `description`, `brandId`, `categoryId` và `price` của biến thể đầu tiên. `initialVariant` có `ram`, `storage`, `color` và `discountPrice` tùy chọn. Nếu bỏ `product.sku`, hệ thống tự sinh SKU. Có thể gửi kèm `specification` và `images` (danh sách `{imageUrl, isPrimary}`). File ảnh được tải lên để lấy URL xem trước trước khi gọi API tạo sản phẩm.

## Đăng ký và đăng nhập bằng mật khẩu

| Endpoint | JSON gửi lên | Phản hồi thành công |
|---|---|---|
| `POST /api/v1/auth/register` | `username`, `password`, `fullName`, `phone` tùy chọn | `201 Created` |
| `POST /api/v1/auth/login` | `username`, `password` | `200 OK` |

Tên đăng nhập mới dài 3–40 ký tự, bắt đầu bằng chữ cái không dấu hoặc số. Các ký tự còn lại có thể thêm dấu chấm, gạch dưới hoặc gạch ngang. Tên đăng nhập được lưu bằng chữ thường và khi đăng nhập không phân biệt hoa thường. Tên đã được sử dụng trả `409 DUPLICATE_RESOURCE`. Thông tin đăng nhập sai trả `401 INVALID_CREDENTIALS`.

Phản hồi xác thực và `GET /api/v1/me` có `username`. `email` có thể là `null` với tài khoản mới tạo bằng mật khẩu. Email đã lưu tiếp tục xuất hiện trong hồ sơ và được dùng khi liên kết tài khoản Google.

## Thông tin thẻ sản phẩm

`GET /api/v1/products/search` trả trang kết quả công khai. Mỗi phần tử `content` có thể chứa `cpu`, `gpu`, `screenSize` và `battery` từ thông số sản phẩm. `availableConfiguration` chứa `ram`, `storage` và `price` của cấu hình đang bán, còn tồn và có giá thấp nhất. Nếu không có cấu hình như vậy, trường này là `null`. `startingPrice` tiếp tục biểu thị giá thấp nhất trong các biến thể của sản phẩm.

`POST /api/v1/chatbot/chat` và `POST /api/v1/chatbot/contextual-chat` đọc tổng quan danh mục từ PostgreSQL cho mỗi lượt. Câu hỏi đếm toàn shop lấy trực tiếp số mẫu đang hiển thị, số mẫu còn hàng, số cấu hình đang bán và tổng số máy còn trong kho. Khi có bộ lọc, công cụ `searchProducts` cung cấp `totalMatchedProducts` trên toàn bộ kết quả và tối đa 5 mẫu mỗi trang. Kết quả gợi ý ngữ nghĩa chỉ dùng để tư vấn. Giá thực trả, giá niêm yết, giá khuyến mãi và tồn kho trong kết quả tra cứu lấy từ SKU hiện tại.

Ladux nhớ các lượt gần nhất theo tài khoản đã xác thực hoặc phiên khách do máy chủ cấp, cùng `conversationId` và danh sách cấu hình đã chọn. Lịch sử hết hạn sau 30 phút không sử dụng và nằm trong bộ nhớ của một instance. Đơn hàng cần đăng nhập và chỉ được tra theo chủ đơn. Công cụ gửi trạng thái, số tiền và chi tiết mặt hàng cho mô hình, còn thông tin liên hệ và địa chỉ giao hàng được xem trong trang Đơn hàng. Mỗi lượt gọi công cụ tối đa 4 vòng và 8 lượt đọc dữ liệu. Các tác vụ sau commit đồng bộ PgVector mặc định kiểm tra mỗi 10 giây (`app.ai.embedding.sync-delay-ms`).

Khi mở hộp thoại thêm vào giỏ, frontend tải cấu hình hiện tại bằng `GET /api/v1/products/{id}`. `POST /api/v1/me/cart/items` nhận `productVariantId` và `quantity` rồi kiểm tra lại trạng thái và tồn kho của cấu hình.

## Ví dụ checkout

Header `Idempotency-Key: checkout-example-001`. Request không nhận giá/tổng/userId:

```json
{
  "addressId": 15,
  "paymentMethod": "COD",
  "couponCode": "STUDENT10"
}
```

Response 201 minh họa:

```json
{
  "id": 125,
  "orderCode": "ORD-20260918-000125",
  "status": "PENDING",
  "paymentStatus": "UNPAID",
  "subtotal": 24990000,
  "discountAmount": 500000,
  "shippingFee": 0,
  "totalAmount": 24490000,
  "createdAt": "2026-09-18T10:30:00Z"
}
```

Module thanh toán quản lý `payments.status` và `payments.method`. `orders.payment_method` lưu phương thức đã chọn khi đặt hàng để kiểm tra điều kiện yêu cầu hủy COD.

Retry cùng key/payload trả order cũ với 200; cùng key khác payload trả 409. BigDecimal được serialize dạng số JSON theo contract MVP VND; frontend không dùng số do nó tính làm số tiền authoritative.

## Hủy đơn trực tiếp

`POST /api/v1/me/orders/{id}/cancel` hủy trực tiếp đơn ở `PENDING_PAYMENT` hoặc `WAITING_CONFIRMATION` với tham số `reason` tùy chọn. Nếu đơn có `refundHold = true`, API trả `409 REFUND_REVIEW_PENDING`. Chủ đơn ở `CONFIRMED` hoặc `PACKING` dùng luồng `refund-request` bên dưới.

`OrderResponse` và `OrderSummaryResponse` bổ sung trường `refundHold` (`boolean`) phản ánh `orders.refund_hold`. Khi `refundHold = true`, cả `PUT /api/v1/staff/orders/{id}/status` và `POST /api/v1/me/orders/{id}/cancel` đều bị chặn với `409 REFUND_REVIEW_PENDING`.

## Yêu cầu hoàn / hủy / trả hàng hợp nhất (`refund-request`)

| Method và path (sau `/api/v1`) | Quyền | Kết quả |
|---|---|---|
| GET `/me/orders/{id}/refund-request` | Chủ đơn | `200` trả yêu cầu mới nhất, `204` khi chưa có |
| POST `/me/orders/{id}/refund-request` | Chủ đơn ở `CONFIRMED` hoặc `PACKING` (mọi `paymentMethod`) | `201` trả yêu cầu `PENDING` và bật `orders.refund_hold = true` |
| GET `/me/refund-requests/{id}/evidence/{evidenceId}` | Chủ đơn | `200` trả ảnh riêng tư |
| GET `/admin/refund-requests` | ADMIN | `200` trả danh sách phân trang, lọc theo `status` và `orderIds` tùy chọn |
| GET `/admin/refund-requests/{id}/evidence/{evidenceId}` | ADMIN | `200` trả ảnh riêng tư |
| PUT `/admin/refund-requests/{id}/decision` | ADMIN | `200` trả yêu cầu đã duyệt hoặc đã từ chối; chặn nếu actor là chủ đơn với `403 SELF_REFUND_DECISION_FORBIDDEN` |

Gửi yêu cầu bằng `multipart/form-data` với `reason` bắt buộc (1–1.000 ký tự) và tối đa 3 phần `images` tùy chọn (JPEG/PNG, tối đa 5 MB và 20 triệu điểm ảnh). Số tiền lấy từ thanh toán `PAID` hoặc `totalAmount` của đơn COD chưa thu. Các trạng thái ngoài `CONFIRMED` và `PACKING` trả `409 REFUND_NOT_ALLOWED_FOR_STATUS`. Chủ đơn vẫn xem được yêu cầu và ảnh minh chứng đã lưu.

Phản hồi yêu cầu có `orderStatus` để hiển thị trạng thái giao hàng. `PUT /api/v1/admin/refund-requests/{id}/decision` nhận `{"approved":true}` hoặc `{"approved":false,"note":"Lý do từ chối"}`. Server khóa đơn và xử lý theo trạng thái hiện tại, kể cả yêu cầu cũ ở `DELIVERY_FAILED` hoặc `DELIVERED`.
- Chống xung đột lợi ích: nếu admin duyệt chính là chủ đơn (`order.userId == actor.id`), chặn với `403 SELF_REFUND_DECISION_FORBIDDEN`. Tài khoản đó vẫn gửi được yêu cầu hoàn tiền với tư cách khách qua `/me/**`.
- Nếu đơn đang ở `SHIPPING`: chặn duyệt với `409 REFUND_ORDER_STATUS_CHANGED`.
- Nếu đơn ở `CONFIRMED`, `PACKING`, `DELIVERY_FAILED`: chuyển đơn sang `CANCELLED`, gọi `restoreForOrder` và `couponService.releaseForOrder`, phát `OrderCancelledEvent(orderId, false)`. Với COD thanh toán `PENDING`, chuyển payment sang `CANCELLED` và không cộng StoreCredit; với đơn đã `PAID` (`VNPAY`/`STORE_CREDIT`), cộng StoreCredit và đặt `PaymentStatus.REFUNDED` (`creditedToStoreCredit: true`).
- Nếu đơn ở `DELIVERED`: chuyển đơn sang `RETURNED`, gọi `restoreForReturnedOrder`, `couponService.releaseForOrder`, và đảo điểm thưởng qua `LoyaltyService.reversePointsForReturnedOrder` (`LoyaltyTransactionType.REVERSE_ORDER`, key `REVERSE_ORDER_{orderId}`, kẹp mức đảo trong `Math.min(pointsBalance, earnedPoints)`). Nếu payment đã `PAID`, cộng StoreCredit và đặt `PaymentStatus.REFUNDED`.
- Khi từ chối (`approved: false`), giải phóng `orders.refund_hold = false` qua `releaseRefundHold`. Gửi lại cùng quyết định trả kết quả trước đó; gửi quyết định ngược lại trả `409 REFUND_REQUEST_REVIEWED`.

Ở `CONFIRMED` hoặc `PACKING`, API trả `409 REFUND_REQUEST_EXISTS` nếu đã có yêu cầu đang chờ hoặc đã duyệt. Sau khi bị từ chối, khách có thể gửi lại khi đơn vẫn ở một trong hai trạng thái đó.

## Phân trang người dùng (`GET /api/v1/admin/users`)

`GET /api/v1/admin/users` hỗ trợ tham số `page` (mặc định `0`), `size` (mặc định `20`, tối đa `100`) và `keyword` (tìm theo `email`, `username`, `fullName`), sắp xếp `id DESC`, trả về `common.dto.PageResponse<UserProfileResponse>`.

## Thu COD (`PUT /api/v1/payments/cod`)

`PUT /api/v1/payments/cod` ghi nhận thu tiền COD bởi `STAFF`/`ADMIN`, cập nhật `payments.status = PAID`, lưu `collectedByUserId` và `collectedAt` (migration V20) và trả về đầy đủ trong `PaymentResponse`. Chống xung đột lợi ích: nếu actor chính là chủ đơn (`order.userId == actor.id`), chặn với `403 SELF_ORDER_OPERATION_FORBIDDEN`.

## Ví StoreCredit

`GET /api/v1/me/store-credit` trả `balance` và tối đa 20 giao dịch gần đây của tài khoản đăng nhập. Ví chưa có giao dịch trả số dư 0 và danh sách rỗng.

`POST /api/v1/me/orders` nhận thêm `paymentMethod: "STORE_CREDIT"`. Backend trừ toàn bộ `totalAmount` từ ví trong cùng transaction tạo đơn. Đơn trả trạng thái `CONFIRMED`, payment là `PAID`. Nếu số dư thiếu, API trả `409 INSUFFICIENT_STORE_CREDIT` và rollback checkout. Áp dụng `Idempotency-Key` như các phương thức thanh toán khác.

## Response lỗi thống nhất

```json
{
  "timestamp": "2026-09-18T10:31:02Z",
  "status": 409,
  "code": "INSUFFICIENT_STOCK",
  "message": "Sản phẩm không đủ tồn kho",
  "path": "/api/v1/me/orders",
  "traceId": "example-trace-id",
  "fieldErrors": []
}
```

| Status | Code điển hình | Ý nghĩa |
|---|---|---|
| 400 | VALIDATION_ERROR | Request sai hình dạng/giá trị cơ bản |
| 401 | UNAUTHENTICATED | Thiếu/sai/hết hạn credential |
| 403 | ACCESS_DENIED | Có danh tính nhưng sai role |
| 403 | SELF_ORDER_OPERATION_FORBIDDEN | Staff/Admin tự xử lý đơn hàng của chính mình (status transition, COD) |
| 403 | SELF_REFUND_DECISION_FORBIDDEN | Admin tự duyệt hoàn tiền đơn hàng của chính mình |
| 404 | RESOURCE_NOT_FOUND | Không tồn tại hoặc tài nguyên cá nhân không thuộc actor |
| 409 | INSUFFICIENT_STOCK, PRODUCT_CHANGED, INVALID_ORDER_STATE, DUPLICATE_RESOURCE, IDEMPOTENCY_CONFLICT | Xung đột dữ liệu/trạng thái |
| 422 | COUPON_NOT_APPLICABLE | Không đáp ứng điều kiện coupon |
| 429 | RATE_LIMITED | Quá tần suất |
| 429 | AI_QUOTA_EXCEEDED | Vượt quota token AI theo ngày (per-user hoặc toàn hệ thống) |
| 500 | INTERNAL_ERROR | Lỗi ngoài dự kiến, không trả chi tiết nội bộ |

GlobalExceptionHandler map lỗi MVC; security EntryPoint/AccessDeniedHandler dùng cùng cấu trúc cho filter. Không trả raw exception, SQL, token hoặc stack trace. Mã lỗi ổn định để frontend xử lý, message cho người dùng.
