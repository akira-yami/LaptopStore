# 30 — Spring Boot Web MVC

Tài liệu công nghệ: cách Spring Boot Web MVC được dùng cụ thể trong LaptopStore. Không phải tutorial chung.

## Phiên bản & phụ thuộc

- Parent POM: `spring-boot-starter-parent` phiên bản **4.1.1** (`backend/pom.xml`).
- Starter web: `spring-boot-starter-webmvc` (không dùng `-web` cũ; đây là starter tên mới của Spring Boot 4).
- OpenAPI UI: `springdoc-openapi-starter-webmvc-ui` phiên bản **3.2.0** (`backend/pom.xml`).

> Lưu ý chênh lệch toolchain (không tự sửa): `backend/pom.xml` đặt `<java.version>21</java.version>`, trong khi `backend/Dockerfile` và `.github/workflows/ci.yml` dùng Java 25.

## Điểm khởi động

`backend/src/main/java/org/akira/laptopstore/LaptopStoreApplication.java`:

```java
@SpringBootApplication
@EnableScheduling
public class LaptopStoreApplication {
    public static void main(String[] args) {
        SpringApplication.run(LaptopStoreApplication.class, args);
    }
}
```

- `@EnableScheduling` được bật ở lớp gốc để phục vụ các job theo lịch (ví dụ kiểm tra đơn hết hạn `app.order.expire-check-interval-ms`, mặc định 60000ms trong `application.properties`).
- Base package `org.akira.laptopstore`, tổ chức feature-first theo 16 module.

## Quy ước REST

Chi tiết đầy đủ ở `docs/knowledge/00-kien-truc-tong-the.md` và tài liệu nền `backend/docs/architecture/07-api-contracts.md`. Tóm tắt phần công nghệ:

- Tiền tố chung: `/api/v1`.
- Phân vùng theo vai trò: `/me` (principal hiện tại), `/staff` (STAFF + ADMIN), `/admin` (chỉ ADMIN).
- Controller trả DTO trực tiếp (record/response DTO), không trả entity JPA.
- Danh sách trả `org.akira.laptopstore.common.dto.PageResponse<T>`: trang bắt đầu từ 0, `size` mặc định 20, tối đa 100, `sort` theo whitelist.
- Controller **không** gọi repository trực tiếp (Golden Rule 5 — xem `backend/AGENTS.md`); giao dịch đặt ở service/use case. Quy tắc này được ArchUnit ép buộc (xem `docs/knowledge/35-archunit.md`).

## Cổng API / Swagger

Cấu hình trong `backend/src/main/resources/application.properties`:

```properties
app.swagger.enabled=${SWAGGER_ENABLED:true}
springdoc.api-docs.enabled=${SWAGGER_ENABLED:true}
springdoc.swagger-ui.enabled=${SWAGGER_ENABLED:true}
springdoc.swagger-ui.path=/swagger-ui.html
```

- UI tại `/swagger-ui.html`, spec JSON tại `/v3/api-docs` (đường dẫn mặc định của springdoc).
- Cả api-docs lẫn UI bật/tắt chung qua biến môi trường `SWAGGER_ENABLED` (mặc định `true`). Đặt `SWAGGER_ENABLED=false` để tắt tài liệu API trên môi trường prod nếu cần.

## Server

```properties
server.address=0.0.0.0
server.port=${PORT:8081}
server.forward-headers-strategy=framework
```

- Port mặc định 8081 (khớp proxy frontend `vite.config.ts` và `vnpay.ipn-url`).
- `forward-headers-strategy=framework` để xử lý đúng `X-Forwarded-*` sau reverse proxy (Caddy/Railway — xem `docs/knowledge/01-deployment-va-van-hanh.md`).
