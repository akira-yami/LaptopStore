# 31 — Spring Data JPA

Cách Spring Data JPA được dùng trong LaptopStore, kèm các ràng buộc kiến trúc riêng của dự án.

## Phụ thuộc

- `spring-boot-starter-data-jpa` (`backend/pom.xml`), quản lý version qua parent Spring Boot 4.1.1.
- Driver `org.postgresql:postgresql` (scope runtime).

## Hibernate chỉ validate, schema do Flyway

`backend/src/main/resources/application.properties`:

```properties
spring.jpa.hibernate.ddl-auto=validate
spring.jpa.show-sql=${SPRING_JPA_SHOW_SQL:false}
spring.jpa.properties.hibernate.format_sql=false
```

- `ddl-auto=validate`: Hibernate **không** tạo/sửa bảng, chỉ xác thực mapping entity khớp schema. Toàn bộ schema do Flyway quản lý (`db/migration/V1..V28`, xem `docs/knowledge/33-postgresql-flyway.md`).
- Hệ quả: mỗi entity mới/cột mới bắt buộc đi kèm một migration mới, nếu không ứng dụng sẽ fail khi khởi động do validate lỗi.

## Ràng buộc quan hệ JPA theo module (Golden Rules)

Nguồn: `backend/AGENTS.md`. Đây là điểm khác biệt quan trọng so với dự án JPA thông thường:

1. **Quan hệ JPA chỉ trong cùng module** (Golden Rule 3). Dù DB có khóa ngoại giữa bảng của hai module, phía Java **không** dùng `@ManyToOne`/`@OneToMany` trỏ sang entity module khác.
2. **Cross-module chỉ giữ ID** (Golden Rule 2 & 3). Ví dụ:
   - `inventory` lưu `variantId` (một trường ID) thay vì `@ManyToOne` tới `ProductVariant` của `catalog`.
   - `order` snapshot thông tin sản phẩm vào `OrderItem` thay vì tham chiếu live sang entity `catalog`.
3. **Không gọi repository/entity của module khác** (Golden Rule 2); giao tiếp qua service/DTO contract. Ví dụ: `cart`/`order` đọc biến thể qua DTO `CartVariantSnapshot` (`catalog/dto/response/CartVariantSnapshot.java`); `payment` phối hợp với `order` qua các contract service `OrderQueryService`, `OrderPaymentService`, `OrderRefundService` và DTO `RefundEligibility` (`order/dto/RefundEligibility.java`) — không có một "snapshot" record đơn lẻ cho order→payment.

Các ràng buộc 1–3 được ArchUnit ép buộc: test `modulesMustNotImportPersistenceTypesFromOtherModules` cấm import `*.entity..` và `*.repository..` của module khác (trừ enum). Xem `docs/knowledge/35-archunit.md`.

## Owner của tồn kho

Golden Rule 4: tồn kho đặt ở cột `product_variants.quantity`. **Chỉ** module `inventory` được phép đổi `quantity`, và phải ghi bảng `stock_movements` **trong cùng transaction**. `catalog` không tự đổi `quantity`.

## Khóa bi quan khi checkout

Khi đặt hàng, luồng khóa để tránh race/deadlock: khóa cart → khóa các `product_variants` theo **thứ tự ID tăng dần** → khóa coupon (pessimistic lock). Thứ tự khóa cố định này ngăn deadlock giữa các giao dịch checkout đồng thời. Chi tiết nghiệp vụ ở `docs/knowledge/14-nghiep-vu-order.md`.

## Vị trí repository

Mỗi module có repository riêng tại `backend/src/main/java/org/akira/laptopstore/<module>/repository/*.java`, ví dụ:

- `catalog/repository/ProductMediaRepository.java`
- Các repository khác theo cùng pattern `<module>/repository/`.

Repository chỉ được gọi từ service/use case trong cùng module, không từ controller (Golden Rule 5) và không từ module khác (Golden Rule 2).
