# Kiểm thử LaptopStore và Ladux

Các lệnh dưới đây dùng PowerShell từ thư mục gốc của repo. Chạy backend Docker Compose với `APP_PORT=8081` và dữ liệu danh mục có ít nhất một sản phẩm đang hiển thị. Riêng bộ Playwright dùng dữ liệu mô phỏng có thể chạy độc lập với backend.

## Playwright

```powershell
Set-Location frontend
npm ci
npx playwright install chromium --only-shell
npm run test:e2e
npm run test:e2e:live
```

Hai lệnh kiểm thử tự khởi động Vite trên `127.0.0.1:5173` nếu cần. Nếu Vite đang chạy sẵn ở `http://localhost:5173`, đặt `$env:E2E_BASE_URL = 'http://localhost:5173'` trong PowerShell đang chạy kiểm thử. Bộ `live` lấy số mẫu đang hiển thị từ API danh mục, hỏi Ladux qua Chromium và kiểm tra quyền tra đơn của khách chưa đăng nhập. Báo cáo nằm trong `frontend/playwright-report` và `quality-artifacts/playwright-live/report`.

## Spring AI evaluators

```powershell
$env:LADUX_LIVE_EVAL = 'true'
Set-Location backend
.\mvnw.cmd '-Dtest=LaduxEvaluationTest' test
```

Cấp `DEEPSEEK_API_KEY` cho tiến trình Maven qua môi trường hiện tại. Bài đánh giá mức độ liên quan dùng DeepSeek qua Spring AI, mặc định là `deepseek-flash`. Có thể chọn model bằng `LADUX_EVAL_MODEL`. Hai bài đối chiếu trực tiếp kiểm tra số mẫu hiện tại và yêu cầu đăng nhập khi tra đơn. Maven ghi kết quả vào `backend/target/surefire-reports`.

## k6

```powershell
New-Item -ItemType Directory -Force -Path quality-artifacts/k6 | Out-Null
k6 run --summary-export quality-artifacts/k6/catalog-summary.json quality/catalog-smoke.k6.js
```

Kịch bản chạy 5 người dùng ảo trong 20 giây trên backend local. Ngưỡng gồm p95 dưới 600 ms, tỷ lệ lỗi HTTP dưới 1% và tỷ lệ kiểm tra đạt trên 99%. Giữ danh mục ổn định trong lượt đo để số mẫu ở mỗi vòng so được với giá trị lúc bắt đầu.

## OWASP ZAP

```powershell
Push-Location frontend
npm run build
Pop-Location
.\quality\run-zap.ps1
```

Runner dùng network `backend_app-network` của Docker Compose, phục vụ bản build bằng Caddy nội bộ và gửi 5 yêu cầu GET tới các trang và API công khai đã khai báo. ZAP chạy các luật thụ động và tạo báo cáo HTML cùng JSON trong `quality-artifacts/zap`. Phát hiện từ mức thấp sẽ làm tiến trình trả mã khác 0, kể cả khi cả hai báo cáo được tạo thành công.
