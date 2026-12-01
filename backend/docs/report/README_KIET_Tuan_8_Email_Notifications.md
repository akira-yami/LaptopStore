# BIÊN BẢN BÀN GIAO TÍNH NĂNG: THÔNG BÁO EMAIL TỰ ĐỘNG KHI CẬP NHẬT TRẠNG THÁI ĐƠN HÀNG & ĐĂNG KÝ TÀI KHOẢN

**Người thực hiện:** `Kiệt`  
**Nhánh làm việc:** `kiet-Catalog-Inventory-Procurement`  
**Ngày hoàn thành:** `30/11/2026`  
**Trạng thái nghiệm thu:** ĐÃ HOÀN THÀNH TOÀN BỘ (Backend Unit + ArchUnit + Frontend Vitest + Production Build Passed)

---

## 1. Quyết Định Kiến Trúc & Hướng Đi Kỹ Thuật (Architectural Decisions)

### 1.1. Mô hình Event-Driven Bất Đồng Bộ (`AFTER_COMMIT` + `@Async`)
* **Hướng đi được lựa chọn:**
  * Phát sự kiện miền (Domain Events) từ module `order` (`OrderCreatedEvent`, `OrderStatusChangedEvent`) và module `auth` (`UserRegisteredEvent`) qua `ApplicationEventPublisher`.
  * Đặt các bộ lắng nghe tại hạ tầng `org.akira.laptopstore.mail.listener` (`OrderEmailNotificationListener`, `AccountEmailNotificationListener`) sử dụng `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)` kết hợp `@Async("mailTaskExecutor")`.
  * Truy vấn thông tin người nhận (`email`, `fullName`) qua contract `UserService.getProfile(userId)` (DTO `UserProfileResponse`), tuyệt đối không truy cập chéo `UserRepository` hoặc `OrderRepository`.
  * Toàn bộ nội dung HTML được dựng tại `OrderEmailTemplateBuilder` và escape ký tự đặc biệt qua `HtmlUtils.htmlEscape(..., "UTF-8")` để vừa giữ nguyên tiếng Việt có dấu vừa chống XSS.
* **Lý do lựa chọn (Rationals):**
  * **Tuân thủ tuyệt đối `ModuleArchitectureTest` (ArchUnit):** `order` và `auth` hoàn toàn không phụ thuộc vào `mail` (chỉ phát event nội bộ trong module mình), nên không tạo ra chu kỳ phụ thuộc vòng (`no cyclic dependencies`) giữa các top-level packages.
  * **An toàn giao dịch (Transactional Integrity):** Chỉ gửi email khi transaction DB đã **commit thành công** (`AFTER_COMMIT`), loại bỏ triệt để rủi ro gửi email xác nhận cho đơn hàng bị rollback do thiếu tồn kho hay lỗi thanh toán.
  * **Không chặn luồng người dùng:** Tách I/O mạng SMTP sang `ThreadPoolTaskExecutor` riêng (`mailTaskExecutor`) giúp API đặt hàng, cập nhật trạng thái và callback VNPay phản hồi tức thì, đồng thời cô lập mọi lỗi mạng/SMTP để không làm sập nghiệp vụ chính.
* **Phân tích giải pháp thay thế (Trade-off Analysis):**
  * *Giải pháp thay thế 1:* Tiêm trực tiếp `EmailService` vào `OrderServiceImpl`, `OrderPaymentServiceImpl` và `AuthServiceImpl`.
    * *Lý do loại bỏ:* Làm phình to constructor của các service nghiệp vụ, giữ khóa dòng (`FOR UPDATE`) và connection DB trong suốt 1–3 giây chờ SMTP Gmail phản hồi, và có nguy cơ gửi email ảo khi transaction rollback.
  * *Giải pháp thay thế 2:* Triển khai Message Broker ngoài (RabbitMQ / Kafka) + Outbox table.
    * *Lý do loại bỏ:* Vi phạm nguyên tắc #9 của `backend/AGENTS.md` (*"Không thêm microservice, broker hoặc abstraction lớn nếu chưa có use case rõ ràng"*), dư thừa hạ tầng so với quy mô Modular Monolith hiện tại.
* **Giá trị mang lại (Value Proposition):**
  * Bao phủ trọn vẹn vòng đời đơn hàng: Tạo đơn mới (`PENDING_PAYMENT` / `WAITING_CONFIRMATION`), xác nhận thanh toán online VNPay (`CONFIRMED`), nhân viên cập nhật trạng thái (`CONFIRMED` $\rightarrow$ `PACKING` $\rightarrow$ `SHIPPING` $\rightarrow$ `DELIVERED` / `DELIVERY_FAILED` / `CANCELLED`), khách hủy đơn online, scheduler hủy đơn quá hạn 15 phút, và admin duyệt trả hàng/hoàn tiền (`RETURNED`).
  * Bổ sung email chào mừng khi người dùng đăng ký tài khoản mới (`UserRegisteredEvent`).
  * Xử lý triệt để các trường hợp biên: bỏ qua khi `fromStatus == toStatus`, bỏ qua khi email trống, bắt lỗi an toàn nếu user không tồn tại hoặc SMTP lỗi, và chống XSS trong nội dung HTML.

---

## 2. Hướng Dẫn Vận Hành & Khởi Chạy File Đặc Biệt (Execution Guide)

### 2.1. Danh sách file mới & cập nhật
1. **Events & Publishers:**
   * `backend/src/main/java/org/akira/laptopstore/order/event/OrderStatusChangedEvent.java` (Mới)
   * `backend/src/main/java/org/akira/laptopstore/order/event/OrderCreatedEvent.java` (Bổ sung `orderCode` + constructor tương thích ngược)
   * `backend/src/main/java/org/akira/laptopstore/auth/event/UserRegisteredEvent.java` (Mới)
   * `backend/src/main/java/org/akira/laptopstore/order/service/impl/OrderServiceImpl.java` (Phát `OrderStatusChangedEvent` ở `recordStatusChange` & `cancelOrder`, truyền `orderCode` vào `OrderCreatedEvent`)
   * `backend/src/main/java/org/akira/laptopstore/order/service/impl/OrderPaymentServiceImpl.java` (Phát `OrderStatusChangedEvent` khi VNPay `confirmOnlinePayment`)
   * `backend/src/main/java/org/akira/laptopstore/order/service/impl/OrderExpirationTxHelper.java` (Phát `OrderStatusChangedEvent` khi hủy đơn quá hạn)
   * `backend/src/main/java/org/akira/laptopstore/auth/service/impl/AuthServiceImpl.java` (Phát `UserRegisteredEvent` khi đăng ký)
2. **Hạ tầng Mail Listener, Template & Async Pool:**
   * `backend/src/main/java/org/akira/laptopstore/mail/config/MailAsyncConfig.java`
   * `backend/src/main/java/org/akira/laptopstore/mail/template/OrderEmailTemplateBuilder.java`
   * `backend/src/main/java/org/akira/laptopstore/mail/listener/OrderEmailNotificationListener.java`
   * `backend/src/main/java/org/akira/laptopstore/mail/listener/AccountEmailNotificationListener.java`
3. **Cấu hình môi trường & Tài liệu:**
   * `backend/.env.example` (Bổ sung biến `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`, `MAIL_DEFAULT_TO` dạng placeholder an toàn, tuyệt đối không commit mật khẩu thật)
   * `backend/docs/architecture/04-dependencies.md`
4. **Bộ kiểm thử tự động (TDD):**
   * `backend/src/test/java/org/akira/laptopstore/mail/OrderEmailTemplateBuilderTest.java`
   * `backend/src/test/java/org/akira/laptopstore/mail/OrderEmailNotificationListenerTest.java`
   * `backend/src/test/java/org/akira/laptopstore/mail/AccountEmailNotificationListenerTest.java`
   * `backend/src/test/java/org/akira/laptopstore/order/service/OrderPaymentServiceImplTest.java`
   * `backend/src/test/java/org/akira/laptopstore/order/service/OrderServiceImplTest.java`
   * `backend/src/test/java/org/akira/laptopstore/auth/service/AuthServiceImplTest.java`

### 2.2. Điều kiện tiên quyết (Prerequisites)
* Sao chép `backend/.env.example` thành `backend/.env` (file `.env` đã được gitignore, không đẩy lên GitHub).
* Cấu hình thông tin SMTP Gmail trong `backend/.env`:
  ```properties
  MAIL_USERNAME=stevenndln@gmail.com
  MAIL_PASSWORD=<Google_App_Password_hoac_mat_khau_SMTP_local>
  MAIL_FROM=stevenndln@gmail.com
  MAIL_DEFAULT_TO=stevenndln@gmail.com
  ```
  > **Lưu ý bảo mật:** Gmail SMTP chuẩn yêu cầu bật xác thực 2 bước (2FA) và dùng **Google App Password** 16 ký tự cho `MAIL_PASSWORD`. Tuyệt đối không ghi mật khẩu thật vào `application.properties` hoặc `.env.example`.

### 2.3. Lệnh khởi chạy & kiểm thử (Commands)
```powershell
# 1. Chạy toàn bộ test Backend (Unit + WebMvc + ArchUnit)
cd backend
.\mvnw.cmd test

# 2. Chạy Backend local (đọc biến từ backend/.env)
.\mvnw.cmd spring-boot:run

# 3. Chạy kiểm thử & build Frontend
cd ..\frontend
npm test
npm run build
```

### 2.4. Kết quả mong đợi (Expected Output)
* **Backend (`.\mvnw.cmd test`):** `Tests run: 331, Failures: 0, Errors: 0, Skipped: 15` (`BUILD SUCCESS`), trong đó `ModuleArchitectureTest` đạt `5/5` passed, bộ test Mail & Listener đạt `20/20` passed, `OrderPaymentServiceImplTest` đạt `3/3` passed.
* Khi đặt hàng, cập nhật trạng thái đơn hàng hoặc đăng ký tài khoản mới, log backend xuất hiện `[EMAIL] Đã gửi email thành công tới: ...` trên luồng `mail-async-*` sau khi transaction commit.

---

## 3. Bằng Chứng Kiểm Thử TDD (RED $\rightarrow$ GREEN $\rightarrow$ REFACTOR)
1. **Bước 1 (RED):** Viết `OrderEmailTemplateBuilderTest`, `OrderEmailNotificationListenerTest`, `AccountEmailNotificationListenerTest` trước $\rightarrow$ chạy Maven test thất bại biên dịch do chưa có class xử lý.
2. **Bước 2 (GREEN):** Triển khai `MailAsyncConfig`, `OrderEmailTemplateBuilder`, `OrderEmailNotificationListener`, `AccountEmailNotificationListener` (sử dụng `HtmlUtils.htmlEscape(..., "UTF-8")` để giữ nguyên tiếng Việt có dấu) $\rightarrow$ `25/25` test (bao gồm `ModuleArchitectureTest`) **PASS**.
3. **Bước 3 (RED $\rightarrow$ GREEN):** Viết `OrderPaymentServiceImplTest`, bổ sung assertion cho `OrderServiceImplTest` và `AuthServiceImplTest` $\rightarrow$ xác nhận lỗi biên dịch (RED) $\rightarrow$ triển khai phát `OrderStatusChangedEvent` và `UserRegisteredEvent` $\rightarrow$ toàn bộ `331` test Backend **BUILD SUCCESS**.
