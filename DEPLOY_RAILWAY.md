# LaptopStore deployment on Railway

## Services

- **web**: React SPA built with Node.js and served by Caddy on port 8080.
- **api**: Spring Boot API built using `backend/Dockerfile`, running on port 8081.
- **Postgres**: persistent PostgreSQL service, not publicly exposed.
- **Public media** is stored in the private R2 bucket `laptopstore-products` and served by the Cloudflare Worker `laptopstore-media`.

## Networking

Caddy proxies `/api/v1`, `/oauth2`, `/login/oauth2` and legacy `/uploads` URLs to `BACKEND_UPSTREAM` over Railway's private network. VNPay can reach the IPN endpoint through the public `web` domain using the same proxy. The API redirects legacy media requests to the CDN, and the web client loads images directly from that CDN.

## Required service variables

**web**

- `BACKEND_UPSTREAM=http://${{api.RAILWAY_PRIVATE_DOMAIN}}:8081`
- Optional build and runtime variable `VITE_ASSET_BASE_URL` for a custom media hostname. Caddy uses it to redirect legacy `/images/` and favicon URLs.

**api**

- `PORT=8081`
- `DB_HOST=${{Postgres.PGHOST}}`
- `DB_PORT=${{Postgres.PGPORT}}`
- `DB_NAME=${{Postgres.PGDATABASE}}`
- `DB_USERNAME=${{Postgres.PGUSER}}`
- `DB_PASSWORD=${{Postgres.PGPASSWORD}}`
- `JWT_SECRET`: generated unpredictable secret (keep private)
- `SPRING_PROFILES_ACTIVE=prod`
- `SPRING_JPA_SHOW_SQL=false`
- `AUTH_COOKIE_SECURE=true`
- Set `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` on `api` for Google sign-in.
- `GOOGLE_OAUTH_REDIRECT_URI=https://<web-domain>/login/oauth2/code/google` must match an authorized redirect URI on the Google OAuth client.
- `OAUTH2_SUCCESS_REDIRECT=https://<web-domain>/auth/oauth2/success`
- `OAUTH2_FAILURE_REDIRECT=https://<web-domain>/login?oauth2Error=true`
- `CORS_ALLOWED_ORIGIN_PATTERNS=https://${{web.RAILWAY_PUBLIC_DOMAIN}},https://${{api.RAILWAY_PUBLIC_DOMAIN}},http://localhost:5173,http://localhost:3000,http://127.0.0.1:*`
- Optional runtime variable `MEDIA_BASE_URL` for the same custom media hostname.
- Set `DEEPSEEK_API_KEY` privately and `AI_ENABLED=true` to enable chat with `deepseek-flash`. Set `AI_ENABLED=false` to disable chat.
- Set `GOOGLE_GENAI_API_KEY` privately to enable Gemini embeddings for PgVector search.
- `SWAGGER_ENABLED=true` for demo/review (serves `/swagger-ui.html` and `/v3/api-docs` publicly); set `SWAGGER_ENABLED=false` to disable/lock API docs in production
- `APP_SEED_DEMO_DATA=false` on production, paired with `ADMIN_BOOTSTRAP_EMAIL` and `ADMIN_BOOTSTRAP_PASSWORD` for the initial admin account
- `VNPAY_PAY_URL=https://sandbox.vnpayment.vn/paymentv2/vpcpay.html` for sandbox payments
- `VNPAY_RETURN_URL=https://<web-domain>/payment/vnpay-return`
- `VNPAY_IPN_URL=https://<web-domain>/api/v1/payments/vnpay/ipn`
- Set `VNPAY_TMN_CODE` and `VNPAY_HASH_SECRET` from the same VNPay merchant account.

Configure the same IPN URL with VNPay for the merchant. The app sends the Return
URL when it creates a payment link. VNPay uses the merchant's registered IPN
URL to send payment notifications to the API.

Do not enable real payment until the correct merchant settings and full callback
flow have been tested. Never put secrets in Git.

## Health checks

- web: `/healthz`
- api: `/api/v1/health` (includes a database check)

## Cloudflare media

Both services default to `https://laptopstore-media.ladux-media.workers.dev`. The R2 binding and Worker entry module are in [cloudflare](cloudflare/). The bucket's direct `r2.dev` endpoint is disabled. Only public image paths are served by the Worker, and Cloudflare caches them at the edge. Refund evidence continues to use the authenticated API.

Upload product images in the Cloudflare R2 dashboard under `uploads/products/<product>/<file>`. Use the full CDN URL or the existing `/uploads/products/...` path in the admin product image editor. Use a new object key when replacing an image so the update takes effect immediately. Store banners and interface images under `images/`. Store public documentation images under `docs/`.

Before updating an existing Railway deployment, migrate any additional files referenced by catalog records in its old `/app/uploads` volume. After verifying their CDN URLs, redeploy `api` and `web`. The API container no longer needs the upload volume after the cutover.

## Operational notes

- Database migrations are applied by Flyway at API startup. Do not enable demo
  seed migrations in production without deliberate review.
- Refresh-token cookies are Secure over HTTPS in production.
- Back up Postgres before major changes.
- Test login, registration, product images, checkout, callbacks and return flows
  after deployment. A healthy endpoint alone is not full end-to-end verification.
