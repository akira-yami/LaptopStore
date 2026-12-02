# 34 — MapStruct & Lombok

Cách MapStruct và Lombok phối hợp để sinh mapper entity ↔ DTO trong LaptopStore.

## Phiên bản & phụ thuộc

`backend/pom.xml`:

- `org.mapstruct:mapstruct` **1.5.5.Final** (dependency).
- `org.projectlombok:lombok` (optional).
- Annotation processor path (trong `maven-compiler-plugin`):
  - `org.projectlombok:lombok`
  - `org.mapstruct:mapstruct-processor` **1.5.5.Final**
  - `org.projectlombok:lombok-mapstruct-binding` **0.2.0**

## Cấu hình annotation processor

Trong `maven-compiler-plugin`:

```xml
<configuration>
    <proc>full</proc>
    <annotationProcessorPaths>
        <path>
            <groupId>org.projectlombok</groupId>
            <artifactId>lombok</artifactId>
        </path>
        <path>
            <groupId>org.mapstruct</groupId>
            <artifactId>mapstruct-processor</artifactId>
            <version>1.5.5.Final</version>
        </path>
        <path>
            <groupId>org.projectlombok</groupId>
            <artifactId>lombok-mapstruct-binding</artifactId>
            <version>0.2.0</version>
        </path>
    </annotationProcessorPaths>
</configuration>
```

## Vì sao cần `lombok-mapstruct-binding`

Lombok và MapStruct đều là annotation processor chạy trong cùng vòng biên dịch. MapStruct sinh code ánh xạ bằng cách đọc getter/setter của POJO, nhưng các accessor đó do Lombok (`@Getter`/`@Setter`/`@Builder`) sinh ra — nếu không có cầu nối, MapStruct có thể biên dịch trước khi Lombok sinh xong accessor và báo "không tìm thấy property". `lombok-mapstruct-binding` 0.2.0 điều phối thứ tự để MapStruct thấy được các thuộc tính Lombok sinh.

## Plugin Kotlin Lombok

`pom.xml` cũng khai báo `kotlin-maven-lombok` trong `kotlin-maven-plugin` (compilerPlugin `lombok`), để trình biên dịch Kotlin hiểu được accessor Lombok trên các class Java trong dự án hỗn hợp Java/Kotlin.

## Các mapper trong dự án

Mỗi module đặt mapper tại `<module>/mapper/` (riêng payment đặt ở gốc module):

- `cart/mapper/CartMapper.java`
- `order/mapper/OrderMapper.java`
- `catalog/mapper/ProductMapper.java`, `catalog/mapper/BrandMapper.java`, `catalog/mapper/CategoryMapper.java`
- `procurement/mapper/PurchaseOrderMapper.java`, `procurement/mapper/SupplierMapper.java`
- `ai/mapper/ProductDocumentMapper.java`
- `payment/PaymentMapper.java`

Mapper nhận entity (trong cùng module) và trả DTO/record để controller trả về — giữ đúng quy ước "controller trả DTO, không trả entity" (xem `docs/knowledge/30-spring-boot-web-mvc.md`).
