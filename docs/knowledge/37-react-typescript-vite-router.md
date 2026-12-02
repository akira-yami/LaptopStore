# 37 — React, TypeScript, Vite & React Router

Nền tảng frontend của LaptopStore. Cấu hình lấy từ `frontend/package.json`, `frontend/vite.config.ts`.

## Phiên bản (`frontend/package.json`)

- `react` **^18.3.1**, `react-dom` **^18.3.1**
- `react-router-dom` **^6.28.0**
- `vite` **^6.0.1** (Vite 6)
- `typescript` **^5.6.3**
- `@vitejs/plugin-react` **^4.3.4**
- Markdown render: `react-markdown` ^10.1.0, `remark-gfm` ^4.0.1, `remark-breaks` ^4.0.0 (dùng cho trả lời AI).

## Script build

```json
"build": "tsc -b && vite build"
```

- `tsc -b`: biên dịch/kiểm tra kiểu TypeScript trước (build project references), chặn build nếu lỗi type.
- `vite build`: bundle production.
- `dev`: `vite`; `preview`: `vite preview`.

## Cấu hình Vite (`frontend/vite.config.ts`)

```ts
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, __dirname, 'VITE_');
  const assetBaseUrl = (env.VITE_ASSET_BASE_URL || DEFAULT_ASSET_BASE_URL).replace(/\/+$/, '');
  return {
    plugins: [react()],
    define: { 'import.meta.env.VITE_ASSET_BASE_URL': JSON.stringify(assetBaseUrl) },
    resolve: { alias: { '@': path.resolve(__dirname, './src') } },
    server: {
      port: 5173,
      proxy: {
        '/api':          { target: 'http://localhost:8081', changeOrigin: true },
        '/uploads':      { target: 'http://localhost:8081', changeOrigin: true },
        '/oauth2':       { target: 'http://localhost:8081', changeOrigin: true, xfwd: true },
        '/login/oauth2': { target: 'http://localhost:8081', changeOrigin: true, xfwd: true },
      },
    },
  };
});
```

- Dev server cổng **5173**.
- Proxy `/api`, `/uploads`, `/oauth2`, `/login/oauth2` → backend `http://localhost:8081` (khớp `server.port`). Nhờ proxy, frontend gọi đường dẫn tương đối, không phụ thuộc CORS khi dev.
- Alias `@` → `frontend/src`.
- `VITE_ASSET_BASE_URL` (mặc định `https://laptopstore-media.ladux-media.workers.dev` — Cloudflare Worker media, xem `docs/knowledge/42-cloudflare-r2-media.md`) được inject vào `import.meta.env`. `.replace(/\/+$/, '')` bỏ dấu `/` cuối.

## Cấu trúc `frontend/src`

- `app/`, `App.tsx`, `main.tsx` — gốc ứng dụng và router.
- `modules/` — 12 module UI: `ai`, `auth`, `cart`, `catalog`, `dashboard`, `inventory`, `order`, `payment`, `procurement`, `promotion`, `review`, `user`.
- `components/`, `layouts/` — UI dùng chung.
- `store/` — state toàn cục.
- `hooks/`, `lib/`, `utils/`, `constants/`, `types/`.
- `services/api/` — axios client (xem `docs/knowledge/38-axios-jwt-interceptor.md`).
- `config/env.ts` — đọc biến `VITE_*` (ví dụ `apiBaseUrl = import.meta.env.VITE_API_BASE_URL || '/api/v1'`).
- `styles/`, `index.css` — Tailwind + design system (xem `docs/knowledge/39-tailwindcss.md`).
- `test/` — Vitest; e2e nằm ngoài src tại `frontend/tests/e2e` (xem `docs/knowledge/40-testing.md`).

Routing dùng `react-router-dom` 6 (data router / `<Routes>`), phân vùng route theo vai trò tương ứng backend `/me`, `/staff`, `/admin`.
