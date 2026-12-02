# 20 — Nghiệp vụ: Trợ lý AI (module `ai/`)

> Nguồn: `backend/src/main/java/org/akira/laptopstore/ai/` (controller/client/config/service/tool), `application.properties`, migration V15 (pgvector) + V23 (hàng đợi embedding). Chi tiết Spring AI xem `41-spring-ai.md`.

## 1. Trách nhiệm module

Module `ai/` cung cấp **chatbot tư vấn, gợi ý "SmartFit", và Hybrid RAG trên danh mục sản phẩm**. Nó đọc danh mục qua contract của `catalog/`, dùng vector store (pgvector) để tìm sản phẩm liên quan, và gọi mô hình ngôn ngữ (DeepSeek chat + Gemini embedding). AI chỉ **đọc**; mọi giá/tồn lấy từ catalog contract tại thời điểm trả lời.

## 2. Thành phần chính (không có entity JPA riêng)

Module `ai/` không sở hữu entity nghiệp vụ; nó dùng:
- Vector store pgvector (V15) và **hàng đợi embedding `ai_catalog_embedding_jobs`** (V23, do trigger của catalog enqueue).
- Config (`ai/config/`): `AIProperties`, `AiRateLimitConfig` + `AiRateLimitInterceptor` + `AiRateLimitProperties`, `ChatBotConfig`, `BoundedChatMemoryRepository`, `AiEnvironmentPostProcessor`.

## 3. API chính

| Controller | Endpoint | Phân quyền |
|------------|----------|------------|
| `ChatbotController` | `POST /api/v1/chatbot/chat`, `POST /api/v1/chatbot/contextual-chat` | public (SecurityConfig cho phép) |
| `ChatbotController` | `POST /index-product/{id}`, `DELETE /index-product/{id}`, `POST /index-all`, `GET /embedding-status` (dưới `/api/v1/chatbot` hoặc `/api/v1/admin/chatbot`) | ADMIN |
| `SmartFitController` | `POST /api/v1/smartfit/recommend` | public |
| `AIController` | `POST /api/v1/ai/chat` | public (`/api/v1/ai/**` permitAll) |

`ChatbotController` đọc `@AuthenticationPrincipal CustomUserDetails` → `getId()` khi đã đăng nhập; khách (guest) dùng `guestSessionId`. Rate limit (`AiRateLimitProperties`): guest 10/phút, user 30/phút (`app.ai.rate-limit.guest-per-minute` / `user-per-minute`).

## 4. Luồng nghiệp vụ

### Hybrid RAG (chatbot)
`ChatbotService` + `ChatbotCatalogService` + `ChatbotTools`: truy vấn kết hợp tìm kiếm vector (pgvector) với `DiscoveryService`/catalog contract. **Chỉ dùng ID từ vector store**, còn giá/tồn kho lấy từ catalog contract hiện tại; khi pgvector/Gemini không khả dụng thì fallback sang SQL.

### Phiên công cụ (`LaduxToolSession`)
Giới hạn mỗi lượt chat: `MAX_ROUNDS = 4` vòng gọi tool, `MAX_CALLS = 8` lần đọc, `MAX_ARGUMENT_LENGTH = 4096`; `ToolContext` mang `userId`. `LaduxGuardrails` ràng buộc hành vi mô hình.

### Đồng bộ embedding (`CatalogEmbeddingSyncWorker`)
`@Scheduled(fixedDelayString = "${app.ai.embedding.sync-delay-ms:10000}", initialDelay=5000)`: định kỳ (~10s) đọc `ai_catalog_embedding_jobs` (`available_at <= now()`, batch 8) do trigger catalog (V23) enqueue, rồi tái tạo embedding qua `ProductEmbeddingService` — chỉ chạy khi `isVectorStoreAvailable()`. `EmbeddingStartupIndexer` lập chỉ mục lúc khởi động (tùy `app.ai.embedding.auto-index-on-startup`).

## 5. Bất biến & ràng buộc

- AI chỉ đọc; không thay đổi dữ liệu nghiệp vụ. Giá/tồn luôn từ catalog contract hiện tại (không tin số trong embedding).
- Chỉ ID sản phẩm lấy từ vector store; fallback SQL khi vector store/Gemini lỗi.
- Endpoint index/embedding-status chỉ ADMIN.
- Rate limit theo guest/user; mỗi lượt chat chặn ≤4 vòng tool, ≤8 lần đọc.
- Client mô hình: `AIModelClient` (interface) + `DeepSeekAIClient` (impl) cho chat; Gemini cho embedding (`spring.ai.google.genai.embedding.*`).

## 6. Tích hợp cross-module

- **ai → catalog**: `CatalogAiQueryService` / `DiscoveryService` (tìm sản phẩm, lấy giá/tồn).
- **ai → order, promotion**: công cụ chatbot tra cứu thông tin đơn/khuyến mãi của user (qua contract, theo `userId` trong `ToolContext`).
- Hàng đợi embedding là điểm nối **catalog → ai**: catalog (trigger DB V23) ghi job, `ai/` tiêu thụ — khớp mô tả ở `12-nghiep-vu-catalog.md`.
