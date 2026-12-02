# 42 — Cloudflare R2 & Media

Lưu trữ ảnh sản phẩm/brand trên Cloudflare R2 (tương thích S3) và phân phối qua Cloudflare Worker.

## Phụ thuộc (`backend/pom.xml`)

AWS SDK S3 **2.59.15** (property `aws-sdk.version`), cấu hình gọn:

- `software.amazon.awssdk:s3` — **loại** `apache-client` và `netty-nio-client` (exclusion).
- `software.amazon.awssdk:url-connection-client` — dùng HTTP client dựa trên `HttpURLConnection` thay cho Apache/Netty, nhẹ hơn.

Xác nhận trong code: `R2CatalogMediaStorage.java` import `UrlConnectionHttpClient` và gắn `.httpClientBuilder(UrlConnectionHttpClient.builder().connectionTimeout(Duration.ofSeconds(3)))`.

## Cấu hình (`application.properties`)

```properties
app.media-base-url=${MEDIA_BASE_URL:https://laptopstore-media.ladux-media.workers.dev}
app.media.r2.enabled=${MEDIA_R2_ENABLED:false}
app.media.r2.endpoint=${MEDIA_R2_ENDPOINT:}
app.media.r2.bucket=${MEDIA_R2_BUCKET:laptopstore-products}
app.media.r2.access-key-id=${MEDIA_R2_ACCESS_KEY_ID:}
app.media.r2.secret-access-key=${MEDIA_R2_SECRET_ACCESS_KEY:}
spring.servlet.multipart.max-file-size=5MB
spring.servlet.multipart.max-request-size=16MB
```

- `MEDIA_R2_ENABLED=false` mặc định — bật R2 khi đã cấu hình endpoint/bucket/key. Đặt lại `false` để rollback về luồng cũ.
- Multipart: mỗi file tối đa **5MB**, mỗi request tối đa **16MB**.
- `app.media-base-url` là base URL public (Cloudflare Worker) để trả cho client; frontend dùng `VITE_ASSET_BASE_URL` cùng giá trị mặc định (xem `docs/knowledge/37-react-typescript-vite-router.md`).

## Lớp & entity

- Lưu trữ: `catalog/service/impl/R2CatalogMediaStorage.java`.
- Dịch vụ media: `catalog/service/ProductMediaService.java` + `impl/ProductMediaServiceImpl.java`.
- Controller: `catalog/controller/ProductMediaController.java`, `LegacyProductMediaController.java` (tương thích URL cũ).
- Entity: `catalog/entity/ProductMedia.java`; repository `catalog/repository/ProductMediaRepository.java`.

## Object key

`ProductMediaServiceImpl.java` sinh key theo tiền tố:

- Ảnh sản phẩm: `uploads/products/<productId>/...` (dòng 99, `attach(url, "uploads/products/" + productId)`).
- Logo brand: `images/brands/<brandId>/...` (dòng 105).

Tên file dạng `<uuid>.<ext>` để tránh trùng (UUID random).

## Migration

- `V25__create_product_media.sql` — bảng `product_media`.
- `V27__track_r2_product_media.sql` — theo dõi media đã đẩy lên R2.

## Cloudflare Worker

Thư mục `cloudflare/`:

- `media-worker.mjs` — Worker phục vụ/proxy media từ R2 ra CDN.
- `media-worker.config.json` — cấu hình Worker.

## Vận hành

Xem `DEPLOY_RAILWAY.md` phần Cloudflare media: bảng biến môi trường R2, dọn draft (media chưa gắn) sau 7 ngày, và rollback bằng `MEDIA_R2_ENABLED=false`.
