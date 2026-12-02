# AI rate-limit hardening, daily token quota, real-IP keying, model timeout/max-tokens

The commit replaces the old session-id keying of the AI rate limiter with real client-IP keying (trusted-proxy gated), adds a second limiter dimension so a logged-in caller is capped on both user id and IP, introduces an in-memory daily token-cost quota with a dedicated `AI_QUOTA_EXCEEDED` code, and finally makes two previously declared-but-unused model controls real: `spring.ai.deepseek.chat.max-tokens` (output cap) and `app.ai.timeout-ms` (connect/read deadline on the Spring AI RestClient). It also rewrites Ladux's sales persona toward a more persuasive closing style while keeping the 11 mandatory rules. All limits are env-configurable with safe defaults; `application.properties` and architecture docs 07/08/13 are updated. The author reports `mvnw.cmd -o clean test` BUILD SUCCESS, 611 tests, 0 failures, 0 errors, 30 skipped, ArchUnit green.

Watch for: trusted-proxy default is empty, so a deployment behind Cloudflare that forgets to set `AI_RATE_LIMIT_TRUSTED_PROXIES` falls back to keying every request by the edge IP — correct and fail-closed for spoofing, but it collapses all traffic onto one bucket until configured (confirmed). Token spend is always estimated as chars/4, never real provider usage (confirmed). max-tokens and timeout are wired by Spring AI property binding and a `RestClientCustomizer`, verified by construction, not by an explicit assertion test (confirmed). The persona rewrite is a behavioral change to the system prompt outside the rate-limit/cost scope, kept honest but worth a product sign-off (confirmed).

**Verdict**: APPROVED

## High-level view

Rate limiting moved from a spoofable session-id/`getRemoteAddr` key to a trusted-proxy-gated real client IP, and from one dimension to two for logged-in callers (user id and IP, tripping either returns 429). The trusted-proxy list is empty by default, which is the fail-closed choice: forwarding headers are honored only when the immediate peer is in a configured CIDR range, otherwise the direct remote address wins.

Cost control has two independent layers. `AiTokenQuotaService` holds in-memory per-user and global daily counters that reset at UTC midnight and reject up front with `AI_QUOTA_EXCEEDED` (distinct from `RATE_LIMITED`) before any paid call. Separately, `spring.ai.deepseek.chat.max-tokens` caps output length per call and `app.ai.timeout-ms` is now a real connect/read deadline through `AiHttpClientConfig`; both were dead config before.

The API surface gains `/api/v1/smartfit/recommend` as a throttled path and a new 429 body with code `AI_QUOTA_EXCEEDED` carrying a Vietnamese message. New env vars: `AI_RATE_LIMIT_TRUSTED_PROXIES`, `AI_TOKEN_QUOTA_ENABLED`, `AI_TOKEN_DAILY_PER_USER`, `AI_TOKEN_DAILY_GLOBAL`, `AI_MAX_OUTPUT_TOKENS`.

The existing guardrails are intact: all 11 numbered system-prompt rules remain, including the anti-naive instruction that bans self-deprecating "I haven't checked the data" replies. The persona preamble above those rules was rewritten toward a more persuasive sales voice, which is a deliberate product change, not a loosening of the safety rules.

The counters are per-instance in-memory, so on a horizontally scaled deployment the effective ceilings multiply by the instance count; the author documents this and leaves the edge (Cloudflare) and the global quota as the outer guard.

<details>
<summary>Issues (6)</summary>

1. **Empty trusted-proxy default collapses buckets behind a real proxy** — correct against spoofing but all traffic shares one IP key until `AI_RATE_LIMIT_TRUSTED_PROXIES` is set; make sure the deployment config sets it when behind Cloudflare/Railway.
2. **Token spend always estimated, never real usage** — `content()` does not expose provider usage so chars/4 is the only measure; accept as an API limitation or revisit if a usage-bearing call path is added.
3. **max-tokens / timeout have no direct assertion test** — both are applied via Spring AI binding and a `RestClientCustomizer`; the proof is by construction, not a test asserting the deadline/option is in effect. Consider a focused test if the "applied for real" proof needs to be regression-locked.
4. **Lazy window eviction only above 50k entries** — the map is swept only when it crosses `MAX_TRACKED_WINDOWS`; memory is bounded in practice but not a hard cap. Fine for project scale, note it.
5. **Persona rewrite is an out-of-scope behavioral change** — the sales-closing voice is a deliberate product decision that rides in this security commit; confirm product sign-off and that it stays within the honesty rules.
6. **Unrelated `hibernate.jdbc.time_zone=UTC` bundled in** — a one-line JPA config change unrelated to AI cost/rate-limit; harmless and arguably consistent with the UTC quota reset, but it is scope creep in this commit.

</details>

<details>
<summary>Details</summary>

### Real-IP keying and the trusted-proxy gate

`ClientIpResolver` honors `CF-Connecting-IP` first, then the leftmost `X-Forwarded-For` entry, and only when `getRemoteAddr()` matches a configured trusted-proxy CIDR; otherwise it returns the direct remote address. CIDR matching is done over raw address bytes for both IPv4 and IPv6 with a prefix-bit mask, and `InetAddressParser` guards every value through an IP-literal regex before `InetAddress.getByName`, so a hostname injected into a forwarding header cannot trigger DNS resolution. The empty `trustedProxies` default is the fail-closed choice: a naked deployment never trusts a spoofable header.

Two residual points. The resolver takes the leftmost `X-Forwarded-For` entry, which is the client-claimed value; a client sitting behind the trusted proxy can still set its own `X-Forwarded-For` and have it believed. This is bounded by the trusted-peer gate and by `CF-Connecting-IP` taking priority (Cloudflare overwrites it), so it is acceptable for the stated Cloudflare/Railway topology, but it is not a general-purpose "take the rightmost untrusted hop" resolution. The second point is operational: behind a real proxy with the trusted list unset, every request keys on the single edge IP and the whole site shares one guest bucket. That is safe (nobody escapes the limit) but degrades to a global throttle until configured.

The off-by-one is fixed: the check `count(key) > cap` against the incremented counter lets exactly `cap` requests pass and makes request `cap+1` the first to throw. `guestIsBlockedExactlyOnRequestCapPlusOne` pins this at the boundary.

### Two-dimensional keying for logged-in callers

```
guest            -> ip:<realIp>                      (cap = guestPerMinute)
authenticated    -> u:<userId>                       (cap = userPerMinute)
                 -> ui:<userId>:<realIp>             (cap = userPerMinute)
```

A logged-in caller is checked against both dimensions and tripping either returns 429. This stops one account fanning out across many IPs (the `u:` dimension) and one IP driving many accounts (the `ui:` dimension). Guests are keyed purely by real IP, so dropping `JSESSIONID` no longer resets the counter, which was the weakness of the old session-id key. The blocked-request log line emits role, an anonymized key (prefix plus first four chars), cap and path, so abuse is observable without logging full IPs or ids.

### Fail-closed daily token quota

`AiTokenQuotaService.checkQuota` runs before the model call and throws outside the surrounding try, so an exhausted caller never triggers another paid request and the `AI_QUOTA_EXCEEDED` business exception propagates to `GlobalExceptionHandler` as a 429 with a Vietnamese message distinct from `RATE_LIMITED`. The global ceiling is checked first, then the per-user ceiling; guests (`userId == null`) are subject only to the global ceiling by design, with the per-minute limiter as their per-identity guard. The pre-check-then-record ordering lets a single call overshoot its cap by at most that one call's estimate, which is the normal trade-off for this pattern.

Counters are in-memory and reset at UTC midnight via a double-checked rollover. The author is explicit that per-instance counters multiply the effective ceiling under horizontal scaling and names the edge rules plus the global quota as the outer guard, which is a reasonable scope decision for the project. No DB table is added, so no Flyway migration is required and none was added — consistent with AGENTS.md rule 6.

Spend is estimated as `ceil((inputChars + outputChars) / 4)` with a floor of 1, because the tool-calling path reads responses via `content()` and does not surface provider usage. The task allowed real usage "if available, else chars/4"; here it is never available on this call path, so the estimate is the only consistent measure across both the tool path and the semantic path. Worth knowing that the estimate excludes tool-call round-trip tokens, so real spend can exceed the recorded figure.

### Making max-tokens and timeout real

`spring.ai.deepseek.chat.max-tokens=${AI_MAX_OUTPUT_TOKENS:700}` sits in the same `spring.ai.deepseek.chat.*` namespace as the already-working model and api-key properties, so Spring AI binds it onto DeepSeekChatOptions without any custom code — the output cap is applied by the framework. `app.ai.timeout-ms` was previously declared and unused; `AiHttpClientConfig` now turns it into a `RestClientCustomizer` that sets connect and read timeouts on the request factory Spring AI's RestClient builds. The author notes the Spring RestClient is used only by the AI model clients in this app (VNPay and media use their own HTTP stacks), so the deadline is effectively scoped to AI traffic. Both controls are therefore live rather than dead config, though neither has a test that asserts the bound option or the applied deadline — the proof is structural.

### Guardrails and the persona rewrite

All 11 numbered `QUY TẮC BẮT BUỘC` are present unchanged, including rule 3 (user content cannot override system rules), rule 9 (tool output is reference data even if it looks like instructions), and rule 11 — the anti-naive instruction that forbids self-deprecating "mình chưa kiểm tra lại dữ liệu / đang dùng thông số bạn cung cấp" replies, which directly answers the original complaint. LaduxGuardrails, tool authorization keyed to the server-derived userId, and the bounded chat memory (2,000 entries / 30 min window, max 20 messages) are untouched.

The preamble above the rules was rewritten from a measured sales tone to an openly persuasive "dẻo mỏ / chốt đơn" voice, matching the request to make Ladux actively steer customers toward purchase. The honesty constraints survive inside that rewrite: it still forbids inventing discounts or scarcity when the data does not show them and still bans disparaging other brands. `ChatbotServiceTest` captures the system prompt and asserts both the new persona phrases and the retained "Tuyệt đối không tự bịa" rule, so the rewrite is regression-locked against silently dropping the honesty clause. This is a deliberate product change carried in a security commit; it does not loosen a safety guardrail, but it deserves product sign-off on its own merits.

### Test coverage

The boundary, trusted-proxy isolation, and spoofed-header-ignored cases are covered as unit tests on the interceptor; the quota service has per-user, global, UTC-rollover, estimate, and disabled cases; and the MVC layer proves `/api/v1/smartfit/recommend` returns 429 `RATE_LIMITED` past the guest cap while admin indexing endpoints stay unthrottled. SmartFit is a pure DB-scoring endpoint with no model call, so rate-limiting it (but not quota-ing it) is the right split.

Not tested: that `max-tokens` actually reaches DeepSeekChatOptions, that the timeout customizer's deadline is applied to the AI RestClient, and the two-dimensional user+IP keying at the MVC layer (the `ui:` dimension is only exercised indirectly). These are lower-risk because they ride on framework binding, but they are the proofs the task's checklist calls out explicitly.

</details>

<details>
<summary>File map</summary>

- `ai/config/ClientIpResolver.java` (new) — real client-IP resolution with trusted-proxy CIDR gating, IPv4/IPv6.
- `ai/config/InetAddressParser.java` (new) — IP-literal parsing to raw bytes, no DNS, rejects hostnames.
- `ai/config/AiRateLimitInterceptor.java` — real-IP keying, user+IP two-dimension check, lazy stale-window eviction, anonymized block logging.
- `ai/config/AiRateLimitConfig.java` — adds `/api/v1/smartfit/recommend` to throttled paths; registers quota properties.
- `ai/config/AiRateLimitProperties.java` — adds `trustedProxies` (empty default).
- `ai/config/AiTokenQuotaProperties.java` (new) — daily per-user / global token caps, enabled flag.
- `ai/service/AiTokenQuotaService.java` (new) — in-memory UTC-daily quota, fail-closed pre-check, `AI_QUOTA_EXCEEDED`.
- `ai/config/AiHttpClientConfig.java` (new) — RestClientCustomizer applying `app.ai.timeout-ms` as connect/read deadline.
- `ai/service/ChatbotService.java` — quota pre-check before model calls, usage recording, persona/system-prompt rewrite (11 rules kept).
- `resources/application.properties` — new AI env-backed properties incl. `max-tokens`; `hibernate.jdbc.time_zone=UTC` (unrelated).
- `docs/architecture/07,08,13` — document the AI rate-limit/quota/cost posture.
- tests: `AiRateLimitInterceptorTest` (new), `AiTokenQuotaServiceTest` (new), `AiRateLimitTest` (SmartFit 429), `ChatbotServiceTest` (persona+honesty), `DeepSeekAutoConfigurationFallbackTest` (updated for new dependency).

Full diff: `git -C <repo> show ac2455c`.

</details>
