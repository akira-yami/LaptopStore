# 36 — VNPay Gateway

Tích hợp cổng thanh toán VNPay (sandbox) trong module `payment`. Nghiệp vụ thanh toán đầy đủ ở `docs/knowledge/15-nghiep-vu-payment.md`.

## Các lớp chính

- `payment/integration/VnPayGateway.java` — tạo URL thanh toán và xác minh chữ ký.
- `payment/config/VnPayProperties.java` — ánh xạ cấu hình `vnpay.*`.
- `payment/controller/PaymentCallbackController.java` — nhận IPN và Return.
- `payment/service/VnPayCallbackService.java` + `service/Impl/VnPayCallbackServiceImpl.java` — xử lý callback.
- DTO: `payment/dto/response/VnPayIpnResponse.java`, `VnPayReturnResponse.java`.

## Cấu hình (`application.properties`)

```properties
vnpay.tmn-code=${VNPAY_TMN_CODE:DEMO_TMN_CODE}
vnpay.hash-secret=${VNPAY_HASH_SECRET:DEMO_HASH_SECRET_KEY_FOR_SANDBOX}
vnpay.pay-url=${VNPAY_PAY_URL:https://sandbox.vnpayment.vn/paymentv2/vpcpay.html}
vnpay.return-url=${VNPAY_RETURN_URL:http://localhost:5173/payment/vnpay-return}
vnpay.ipn-url=${VNPAY_IPN_URL:http://localhost:8081/api/v1/payments/vnpay/ipn}
```

- `pay-url` mặc định trỏ sandbox `vpcpay.html`.
- `VnPayGateway.validateConfiguration()` ném `IllegalStateException` nếu `tmn-code`/`hash-secret` rỗng hoặc còn giá trị demo (bắt đầu bằng `DEMO_`) — tránh chạy thật với cấu hình mẫu.

## Ký và tạo URL thanh toán

`VnPayGateway.createPaymentUrl(...)` xây tham số `vnp_*` trong `TreeMap` (sắp theo khóa), gồm:

- `vnp_Version=2.1.0`, `vnp_Command=pay`, `vnp_CurrCode=VND`, `vnp_OrderType=other`, `vnp_Locale=vn`.
- `vnp_TmnCode` từ `properties.getTmnCode()`.
- `vnp_Amount` = số tiền × 100 (`toBigIntegerExact()`), theo quy ước VNPay nhân 100.
- `vnp_TxnRef`, `vnp_OrderInfo = "Thanh toan don hang " + transactionRef`.
- `vnp_ReturnUrl` (có thể override), `vnp_IpAddr` (chuẩn hóa IPv6 loopback `::1`/`0:0:0:0:0:0:0:1` → `127.0.0.1`).
- `vnp_CreateDate`, `vnp_ExpireDate` định dạng `yyyyMMddHHmmss` theo múi giờ `Asia/Ho_Chi_Minh`.

Chữ ký: **HMAC-SHA512** (`Mac.getInstance("HmacSHA512")`) trên chuỗi `hashData` (các cặp key=urlEncode(value) nối bằng `&`, bỏ giá trị rỗng), key là `hash-secret`. URL cuối nối thêm `&vnp_SecureHash=<hash hex>`.

URL encode dùng `StandardCharsets.US_ASCII`.

## Xác minh chữ ký callback

`VnPayGateway.verifySignature(Map)`:

- Lấy `vnp_SecureHash` từ tham số đến; bỏ `vnp_SecureHash` và `vnp_SecureHashType` khi dựng lại `hashData`.
- Tính lại HMAC-SHA512 và so sánh bằng `MessageDigest.isEqual` (so sánh hằng thời gian, chống timing attack), hai bên hạ về chữ thường.
- `isExpectedTmnCode(String)` kiểm tra `tmn-code` trả về khớp cấu hình.

## Endpoint callback

`PaymentCallbackController` (`@RequestMapping("/api/v1/payments/vnpay")`):

- `@GetMapping("/ipn")` → `POST`-tương-đương server-to-server; **nguồn đáng tin cậy** để cập nhật `Payment`/`PaymentTransaction`. Mọi lỗi hệ thống vẫn trả 200 với `VnPayIpnResponse.systemError()` theo định dạng VNPay yêu cầu. Endpoint đầy đủ: `GET /api/v1/payments/vnpay/ipn` (khớp `vnpay.ipn-url`).
- `@GetMapping("/return")` → kiểm tra để hiển thị kết quả cho người dùng; **không** dùng làm nguồn chính cập nhật trạng thái PAID. Trình duyệt người dùng được VNPay redirect về trang frontend `/payment/vnpay-return` (`vnpay.return-url`), trang này gọi backend để tra cứu.

## Quy tắc trạng thái liên quan

- `PaymentStatus.REFUNDED` chặn khởi tạo phiên thanh toán mới (xem `docs/knowledge/15-nghiep-vu-payment.md`).
- Callback `FAILED` đến trễ không được lùi một đơn đã `PAID`.
