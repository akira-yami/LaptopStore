# Báo cáo điều tra: Tự động index & độ chính xác điểm SmartFit

> Read-only. Mọi kết luận đều grounded vào code thật (file + symbol + số dòng). Phân biệt rõ **ĐÃ CÓ trong code** vs **CHƯA CÓ / KHUYẾN NGHỊ**.
> Repo: `c:\Users\ADMIN\OneDrive\Desktop\j2ee\LaptopStore`

---

## PHẦN TÓM TẮT (trả lời nhanh)

### CÂU HỎI 1 — Hệ thống có tự động index không?

| Loại dữ liệu | Có vào vector store (pgvector) không? | Cơ chế | Tự động hay thủ công? |
|---|---|---|---|
| **(a) Thông tin sản phẩm / biến thể** | **CÓ** | Trigger Postgres (V23) enqueue vào bảng `ai_catalog_embedding_jobs` → worker `@Scheduled` poll và đẩy vào pgvector | **TỰ ĐỘNG** (qua trigger DB + worker). Vẫn còn đường thủ công `POST /index-all`, `/index-product/{id}` song song. |
| **(b) Thông tin shop (số liệu tổng quan danh mục)** | **KHÔNG** | Tool `getCatalogOverview()` → `ProductRepository.readCatalogOverview()` là truy vấn JPQL realtime trên bảng `products` | **Realtime, KHÔNG index** |
| **(c) Đơn hàng của khách** | **KHÔNG** | Tool `getMyOrders` / `getMyOrderDetail` gọi `OrderService` truy vấn DB realtime theo userId | **Realtime, KHÔNG index** (quan trọng về riêng tư — đơn hàng không bao giờ được đưa vào vector store) |

**Kết luận Q1:** Chỉ **thông tin sản phẩm** được đưa vào pgvector và nó **tự động** đồng bộ khi admin thêm/sửa/xóa sản phẩm/biến thể/thông số — nhưng **tự động hóa đến từ trigger Postgres (V23) + worker `@Scheduled`**, KHÔNG phải từ `CatalogProductChangedEvent`. Event này được publish nhưng **không có listener nào** (xem chi tiết — đây là điểm cần lưu ý). Thông tin shop và đơn hàng là truy vấn realtime, không index.

### CÂU HỎI 2 — Điểm SmartFit đã tối ưu và chính xác chưa?

- **Chính xác về mặt tính toán / tất định:** CÓ. Hàm thuần, không gọi LLM, không ngẫu nhiên; cùng input → cùng output. Các trọng số **đều cộng đúng 100**. Các `*Fit` nằm trong `[0,1]`. Có unit test (`SmartFitServiceTest`) nhưng **chỉ test lọc ứng viên, đổi trọng số theo ưu tiên và khử trùng lặp — KHÔNG có test nào assert giá trị `score` cụ thể**. Vì vậy công thức điểm **chưa được kiểm chứng số học bằng test**.
- **"Tối ưu" cho đúng nhu cầu:** Đây là **heuristic**, không thể khẳng định tối ưu tuyệt đối. Có vài điểm phản trực giác / không nhất quán (chi tiết ở dưới): DISCLAIMER ghi sai trọng số gốc; `budgetFit` thiên vị máy đắt tiền; RAM/SSD vượt mục tiêu bị cắt (không được thưởng); pin không tính điểm.
- **Một lỗi tài liệu rõ ràng:** DISCLAIMER nói trọng số gốc là **"40/25/20/15"** nhưng code không có bộ trọng số nào như vậy.

---

## PHẦN BẰNG CHỨNG (file / symbol / số dòng)

### Q1(a) — Thông tin sản phẩm: cơ chế tự động index

#### 1. Trigger Postgres enqueue (ĐÃ CÓ) — đây là nguồn tự động hóa thật

`backend/src/main/resources/db/migration/V23__queue_catalog_embedding_changes.sql`:

- Dòng 1–7: tạo bảng hàng đợi `ai_catalog_embedding_jobs` (PK `product_id`, cột `revision UUID`, `failed_attempts`, `available_at`).
- Dòng 12–17: hàm `ai_enqueue_catalog_embedding(id)` — INSERT ... ON CONFLICT để enqueue/ghi đè revision.
- Dòng 31–34: trigger `ai_product_insert_or_delete` AFTER INSERT OR DELETE ON `products`.
- Dòng 36–41: trigger `ai_product_changed` AFTER UPDATE ON `products` (chỉ khi name/description/brand_id/category_id/active/status đổi).
- Dòng 56–59: trigger `ai_variant_insert_or_delete` AFTER INSERT OR DELETE ON `product_variants`.
- Dòng 61–66: trigger `ai_variant_changed` AFTER UPDATE ON `product_variants` (khi product_id/sku/ram/storage/color/active/status đổi).
- Dòng 68–70: trigger `ai_spec_changed` trên `product_specifications`.
- Dòng 80–88: trigger trên `brands`/`categories` enqueue mọi product thuộc brand/category khi name/active đổi.
- Dòng 92: seed 1 lần toàn bộ `products` vào hàng đợi.

**=> Khi admin CRUD sản phẩm/biến thể/thông số, DB tự enqueue. Đây là cơ chế tự động chạy ở tầng database, không phụ thuộc code Java publish event.**

#### 2. Worker `@Scheduled` tiêu thụ hàng đợi (ĐÃ CÓ)

`backend/src/main/java/org/akira/laptopstore/ai/service/CatalogEmbeddingSyncWorker.java`:

- Dòng 32–33: `@Scheduled(fixedDelayString = "${app.ai.embedding.sync-delay-ms:10000}", initialDelay = 5000, scheduler = "laduxEmbeddingScheduler")` trên `synchronize()`. **Poll mặc định mỗi 10 giây** (initialDelay 5s).
- Dòng 35–37: nếu vector store không khả dụng thì bỏ qua.
- Dòng 38–43: SELECT từ `ai_catalog_embedding_jobs WHERE available_at <= now()` ORDER BY available_at, product_id LIMIT `BATCH_SIZE` (= 8, dòng 19).
- Dòng 47–66 (`synchronizeJob`): dùng `pg_try_advisory_xact_lock` để serialize ghi vector giữa các replica; nếu còn hiện hành thì gọi `embeddings.synchronizeProduct(productId)` rồi DELETE job; lỗi thì tăng `failed_attempts` với backoff mũ (tối đa 900s).

#### 3. Dịch vụ embedding (ĐÃ CÓ)

`backend/src/main/java/org/akira/laptopstore/ai/service/ProductEmbeddingService.java`:

- `synchronizeProduct(long productId)` (dòng ~88–97): lấy snapshot active → nếu không active/không tồn tại thì `vectorStore.delete(...)`, ngược lại `vectorStore.add(...)`. (Đây là hàm worker gọi.)
- `indexProduct(Long id)` / `deleteProductEmbedding(Long id)` / `indexAllProducts()`: đường **thủ công** (controller gọi). `indexAllProducts()` batch theo `app.ai.embedding.batch-size` (mặc định 20).
- `getEmbeddingStatus()` (dòng ~99–120): đếm `SELECT COUNT(*) FROM vector_store` và số product active.

#### 4. `CatalogProductChangedEvent` — publish nhưng KHÔNG CÓ LISTENER (điểm cần lưu ý)

- `backend/src/main/java/org/akira/laptopstore/catalog/event/CatalogProductChangedEvent.java`: record `(Long productId, ChangeType changeType)`, enum `UPSERT`/`STATUS_CHANGED`.
- **Được publish** bởi:
  - `ProductServiceImpl` (`publishProductChanged`, dòng ~201–205) tại create (dòng 131), update (dòng 175), status change (dòng 198), add spec (dòng 487).
  - `ProductVariantServiceImpl` (`publishProductChanged`, dòng ~188–192) tại create (dòng 114), update (dòng 167), status change (dòng 185).
- **Không có bất kỳ `@EventListener` / `@TransactionalEventListener` nào** lắng nghe event này. Grep toàn bộ `backend/src/main/java` cho `CatalogProductChangedEvent` chỉ ra file định nghĩa + 2 nơi publish; grep `@EventListener`/`@TransactionalEventListener` chỉ thấy listener cho order/mail/account, **không có cho catalog embedding**.

**=> Diễn giải (theo đúng yêu cầu "không bịa"):** Tự động index hoạt động **nhờ trigger DB V23 + worker `@Scheduled`**, không nhờ event. `CatalogProductChangedEvent` hiện là **cơ chế chết (dead code đường event)** — nó được phát ra nhưng không ai xử lý. Có thể đây là tàn dư của một thiết kế trước (đồng bộ qua Spring event) đã được thay bằng hàng đợi DB. **Cần xác minh chủ ý** nếu muốn khẳng định là "lỗi" hay "thiết kế bỏ đi có chủ đích"; về mặt hành vi, việc thiếu listener **không làm hỏng** tự động index vì trigger DB đã bao phủ.

#### 5. Cấu hình (ĐÃ CÓ)

`backend/src/main/resources/application.properties`:
- Dòng 57: `spring.ai.vectorstore.pgvector.dimensions=3072`
- Dòng 58: `spring.ai.vectorstore.pgvector.index-type=NONE`
- Dòng 59: `spring.ai.vectorstore.pgvector.initialize-schema=${PGVECTOR_INITIALIZE_SCHEMA:false}`
- Dòng 69: `app.ai.embedding.batch-size=${AI_EMBEDDING_BATCH_SIZE:20}`
- Dòng 70: `app.ai.embedding.auto-index-on-startup=${AI_EMBEDDING_AUTO_INDEX:false}` (**mặc định false**)
- `app.ai.embedding.sync-delay-ms` không khai báo tường minh → dùng default `10000` trong annotation của worker.

`EmbeddingStartupIndexer.java`: `@ConditionalOnProperty(name = "app.ai.embedding.auto-index-on-startup", havingValue = "true")`. Chỉ full-index khi khởi động nếu `AI_EMBEDDING_AUTO_INDEX=true` **và** vector store sẵn sàng **và** có product active **và** `vector_store` đang rỗng (indexedDocumentCount == 0). Mặc định không chạy.

### Q1(b) — Thông tin shop: realtime, KHÔNG index

- `ChatbotTools.getCatalogOverview()` (ChatbotTools.java) → `catalogAiQueryService.getCatalogOverview()`.
- `CatalogAiQueryServiceImpl.getCatalogOverview()` (dòng 36–39) → `productRepository.readCatalogOverview()`.
- `ProductRepository.readCatalogOverview()` (dòng ~71) là `@Query` JPQL aggregate `WHERE p.status = 'ACTIVE'`.
- **=> Số liệu tổng quan lấy trực tiếp từ bảng `products` tại thời điểm hỏi; không qua embedding.** Mô tả `@Tool` cũng ghi rõ "...từ cơ sở dữ liệu".

### Q1(c) — Đơn hàng khách: realtime tool, KHÔNG index (riêng tư)

`ChatbotTools.java`:
- `getMyOrders(...)`: lấy `currentUserId` từ `ToolContext` (`USER_ID_CONTEXT_KEY`); nếu chưa đăng nhập → trả thông báo, không truy vấn. Có đăng nhập → `orderService.getOwnOrders(currentUserId, statuses, pageable)` (giới hạn 1–10).
- `getMyOrderDetail(...)`: `orderService.getOwnOrder(currentUserId, orderId)` hoặc `getOwnOrderByCode(currentUserId, cleanCode)`.
- Cả hai đều truy vấn DB realtime theo chủ sở hữu, lọc theo userId; **không có bất kỳ thao tác `vectorStore` nào**. Đơn hàng **không được đưa vào vector store** → đảm bảo riêng tư.

---

### Q2 — Điểm SmartFit

Nguồn: `backend/src/main/java/org/akira/laptopstore/ai/service/SmartFitService.java`, `.../ai/util/SmartFitSpecs.java`, test `backend/src/test/java/org/akira/laptopstore/ai/service/SmartFitServiceTest.java`.

#### Trọng số theo ưu tiên (`recommend`, dòng 39–43) — thứ tự `(purpose, budget, memory, mobility)`
- `PERFORMANCE` → `(50, 15, 25, 10)` = **100** ✔
- `VALUE` → `(35, 40, 15, 10)` = **100** ✔
- `MOBILITY` → `(30, 20, 15, 35)` = **100** ✔

**Tất cả cộng đúng 100.** Nhưng DISCLAIMER (dòng ~29–32) ghi *"Trọng số gốc 40/25/20/15..."* — **không khớp** bất kỳ bộ nào trong code. Đây là **sai lệch tài liệu/văn bản hiển thị cho người dùng** (mục ĐÃ CÓ nhưng SAI).

#### Các thành phần `*Fit` (hàm `rank`, dòng ~90–120)
- `capacityFit(actual, target)` (dòng ~140): `min(1, actual/target)`, null→0 ⇒ nằm `[0,1]`, **cắt trên tại 1** (vượt mục tiêu không được thưởng thêm).
- `purposeFit`: tổ hợp các hệ số cộng lại tối đa = 1 cho mỗi purpose (PROGRAMMING `.4+.35+.25`; GAMING `.2+.55+.15+.1`; DESIGN `.15+.45+.25+.15`; OFFICE `.4+.4+.2`) ⇒ `[0,1]` ✔
- `budgetFit = .4 + .6*(1 - budgetRatio)` với `budgetRatio = price/budgetMax ∈ (0,1]` ⇒ `budgetFit ∈ [.4, 1)`. **Luôn ≥ 0.4**, nên không bao giờ về 0.
- `memoryFit = .65*ramFit + .35*ssdFit` ⇒ `[0,1]` ✔
- `mobilityFit`: bậc thang theo cân nặng `≤1.3→1, ≤1.6→.85, ≤1.9→.6, ≤2.3→.35, else .1`, null→0 ⇒ `[0,1]` ✔
- `score = round((purposeFit*wP + budgetFit*wB + memoryFit*wM + mobilityFit*wMob) * 10)/10` ⇒ do mỗi Fit∈[0,1] và Σw=100 ⇒ **score ∈ [0,100]**, làm tròn 1 chữ số thập phân. **Tất định.**

#### Mapping priority → weights có hợp lý theo purpose không?
- Trọng số **chỉ phụ thuộc `priority`**, KHÔNG phụ thuộc `purpose` (dòng 39–43). `purpose` chỉ ảnh hưởng `purposeFit` và mục tiêu RAM/SSD (dòng ~84–89).
- Hệ quả ví dụ người dùng nêu — **GAMING + VALUE**: weights = `(35,40,15,10)`, tức tiêu chí "giá rẻ" (budget 40%) **nặng hơn** tiêu chí mục đích chơi game (purpose 35%). Một máy gaming yếu nhưng rẻ có thể xếp trên máy gaming mạnh hơn. Đây là **lựa chọn heuristic nhất quán với ý nghĩa "VALUE"** nhưng có thể phản trực giác với người dùng chọn GAMING. **Không sai về toán**, là vấn đề thiết kế trọng số.

#### Điểm phản trực giác / cần cân nhắc (trung thực)
1. **`budgetFit` thiên vị máy đắt.** Với 2 máy đáp ứng nhu cầu như nhau, máy **rẻ hơn** có `budgetRatio` nhỏ hơn ⇒ `budgetFit` **cao hơn** — điều này đúng hướng (rẻ được điểm cao). Nhưng vì sàn `.4`, khoảng chênh lệch budget bị nén: máy dùng 100% ngân sách vẫn được 0.4, máy dùng 10% ngân sách được 0.94. Máy rẻ **không bị thiệt oan**, nhưng lợi thế giá bị làm phẳng đáng kể. (Người dùng hỏi "máy rẻ hơn nhiều có bị thiệt budget oan không" → **KHÔNG thiệt**, ngược lại được cộng, chỉ là mức cộng bị nén.)
2. **RAM/SSD vượt mục tiêu không được thưởng** (`capacityFit` cắt tại 1). Máy 64GB RAM và máy 16GB RAM (target 16) cùng `ramFit=1`. Đây là lựa chọn có chủ đích (tránh "thừa vô ích"), nhưng với người cần dư tài nguyên thì **thiệt tương đối**. Không sai, là heuristic.
3. **Ngưỡng cân nặng cứng (1.3/1.6/1.9/2.3).** Bậc thang gây "vách đá": máy 1.61 kg (0.85) vs 1.60 kg (0.85 vs cùng bậc) — biên tại đúng ngưỡng tạo nhảy bậc (1.60→.85 nhưng 1.61→.6, chênh .25 chỉ vì 10g). Có thể gây xếp hạng nhảy ở quanh ngưỡng. Hằng số hợp lý về trực giác nhưng **không nội suy mượt**.
4. **Pin KHÔNG tính điểm** — **xác nhận**: `battery` chỉ xuất hiện trong phần `tradeoffs`/`Specs` (dòng ~128–134, và trong `Specs`), **không có số hạng pin trong công thức `score`**. DISCLAIMER cũng nói rõ "Pin chỉ hiển thị...". Đánh giá: **hợp lý** vì dữ liệu pin trong danh mục là chuỗi thô ("55 Wh") không quy đổi được thành số giờ; cộng/trừ điểm pin từ Wh thô sẽ dễ gây sai lệch. Nếu muốn tính, cần chuẩn hóa dữ liệu pin trước.

#### `SmartFitSpecs` (parse)
- `ramGb`/`ssdGb`: regex thận trọng; `AMBIGUOUS_CAPACITY` loại các chuỗi "up to / tối đa / hỗ trợ / a×b" → trả null (không đoán). `ssdGb` yêu cầu có "ssd"/"nvme" và loại "hdd"/"emmc". Giới hạn RAM ≤1024GB, SSD ≤65536GB.
- `weightKg`: chỉ nhận chuỗi **thuần** "x kg"/"x g" (regex `^...$`), hợp lệ trong [0.5, 6] kg; ngoài ra null.
- `recognizedCpu`/`discreteGpu`/`appleGpu`: khớp mẫu cụ thể (Core i3/5/7/9/Ultra, Ryzen, Apple M, Snapdragon X; RTX/GTX/Radeon RX/Arc/Quadro). **Có chủ đích thận trọng** — không nhận dạng được thì coi như không có (ảnh hưởng điểm, không crash).

#### Unit test (ĐÃ CÓ nhưng không cover giá trị điểm)
`SmartFitServiceTest.java` có 3 test:
1. `rejectsIneligibleCandidatesStrictly` — loại hết hàng/ngừng bán/vượt ngân sách/thiếu RAM-SSD tối thiểu; assert weights = `(50,15,25,10)`.
2. `prioritiesChangeWeightsAndRanking` — đổi priority đổi thứ hạng (PERFORMANCE chọn máy mạnh, MOBILITY chọn máy nhẹ).
3. `deduplicatesProductKeepingBestScoringVariant` — mỗi product 1 lần, giữ biến thể điểm cao nhất.

**Không có test nào assert giá trị `score` số học cụ thể** (ví dụ "input X → score = 78.5"). ⇒ Công thức/hằng số điểm **chưa được pin xuống bằng test**; thay đổi trọng số/ngưỡng sẽ không bị test bắt lỗi (trừ khi vô tình làm đảo thứ hạng trong 3 case trên).

---

## PHẦN KẾT LUẬN & KHUYẾN NGHỊ

### Q1
- **(a) Sản phẩm: TỰ ĐỘNG** index qua **trigger Postgres V23 → `ai_catalog_embedding_jobs` → `CatalogEmbeddingSyncWorker` (@Scheduled ~10s) → pgvector**. Đường thủ công (`/index-all`, `/index-product`, `/embedding-status`) vẫn tồn tại song song.
- **(b) Thông tin shop: realtime** (`readCatalogOverview` JPQL), không index.
- **(c) Đơn hàng: realtime tool** theo userId, **không index** — đúng về riêng tư.
- **Lưu ý (CHƯA RÕ CHỦ Ý):** `CatalogProductChangedEvent` được publish ở `ProductServiceImpl`/`ProductVariantServiceImpl` nhưng **không có listener** → đường đồng bộ qua Spring event là dead code. Hành vi tự động index **không bị ảnh hưởng** (trigger DB đã bao phủ), nhưng nên **xác minh** để quyết định xóa event hay nối listener.

#### Khuyến nghị Q1 (không triển khai trong báo cáo này)
1. **Dọn dead code hoặc tài liệu hóa:** hoặc gỡ `CatalogProductChangedEvent` + các chỗ publish, hoặc thêm `@TransactionalEventListener(AFTER_COMMIT)` enqueue/synchronize nếu muốn chủ động hơn trigger DB. Tránh để lập trình viên sau hiểu nhầm event đang điều khiển index.
2. Cân nhắc giảm độ trễ cảm nhận: hiện thay đổi hiển thị trong chatbot semantic sau tối đa ~10s (poll) + thời gian gọi embedding. Nếu cần nhanh hơn, hạ `app.ai.embedding.sync-delay-ms` hoặc dùng `LISTEN/NOTIFY`. **Cần xác minh** yêu cầu thực tế trước khi đổi.
3. Ghi vào tài liệu AI (`docs/knowledge/20-nghiep-vu-ai.md` / `41-...`) rằng chỉ sản phẩm được index; shop-overview và order là realtime — để tránh hiểu nhầm về riêng tư đơn hàng.

### Q2
- **Chính xác (tất định, giải thích được, không bịa): CÓ.** Hàm thuần, Σ trọng số = 100, mọi `*Fit ∈ [0,1]`, score ∈ [0,100] làm tròn 1 chữ số. Mỗi điểm cộng/trừ đều kèm lý do văn bản (`reasons`/`tradeoffs`). Không gọi LLM nên không "bịa".
- **Tối ưu (trọng số chuẩn cho nhu cầu): KHÔNG thể khẳng định — là heuristic.** Có các điểm cần cải thiện/kiểm chứng.

#### Khuyến nghị Q2 (không triển khai)
1. **Sửa DISCLAIMER:** "40/25/20/15" không khớp code (`SmartFitService` dòng ~29). Hoặc sửa text cho đúng theo `priority`, hoặc bỏ con số gây hiểu nhầm.
2. **Thêm test giá trị điểm:** ít nhất 1–2 test assert `score` số học cho input cố định, để khóa công thức (hiện `SmartFitServiceTest` chỉ kiểm thứ hạng/lọc/khử trùng).
3. **Cân nhắc `budgetFit`:** sàn `.4` nén chênh lệch giá; nếu muốn "VALUE" phản ánh mạnh hơn, giảm sàn hoặc đổi dạng hàm — **cần xác minh** ý đồ sản phẩm.
4. **Trọng số nên theo cả `purpose`:** hiện GAMING+VALUE khiến budget (40) > purpose (35), có thể phản trực giác. Cân nhắc điều chỉnh có kiểm thử.
5. **Ngưỡng cân nặng:** cân nhắc nội suy tuyến tính thay bậc thang để tránh nhảy điểm quanh biên (1.60 vs 1.61 kg).
6. **Pin:** giữ không tính điểm là an toàn với dữ liệu hiện tại; chỉ nên cộng điểm pin **sau khi** chuẩn hóa dữ liệu pin thành đại lượng so sánh được.

---

## Lệnh build/test để kiểm chứng (tham khảo — KHÔNG chạy trong điều tra này)
- Backend là Maven (`backend/pom.xml`). Test SmartFit: `mvn -pl backend test -Dtest=SmartFitServiceTest` (cần xác minh profile/surefire của dự án).
- Lưu ý: báo cáo này read-only, **không chạy** mvn/npm theo yêu cầu brief.
