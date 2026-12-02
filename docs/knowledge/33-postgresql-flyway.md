# 33 — PostgreSQL & Flyway

Cách PostgreSQL và Flyway được dùng để quản lý schema trong LaptopStore.

## Phiên bản & phụ thuộc

- `spring-boot-starter-flyway` + `flyway-database-postgresql` (`backend/pom.xml`).
- Image DB:
  - `docker-compose.yml`: `pgvector/pgvector:pg17` (PostgreSQL 17 kèm extension pgvector cho Spring AI), host port **5434**.
  - CI (`.github/workflows/ci.yml`): `postgres:17`.
- pgvector cần cho vector store của module AI (xem `docs/knowledge/41-spring-ai-deepseek-gemini-pgvector.md`).

## Cấu hình Flyway

`application.properties`:

```properties
spring.jpa.hibernate.ddl-auto=validate
spring.flyway.enabled=true
spring.flyway.locations=${FLYWAY_LOCATIONS:classpath:db/migration}
spring.flyway.ignore-migration-patterns=*:future,repeatable:missing
```

- Hibernate chỉ `validate`; toàn bộ schema do Flyway tạo.
- `docker-compose.yml` ghi đè `FLYWAY_LOCATIONS=db/migration,db/seed` để nạp cả seed repeatable khi chạy bằng Docker.

## Quy ước schema

- Tiền tệ: `NUMERIC(19,2)` (ánh xạ `BigDecimal` phía Java).
- Thời gian: `TIMESTAMPTZ` lưu UTC (ánh xạ `Instant`).
- Enum lưu dạng chuỗi (STRING), không lưu ordinal.
- Ràng buộc `CHECK`: số lượng/tiền không âm, rating trong khoảng 1..5.
- **Không sửa migration đã merge** (Golden Rule 6, `backend/AGENTS.md`); thay đổi schema luôn là một `Vxx` mới.

## Danh sách migration version (`backend/src/main/resources/db/migration/`)

28 version V1..V28, ý nghĩa suy từ tên file:

| Version | Nội dung |
|---------|----------|
| V1 | init schema |
| V2 | create catalog schema |
| V3 | align catalog entity columns |
| V4 | update product images to uploads |
| V5 | fix vnpay transaction constraints |
| V6 | normalize order packing status |
| V7 | add payment transaction unique constraints |
| V8 | scope order idempotency key to user |
| V9 | add order notes |
| V10 | create loyalty schema |
| V11 | add COD cancellation requests |
| V12 | create refund requests |
| V13 | create store credit |
| V14 | add Google OAuth identity |
| V15 | enable smart search & vector store (pgvector) |
| V16 | add usernames |
| V17 | add user avatar & email verification |
| V18 | add purpose to email verification OTPs |
| V19 | unify refund & order hold |
| V20 | add COD collection & review moderation audit |
| V21 | add discount price to product variants |
| V22 | allow cancellation store credit |
| V23 | queue catalog embedding changes |
| V24 | populate brand logos |
| V25 | create product media |
| V26 | add featured coupons |
| V27 | track R2 product media |
| V28 | enforce one default address per user |

## Seed repeatable (`backend/src/main/resources/db/seed/`)

Script `R__` chạy lại khi checksum đổi:

- `R__seed_demo_catalog.sql`
- `R__seed_product_gallery.sql`
- `R__seed_product_story.sql`
- `R__seed_verified_laptop_catalog.sql`

## Tài liệu kèm theo

- `backend/src/main/resources/db/migration/README.md`
- `backend/src/main/resources/db/seed/README.md`
