# Bảo mật và quyền truy cập

Thiết kế này chưa được cài đặt trong source. Security/JWT/validation cần dependency và cấu hình tương thích với version trong pom trước khi dùng annotation hoặc viết filter.

## Role và ownership

| Hành động | Public | USER | STAFF | ADMIN |
|---|---|---|---|---|
| Xem catalog/review public | Có | Có | Có | Có |
| Sửa profile/địa chỉ mình | Không | Có | Có | Có |
| Giỏ, mua và đánh giá | Không | Có | Chỉ nếu có thêm USER | Chỉ nếu có thêm USER |
| Xử lý đơn/nhập hàng (tạo, nhận, đóng phiếu `PARTIALLY_RECEIVED → CLOSED`)/thu COD (lưu `collectedByUserId`, `collectedAt`) | Không | Không | Có | Có |
| CRUD catalog (products, variants, images, brands, categories — bao gồm xóa ở `AdminBrandController` và `AdminCategoryController`) | Không | Không | Có (chủ đích theo [ADR-005](../adr/ADR-005-staff-catalog-management.md)) | Có |
| CRUD coupon / supplier / email test hệ thống / duyệt `refund-request` | Không | Không | Không | Có |
| Điều chỉnh kho thủ công (`idempotencyKey` bắt buộc) | Không | Không | Không trong MVP | Có |
| Đổi role/khóa tài khoản (`rank < actorMaxRank`, không gán/hạ cấp `ROLE_ADMIN` qua API) | Không | Không | Không | Có |

`/staff/**` cho cả STAFF/ADMIN; không giả định framework tự kế thừa role. `/me` mang nghĩa tài nguyên của principal, không đồng nghĩa mọi `/me/**` đều cho mọi role. Chặn mặc định các endpoint ngoài allowlist đã định nghĩa.

Controller kiểm tra xác thực/role; service luôn kiểm tra quyền sở hữu khi đọc/ghi ID cá nhân. Quy ước tài nguyên cá nhân của người khác trả 404 để tránh tiết lộ tồn tại. Không lấy actor từ body/query.

## Token và tài khoản

- Mật khẩu hash qua PasswordEncoder; không plaintext hoặc tự thiết kế thuật toán hash.
- JWT access gửi Bearer; kiểm tra chữ ký, hạn và các claim được cấu hình. TTL access/refresh phải được nhóm thống nhất và cấu hình, không hard-code khắp code.
- Đề xuất access 15 phút, refresh 7 ngày; raw refresh chỉ ở HttpOnly cookie, DB lưu hash. Cookie Secure khi HTTPS; Path/SameSite phù hợp môi trường frontend/backend.
- Rotate refresh dưới khóa, mark used và tạo token mới atomic; logout revoke session. Family/reuse detection nâng cao ngoài baseline, nếu bổ sung phải xử lý rollback khi thu hồi và throw exception.
- Để khóa tài khoản/đổi role có hiệu lực ngay ở MVP, security nạp user status/role hiện tại mỗi request xác thực. Không chỉ tin role cũ trong JWT rồi giả rằng khóa user đã hiệu lực.
- Phân cấp role (`UserServiceImpl.normalizeAndValidateRequestedRoles`): bắt buộc `rank < actorMaxRank` (vi phạm trả `403 FORBIDDEN_ROLE_OPERATION`). `ADMIN` không thể gán `ROLE_ADMIN` qua API; tài khoản `ROLE_ADMIN` chỉ được tạo khi bootstrap (`DatabaseSeeder`), và không có API tạo mới hoặc hạ cấp `ROLE_ADMIN`.

## Cookie, CORS và CSRF

Bearer API và refresh cookie có đặc tính khác nhau. Browser tự gửi cookie nên refresh/logout cần CSRF protection hoặc kiểm tra Origin kèm biện pháp token phù hợp với topology. Không tắt CSRF toàn hệ thống chỉ vì dùng JWT. CORS giới hạn origin cụ thể, credentials chỉ khi cần; CORS không thay xác thực hoặc bảo vệ CSRF. Chốt cùng người làm frontend trước triển khai.

## Bảo mật và chi phí cho trợ lý AI

Các endpoint AI công khai (`/api/v1/ai/**`, `/api/v1/chatbot/chat`, `/api/v1/chatbot/contextual-chat`, `/api/v1/smartfit/recommend`) được bảo vệ nhiều lớp tự viết (không dùng Bucket4j/Resilience4j):

- **Rate limit theo request** (`AiRateLimitInterceptor`, fixed-window 60s, in-memory): khóa guest theo **IP thật**, khóa user đã đăng nhập theo **cả user id lẫn IP** (vượt bất kỳ chiều nào trả `429 RATE_LIMITED`). IP thật đọc ưu tiên `CF-Connecting-IP` rồi `X-Forwarded-For` (IP đầu) **chỉ khi** peer nằm trong dải proxy tin cậy `app.ai.rate-limit.trusted-proxies` (rỗng = chỉ tin `getRemoteAddr()`, không tin header giả). Map window tự dọn entry hết hạn để không rò rỉ bộ nhớ. Vượt hạn được log cảnh báo với khóa đã ẩn danh.
- **Quota token/ngày** (`AiTokenQuotaService`, in-memory, reset 00:00 UTC): trần theo từng user (`app.ai.token-quota.daily-per-user`, mặc định 50 000) và trần tổng toàn hệ thống (`app.ai.token-quota.daily-global`, mặc định 1 000 000). Token ước lượng ký tự/4 trên input+output. Vượt quota trả `429` với mã riêng `AI_QUOTA_EXCEEDED` (khác `RATE_LIMITED`), render qua `GlobalExceptionHandler`.
- **Giới hạn output model**: `spring.ai.deepseek.chat.max-tokens` (mặc định 700) chặn độ dài/chi phí mỗi lượt; input prompt vẫn giới hạn 2000 ký tự.
- **Deadline cứng cho model**: `app.ai.timeout-ms` (mặc định 10s) được áp dụng thật qua `AiHttpClientConfig` (đặt connect/read timeout cho `RestClient` mà Spring AI dùng cho DeepSeek).
- Các guardrail hiện có giữ nguyên: `LaduxGuardrails`, system prompt 11 quy tắc, phân quyền tool theo trạng thái đăng nhập (userId lấy từ server), bounded chat memory. Endpoint admin indexing (`index-product`, `index-all`, `embedding-status`) chỉ ADMIN và không bị rate limit.

Mọi hạn mức đều cấu hình qua biến môi trường (`AI_RATE_LIMIT_*`, `AI_TOKEN_DAILY_*`, `AI_MAX_OUTPUT_TOKENS`, `AI_TIMEOUT_MS`) với default an toàn. Bộ đếm in-memory là per-instance; khi scale ngang, lớp biên (Cloudflare) và quota tổng vẫn là vòng bảo vệ ngoài.

## Payment và dữ liệu nhạy cảm

Chỉ server xác nhận kết quả payment sau xác minh provider. Endpoint mô phỏng profile dev/test không được tồn tại ở prod. Lưu reference/amount/result cần thiết, không log payload chứa bí mật. Không đưa JWT signing key, DB password, provider secret, raw token hoặc thông tin thẻ vào repository, DTO hay README.

Ảnh upload khi được thêm cần whitelist loại/kích thước, tên/object key do server sinh, kiểm tra quyền owner và không dùng tên file client để ghi tùy ý đường dẫn. Object storage chưa được chọn trong MVP hiện tại.

## Kiểm tra trước bàn giao

Test public/401/403/ownership 404; register gửi role ADMIN; DTO cập nhật profile chứa trường cấm; user bị khóa với JWT cũ; refresh race; callback sai chữ ký; redirect browser giả thành công. Kiểm tra cả filter và service, không chỉ route matcher.
