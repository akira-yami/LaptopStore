# 10 — Nghiệp vụ: Xác thực (module `auth/`)

> Nguồn: `backend/src/main/java/org/akira/laptopstore/auth/`, tham chiếu `backend/docs/architecture/06-business-flows.md`, SD-05, SD-06.

## 1. Trách nhiệm module

Module `auth/` chịu trách nhiệm **cấp và thu hồi phiên đăng nhập**: đăng ký tài khoản mới, đăng nhập bằng username/password, xoay (rotate) refresh token, đăng xuất, và xử lý đăng nhập Google OAuth2. Module này **không sở hữu dữ liệu người dùng** — nó mượn `user/` qua contract `UserCredentialService` để tạo/tra cứu credential, và mượn `security/` để sinh JWT (`JwtTokenProvider`) và so khớp mật khẩu (`PasswordEncoder`). Dữ liệu duy nhất `auth/` sở hữu là **refresh token** (bảng `refresh_tokens`).

## 2. Entity & bảng

| Entity | Bảng | Cột then chốt |
|--------|------|---------------|
| `RefreshToken` (`auth/entity/RefreshToken.java`) | `refresh_tokens` | `token_hash` (UNIQUE, lưu SHA-256 hex của token thô — không lưu token gốc), `family_id` (UUID, nhóm các token cùng một chuỗi xoay), `expires_at`, `used_at`, `revoked_at`, `user_id` (chỉ giữ ID — không FK JPA sang `user/`), `created_at` |

Token thô (raw) **không bao giờ lưu DB**; chỉ lưu bản băm SHA-256 (`hashToken()` trong `RefreshTokenServiceImpl`). Token thô được sinh bằng `SecureRandom` 32 byte, Base64 URL không padding.

## 3. API chính

Controller `auth/controller/AuthController.java`, prefix `/api/v1/auth`:

| Method + path | Mô tả | Mã trả về |
|---------------|-------|-----------|
| `POST /api/v1/auth/register` | Đăng ký, body `RegisterRequest` | `201 CREATED` + `AuthResponse` |
| `POST /api/v1/auth/login` | Đăng nhập, body `LoginRequest` | `200` + `AuthResponse` |
| `POST /api/v1/auth/refresh` | Xoay token (đọc refresh cookie) | `200` + `RefreshTokenResponse` |
| `POST /api/v1/auth/logout` | Thu hồi token + xóa cookie | `204 No Content` |

- **Access token** trả trong body (`AuthResponse.accessToken` / `RefreshTokenResponse.accessToken`).
- **Refresh token** đặt trong cookie HttpOnly (`setRefreshTokenCookie`): `httpOnly=true`, `sameSite=Lax`, `path=/api/v1/auth`, `secure` theo biến môi trường `AUTH_COOKIE_SECURE` (mặc định `false`). Tên cookie và thời hạn lấy từ `JwtProperties` (`getRefreshCookieName()`, `getRefreshTokenExpirationMs()`).

## 4. Luồng nghiệp vụ

### Đăng ký (`AuthServiceImpl.register`)
1. Băm mật khẩu bằng `PasswordEncoder.encode`.
2. Gọi contract `userCredentialService.createUser(username, encodedPassword, fullName, phone, Set.of("ROLE_USER"))` — chỉ gán `ROLE_USER` qua đường đăng ký.
3. Sinh access token (`jwtTokenProvider.generateAccessToken`) + refresh token (`refreshTokenService.createRefreshToken`).
4. Phát `UserRegisteredEvent` (userId, email, fullName, thời điểm) để `mail/` gửi email chào mừng theo cơ chế AFTER_COMMIT.

### Đăng nhập (`AuthServiceImpl.login`)
1. Tìm credential theo username; không thấy → `401 INVALID_CREDENTIALS`.
2. Trạng thái ≠ `ACTIVE` → `403 ACCOUNT_INACTIVE`.
3. Mật khẩu sai → `401 INVALID_CREDENTIALS` (cùng message với bước 1 để không lộ username tồn tại hay không).
4. Sinh access + refresh token.

### Refresh token rotation (`RefreshTokenServiceImpl.rotateRefreshToken`) — SD-06
1. Băm token thô, tra `findByTokenHash`; không thấy → `401 INVALID_TOKEN`.
2. Nếu `revoked_at != null` → `401 REVOKED_TOKEN`.
3. Nếu `used_at != null` → **phát hiện tái sử dụng token** (token reuse attack): gọi `revokeFamily(familyId, now)` thu hồi **toàn bộ family**, trả `401 TOKEN_REUSE_DETECTED`.
4. Nếu hết hạn → đặt `revoked_at`, trả `401 TOKEN_EXPIRED`.
5. Hợp lệ: đánh dấu `used_at` cho token cũ, phát token mới **cùng `family_id`** (one-time use + rotation), trả token mới.

### Đăng xuất (`AuthServiceImpl.logout`)
Băm token và đặt `revoked_at` nếu tồn tại (`revokeRefreshToken`); xóa cookie.

## 5. Bất biến & ràng buộc

- `token_hash` UNIQUE; raw token không lưu DB (chỉ SHA-256).
- Mỗi refresh token dùng một lần: xoay thì token cũ bị đánh dấu `used_at`, tái dùng → thu hồi cả family.
- Username lưu lowercase, dài 3–40 ký tự (ràng buộc thực thi phía `user/` khi `createUser`).
- Đăng ký chỉ cấp `ROLE_USER`; không thể tự gán quyền cao hơn qua API đăng ký.
- Trùng username khi đăng ký → `409 DUPLICATE_RESOURCE` (do `user/` ném khi `createUser`).
- Sai thông tin đăng nhập → `401 INVALID_CREDENTIALS`.

## 6. Tích hợp cross-module

- **auth → user**: qua `UserCredentialService` (`createUser`, `findByUsername`, `findById`) trả DTO `UserCredentialDto`. Không truy cập repository/entity `User` trực tiếp (Golden Rule #2).
- **auth → security**: `JwtTokenProvider.generateAccessToken`, `PasswordEncoder`, `CustomUserDetails` (principal). OAuth2 Google xử lý qua `auth/security/OAuth2SuccessHandler` + `OAuth2FailureHandler` và `GoogleOAuth2AuthService`.
- **auth → mail** (gián tiếp): phát `UserRegisteredEvent`; listener trong `mail/` nghe theo AFTER_COMMIT.
