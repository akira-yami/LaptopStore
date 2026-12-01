# Module order — Đơn hàng & Checkout

**Owner:** Phan Anh Khang (C theo [bảng ownership](../../../../../../../docs/architecture/03-ownership.md)).
**Trạng thái (Tuần 4):** Đã hoàn thiện luồng Checkout service (chọn `addressId` từ sổ địa chỉ hoặc nhập thông tin nhận hàng, validate `paymentMethod`, tính `subtotal`/`discountAmount`/`shippingFee`/`totalAmount`, validate tồn kho và mã giảm giá `couponCode` trước khi tạo đơn, trừ kho atomic, xóa mục đã mua khỏi giỏ hàng và hỗ trợ `Idempotency-Key`) cùng API preview checkout và giao diện Checkout UI.

## Trách nhiệm

Điều phối checkout, snapshot giá/địa chỉ/mã giảm giá, trạng thái đơn và lịch sử. Cung cấp hợp đồng truy vấn/xác thực trạng thái đơn (`OrderQueryService`) cho module `payment` và `review`.

## Thành phần chính

| Thành phần | Class |
|---|---|
| Entity | `Order`, `OrderItem`, `OrderStatusHistory` |
| Enum | `OrderStatus`, `CheckoutPaymentMethod` |
| Repository | `OrderRepository`, `OrderItemRepository`, `OrderStatusHistoryRepository` |
| Service | `OrderService`, `OrderServiceImpl`, `OrderQueryService`, `OrderQueryServiceImpl` |
| Controller | `OrderController` |
| Request DTO | `CreateOrderRequest`, `CheckoutPreviewRequest`, `UpdateOrderStatusRequest` |
| Response DTO | `OrderResponse`, `OrderSummaryResponse`, `OrderPageResponse`, `OrderItemResponse`, `OrderStatusHistoryResponse`, `CheckoutPreviewResponse`, `OrderItemReviewInfo` |

## Dữ liệu và phụ thuộc

**Dữ liệu sở hữu:** `orders`, `order_items`, `order_status_history`.

**Được gọi:** `user.service` (`AddressService`), `cart.service` (`CartService`), `catalog.service` (`CatalogCheckoutService`), `inventory.service` (`InventoryService`), `promotion.service` (`CouponService`). Không gọi `payment` để tránh vòng phụ thuộc. Không gọi repository/entity module khác. Xem [allowlist và contract](../../../../../../../docs/architecture/04-dependencies.md).

## API đã triển khai

- `GET /api/v1/me/orders`: danh sách đơn của người đang đăng nhập.
- `GET /api/v1/me/orders/{orderId}`: chi tiết đơn thuộc người đang đăng nhập; đơn của người khác trả 404.
- `GET /api/v1/staff/orders`: danh sách đơn cho `STAFF`/`ADMIN`.
- `POST /api/v1/me/orders/preview`: xem trước kết quả tính toán checkout (`subtotal`, `discountAmount`, `shippingFee`, `totalAmount`, địa chỉ nhận hàng, phương thức thanh toán, kiểm tra tồn kho và điều kiện coupon) mà không ghi DB.
- `POST /api/v1/me/orders`: tạo đơn hàng từ giỏ hàng hiện tại của user, hỗ trợ header `Idempotency-Key`.

## Bất biến và ràng buộc

- Một transaction bao trùm `order`/`items`/`history`, trừ tồn/ledger (`InventoryService.deductForOrder`), lượt sử dụng coupon (`CouponService.reserveForOrder`) và dọn giỏ (`CartService.clearPurchasedItems`).
- Hỗ trợ chọn địa chỉ qua `addressId` (kiểm tra quyền sở hữu qua `AddressService.getAddressById` và ghép snapshot địa chỉ) hoặc truyền trực tiếp `recipientName`, `recipientPhone`, `shippingAddress`.
- Validate phương thức thanh toán (`COD`, `VNPAY`, `STORE_CREDIT`), kiểm tra tồn kho khả dụng (`availableQuantity`) của từng biến thể và hiệu lực/điều kiện mã giảm giá (`CouponService.evaluateForCheckout`) trước khi lưu `Order`.
- Đơn StoreCredit bắt đầu ở `CONFIRMED` sau khi module payment trừ đủ số dư và tạo payment `PAID` trong transaction checkout.
- `OrderRefundService.confirmRefund` ghi `RETURNED` và nhập lại kho khi ADMIN chấp nhận yêu cầu của đơn đã giao, trong transaction duyệt hoàn tiền.
- Giá, phí vận chuyển, giảm giá và tổng thanh toán được tính hoàn toàn ở server.
- Hỗ trợ `Idempotency-Key` ràng buộc theo user; cùng key và cùng payload trả lại đơn đã tạo, khác payload trả lỗi.

## Lifecycle và API xử lý đơn

- Trạng thái đóng gói là `PACKING`; V6 chuyển dữ liệu `PACKED` cũ trong orders/history.
- STAFF/ADMIN đọc chi tiết qua GET /api/v1/staff/orders/{orderId}.
- PUT /api/v1/staff/orders/{orderId}/status chỉ cho bước kế tiếp hợp lệ; đơn online chỉ xác nhận sau payment đã xác minh. DELIVERY_FAILED giao lại dưới 3 lần thất bại.
- Chủ đơn COD dùng `POST /api/v1/me/orders/{orderId}/cancel` để hủy ngay ở `WAITING_CONFIRMATION`, với lý do tùy chọn. Ở `CONFIRMED` hoặc `PACKING`, khách phải nhập lý do để gửi yêu cầu. Đơn giữ nguyên trạng thái và hiển thị `cancellationRequestReason` trong danh sách và chi tiết trong lúc chờ duyệt.
- STAFF/ADMIN duyệt bằng `PUT /api/v1/staff/orders/{orderId}/status` với `{"status":"CANCELLED"}`. Yêu cầu đang chờ duyệt chặn các bước xử lý tiếp theo. Khi duyệt, lý do của khách và người duyệt được ghi vào lịch sử trạng thái, sau đó thực hiện hoàn kho, giải phóng lượt dùng mã giảm giá và hủy thanh toán COD đang chờ thu.
- Flyway V11 bổ sung `orders.payment_method` và `orders.cancellation_request_reason`, đồng thời điền phương thức của đơn cũ từ bản ghi thanh toán hoặc trạng thái lúc tạo đơn.
- Hủy và cập nhật trạng thái khóa hàng order. Lặp cùng trạng thái/hủy trả kết quả hiện tại, không ghi lại lịch sử hoặc hoàn kho/coupon.
- Quét hết hạn khóa các đơn PENDING_PAYMENT, xử lý status/history/stock/coupon cùng transaction; lỗi bất kỳ rollback cả đợt và được báo ra scheduler.
- UI flow theo Figma: /cart → /checkout → /orders/:id; /orders; /staff/orders → /staff/orders/:id. Các trạng thái loading, rỗng, lỗi, hết hạn và giao thất bại được xử lý trên từng màn.
