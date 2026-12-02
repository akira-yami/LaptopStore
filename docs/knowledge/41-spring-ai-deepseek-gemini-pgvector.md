# 41 — Spring AI: DeepSeek, Gemini Embedding & pgvector

Khía cạnh công nghệ/cấu hình của module AI. Nghiệp vụ AI (trợ lý, smart search) ở `docs/knowledge/20-nghiep-vu-ai.md`.

## Phụ thuộc (`backend/pom.xml`)

- BOM: `spring-ai-bom` **2.0.2** (import trong `dependencyManagement`, property `spring-ai.version`).
- Starter:
  - `spring-ai-starter-model-deepseek` — chat.
  - `spring-ai-starter-model-google-genai-embedding` — embedding.
  - `spring-ai-starter-vector-store-pgvector` — vector store.

Vector store cần PostgreSQL có extension pgvector (`pgvector/pgvector:pg17` — xem `docs/knowledge/33-postgresql-flyway.md`).

## Cấu hình (`application.properties`)

### Bật ghi đè bean

```properties
spring.main.allow-bean-definition-overriding=true
```

Cho phép ghi đè bean khi dùng nhiều starter AI (chat + embedding + vector store) cùng lúc.

### Chat — DeepSeek

```properties
spring.ai.model.chat=deepseek
spring.ai.deepseek.api-key=${DEEPSEEK_API_KEY:}
spring.ai.deepseek.chat.model=${DEEPSEEK_CHAT_MODEL:deepseek-flash}
spring.ai.deepseek.chat.thinking.type=disabled
```

- Model mặc định `deepseek-flash`, chế độ "thinking" tắt (`disabled`) để giảm độ trễ/chi phí.

### Embedding — Google GenAI (Gemini)

```properties
spring.ai.model.embedding.text=google-genai
spring.ai.google.genai.embedding.api-key=${GOOGLE_GENAI_API_KEY:${AI_API_KEY:}}
spring.ai.google.genai.embedding.text.model=${GEMINI_EMBEDDING_MODEL:gemini-embedding-001}
app.ai.embedding.batch-size=${AI_EMBEDDING_BATCH_SIZE:20}
app.ai.embedding.auto-index-on-startup=${AI_EMBEDDING_AUTO_INDEX:false}
```

- Model mặc định `gemini-embedding-001`.
- Nạp embedding theo batch 20; không tự index khi khởi động (mặc định `false`).

### Vector store — pgvector

```properties
spring.ai.vectorstore.pgvector.dimensions=3072
spring.ai.vectorstore.pgvector.index-type=NONE
spring.ai.vectorstore.pgvector.initialize-schema=${PGVECTOR_INITIALIZE_SCHEMA:false}
```

- Số chiều **3072** (khớp `gemini-embedding-001`).
- `index-type=NONE`: không để Spring AI tạo index vector.
- `initialize-schema=false`: schema vector store do Flyway quản lý, không để Spring AI tự tạo bảng.

### App-level AI

```properties
app.ai.enabled=${AI_ENABLED:true}
app.ai.provider=deepseek
app.ai.timeout-ms=${AI_TIMEOUT_MS:10000}
app.ai.rate-limit.enabled=${AI_RATE_LIMIT_ENABLED:true}
app.ai.rate-limit.guest-per-minute=${AI_RATE_LIMIT_GUEST_PER_MIN:10}
app.ai.rate-limit.user-per-minute=${AI_RATE_LIMIT_USER_PER_MIN:30}
```

Giới hạn tần suất: khách 10 req/phút, user đăng nhập 30 req/phút.

## Migration liên quan

- `V15__enable_smart_search_and_vector_store.sql` — bật smart search + bảng vector store.
- `V23__queue_catalog_embedding_changes.sql` — hàng đợi job cập nhật embedding khi catalog đổi.

## Lớp cấu hình

`backend/src/main/java/org/akira/laptopstore/ai/config/AiEnvironmentPostProcessor.java` — `EnvironmentPostProcessor` tinh chỉnh thuộc tính môi trường AI trước khi context khởi tạo (phối hợp với `spring.main.allow-bean-definition-overriding=true`).
