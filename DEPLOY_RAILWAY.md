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

## Transactional email with Brevo

Verify a sender and enable transactional email in Brevo. Add these variables on
the Railway `api` service in the same deployment as the Brevo-capable backend.

| Variable | Value |
|---|---|
| `MAIL_PROVIDER` | `brevo` |
| `BREVO_API_KEY` | Brevo API key stored privately in Railway |
| `BREVO_SENDER_EMAIL` | Email address registered and verified as a sender in Brevo |
| `MAIL_DEFAULT_TO` | Controlled inbox for admin test sends when a recipient is omitted |

Brevo sends over HTTPS and handles OTPs, welcome messages, order notifications
and admin test emails. Local development uses SMTP by default. After deployment,
send a test email from the admin endpoint (`POST /api/v1/admin/emails/send-test`)
to a controlled inbox and confirm delivery in Brevo's transactional logs. Verify
the OTP and order status flows with a test account and order before calling the
production setup complete.

## Health checks

- web: `/healthz`
- api: `/api/v1/health` (includes a database check)

## Cloudflare media

Both services default to `https://laptopstore-media.ladux-media.workers.dev`. The Worker in [cloudflare](cloudflare/) reads the private `laptopstore-products` bucket. Its `r2.dev` endpoint is disabled. Refund evidence uses the authenticated API.

Set these variables on the Railway `api` service. Create an R2 **Object Read & Write** token scoped only to `laptopstore-products` and keep its credentials in Railway variables.

| Variable | Value |
|---|---|
| `MEDIA_R2_ENABLED` | `true` once the API build with Flyway V27 is available |
| `MEDIA_R2_ENDPOINT` | The bucket's S3 API endpoint, such as `https://<account-id>.r2.cloudflarestorage.com` |
| `MEDIA_R2_BUCKET` | `laptopstore-products` |
| `MEDIA_R2_ACCESS_KEY_ID` | R2 Access Key ID |
| `MEDIA_R2_SECRET_ACCESS_KEY` | R2 Secret Access Key |

Uploads in the admin form use a database preview until the form is saved. Saving sends new files to `uploads/products/<product-id>/<uuid>.<extension>` or `images/brands/<brand-id>/<uuid>.<extension>`. PostgreSQL keeps the object key and catalog references. The old preview URL redirects to the CDN after a successful save. Existing database images and manually managed CDN URLs keep working.

Replacing an image produces a fresh object key. Editing display order or deleting a catalog association only changes database references. Objects already published to R2 stay available for other references. The API clears unlinked R2 drafts from PostgreSQL after seven days. If R2 rejects an upload, the enclosing catalog save rolls back and the draft stays available to retry.

Verify product uploads, brand uploads, and replacement in the target environment. A rollback can disable new R2 writes with `MEDIA_R2_ENABLED=false` while keeping the V27-capable API and Worker serving published files. For dev, use the default database mode or configure a separate test bucket.

## Operational notes

- Database migrations are applied by Flyway at API startup. Do not enable demo
  seed migrations in production without deliberate review.
- Refresh-token cookies are Secure over HTTPS in production.
- Back up Postgres before major changes.
- Test login, registration, product images, checkout, callbacks and return flows
  after deployment. A healthy endpoint alone is not full end-to-end verification.
