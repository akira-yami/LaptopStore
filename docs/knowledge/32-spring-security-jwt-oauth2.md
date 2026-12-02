# 32 — Spring Security, JWT & OAuth2

Cách Spring Security + JWT + Google OAuth2 được cấu hình trong LaptopStore. Nghiệp vụ auth chi tiết ở `docs/knowledge/10-nghiep-vu-auth.md`; nền kiến trúc ở `backend/docs/architecture/08-security.md`.

## Phụ thuộc

- `spring-boot-starter-security`
- `spring-boot-starter-security-oauth2-client`
- `spring-security-test` (test scope)
- JJWT **0.12.6**: `jjwt-api` (compile), `jjwt-impl` (runtime), `jjwt-jackson` (runtime) — `backend/pom.xml`.

## Các lớp chính

Thư mục `backend/src/main/java/org/akira/laptopstore/security/`:

| Lớp | Vai trò |
|-----|---------|
| `SecurityConfig.java` | Khai báo `SecurityFilterChain`, `PasswordEncoder`, gắn các handler/filter |
| `filter/JwtAuthenticationFilter.java` | Đọc Bearer token mỗi request, nạp principal |
| `jwt/JwtTokenProvider.java` | Ký/giải mã JWT bằng JJWT |
| `jwt/JwtProperties.java` | `@ConfigurationProperties(prefix = "app.jwt")` |
| `principal/CustomUserDetailsService.java` | Nạp `UserDetails` theo định danh |
| `principal/CustomUserDetails.java` | Principal mang id/role/status |
| `JwtAuthenticationEntryPoint.java` | Trả 401 khi chưa xác thực |
| `CustomAccessDeniedHandler.java` | Trả 403 khi thiếu quyền |
| `oauth2/OAuth2LoginSuccessHandler.java` | Xử lý sau khi Google trả authorization code |
| `oauth2/OAuth2LoginFailureHandler.java` | Xử lý lỗi OAuth2 |

## PasswordEncoder

`SecurityConfig.java` khai báo bean BCrypt:

```java
@Bean
public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
}
```

Được tiêm vào `auth/service/impl/AuthServiceImpl.java` (`encode`/`matches`) và các nơi băm mật khẩu khác (`config/DatabaseSeeder.java`, đổi mật khẩu ở `user` module).

## Cấu hình JWT

`JwtProperties` (`prefix = "app.jwt"`), ánh xạ từ `application.properties`:

```properties
app.jwt.secret=${JWT_SECRET:...}
app.jwt.access-token-expiration-ms=${JWT_ACCESS_EXP_MS:900000}
app.jwt.refresh-token-expiration-ms=${JWT_REFRESH_EXP_MS:604800000}
app.jwt.refresh-cookie-name=refresh_token
```

- Access token: **900000ms = 15 phút**, gửi qua header `Authorization: Bearer ...`.
- Refresh token: **604800000ms = 7 ngày**, lưu trong cookie **HttpOnly** tên `refresh_token`.
- Mỗi request nạp lại role/status của user từ DB (qua `CustomUserDetailsService`) thay vì tin tưởng hoàn toàn claim cũ — thay đổi quyền/khóa tài khoản có hiệu lực ngay.
- Rotation refresh token thực hiện dưới khóa (tránh dùng lại token cũ sau khi đã cấp token mới).

Giá trị `secret` mặc định trong file chỉ dùng cho dev; prod phải đặt biến `JWT_SECRET`.

## Cookie bảo mật theo môi trường

```properties
server.servlet.session.cookie.same-site=lax
server.servlet.session.cookie.secure=${AUTH_COOKIE_SECURE:false}
```

Prod đặt `AUTH_COOKIE_SECURE=true` để cookie chỉ gửi qua HTTPS.

## Google OAuth2 (Authorization Code)

`application.properties`:

```properties
spring.security.oauth2.client.registration.google.client-id=${GOOGLE_CLIENT_ID:disabled-google-client-id}
spring.security.oauth2.client.registration.google.client-secret=${GOOGLE_CLIENT_SECRET:...}
spring.security.oauth2.client.registration.google.scope=openid,profile,email
spring.security.oauth2.client.registration.google.authorization-grant-type=authorization_code
spring.security.oauth2.client.registration.google.redirect-uri=${GOOGLE_OAUTH_REDIRECT_URI:{baseUrl}/login/oauth2/code/{registrationId}}

app.oauth2.success-redirect=${OAUTH2_SUCCESS_REDIRECT:http://localhost:5173/auth/oauth2/success}
app.oauth2.failure-redirect=${OAUTH2_FAILURE_REDIRECT:http://localhost:5173/login?oauth2Error=true}
```

- Flow `authorization_code`, scope `openid,profile,email`.
- Sau khi Google trả code, `OAuth2LoginSuccessHandler` tạo/khớp user rồi redirect về frontend (`app.oauth2.success-redirect`). Lược đồ định danh Google lưu qua migration `V14__add_google_oauth_identity.sql` (xem `docs/knowledge/33-postgresql-flyway.md`).
- Frontend proxy các path `/oauth2`, `/login/oauth2` sang backend (`frontend/vite.config.ts`).
