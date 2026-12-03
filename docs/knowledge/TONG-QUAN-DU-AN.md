# Tổng quan dự án LaptopStore

> Tài liệu tóm lược toàn bộ dự án ở mức "dễ hiểu nhất": từng phần làm gì, dùng công nghệ gì, **vì sao chọn công nghệ đó**, và những điều cơ bản cần nắm. Dùng làm điểm khởi đầu trước khi đọc các tài liệu chi tiết trong `docs/knowledge/`.

---

## 1. Dự án là gì?

**LaptopStore** là một website thương mại điện tử bán laptop theo mô hình **B2C** (doanh nghiệp bán trực tiếp cho người tiêu dùng), hoàn chỉnh từ lúc khách duyệt sản phẩm cho tới khi đặt hàng, thanh toán và nhận hàng.

Điểm làm dự án khác biệt so với một website bán hàng thông thường:

- **Trợ lý AI "Ladux"**: khách hỏi bằng câu nói tự nhiên, AI hiểu nhu cầu rồi tra đúng giá và tồn kho từ cơ sở dữ liệu để tư vấn.
- **SmartFit**: công cụ chấm điểm mức độ phù hợp của từng cấu hình laptop theo đúng ưu tiên của khách (hiệu năng / giá trị / tính di động).
- **Các bài toán kỹ thuật thật của e-commerce** được xử lý nghiêm túc: chống bán vượt tồn kho khi nhiều người mua cùng lúc, thanh toán online có xác thực chữ ký, phân quyền chặt chẽ.

Hệ thống phục vụ **ba vai trò**:

| Vai trò | Làm gì |
|---|---|
| **USER** (khách hàng) | Duyệt/tìm/lọc laptop, hỏi Ladux, dùng SmartFit, giỏ hàng, đặt hàng, thanh toán, theo dõi đơn, đánh giá, tích điểm. |
| **STAFF** (nhân viên) | Xử lý đơn hàng, nhập hàng, quản lý tồn kho, duyệt đánh giá. |
| **ADMIN** (quản trị) | Toàn quyền: quản lý sản phẩm, tài khoản, phân quyền, duyệt hoàn tiền. |

---

## 2. Dự án gồm những phần nào?

Dự án là một **full-stack monolith** chia làm hai phần lớn, cộng thêm hạ tầng bên ngoài:

```
LaptopStore/
├── backend/     → Spring Boot (API, nghiệp vụ, CSDL)   — cổng 8081
├── frontend/    → React + TypeScript + Vite (giao diện) — cổng 5173
├── cloudflare/  → Worker phục vụ ảnh sản phẩm qua CDN
└── docs/        → Tài liệu kiến trúc & tri thức
```

### 2.1. Backend — bộ não của hệ thống

Backend viết bằng **Spring Boot**, tổ chức theo kiến trúc **Modular Monolith feature-first**: một khối triển khai duy nhất, nhưng chia thành nhiều module theo **nghiệp vụ** (không phải theo tầng kỹ thuật). Mỗi module là một "ngăn" riêng:

| Module | Trách nhiệm |
|---|---|
| `auth` | Đăng ký, đăng nhập, cấp/làm mới token, OAuth2 Google |
| `user` | Hồ sơ cá nhân, sổ địa chỉ, quản trị tài khoản |
| `catalog` | Sản phẩm, biến thể (SKU), thương hiệu, danh mục, thông số |
| `cart` | Giỏ hàng, chọn sản phẩm để checkout |
| `order` | Đặt hàng, máy trạng thái đơn, scheduler hết hạn đơn |
| `payment` | Thanh toán COD/VNPay/ví StoreCredit, hoàn tiền |
| `promotion` | Mã giảm giá (coupon), điểm thưởng (loyalty) |
| `inventory` | Khóa tồn kho, sổ cái `stock_movements` |
| `procurement` | Nhà cung cấp, phiếu nhập hàng |
| `review` | Đánh giá sản phẩm sau khi giao |
| `ai` | Trợ lý Ladux (chatbot) và SmartFit |

### 2.2. Frontend — giao diện người dùng

Frontend là một **SPA** (Single Page Application) viết bằng **React + TypeScript**, cũng chia module theo nghiệp vụ tương ứng với backend (auth, catalog, cart, order, payment...). Nó gọi API của backend qua **Axios**.

### 2.3. Hạ tầng ngoài

- **PostgreSQL 17**: cơ sở dữ liệu chính, có tích hợp **pgvector** để lưu "vector" phục vụ tìm kiếm theo ngữ nghĩa cho chatbot.
- **Cloudflare R2 + Worker**: lưu và phục vụ ảnh sản phẩm qua CDN.
- **Railway**: nền tảng cloud để triển khai chạy thật.

---

## 3. Sơ đồ kiến trúc & các công nghệ nối với nhau

Sơ đồ dưới đây cho thấy toàn cảnh hệ thống: trình duyệt gọi vào frontend, frontend gọi API backend, backend nói chuyện với PostgreSQL và các dịch vụ bên ngoài (AI, VNPay, Cloudflare, Google, SMTP). Nhãn trên mỗi mũi tên là **giao thức / công nghệ dùng để nối**.

```mermaid
flowchart TB
    subgraph CLIENT["🌐 Trình duyệt (USER / STAFF / ADMIN)"]
        BROWSER["React 18 + TypeScript SPA<br/>Vite · React Router · Tailwind"]
    end

    subgraph RAILWAY["☁️ Railway — mạng riêng (private)"]
        CADDY["web · Caddy :8080<br/>phục vụ React build + proxy"]
        API["api · Spring Boot 4 (Docker :8081)<br/>Modular Monolith<br/>Web MVC · Data JPA · Spring Security · Spring AI"]
        DB[("PostgreSQL 17 + pgvector<br/>Flyway migration")]
    end

    subgraph CF["⚡ Cloudflare"]
        WORKER["Worker + cache<br/>phục vụ ảnh"]
        R2[("R2 bucket riêng tư<br/>ảnh sản phẩm")]
    end

    subgraph EXT["🔌 Dịch vụ ngoài"]
        DEEPSEEK["DeepSeek<br/>(chat model)"]
        GEMINI["Gemini<br/>(embedding)"]
        VNPAY["VNPay<br/>(cổng thanh toán)"]
        GOOGLE["Google OAuth2"]
        SMTP["SMTP (email)"]
    end

    BROWSER -->|"HTTPS"| CADDY
    BROWSER -->|"GET ảnh (HTTPS)"| WORKER
    CADDY -->|"Axios → REST /api/v1 (JWT Bearer)"| API
    API -->|"JPA / JDBC (SQL)"| DB
    API -->|"lưu vector · tìm ngữ nghĩa"| DB
    API -->|"HTTPS (Spring AI)"| DEEPSEEK
    API -->|"HTTPS (Spring AI)"| GEMINI
    API -->|"redirect + IPN (HMAC-SHA512)"| VNPAY
    VNPAY -.->|"gọi IPN đã ký về backend"| API
    API -->|"OAuth2 Authorization Code"| GOOGLE
    API -->|"gửi email xác nhận đơn"| SMTP
    API -->|"ghi ảnh qua S3 API"| R2
    WORKER -.->|"khi cache MISS: đọc ảnh"| R2
```

Nếu nơi bạn mở không hiển thị được sơ đồ Mermaid ở trên, đây là bản sơ đồ dạng chữ tương đương:

```
                         ┌─────────────────────────────────────────┐
                         │  TRÌNH DUYỆT (USER / STAFF / ADMIN)       │
                         │  React 18 + TypeScript · Vite · Tailwind  │
                         └───────────────┬───────────────┬──────────┘
                      HTTPS (trang, API) │               │ GET ảnh (HTTPS)
                                         ▼               ▼
        ┌──────────────────────────────────────┐   ┌──────────────────────────┐
        │  RAILWAY — mạng riêng                 │   │  CLOUDFLARE               │
        │                                       │   │  Worker + cache           │
        │  Caddy :8080  (React build + proxy)   │   │        │ cache MISS        │
        │        │ Axios → REST /api/v1          │   │        ▼                  │
        │        │ (JWT Bearer)                  │   │  R2 bucket (ảnh, riêng tư)│
        │        ▼                               │   └──────────▲────────────────┘
        │  Spring Boot 4 (Docker :8081)          │              │ ghi ảnh (S3 API)
        │  Modular Monolith                      │──────────────┘
        │  Web MVC · Data JPA · Security · AI    │
        │        │ JPA/JDBC (SQL) + pgvector     │
        │        ▼                               │
        │  PostgreSQL 17 + pgvector (Flyway)     │
        └───────┬───────────────────────────────┘
                │ HTTPS (gọi dịch vụ ngoài)
                ├──────────────► DeepSeek      (chat model, qua Spring AI)
                ├──────────────► Gemini        (embedding, qua Spring AI)
                ├──────────────► VNPay         (redirect + IPN ký HMAC-SHA512)  ◄── IPN gọi ngược về
                ├──────────────► Google OAuth2 (đăng nhập)
                └──────────────► SMTP          (email xác nhận đơn)
```

**Đọc sơ đồ nhanh:**

- **Trình duyệt → Caddy (HTTPS):** người dùng mở web; Caddy vừa trả giao diện React, vừa chuyển tiếp các lời gọi API.
- **Caddy → Spring Boot (Axios/REST, kèm JWT):** mọi thao tác nghiệp vụ đi qua API `/api/v1`, có token xác thực.
- **Spring Boot → PostgreSQL (JPA/JDBC):** đọc/ghi dữ liệu; pgvector nằm ngay trong PostgreSQL để tìm kiếm ngữ nghĩa.
- **Spring Boot → DeepSeek / Gemini (Spring AI):** sinh câu trả lời và tạo vector cho chatbot.
- **Spring Boot ↔ VNPay (HMAC-SHA512 + IPN):** đẩy khách sang VNPay trả tiền; VNPay gọi IPN đã ký **ngược về** backend để xác nhận.
- **Ảnh sản phẩm tách riêng:** trình duyệt lấy ảnh thẳng từ Cloudflare Worker (có cache); admin lưu ảnh mới thì backend ghi lên R2 qua S3 API.

---

## 4. Công nghệ sử dụng & vì sao chọn

### 4.1. Backend

| Công nghệ | Dùng để làm gì | Vì sao chọn |
|---|---|---|
| **Java + Spring Boot 4** | Nền tảng backend, API REST | Hệ sinh thái trưởng thành, chuẩn cho ứng dụng doanh nghiệp; Spring Boot giúp cấu hình nhanh, ít boilerplate. |
| **Spring Web MVC** | Xây dựng REST API | Mô hình controller rõ ràng, tích hợp sẵn trong Spring Boot. |
| **Spring Data JPA** | Truy cập cơ sở dữ liệu qua ORM | Viết truy vấn bằng Java object thay vì SQL thủ công, giảm lỗi và tăng tốc phát triển. |
| **Spring Security** | Xác thực & phân quyền | Chuẩn công nghiệp cho bảo mật trong Spring; hỗ trợ JWT, OAuth2, phân quyền theo vai trò. |
| **JWT (jjwt) + Refresh token rotation** | Quản lý phiên đăng nhập không trạng thái | Stateless (server không cần nhớ phiên) nên dễ mở rộng; refresh rotation chống đánh cắp token. |
| **MapStruct + Lombok** | Chuyển đổi Entity ↔ DTO, giảm code lặp | Sinh code tự động lúc biên dịch → nhanh, không phản chiếu lúc chạy, ít lỗi tay. |
| **Flyway** | Quản lý thay đổi schema cơ sở dữ liệu (migration) | Mỗi thay đổi schema là một file có phiên bản → tái lập được, không "lệch" giữa các môi trường. |
| **ArchUnit** | Kiểm tra ranh giới kiến trúc bằng test | Ép buộc các module không gọi chéo nhau; build sẽ **fail** nếu vi phạm — kiến trúc được bảo vệ tự động. |

### 4.2. Trí tuệ nhân tạo (AI)

| Công nghệ | Dùng để làm gì | Vì sao chọn |
|---|---|---|
| **Spring AI** | Khung điều phối AI trong Spring (gọi model, tool calling) | Tích hợp liền mạch với Spring Boot, chuẩn hóa cách gọi nhiều nhà cung cấp AI khác nhau. |
| **DeepSeek** (chat model) | Sinh câu trả lời tư vấn cho chatbot Ladux | Chi phí hợp lý, chất lượng tốt cho tư vấn tiếng Việt. |
| **Gemini embedding** | Chuyển mô tả sản phẩm và câu hỏi thành "vector" | Tạo vector chất lượng để tìm kiếm theo ngữ nghĩa (hiểu ý, không chỉ khớp từ khóa). |
| **pgvector** | Lưu và tìm kiếm vector ngay trong PostgreSQL | Không cần thêm một cơ sở dữ liệu vector riêng → đơn giản hóa hạ tầng. |
| **Tool Calling** | Cho phép AI gọi các "công cụ" chỉ đọc để tra dữ liệu thật | Giá/tồn/đơn hàng luôn lấy từ CSDL, **không để AI bịa số**. |

> **Nguyên tắc AI quan trọng:** tìm kiếm có thể dùng vector, nhưng **giá và tồn kho luôn đọc trực tiếp từ cơ sở dữ liệu**. Đây là lý do chatbot không bao giờ báo sai giá — khác biệt lớn so với chatbot FAQ cố định.

### 4.3. Cơ sở dữ liệu

| Công nghệ | Dùng để làm gì | Vì sao chọn |
|---|---|---|
| **PostgreSQL 17** | Cơ sở dữ liệu quan hệ chính | Mạnh, ổn định, hỗ trợ giao dịch chặt chẽ (cần cho checkout), và có pgvector cho AI. |
| **Kiểu `NUMERIC(19,2)`** cho tiền | Lưu giá trị tiền tệ | Không bị sai số làm tròn như kiểu `float/double` — bắt buộc với tiền. |
| **Kiểu `TIMESTAMPTZ` (UTC)** cho thời gian | Lưu mốc thời gian | Chuẩn hóa múi giờ, tránh lệch giờ giữa các máy chủ. |

### 4.4. Frontend

| Công nghệ | Dùng để làm gì | Vì sao chọn |
|---|---|---|
| **React 18 + TypeScript** | Xây giao diện SPA | React phổ biến, hệ sinh thái lớn; TypeScript bắt lỗi kiểu dữ liệu ngay khi code. |
| **Vite** | Công cụ build & dev server | Khởi động và nạp lại cực nhanh so với công cụ cũ. |
| **React Router** | Điều hướng trang trong SPA | Chuẩn de-facto cho định tuyến phía client trong React. |
| **Axios** | Gọi API backend | Dễ dùng, hỗ trợ interceptor để tự gắn và làm mới JWT. |
| **Tailwind CSS** | Viết giao diện bằng utility class | Dựng UI nhanh, nhất quán, không phải đặt tên CSS thủ công. |

### 4.5. Thanh toán & tích hợp ngoài

| Công nghệ | Dùng để làm gì | Vì sao chọn |
|---|---|---|
| **VNPay (HMAC-SHA512, IPN + Return URL)** | Cổng thanh toán online | Phổ biến ở Việt Nam; chữ ký HMAC đảm bảo backend chỉ tin kết quả thật, chống giả mạo. |
| **Google OAuth2** | Đăng nhập bằng tài khoản Google | Tiện cho khách, giảm rào cản đăng ký. |
| **SMTP (Spring Mail)** | Gửi email xác nhận đơn hàng | Tích hợp sẵn trong Spring, đủ cho nhu cầu thông báo. |
| **Cloudflare R2 + Worker** | Lưu & phục vụ ảnh sản phẩm qua CDN | Không nhồi ảnh vào server ứng dụng; CDN phục vụ ảnh nhanh và rẻ. |

### 4.6. Hạ tầng & kiểm thử (DevOps)

| Công nghệ | Dùng để làm gì | Vì sao chọn |
|---|---|---|
| **Docker + Docker Compose** | Đóng gói và chạy ứng dụng + CSDL | Chạy giống nhau ở mọi máy, dễ triển khai. |
| **Railway** | Nền tảng cloud triển khai thật | Đơn giản, hỗ trợ Docker, mạng riêng giữa các service. |
| **GitHub Actions (CI)** | Tự động build + test mỗi khi đẩy code | Phát hiện lỗi sớm, không để code hỏng lọt vào nhánh chính. |
| **JUnit 5, Mockito, MockMvc** | Kiểm thử backend | Bộ test chuẩn của hệ sinh thái Java/Spring. |
| **Testcontainers** | Chạy test trên PostgreSQL thật (trong container) | Test sát môi trường thật hơn so với DB giả lập trong bộ nhớ. |
| **Vitest + React Testing Library** | Kiểm thử frontend | Nhanh, hợp với Vite; kiểm thử component theo hành vi người dùng. |
| **Playwright** | Kiểm thử end-to-end (E2E) | Mô phỏng người dùng thật trên trình duyệt từ đầu đến cuối. |

---

## 5. Những điều cơ bản nhất cần nắm

### 5.1. Năm điểm nổi bật (trụ cột của dự án)

1. **Ladux tư vấn** — chatbot AI hiểu câu tự nhiên, tra giá/tồn thật từ danh mục.
2. **SmartFit** — chấm điểm phù hợp theo nhu cầu, lọc máy còn hàng, xếp hạng theo ưu tiên.
3. **Kiểm soát tồn** — checkout khóa cấu hình, trừ tồn và tạo đơn trong **cùng một giao dịch**.
4. **Thanh toán VNPay** — backend xác minh thông báo IPN đã ký, cập nhật đơn theo kết quả thật.
5. **Phân quyền** — Spring Security kiểm quyền ngay tại API; ba vai trò có quyền riêng.

### 5.2. Bài toán chống bán vượt tồn (quan trọng nhất về kỹ thuật)

Khi nhiều người cùng mua chiếc máy cuối cùng, hệ thống phải đảm bảo **không bán quá số lượng thật**. Cách giải:

- Toàn bộ quy trình đặt hàng (chống trùng đơn → khóa giỏ → khóa biến thể → giữ coupon → trừ tồn → tạo đơn) nằm trong **một giao dịch `@Transactional`**. Lỗi bất kỳ bước nào → **rollback sạch**, không để lại đơn dở dang.
- Khóa các biến thể theo **thứ tự ID tăng dần** để tránh **deadlock** (hai đơn khóa chéo nhau rồi chờ nhau mãi).
- Mọi thay đổi tồn kho ghi vào **sổ cái `stock_movements`**, và `inventory` là module duy nhất được phép đổi số lượng.

### 5.3. Bảo mật phiên đăng nhập

- **Access token** sống ngắn (15 phút), gửi qua header `Authorization: Bearer`.
- **Refresh token** sống 7 ngày, lưu trong **cookie HttpOnly** (JavaScript không đọc được), trong DB chỉ lưu **bản băm**.
- Refresh token **dùng một lần rồi xoay vòng**; nếu phát hiện token cũ bị dùng lại → thu hồi cả "họ" token (dấu hiệu bị đánh cắp).
- Phân quyền 3 cấp **USER < STAFF < ADMIN**; không ai tự nâng quyền mình lên ADMIN.

### 5.4. Năm "quy tắc vàng" của kiến trúc

1. Không gọi Repository/Entity của module khác — giao tiếp qua **Service Contract + DTO** (ArchUnit chặn build nếu vi phạm).
2. Không quan hệ JPA xuyên module — chỉ giữ ID kiểu `Long`; ràng buộc khóa ngoại đặt ở SQL (Flyway).
3. Không sửa migration Flyway đã chạy — mọi thay đổi schema tạo file `V<next>__*.sql` mới.
4. Tiền dùng `BigDecimal` (map sang `NUMERIC`), thời gian dùng `Instant` (UTC).
5. Controller mỏng, transaction đặt ở Service — không gọi cổng thanh toán bên thứ ba khi đang giữ khóa DB.

---

## 6. Cách chạy nhanh (tóm tắt)

```powershell
# 1) Backend + Database (khuyên dùng Docker)
cd backend
docker compose up -d --build        # API tại http://localhost:8081

# 2) Frontend
cd frontend
npm install
npm run dev                         # Giao diện tại http://localhost:5173

# 3) Tài liệu API tương tác
#    http://localhost:8081/swagger-ui.html
```

> Lưu ý: để chatbot AI hoạt động đầy đủ, cần cấu hình khóa API trong `backend/.env`:
> `DEEPSEEK_API_KEY` (cho phần chat) và `GOOGLE_GENAI_API_KEY` (cho tìm kiếm ngữ nghĩa),
> và nạp embedding cho sản phẩm (tự động qua trigger khi thêm/sửa sản phẩm, hoặc gọi `POST /api/v1/chatbot/index-all`).

---

## 7. Đọc tiếp ở đâu?

Bộ tài liệu chi tiết nằm trong `docs/knowledge/`:

- **Kiến trúc & vận hành:** `00-kien-truc-tong-the.md`, `01-deployment-va-van-hanh.md`
- **Nghiệp vụ theo module:** các file `10` → `21`
- **Công nghệ & nền tảng:** các file `30` → `42`
- **Chỉ mục đầy đủ:** `README.md`

Và tài liệu kiến trúc gốc tại `backend/docs/architecture/` (các file `01` → `12`, gồm ERD và luồng nghiệp vụ).
