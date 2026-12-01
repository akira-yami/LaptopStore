# Plan: Hợp nhất luồng hủy đơn và hoàn tiền, sửa các lỗi nghiệp vụ Admin / Staff

Trạng thái: **đã chốt thiết kế, chưa code**.
Nguồn: rà soát nghiệp vụ admin/staff bằng đọc code (chưa chạy ứng dụng hay test).

## Trạng thái triển khai (cập nhật sau rà soát + fix)

Toàn bộ luồng hoàn tiền (mục 2, 3) và các lỗi mục 4 đã có trong code. Hai lỗ hổng còn lại phát hiện khi rà soát đã được sửa trong đợt này:

- **Hủy đơn đã thanh toán làm khách mất tiền (đã sửa).** Khi đơn đã `PAID` bị hủy (staff hủy, hoặc VNPay báo thành công trễ sau khi đơn hết hạn), hệ thống tự cộng StoreCredit và chuyển payment sang `REFUNDED` trong cùng transaction qua `OrderLifecyclePaymentListener.onOrderCancelled`. `OrderCancelledEvent` được bổ sung `userId` và cờ `paidRefundHandledExternally` để luồng duyệt hoàn tiền (vốn đã tự cộng tiền) không bị cộng hai lần. Giao dịch kiểu `CANCELLATION` idempotent theo `order_id` (migration `V22`).
- **Bộ lọc trạng thái/vai trò ở màn quản lý user lọc sai (đã sửa).** Trước đây lọc phía client trên một trang 20 dòng. Nay `status` và `role` được đẩy lên server (`UserRepository.searchUsers`, `UserService.getAllUsers`, `AdminUserController`, và `AdminUserListPage`).

Kiểm chứng đã chạy: biên dịch backend và test-compile sạch; `OrderServiceImplTest`, `OrderLifecyclePaymentListenerTest`, `UserServiceImplTest`, `AdminUserControllerTest` pass (77 test, BUILD SUCCESS); `tsc --noEmit` frontend sạch. Test tích hợp cần Postgres (`RefundRequestIntegrationTest`, có thêm ca staff hủy đơn PAID) chưa chạy vì môi trường không có sẵn `cart.test.jdbc-url`.

## 0. Quyết định đã chốt

| # | Quyết định |
|---|---|
| 1 | Một luồng duy nhất qua `refund-request` cho COD, VNPAY, STORE_CREDIT. Khác biệt duy nhất: VNPAY và STORE_CREDIT đã `PAID` thì được cộng StoreCredit. |
| 2 | Đơn `SHIPPING`: chặn gửi và chặn duyệt hoàn tiền (409) cho tới khi có kết quả giao. |
| 3 | `WAITING_CONFIRMATION`: khách hủy tự do bằng nút hủy nhanh (`cancelOrder`), lý do tùy chọn. Không dùng form hoàn tiền ở trạng thái này. |
| 4 | Các bước trước khi giao (`CONFIRMED`, `PACKING`, `DELIVERY_FAILED`): khách gửi yêu cầu qua form hoàn tiền, **lý do bắt buộc**. |
| 5 | Thu hồi điểm loyalty khi trả hàng chỉ trừ tối đa bằng số dư hiện có, **không để âm**. |
| 6 | Thêm payment `REFUNDED`. |
| 7 | Mục 4.2 (quyền admin): **chặn nâng quyền ngang cấp**. Không ai gán được role có rank bằng hoặc cao hơn rank của mình qua API. |
| 8 | Toàn bộ mục 4 (lỗi khác) đều làm trong đợt này. Mục 4.12 chỉ ghi nhận chính sách, không đổi code. |

## 1. Vấn đề chính

Khách đã trả tiền (VNPAY hoặc STORE_CREDIT) được hoàn tiền xong nhưng đơn vẫn chạy tiếp. Staff đẩy đơn đến `DELIVERED`, khách vừa có StoreCredit vừa nhận hàng và còn được cộng điểm loyalty.

Nguyên nhân:

1. `RefundRequestServiceImpl.submit` chỉ kiểm tra payment `PAID`, không kiểm tra trạng thái đơn.
2. `OrderServiceImpl.confirmRefund` chỉ đổi trạng thái đơn ở nhánh `DELIVERED` (trả hàng). Với `CONFIRMED`, `PACKING`, `SHIPPING`, `DELIVERY_FAILED` thì không làm gì với đơn, nhưng `RefundRequestServiceImpl.review` vẫn cộng StoreCredit.
3. `OrderServiceImpl.updateOrderStatus` chỉ chặn đẩy trạng thái khi có `cancellationRequestReason` (yêu cầu hủy COD). Không có chốt chặn nào khi có yêu cầu hoàn tiền đang chờ.
4. Test `RefundRequestIntegrationTest.approvesRefundBeforeDeliveryWithoutAStockReturn` đang khẳng định hành vi lỗi này (đơn `CONFIRMED` vẫn là `CONFIRMED` sau khi duyệt). Phải sửa test.

Hệ quả phụ:

- Đơn đã trả tiền bị staff hủy (`CONFIRMED` hoặc `DELIVERY_FAILED`), hoặc VNPay báo thành công trễ sau khi đơn hết hạn, để payment ở `PAID`. `OrderLifecyclePaymentListener.onOrderCancelled` bỏ qua payment `PAID`. `OrderDetailPage.tsx` ẩn form hoàn tiền với đơn `CANCELLED`. Khách mất tiền.
- Trả hàng (`DELIVERED` sang `RETURNED`) không thu hồi điểm loyalty và không nhả coupon, dù `tong_hop_nghiep_vu_cart_checkout_order.md` ghi là có.
- `PaymentStatus` không có `REFUNDED`, nên màn staff vẫn hiện "Đã thanh toán" sau khi đã hoàn tiền.
- Hai luồng hủy chạy song song và không biết nhau: `cancellationRequestReason` (COD) và `refund_requests` (đã trả tiền).

## 2. Thiết kế

Phương thức thanh toán quyết định trạng thái khởi tạo: COD vào `WAITING_CONFIRMATION`, VNPAY vào `PENDING_PAYMENT` rồi `CONFIRMED` khi thanh toán xong, STORE_CREDIT vào `CONFIRMED` và `PAID` ngay. Vì vậy `WAITING_CONFIRMATION` chỉ có đơn COD, chưa có tiền nào để hoàn.

| Trạng thái đơn | Hành vi |
|---|---|
| `CREATED`, `PENDING_PAYMENT` | Khách hủy bằng `cancelOrder` như hiện tại. Form hoàn tiền bị chặn (409). |
| `WAITING_CONFIRMATION` | Khách hủy bằng `cancelOrder`, lý do tùy chọn. Form hoàn tiền bị chặn (409, hướng dẫn dùng nút hủy). |
| `CONFIRMED`, `PACKING`, `DELIVERY_FAILED` | Khách gửi yêu cầu qua form hoàn tiền, lý do bắt buộc. Đơn bị khóa. Admin duyệt thì đơn thành `CANCELLED`, hoàn kho, nhả coupon. Nếu payment `PAID` thì cộng StoreCredit và payment thành `REFUNDED`. COD (payment `PENDING`) thì payment thành `CANCELLED` qua `OrderCancelledEvent` và không cộng tiền. |
| `SHIPPING` | Chặn gửi và chặn duyệt (409). |
| `DELIVERED` | Khách gửi yêu cầu (lý do bắt buộc, ảnh tùy chọn). Admin duyệt thì đơn thành `RETURNED`, nhập lại kho, nhả coupon, thu hồi điểm loyalty. Cộng StoreCredit và payment thành `REFUNDED` nếu payment `PAID`. |
| `CANCELLED`, `RETURNED` | Chặn (409). |

Quy tắc đi kèm:

- Khi có yêu cầu `PENDING`, đơn bị khóa bằng `orders.refund_hold`. Staff không đẩy được trạng thái và khách không hủy được. Từ chối yêu cầu thì mở khóa và khách gửi lại được.
- Server tự quyết nhánh `CANCELLED` hay `RETURNED` theo trạng thái đơn. Client không gửi `returnOrder` nữa.
- Luồng `cancellationRequestReason` bị thay thế. Gỡ logic, giữ cột để không phá migration cũ, và chuyển dữ liệu đang chờ sang `refund_requests` (xem mục 3.A).
- Số tiền của yêu cầu: lấy `payments.amount` nếu `PAID`, nếu không lấy tổng tiền đơn qua `OrderQueryService.getOrderTotalAmount`.

## 3. Các bước thực hiện (luồng hoàn tiền)

Thứ tự: A, B, C, D, E, F, rồi mục 4. Tuân thủ `backend/AGENTS.md`: không sửa migration đã có, không gọi repository của module khác, transaction đặt ở service, cập nhật tài liệu cùng PR, cập nhật `04-dependencies.md` và ArchUnit nếu đổi phụ thuộc module.

### A. Migration `V19__unify_refund_and_order_hold.sql`

- `ALTER TABLE orders ADD COLUMN refund_hold BOOLEAN NOT NULL DEFAULT FALSE;`
- Chuyển dữ liệu: với mỗi đơn có `cancellation_request_reason IS NOT NULL`, trạng thái `CONFIRMED` hoặc `PACKING`, và chưa có yêu cầu hoàn tiền đang mở, tạo một dòng `refund_requests` trạng thái `PENDING` (lý do lấy từ `cancellation_request_reason`, số tiền lấy từ payment `PAID` hoặc `orders.total_amount`), đặt `refund_hold = TRUE`, rồi xóa `cancellation_request_reason`.
- Giữ `uq_refund_requests_open_or_approved`.
- `refund_requests.order_id` có FK tới `payments(order_id)`. Đơn COD luôn có payment `PENDING` từ lúc tạo đơn nên FK thỏa. Xác nhận lại khi code.
- `payments.status` là `VARCHAR(30)` không có CHECK, nên thêm `REFUNDED` chỉ cần sửa enum Java.

### B. Backend

**B1. Enum**

- `PaymentStatus`: thêm `REFUNDED`.
- `LoyaltyTransactionType`: thêm `REVERSE_ORDER`.

**B2. Contract `OrderRefundService`** (payment gọi order qua service, theo hướng phụ thuộc hiện có `payment → order`)

```java
RefundEligibility prepareRefund(Long orderId);   // khi khách gửi: kiểm tra trạng thái, bật refund_hold
Long confirmRefund(Long orderId, Long adminId, Long refundRequestId); // khi duyệt: server tự quyết CANCELLED hoặc RETURNED
void releaseRefundHold(Long orderId);            // khi từ chối: tắt refund_hold
```

Bỏ tham số `returnOrder`.

**B3. `OrderServiceImpl`**

- `prepareRefund`: khóa đơn bằng `findByIdForUpdate`. Chặn `CREATED`, `PENDING_PAYMENT`, `WAITING_CONFIRMATION`, `SHIPPING`, `CANCELLED`, `RETURNED` bằng `409 REFUND_NOT_ALLOWED_FOR_STATUS`. Bật `refund_hold`.
- `confirmRefund`, theo trạng thái:
  - `DELIVERED`: `RETURNED`, `restoreForReturnedOrder`, `couponService.releaseForOrder`, thu hồi điểm loyalty, tắt hold.
  - `CONFIRMED`, `PACKING`, `DELIVERY_FAILED`: `CANCELLED`, `restoreForOrder`, `releaseForOrder`, phát `OrderCancelledEvent(orderId, false)`, tắt hold.
  - Trạng thái khác: `409 REFUND_ORDER_STATUS_CHANGED`.
  - Trả về `userId` chủ đơn.
- `releaseRefundHold`: khóa đơn, đặt `refund_hold = false`.
- `updateOrderStatus` và `cancelOrder`: nếu `refund_hold = true` thì trả `409 REFUND_REVIEW_PENDING`.
- `cancelOrder`: nhánh COD ở `CONFIRMED` và `PACKING` không còn tạo `cancellationRequestReason`. Trả `409` hướng dẫn dùng form hoàn tiền. Gỡ logic `cancellationRequestReason` trong `updateOrderStatus`.
- `handleOrderReturnSideEffects`: thêm `couponService.releaseForOrder`.

**B4. Loyalty (`LoyaltyService`)**

- `reversePointsForReturnedOrder(userId, orderId, orderCode)`:
  - operation key `REVERSE_ORDER_{orderId}` (idempotent);
  - đọc giao dịch `EARN_ORDER_{orderId}` để biết số điểm đã cộng (không có thì bỏ qua);
  - trừ `min(số điểm đã cộng, số dư hiện có)`, ghi giao dịch với số điểm thực trừ, cập nhật `totalEarned` tương ứng.
- Phụ thuộc `order → promotion` đã có trong `04-dependencies.md`.

**B5. `RefundRequestServiceImpl`**

- `submit`: gọi `orderRefundService.prepareRefund(orderId)` thay cho kiểm tra `PAID` cứng. Lý do bắt buộc (1 đến 1000 ký tự). Bỏ mã lỗi `ORDER_NOT_PAID` nếu không còn dùng.
- `review`:
  - duyệt: gọi `confirmRefund`. Chỉ cộng StoreCredit khi payment `PAID`, rồi chuyển payment sang `REFUNDED` trong cùng transaction và đặt `creditedToStoreCredit = true`;
  - từ chối: gọi `releaseRefundHold`.

**B6. DTO và API**

- `ReviewRefundRequest`: bỏ `returnOrder`.
- Mã lỗi mới: `REFUND_NOT_ALLOWED_FOR_STATUS`, `REFUND_REVIEW_PENDING`. Giữ `REFUND_REQUEST_EXISTS`, `REFUND_REQUEST_REVIEWED`, `REFUND_ORDER_STATUS_CHANGED`.
- `OrderResponse` và `OrderSummaryResponse`: thêm `refundHold` để frontend ẩn nút.

### C. Frontend

- `refundApi.review`: bỏ `returnOrder`.
- `AdminRefundReviewModal.tsx`: nhãn nút theo `orderStatus` (`DELIVERED`: "Chấp nhận trả hàng"; còn lại: "Duyệt và hủy đơn"). Mô tả rõ: duyệt sẽ hủy đơn, hoàn kho, và cộng StoreCredit nếu đã thanh toán.
- `StaffOrderListPage.tsx`: khi `refundHold`, ẩn nút chuyển trạng thái và hiện "Chờ duyệt hoàn tiền". Mở modal duyệt cho mọi đơn có yêu cầu `PENDING`, không chỉ `DELIVERED`. Bỏ phần "Duyệt yêu cầu hủy" của luồng cũ.
- `OrderDetailPage.tsx` và `OrderRefundSection`: hiện form ở `CONFIRMED`, `PACKING`, `DELIVERY_FAILED`, `DELIVERED`, cho mọi trạng thái payment (hiện chỉ hiện khi `payment.status === 'PAID'`, phải bỏ điều kiện này để đơn COD dùng được). Ẩn ở các trạng thái còn lại. Bỏ nhánh `canRequestCodCancellation`.
- Thêm nhãn payment `REFUNDED` ("Đã hoàn tiền") ở màn khách và màn staff.

### D. Test (cần Postgres, đặt `cart.test.jdbc-url`)

- Sửa `RefundRequestIntegrationTest.approvesRefundBeforeDeliveryWithoutAStockReturn`: đơn `CONFIRMED` sau khi duyệt phải là `CANCELLED`, có hoàn kho, cộng StoreCredit, payment `REFUNDED`.
- Ca mới:
  - chặn gửi và duyệt khi `SHIPPING` (409);
  - chặn gửi khi `WAITING_CONFIRMATION`, `CANCELLED`, `RETURNED` (409);
  - COD trước khi giao: duyệt xong đơn `CANCELLED`, payment `CANCELLED`, StoreCredit không đổi;
  - `refund_hold` chặn `updateOrderStatus` và `cancelOrder` (409);
  - từ chối thì mở khóa và gửi lại được;
  - trả hàng `DELIVERED` thu hồi điểm, số dư điểm không âm khi khách đã tiêu bớt;
  - duyệt lặp lại không cộng tiền hai lần;
  - migration `V19` chuyển đúng yêu cầu hủy COD đang chờ.
- Cập nhật `OrderServiceImplTest.confirmRefund`, `OrderLifecycleE2ETest`, `StaffOrderListPage.test.tsx` theo chữ ký và luồng mới.

### E. Tài liệu

Cập nhật: `06-business-flows.md`, `07-api-contracts.md`, `04-dependencies.md`, `order/README.md`, `payment/README.md`, `tong_hop_nghiep_vu_cart_checkout_order.md` (bảng chuyển trạng thái, luồng hoàn tiền, mã lỗi, thu hồi điểm, payment `REFUNDED`, gỡ luồng yêu cầu hủy COD).

### F. Kiểm tra cuối

Chạy test module order, payment, promotion và frontend. Rà từng tiêu chí ở mục 5.

## 4. Lỗi và lỗ hổng khác (làm cùng đợt)

| # | Mức | Vấn đề | Vị trí |
|---|---|---|---|
| 4.1 | Cao | Nhận hàng nhập kho lệch khi bấm đúp | `PurchaseOrderServiceImpl`, `InventoryServiceImpl` |
| 4.2 | Cao | Admin nâng user lên admin, sau đó không ai gỡ được | `UserServiceImpl.updateUserRoles` |
| 4.3 | Trung bình | Phiếu nhập `PARTIALLY_RECEIVED` không đóng được | `PurchaseOrderServiceImpl` |
| 4.4 | Trung bình | Trạng thái nhận chuỗi tự do | `AdminProductController`, `SupplierServiceImpl` |
| 4.5 | Trung bình | Thu tiền COD không ghi người thu | `PaymentImpl.recordCodPayment` |
| 4.6 | Trung bình (chưa kiểm chứng) | Ẩn brand/category còn sản phẩm có thể làm lỗi danh sách | `BrandServiceImpl`, `CategoryServiceImpl` |
| 4.7 | Thấp | Ẩn/hiện review không ghi người làm | `ReviewServiceImpl.setVisibility` |
| 4.8 | Thấp | `getAllUsers` không phân trang | `UserServiceImpl.getAllUsers` |
| 4.9 | Thấp | `UpdateProductRequest` bắt buộc `price`, `isActive` nhưng bị bỏ qua | `ProductServiceImpl.updateProduct` |
| 4.10 | Thấp | Admin nhả lượt coupon không kiểm tra đơn | `CouponUsageServiceImpl.releaseUsage` |
| 4.11 | Thấp | Điều chỉnh kho dùng thời gian làm operation key | `InventoryServiceImpl.adjustStock` |
| 4.12 | Thấp | Staff xóa được brand, category | `AdminBrandController`, `AdminCategoryController` |

### Migration `V20__add_cod_collection_and_review_moderation_audit.sql`

- `payments`: thêm `collected_by_user_id BIGINT REFERENCES users(id)`, `collected_at TIMESTAMPTZ` (cho 4.5).
- `reviews`: thêm `moderated_by_user_id BIGINT REFERENCES users(id)`, `moderated_at TIMESTAMPTZ`, `moderation_note VARCHAR(500)` (cho 4.7).

### 4.1 Nhận hàng nhập kho lệch khi bấm đúp

Hiện tại `receivePurchaseOrder` cộng `receivedQuantity` trước, rồi kho bỏ qua dòng đã xử lý vì `idempotencyKey` trùng. Ví dụ nhận 3 trên 10, bấm đúp: phiếu ghi 6, tồn kho chỉ tăng 3.

Sửa:

- `InventoryService.receivePurchase` trả về danh sách dòng thực sự được áp dụng (không bị bỏ qua vì key đã dùng).
- `receivePurchaseOrder`: sau khi khóa phiếu và kiểm tra payload, gọi kho trước. Chỉ cộng `receivedQuantity` và kiểm tra `OVER_RECEIVE` trên các dòng được áp dụng. Nếu không dòng nào được áp dụng (lặp lại hoàn toàn), trả về trạng thái hiện tại của phiếu, không đổi gì. Tất cả trong một transaction nên lỗi `OVER_RECEIVE` vẫn rollback phần cộng kho.
- Test: `PurchaseOrderServiceImplTest` (lặp cùng key không cộng lần hai), `InventoryServiceImplTest`, `ProcurementIntegrationTest` (nhận một phần rồi lặp cùng key, số phiếu khớp tồn kho).

### 4.2 Chặn nâng quyền ngang cấp

- `normalizeAndValidateRequestedRoles`: role được gán phải có rank **thấp hơn hẳn** rank cao nhất của người gán (hiện là `rank > actorMaxRank` bị chặn, đổi thành `rank >= actorMaxRank`). Kết quả: admin không gán được `ROLE_ADMIN` qua API. Tài khoản admin chỉ tạo qua bootstrap (`DatabaseSeeder`).
- Hệ quả cần ghi rõ trong tài liệu: không có API tạo hoặc gỡ admin.
- Frontend `AdminUserListPage`: bỏ lựa chọn `ROLE_ADMIN` khỏi form đổi role.
- Test: cập nhật `UserServiceImplTest` (thêm ca gán `ROLE_ADMIN` bị `403 FORBIDDEN_ROLE_OPERATION`, ca gán `ROLE_STAFF` vẫn được), `AdminUserControllerTest`.

### 4.3 Đóng phiếu nhập nhận một phần

- Thêm `POST /api/v1/staff/purchase-orders/{id}/close`: chỉ cho phiếu `PARTIALLY_RECEIVED`, chuyển sang trạng thái `CLOSED`. Khóa phiếu bằng `findByIdForUpdate`. `receivePurchaseOrder` và `cancelPurchaseOrder` từ chối phiếu `CLOSED`.
- `purchase_orders.status` là `VARCHAR(30)` không có CHECK nên không cần migration.
- Frontend `PurchaseOrderListPage.tsx`: thêm nhãn `CLOSED` ("Đã đóng"), nút "Đóng phiếu" cho phiếu `PARTIALLY_RECEIVED`, thêm `purchaseOrderApi.closePurchaseOrder`. Cập nhật type `PurchaseOrder.status`.
- Test: `PurchaseOrderServiceImplTest`.

### 4.4 Kiểm tra trạng thái đầu vào

- `PATCH /admin/products/{id}/status`: chỉ nhận `ACTIVE` hoặc `INACTIVE` (không phân biệt hoa thường, lưu dạng in hoa). Sai thì `400 INVALID_PRODUCT_STATUS`.
- `SupplierServiceImpl.updateSupplier` và `toggleSupplierStatus`: cùng quy tắc, sai thì `400 INVALID_SUPPLIER_STATUS`.
- Test: `ProductServiceImplTest`, thêm test cho `SupplierServiceImpl`.

### 4.5 Ghi người thu tiền COD

- `PaymentService.recordCodPayment(actorId, request)`: lưu `collected_by_user_id`, `collected_at`. `PaymentController.recordCod` truyền `userDetails.getId()`.
- `PaymentResponse`: thêm `collectedByUserId`, `collectedAt`.
- Test: `PaymentControllerSecurityTest`, test service.

### 4.6 Ẩn hoặc xóa brand/category còn sản phẩm

Chưa kiểm chứng. Làm theo hai bước:

1. Viết test tích hợp: tạo brand và category, gắn sản phẩm, ẩn brand rồi gọi danh sách và chi tiết sản phẩm. Ghi lại kết quả thật.
2. Nếu lỗi: chặn `deleteBrand`, `updateBrandStatus(active=false)`, `deleteCategory`, `updateCategoryStatus(active=false)` khi còn sản phẩm đang hoạt động, trả `409 BRAND_HAS_ACTIVE_PRODUCTS` hoặc `409 CATEGORY_HAS_ACTIVE_PRODUCTS`. Nếu không lỗi: chỉ ghi kết quả test vào tài liệu và giữ nguyên code.

### 4.7 Ghi nhận người ẩn/hiện review

- `ReviewService.setVisibility(reviewId, visible, actorId, note)`: lưu `moderated_by_user_id`, `moderated_at`, `moderation_note` (tùy chọn, tối đa 500 ký tự). `StaffReviewController` truyền `userDetails.getId()`.
- Test: `ReviewControllerSecurityTest`, `ReviewServiceImplTest`.

### 4.8 Phân trang danh sách user

- `GET /api/v1/admin/users`: nhận `page`, `size` (mặc định 20, tối đa 100), `keyword` (email, username, họ tên), sắp xếp `id` giảm dần. Trả `OrderPageResponse<UserProfileResponse>`.
- Frontend `adminUserApi.getAllUsers` và `AdminUserListPage`: dùng phân trang và tìm kiếm phía server (kiểm tra xem trang hiện lọc phía client không, nếu có thì chuyển sang `keyword`).
- Test: `AdminUserControllerTest`, `UserServiceImplTest`.

### 4.9 Dọn `UpdateProductRequest`

- Bỏ `price` và `isActive` khỏi `UpdateProductRequest` (giá nằm ở biến thể, trạng thái có endpoint riêng). `id` nếu có phải trùng `{id}` trên path, sai thì `400`.
- Frontend `AdminProductPage`: bỏ trường giá và trạng thái khỏi form sửa sản phẩm nếu đang gửi.
- Test: `ProductServiceImplTest`, test controller.

### 4.10 Lượt dùng coupon

`promotion` không được phụ thuộc `order` (xem `04-dependencies.md`), nên không thể kiểm tra trạng thái đơn trong `releaseUsage` mà không tạo vòng phụ thuộc. Đơn bị hủy, trả hoặc hết hạn đã tự nhả coupon qua `couponService.releaseForOrder`.

Quyết định: **gỡ** `PUT /admin/coupon-usages/{id}/release`, `CouponUsageService.releaseUsage`, `couponApi.releaseUsage` và nút nhả trong `CouponUsageHistoryPage.tsx`. Giữ phần xem lịch sử.

Phương án thay thế đã loại: thêm phụ thuộc `promotion → order` (tạo vòng với `order → promotion`, phải sửa `04-dependencies.md` và ArchUnit).

### 4.11 Điều chỉnh kho có khóa idempotency

- Request `POST /admin/inventory/variants/{variantId}/adjust` thêm `idempotencyKey` (bắt buộc). `operationKey = "adj-" + variantId + "-" + idempotencyKey`.
- `InventoryServiceImpl.adjustStock`: nếu `operationKey` đã tồn tại thì trả thành công, không áp dụng lần hai.
- Frontend: sinh UUID mỗi lần mở form điều chỉnh.
- Test: `InventoryServiceImplTest` (lặp cùng key chỉ ghi một movement).

### 4.12 Staff xóa brand/category

Không đổi code. Comment trong `AdminBrandController`, `AdminCategoryController` cho thấy quyền STAFF+ADMIN là chủ ý. Ghi lại trong tài liệu phân quyền.

## 5. Tiêu chí hoàn thành

1. Duyệt hoàn tiền đơn `CONFIRMED`, `PACKING` hoặc `DELIVERY_FAILED`: đơn thành `CANCELLED`, tồn kho được hoàn, coupon được nhả, staff không đẩy tiếp được.
2. Đơn có yêu cầu `PENDING`: staff không đổi được trạng thái và khách không hủy được (409 `REFUND_REVIEW_PENDING`). Từ chối thì mở khóa.
3. Đơn `SHIPPING`: không gửi và không duyệt được yêu cầu hoàn tiền.
4. Đơn `WAITING_CONFIRMATION`: khách hủy được bằng nút hủy nhanh, form hoàn tiền bị chặn.
5. Đơn `DELIVERED`: duyệt thì thành `RETURNED`, nhập kho, nhả coupon, thu hồi điểm, số dư điểm không âm.
6. COD trước khi giao: duyệt thì hủy đơn, không cộng StoreCredit.
7. VNPAY và STORE_CREDIT: payment thành `REFUNDED`, StoreCredit cộng đúng một lần kể cả khi duyệt lặp.
8. Yêu cầu hủy COD đang chờ trước khi triển khai được chuyển thành yêu cầu hoàn tiền `PENDING`.
9. Form hoàn tiền luôn yêu cầu lý do.
10. Mục 4: nhận hàng nhập kho lặp cùng key không lệch số; admin không gán được `ROLE_ADMIN` qua API; phiếu nhận một phần đóng được; trạng thái sai bị `400`; COD ghi người thu; review ghi người xử lý; danh sách user phân trang; không còn endpoint nhả coupon thủ công; điều chỉnh kho lặp cùng key chỉ ghi một lần; kết quả 4.6 được ghi lại.
11. Test cũ đã sửa, test mới đạt, tài liệu đã cập nhật.

## 6. Ghi chú và rủi ro

- Thay đổi hợp đồng API (cần thông báo frontend và ghi vào `07-api-contracts.md`): bỏ `returnOrder` ở `PUT /admin/refund-requests/{id}/decision`, thêm `refundHold` ở response đơn, phân trang `GET /admin/users`, thêm `idempotencyKey` ở điều chỉnh kho, thêm `POST .../purchase-orders/{id}/close`, gỡ `PUT /admin/coupon-usages/{id}/release`, thêm `collectedByUserId` và `collectedAt` ở `PaymentResponse`.
- Mục 4.2 làm mất khả năng tạo admin qua giao diện. Nếu sau này cần, thêm một luồng riêng có kiểm soát thay vì nới rank.
- Mục 4.6 chưa kiểm chứng, kết luận phụ thuộc kết quả test.
- Toàn bộ phát hiện dựa trên đọc code. Mọi tiêu chí ở mục 5 phải được xác nhận bằng test chạy thật trên Postgres trước khi báo hoàn thành.
