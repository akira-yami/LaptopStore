# 11 — Nghiệp vụ: Người dùng & phân quyền (module `user/`)

> Nguồn: `backend/src/main/java/org/akira/laptopstore/user/`.

## 1. Trách nhiệm module

Module `user/` **sở hữu danh tính người dùng, vai trò (role), địa chỉ, ảnh đại diện, và xác thực email/đổi mật khẩu bằng OTP**. Đây là module nền cung cấp contract cho `auth/` (tạo/tra credential) và cho các module khác cần hồ sơ công khai (`getPublicProfiles`). Quản trị viên quản lý tài khoản qua `AdminUserController`.

## 2. Entity & bảng

| Entity | Bảng | Ghi chú |
|--------|------|---------|
| `User` (`user/entity/User.java`) | `users` | username (lowercase 3–40 ký tự — V16), email, `password_hash`, `status` (ACTIVE/LOCKED/SUSPENDED), `token_version`, `avatar_url` |
| `Role` (`user/entity/Role.java`) | `roles` + bảng nối `user_roles` | ROLE_USER / ROLE_STAFF / ROLE_ADMIN |
| `Address` (`user/entity/Address.java`) | `addresses` | một `default` address / user (V28) |
| `UserAvatar` (`user/entity/UserAvatar.java`) | `user_avatars` | lưu `content` (byte) + `content_type` (V17) |
| `EmailVerificationOtp` (`user/entity/EmailVerificationOtp.java`) | — | OTP xác minh email / đổi mật khẩu (V17) |
| `EmailVerificationPurpose` (enum) | — | mục đích OTP |

Quan hệ `User`–`Role` là JPA nội module (`@ManyToMany` qua `user_roles`). Cross-module chỉ giữ ID (Golden Rule #3).

## 3. API chính

### `UserController` — prefix `/api/v1/me` (principal hiện tại)
`GET /` hồ sơ; `PATCH /` cập nhật hồ sơ; `POST /avatar` (multipart); OTP email: `POST /email/send-otp`, `POST /email/verify-otp`; đổi mật khẩu: `POST /password/send-otp`, `POST /password`; địa chỉ: `GET|POST /addresses`, `GET|PATCH|DELETE /addresses/{id}`.

### `AdminUserController` — prefix `/api/v1/admin/users`, `@PreAuthorize("hasRole('ADMIN')")`
- `GET /admin/users` → `PageResponse<UserProfileResponse>`, lọc theo `keyword`, `status`, `role` (page 0, size mặc định 20, max 100).
- `PATCH /admin/users/{id}/status` — đổi trạng thái tài khoản.
- `PATCH /admin/users/{id}/roles` — phân quyền.

### `UserAvatarController` — prefix `/api/v1/users`
- `GET /users/{userId}/avatar` → trả byte ảnh (public, cache 7 ngày).

## 4. Luồng nghiệp vụ

- **Cập nhật hồ sơ** (`updateProfile`): chuẩn hóa + xác thực số điện thoại Việt Nam (`common.validation.VietnamPhoneValidator`).
- **Upload avatar** (`uploadAvatar`): giới hạn 2 MB, ≤16 triệu pixel, chỉ JPEG/PNG/WebP; lưu vào `user_avatars`; cập nhật `avatar_url` có tham số version để bẻ cache.
- **Phân quyền** (`updateUserRoles`) và **đổi trạng thái** (`updateUserStatus`): đều đi qua `authorizeTargetManagement` rồi tăng `token_version` để **vô hiệu hóa token cũ ngay lập tức**.

## 5. Bất biến & ràng buộc

- **Hệ thống cấp bậc vai trò** (`ROLE_HIERARCHY`): USER=1, STAFF=2, ADMIN=3.
- `authorizeTargetManagement`: không được tự thao tác với chính mình (`403 FORBIDDEN_ROLE_OPERATION`); actor phải có rank **cao hơn hẳn** target (`actorMaxRank <= 0 || targetMaxRank >= actorMaxRank` → `403`).
- `normalizeAndValidateRequestedRoles`: chỉ gán vai trò có `rank < actorMaxRank`; gán ngang/cao hơn → `403 FORBIDDEN_ROLE_OPERATION`. Do đó **không thể gán ROLE_ADMIN qua API** (không actor nào có rank > 3).
- Một địa chỉ mặc định / user (V28).
- Trạng thái hợp lệ: `ACTIVE`, `LOCKED`, `SUSPENDED`.

## 6. Tích hợp cross-module

- **user → (các module)**: cung cấp contract `UserCredentialService` (cho `auth/`) và `UserService.getPublicProfiles(Collection<Long>)` → `Map<Long, PublicUserProfile>` (cho `inventory/`, `review/`... hiển thị tên người thao tác/mua).
- Phát/nghe event: email OTP và mật khẩu gửi qua `mail/` (listener AFTER_COMMIT).
- Không module nào gọi repository/entity `User` trực tiếp — chỉ qua service/DTO (Golden Rule #2).
