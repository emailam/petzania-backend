# Capacity & Storage Snapshot (REST polling, no WebSockets)

**Branch assumption:** WebSockets removed; foreground polling only  
**Poll plan:** notifications every **10s**, chat every **4s** (from `REST_POLLING_MIGRATION_PLAN.md`)  
**Honesty rule:** this repo has **no load-test results**. Numbers below are derived from **code/config + math**. Treat them as planning bounds, not guarantees.

---

## 1. Simultaneous users — what the config can support

### Definition
**Simultaneous users** = users with the app **open in foreground** (polling).  
Background/closed users do **not** poll (per plan) → they cost almost no realtime capacity.

### Fixed facts from this codebase

| Fact | Value | Proof |
|------|-------|-------|
| DB pool size (per app instance) | **10** | No Hikari override in `application*.yml`; Spring Boot default `spring.datasource.hikari.maximum-pool-size=10` (Boot parent **3.4.5** in `pom.xml`) |
| Tomcat max threads (per instance) | **200** | No `server.tomcat.threads.max` override; Tomcat default is 200 |
| Default API rate limit | **50 req / 60s / user / method** | `CommonConstants.RATE_LIMIT_DEFAULT_*`; `@RateLimit` on chat/notification controllers |
| Postgres image | `postgres:14-alpine` | `docker-compose.yml` (default Postgres `max_connections` is typically **100** unless you change it) |
| App instances in compose | **1** `fauna` service | `docker-compose.yml` |

### Poll traffic formula (proven arithmetic)

With every online user polling both endpoints:

\[
RPS_{poll} = U \times \left(\frac{1}{10} + \frac{1}{4}\right) = 0.35U
\]

| Online users \(U\) | Poll RPS |
|--------------------|----------|
| 100 | 35 |
| 250 | 87.5 |
| 500 | 175 |
| 1,000 | 350 |

### Rate-limit check (will polling 429 itself?)

Chat every 4s → \(60/4 = 15\) calls/min on that method.  
Notif every 10s → \(60/10 = 6\) calls/min.  
Both are **under 50/min** → default `@RateLimit` does **not** block this poll pattern  
(`RateLimitAspect` keys by `userId + methodName`).

### Capacity bands (1 app instance, current pool=10)

DB pool is tighter than Tomcat threads (**10 << 200**), so capacity is dominated by **Postgres connections + query time**.

Rough usable poll QPS from the pool:

\[
QPS_{db} \approx \frac{\text{pool}}{\text{avg seconds a request holds a connection}}
\]

Examples (same formula, different latency assumptions):

| Avg DB hold time | Theoretical poll QPS (all 10 conns) | Implied max \(U\) from \(0.35U\) only |
|------------------|--------------------------------------|----------------------------------------|
| 20ms | ~500 | ~1,400 |
| 50ms | ~200 | ~570 |
| 100ms | ~100 | ~285 |

**Real apps also do writes/reads beyond polls**, so you cannot spend 100% of the pool on polling.

**Practical planning answer (1 instance, current defaults):**

| Band | Simultaneous foreground users | Meaning |
|------|-------------------------------|---------|
| Safe MVP target | **~100–200** | Poll RPS ~35–70; leaves headroom for login/chat send/uploads |
| Stretch | **~250–400** | Needs cheap sync endpoints + low DB latency; measure before promising |
| Likely pain without tuning | **500+** | Poll RPS ≥175 against a 10-conn pool; expect queueing/timeouts under mixed traffic |

**Multi-instance:** capacity scales roughly with instances **until Postgres `max_connections` or CPU saturates**.  
\(N\) instances × pool 10 ≈ \(10N\) DB connections (must stay under Postgres max).

> **Correctness note:** Without a load test in this repo, do **not** market a single hard number. The binding constraint today is **Hikari pool = 10/instance**, proven by missing override + Boot default.

---

## 2. Bottlenecks (ordered)

| # | Bottleneck | Why it bites | Proof |
|---|------------|--------------|-------|
| 1 | **DB connection pool = 10/instance** | Polls + business APIs share 10 connections; excess waits | No Hikari config in YAML |
| 2 | **Chat poll frequency (3–5s app-wide)** | Dominates RPS (`U/4` vs `U/10`) | Polling plan |
| 3 | **Heavy poll queries** | If polls hit full list endpoints instead of cheap sync/`304`, each poll holds DB longer → lowers \(U\) | Current controllers expose full pages (`NotificationController`, `MessageController`/`ChatController`); sync APIs are planned, not shipped |
| 4 | **Postgres CPU / indexes** | Slow `messages`/`notifications` queries amplify pool exhaustion | `messages` indexed by `chat_id`; `notifications` by `recipient_id` only (`V7`/`V8`) — fine for inbox-by-user, weaker for some sync patterns |
| 5 | **S3 upload bandwidth/time** | Large image/video uploads hold server threads + memory during transfer | Size caps via `spring.aws.max-size.*`; defaults in `CloudConstants` (10MB image/PDF, 50MB video) |
| 6 | **Redis** | Rate limits + notif unread + cache | Used by `RateLimitService`, `NotificationUnreadCounterService`; unlikely first bottleneck vs DB pool at MVP scale |
| 7 | **Tomcat threads (200)** | Only matters after DB/I/O already unhealthy | Default; currently above DB pool |

**Not a bottleneck after WS removal:** in-memory STOMP fan-out across instances (that problem goes away with REST-only).

---

## 3. Storage estimates

Two stores: **Postgres** (metadata) and **S3** (bytes). S3 dominates.

### 3.1 Product caps that bound S3 (from code)

| Cap | Value | Proof |
|-----|-------|-------|
| Pets / user | ≤ **10** | `PetConstants.MAX_PETS_PER_USER` |
| Profile pictures | **1** | `MediaService` attach map |
| Pet gallery images/videos | ≤ **5** / pet | `CloudConstants.MAX_PET_GALLERY_IMAGES` |
| Vaccine files | ≤ **3** / pet | `CloudConstants.MAX_VACCINE_RECORDS` |
| Default max image/PDF | **10 MiB** | `CloudConstants.DEFAULT_MAX_IMAGE_BYTES` / `DEFAULT_MAX_PDF_BYTES` (= 10_485_760) |
| Default max video | **50 MiB** | `CloudConstants.DEFAULT_MAX_VIDEO_BYTES` (= 52_428_800) |
| Live limits | env `SPRING_AWS_MAX_SIZE_*` | `application.yml` → `spring.aws.max-size` |

### 3.2 S3 estimate (upper bound per active user)

Worst case if every slot is filled at max size (unlikely):

- Profile: \(1 \times 10MiB\)
- Gallery: \(10 \text{ pets} \times 5 \times 50MiB\) if all videos (extreme)
- Vaccines: \(10 \times 3 \times 10MiB\)

That extreme is **not** useful for planning. Use a **realistic average** instead:

**Assumptions (labeled — change if your analytics differ):**
- Avg **2 pets** / user
- Avg **3 gallery images** / pet @ **1.5 MB** each
- Avg **0.3 videos** / pet @ **15 MB** each
- Avg **1 vaccine PDF/image** / pet @ **1 MB**
- Profile image @ **0.5 MB**
- Chat media: **5 MB** / user / year (rough)

\[
\begin{align*}
S3/user &\approx 0.5 + 2(3\times1.5 + 0.3\times15 + 1) + 5 \\
&= 0.5 + 2(4.5 + 4.5 + 1) + 5 \\
&= 0.5 + 22 + 5 \\
&= \mathbf{27.5\ MB/user}
\end{align*}
\]

| Registered users | Approx S3 |
|------------------|-----------|
| 1,000 | ~27 GB |
| 10,000 | ~275 GB |
| 100,000 | ~2.7 TB |

Hard ceiling math (if you need max possible under code caps with all images not videos):  
\(0.5 + 10\times5\times10 + 10\times3\times10 ≈ 0.5 + 500 + 300 = ~800\ MB/user\) — theoretical max-ish for image/PDF-only full slots; videos push much higher.

### 3.3 Postgres estimate (metadata)

Row-size method: approximate on-disk bytes ≈ tuple data + overhead. These are **order-of-magnitude** planning numbers (Postgres packing varies).

| Data | Assumption | Bytes / unit (approx) | Proof basis |
|------|------------|------------------------|-------------|
| `users` | 1 row / user | ~0.5–1 KB | columns in `User` entity + indexes |
| `pets` | 2 / user | ~0.4 KB each → ~0.8 KB | `pets` table + soft-delete cols |
| `media` rows | ~10 / user | ~0.3 KB each → ~3 KB | `Media` entity (S3 key + metadata only) |
| `follows` | 50 / user | ~100 B → ~5 KB | UUID pair row |
| `notifications` | 100 / user retained | ~200–300 B → ~25 KB | `VARCHAR(255)` message + UUIDs (`V7`) |
| `chats` + `user_chats` | 20 chats / user | ~0.5 KB → ~10 KB | `V8` schema |
| `messages` | 500 / user lifetime | avg content 100 chars → ~250 B → ~125 KB | `TEXT` content + UUIDs/indexes |

**Ballpark Postgres / user:** ~**0.2 MB** (metadata-heavy chat history dominates).

| Registered users | Approx Postgres |
|------------------|-----------------|
| 1,000 | ~0.2 GB |
| 10,000 | ~2 GB |
| 100,000 | ~20 GB |

**Messages are the DB growth lever.** If average messages/user is 5× higher, DB storage scales ~5× on that component.

### 3.4 Redis (small)

- Notif unread: one key / active user (`notif:unread:{id}`) → a few bytes  
- Rate limit keys: short TTL (duration seconds)  
→ Usually **MBs**, not GBs, at MVP scale. Proof: key patterns in `NotificationUnreadCounterService`, `RateLimitService`.

---

## 4. Extra useful notes

1. **Registered users ≠ simultaneous users.** Storage cares about registered; realtime capacity cares about foreground online.
2. **Raising simultaneous capacity cheaply:** increase Hikari pool (and Postgres `max_connections`), ship cheap sync+`304`, slow chat polling off chat screens.
3. **Uploads:** enforce/know real `SPRING_AWS_MAX_SIZE_*` in each env; code defaults are only fallbacks in `CloudConstants`.
4. **Next correctness step:** one load test — \(U \in \{100,250,500\}\) foreground pollers + light chat sends; watch DB pool wait, p95 latency, error rate. That replaces this estimate with measured capacity.

---

## 5. Bottom line

- **Simultaneous foreground users (1 instance, current defaults):** plan for **~100–200** comfortably; treat **500+** as needing pool/query tuning and measurement.  
- **Primary bottleneck:** **DB pool size 10**, amplified by **chat polling RPS**.  
- **Storage:** expect **~tens of MB/user on S3** under realistic media use; Postgres stays comparatively small unless chat history explodes.  
- **Proof standard used:** every capacity claim ties to repo config, Boot defaults, or an explicit arithmetic assumption.
