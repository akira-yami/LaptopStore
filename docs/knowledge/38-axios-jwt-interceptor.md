# 38 — Axios & JWT Interceptor

Cách frontend gọi API và tự làm mới token, dựa trên hai file thật:

- `frontend/src/services/api/apiClient.ts` (client chính, có xử lý refresh)
- `frontend/src/services/api/axiosClient.ts` (client đọc catalog công khai)

## Phiên bản

`axios` **^1.21.0** (`frontend/package.json`).

## `apiClient.ts`

### Khởi tạo

```ts
export const apiClient = axios.create({
  baseURL: env.apiBaseUrl,              // mặc định '/api/v1'
  headers: { 'Content-Type': 'application/json' },
  withCredentials: true,                // để gửi/nhận cookie refresh_token (HttpOnly)
});
```

`withCredentials: true` là điều kiện để cookie `refresh_token` HttpOnly đi theo request refresh (xem backend `docs/knowledge/32-spring-security-jwt-oauth2.md`).

### Token trong bộ nhớ (không localStorage)

Access token giữ trong biến module `inMemoryAccessToken`, truy cập qua `setAccessToken(token)` / `getAccessToken()`. Không lưu localStorage → giảm rủi ro XSS đánh cắp token.

### Request interceptor

- Gọi `stripDuplicatedPrefix(config.url)`: vì `baseURL` đã là `/api/v1`, một số module lỡ gọi `'/api/v1/...'` sẽ thành `/api/v1/api/v1/...` (404). Hàm này cắt tiền tố `/api/v1` lặp (`API_PREFIX = '/api/v1'`).
- Nếu có `inMemoryAccessToken`, gắn header `Authorization: Bearer <token>`.

### Response interceptor — tự refresh khi 401

Khi response lỗi `401` và request **chưa** retry (`_retry`), không phải `/auth/login` hay `/auth/refresh`:

1. Nếu đang có một lần refresh chạy (`isRefreshing`), request mới được đẩy vào `failedQueue` và chờ; sau khi có token mới thì retry với token đó.
2. Lần đầu: đặt `_retry = true`, `isRefreshing = true`, gọi:
   ```ts
   axios.post<{ accessToken: string }>(`${env.apiBaseUrl}/auth/refresh`, {}, { withCredentials: true })
   ```
   (dùng instance `axios` gốc, không qua `apiClient`, để tránh vòng lặp interceptor).
3. Thành công: `setAccessToken(newAccessToken)`, gắn lại header, `processQueue(null, token)` để giải phóng hàng đợi, rồi retry request gốc bằng `apiClient(originalRequest)`.
4. Thất bại: `processQueue(error, null)`, `setAccessToken(null)`, phát sự kiện `window.dispatchEvent(new Event('auth:unauthorized'))` để lớp trên điều hướng về đăng nhập.
5. `finally`: `isRefreshing = false`.

Cơ chế `failedQueue` + cờ `isRefreshing` đảm bảo **chỉ một** lần gọi `/auth/refresh` dù nhiều request cùng gặp 401 đồng thời. Điều này ăn khớp với rotation refresh token phía backend (một refresh dưới khóa cấp access token mới).

## `axiosClient.ts`

Client cho API catalog công khai:

```ts
const axiosClient = axios.create({
  baseURL: env.apiBaseUrl,
  headers: { 'Content-Type': 'application/json' },
  withCredentials: true,
});
```

- Request interceptor: gắn `Authorization: Bearer <token>` nếu có, lấy token từ `getAccessToken()` của `apiClient` (dùng chung token trong bộ nhớ, không tự lưu).
- Response interceptor: **trả thẳng `response.data`** (khác `apiClient` giữ nguyên `response`), tiện cho các màn hình đọc catalog.
- `axiosClient` **không** tự refresh khi 401 (đó là trách nhiệm của `apiClient`). Dùng cùng `baseURL` tương đối để đi qua Vite proxy, không phụ thuộc CORS/host cứng.
