# 39 — Tailwind CSS

Cách Tailwind được cấu hình và dùng trong frontend LaptopStore.

## Phiên bản (`frontend/package.json`)

- `tailwindcss` **^3.4.19** (Tailwind 3, dùng config JS + PostCSS — chưa phải cơ chế Tailwind 4).
- `postcss` **^8.5.32**
- `autoprefixer` **^10.6.2**

## File cấu hình (đường dẫn thật)

- `frontend/tailwind.config.js`
- `frontend/postcss.config.js`

(Cả hai là `.js`, không phải `.ts`/`.cjs`.)

### `postcss.config.js`

```js
export default {
  plugins: {
    tailwindcss: {},
    autoprefixer: {},
  },
}
```

Tailwind chạy như plugin PostCSS; Vite áp dụng PostCSS tự động cho CSS được import nên không cần cấu hình thêm trong `vite.config.ts`.

### `tailwind.config.js`

```js
/** @type {import('tailwindcss').Config} */
export default {
  content: ["./index.html", "./src/**/*.{js,ts,jsx,tsx}"],
  theme: {
    extend: {
      colors: {
        primary: { DEFAULT: '#C74615', dark: '#A7370F', light: '#FFF2E9', soft: '#FFF2E9', accent: '#F47637' },
        ink:     { DEFAULT: '#202126', lighter: '#62656D' },
        surface: { DEFAULT: '#FFFFFF', gray: '#F6F7F9', border: '#E7E8EB' },
        success: { DEFAULT: '#157450', soft: '#E9F6EF' },
        danger:  { DEFAULT: '#B63838', soft: '#FFF0F0' },
        info:    { DEFAULT: '#2E61AD', soft: '#EDF3FC' },
      },
      fontFamily: { sans: ['"Be Vietnam Pro"', 'Arial', 'sans-serif'] },
      boxShadow: { card: '0 12px 28px #2021260c', primary: '0 4px 14px #c7461520' },
    },
  },
  plugins: [],
}
```

- `content` quét `index.html` và mọi file `.js/.ts/.jsx/.tsx` trong `src` để tree-shake class không dùng.
- Bảng màu mở rộng là design token lấy từ `design/html/app.css` (bản HTML đã QA) — ví dụ `primary` (#C74615, cam thương hiệu), `ink`, `surface`. Dùng qua class như `bg-primary`, `text-ink-lighter`, `border-surface-border`.
- Font mặc định "Be Vietnam Pro".
- `shadow-card`, `shadow-primary` tùy biến.
- `plugins: []` — không dùng plugin Tailwind ngoài.

## Directive `@tailwind` (`frontend/src/index.css`)

```css
@tailwind base;        /* dòng 1 */
/* ... biến CSS :root của design system, ~1600 dòng ... */
@tailwind components;  /* dòng 1635 */
@tailwind utilities;   /* dòng 1636 */
```

Thứ tự đặc biệt: khối design system (biến `:root` chuyển từ `design/html/app.css`) nằm **giữa** `@tailwind base` và `@tailwind components`. Comment trong file giải thích: đặt vậy để ghi đè preflight nhưng utility Tailwind vẫn ưu tiên cao hơn.

## Quy ước styling

- Styling chủ yếu bằng utility class Tailwind trực tiếp trên JSX trong `frontend/src/components/` và `frontend/src/modules/*`.
- Màu/khoảng cách lấy từ token trong config, hạn chế giá trị tùy ý (arbitrary value) để giữ nhất quán hệ thiết kế.
