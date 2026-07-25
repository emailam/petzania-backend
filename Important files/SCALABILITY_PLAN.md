# Scalability Plan — Thousands of Users

**Goal:** Make Petzania/Fauna handle **thousands of users** safely.  
**Related docs:** `CAPACITY_AND_STORAGE.md`, `REST_POLLING_MIGRATION_PLAN.md`  
**Assumption:** WebSockets removed; foreground REST polling.

---

## 0. What “thousands of users” means

| Meaning | Target | Hard today? |
|---------|--------|-------------|
| **Registered accounts** (most offline) | 10k–100k+ | No — mostly storage/ops |
| **Simultaneous foreground** (app open, polling) | 1k–5k online | Yes — needs pool, instances, cheap polls |
| **Peak chat senders** at once | hundreds | Needs DB + app capacity |

This plan focuses on **simultaneous online** capacity. Registered-user growth is mostly S3 + Postgres disk (see storage doc).

---

## 0.1 Simultaneous API requests — current limits

“Thousands of **users**” and “thousands of **API requests at the same moment**” are related but not identical.  
Polling users generate steady RPS; this section is about **concurrency** (how many requests in flight together).

### What one instance can do today (defaults)

| Limit | Value | Meaning |
|-------|-------|---------|
| Tomcat threads | **~200** | Max HTTP requests **in flight** per instance (no override in YAML → Tomcat default) |
| Hikari pool | **10** | Max of those that can **use Postgres at once** |
| Realistic healthy concurrent DB-backed APIs | **~20–50** | Extra requests wait briefly on the pool; OK if queries finish in ~5–20ms |
| Pain zone | many DB APIs piled on 10 busy connections | Latency spikes / pool timeouts |

**Summary today (1 instance):**
- Can **accept** up to ~**200** API requests simultaneously  
- Only ~**10** can run SQL at the same moment  
- The rest wait for a free DB connection (or don’t need DB)

### How to reach thousands of simultaneous API requests

You do **not** set Hikari to 2000. You combine faster work + more lanes + more instances.

| Step | What to do | Effect on concurrent APIs |
|------|------------|---------------------------|
| 1 | Cheap sync/`304` polls; short transactions | Each request holds a pool slot for less time → same 10–30 slots serve more concurrency |
| 2 | Set Hikari to **20–30**/instance (not 10, not hundreds) | More true concurrent DB ops per instance |
| 3 | Raise Tomcat threads only if metrics show thread exhaustion (often not first) | Raises HTTP in-flight ceiling above 200 if needed |
| 4 | Run **K** instances behind a load balancer | ≈ \(K ×\) HTTP capacity and \(K ×\) pool DB capacity |
| 5 | Size Postgres: `max_connections ≥ K × pool + 20`; enough CPU | Stops DB from collapsing when you add instances |
| 6 | Optional: PgBouncer if many instances need many connections | Multiplexes app pools into fewer real Postgres backends |

**Example math (planning only — measure to confirm):**

| Setup | Approx max HTTP in-flight | Approx concurrent DB ops |
|-------|---------------------------|---------------------------|
| 1 instance, defaults | ~200 | ~10 |
| 1 instance, pool 25, threads 200 | ~200 | ~25 |
| 5 instances, pool 25 each | ~1000 | ~125 |
| 10 instances, pool 25 each | ~2000 | ~250 |

So **thousands of simultaneous HTTP requests** ≈ several instances × ~200 threads (and a load balancer).  
**Thousands of simultaneous DB queries** is much harder and usually **unnecessary** — you want fast queries so fewer concurrent DB ops still clear a huge request rate.

**RPS vs simultaneous (don’t confuse them):**  
1,000 users polling chat every 4s ≈ **250 req/s**, but only a **fraction** are in flight at the exact same millisecond if each poll takes ~20–50ms.  
Capacity planning needs both: steady RPS **and** pool size.

**Exit criteria for “thousands of concurrent requests”:**
- Load test with target concurrent in-flight requests (e.g. 1k–2k)  
- p95 under SLO, error rate low  
- Hikari pending not stuck high  
- Postgres CPU/connections healthy  

---

## 1. Database connection pool — explained

### What it is
Opening a Postgres connection is expensive (TCP + auth + memory).  
Your app does **not** open a new connection for every HTTP request.

Instead it keeps a **pool**: a small set of ready connections.

In this project the pool library is **HikariCP** (Spring Boot’s default).

```
Mobile request
    → Tomcat thread
        → borrows 1 connection from Hikari pool
            → runs SQL
        → returns connection to pool
```

### Why you currently have pool = 10
There is **no** `spring.datasource.hikari.*` in `application.yml`.  
Spring Boot **3.4.5** default:

- `maximum-pool-size` = **10** (per app instance)

So one `fauna` container can talk to Postgres on **at most 10 connections at the same time**.

### Borrow / wait / timeout (what users feel)
If all 10 are busy:

1. Next request **waits** for a free connection  
2. If it waits too long → fail (`HikariPool` timeout; default often 30s)  
3. User sees slow API or errors  

So “pool too small” feels like **random slowness under load**, not a clear “capacity full” message.

### Pool vs Tomcat threads (important)
| Resource | Default here | Role |
|----------|--------------|------|
| Tomcat threads | **200** | How many HTTP requests can be in-flight |
| Hikari pool | **10** | How many of those can hit Postgres at once |

You can accept 200 HTTP requests, but only **10** can run DB work simultaneously.  
The other 190 either don’t need DB, or **queue for a connection**.

**That mismatch is why pool=10 is your first scalability bottleneck** (see capacity doc).

### Pool vs Postgres `max_connections`
Postgres also has a max (often **100** by default on a stock server).

Rule:

\[
(\text{app instances} \times \text{pool size}) + \text{admin/tools} < \text{Postgres max\_connections}
\]

Example:
- 3 app instances × pool 20 = **60** connections → OK on max 100  
- 10 instances × pool 20 = **200** → **breaks** unless you raise Postgres max or add PgBouncer  

### How big should the pool be?
Hikari’s own guidance (and common practice): pools should stay **relatively small**.  
More connections ≠ always faster — too many make Postgres context-switch and get slower.

Practical starting formula for one instance:

\[
\text{pool size} \approx \text{CPU cores on DB} \times 2\ \text{to}\ 4
\]

Then **measure** (see Phase 0). For a small managed Postgres (2–4 vCPU), pools of **20–40 per instance** are common; don’t jump to 200.

Also set:
- `maximum-pool-size` — max connections
- `minimum-idle` — keep some warm (often same as max for steady traffic, or lower to save DB slots)
- `connection-timeout` — fail fast instead of hanging (e.g. 5–10s in prod APIs)
- `max-lifetime` / `idle-timeout` — recycle connections cleanly behind NATs/load balancers

### Where to configure it in this app
Add under `spring.datasource` in `application.yml` / env-specific YAML, for example:

```yaml
spring:
  datasource:
    hikari:
      maximum-pool-size: 20
      minimum-idle: 10
      connection-timeout: 5000
      max-lifetime: 1800000
```

Tune per environment (dev can stay smaller).

### What the pool does **not** fix
- Slow SQL (missing indexes, N+1 queries)  
- Huge poll payloads every 4s  
- One underpowered Postgres CPU  
- S3 upload time (not DB pool)

Faster queries → each connection frees sooner → **same pool serves more users**.

---

## 2. Current blockers to “thousands online”

| Blocker | Today | Why it caps you |
|---------|-------|-----------------|
| Hikari pool | 10/instance | Only 10 concurrent DB ops |
| Single app instance | `docker-compose` has one `fauna` | Vertical limit only |
| Chat poll every ~4s app-wide | Planned | High steady RPS: \(0.25U\) from chat alone |
| Heavy list endpoints for polls | Current REST | Holds DB longer than a delta/`304` sync |
| No load tests in repo | — | Can’t prove real capacity yet |
| Postgres max connections | Likely ~100 unless set | Limits how many instances × pool you can run |

---

## 3. Target architecture (simple)

```
Load balancer
   ├─ fauna instance 1  (Hikari pool N)
   ├─ fauna instance 2  (Hikari pool N)
   └─ fauna instance K  (Hikari pool N)
            │
            ▼
     Postgres (sized max_connections ≥ K×N + headroom)
            │
          Redis (rate limit, notif unread, cache)
            │
           S3  (media)
```

REST polling only → any instance can serve any user (no sticky WS needed).

---

## 4. Phased plan

### Phase 0 — Measure (do this first)
**Why:** Without numbers you’ll guess wrong on pool size.

- [ ] Add metrics: Hikari active/idle/pending, Postgres connections, API p95, error rate  
- [ ] Load test foreground users: 100 → 250 → 500 → 1000  
  - Poll notif 10s + chat 4s  
  - Mix in some send-message / login  
- [ ] Record: when pool pending climbs, when p95 breaks (e.g. >300ms), when errors start  

**Exit:** a measured “max comfortable online users” on current hardware.  
**How:** see **§6 How to load test**.

---

### Phase 1 — Cheap wins (same hardware, bigger capacity)

| Action | Why |
|--------|-----|
| Ship **sync + 304** poll APIs (polling plan) | Less DB work per poll |
| Poll chat fast **only on chat screens**; slower elsewhere | Cuts RPS a lot |
| Add/verify indexes for sync queries (`recipient_id, created_at`, message cursors) | Shorter connection hold time |
| Set Hikari explicitly (e.g. 20) + raise Postgres `max_connections` with headroom | Removes accidental default=10 trap |
| Keep transactions short; don’t do S3 upload inside long DB transactions | Free pool slots faster |

**Exit:** hundreds online stable on **1** properly tuned instance.

---

### Phase 2 — Horizontal scale (thousands online)

| Action | Why |
|--------|-----|
| Run **K** app instances behind a load balancer | Multiply request capacity |
| Keep \(K \times pool <\) Postgres `max_connections` | Avoid connection stampede |
| Managed Postgres with enough CPU/RAM/IOPS | DB often becomes the next wall |
| Redis sized for rate-limit + unread keys | Stays shared across instances |
| Autoscale app on CPU/RPS/p95 — not only CPU | Polling load is traffic-shaped |

**Rough planning math (still measure):**  
If one tuned instance holds ~400 online comfortably, then **3 instances ≈ ~1k online** (until DB CPU saturates).

**Optional later:** PgBouncer (connection pooler) in front of Postgres if you need many app instances without huge `max_connections`.

**Exit:** **1k+ simultaneous** foreground users with acceptable latency.

---

### Phase 3 — Protect the system at scale

| Action | Why |
|--------|-----|
| Tune `@RateLimit` for sync GETs (allow polls, block abuse) | Polling must not 429 legit users; scrapers must |
| Separate limits for upload/send vs sync | Uploads are heavier |
| Timeouts + circuit breaking on external calls (S3, SendGrid) | Don’t pin Tomcat threads forever |
| DB slow-query logging + alert on Hikari pending > 0 for sustained periods | Early warning |
| Backups, disk growth alerts for Postgres + S3 | Thousands of users = storage growth |

---

### Phase 4 — Product/infra extras (when needed)

- Push notifications (FCM/APNs) so background users don’t need polling  
- Read replicas for heavy read/sync traffic if primary CPU-bound  
- CDN already planned via `cdn-url` — keep media off the app servers  
- Revisit WebSockets only if chat UX demands it **and** you add a shared broker  

---

## 5. Suggested config starting point (to refine after Phase 0)

**Small prod Postgres (2–4 vCPU), 2 app instances, aiming ~1k online:**

| Setting | Starting value | Notes |
|---------|----------------|-------|
| `hikari.maximum-pool-size` | 20–30 / instance | Not 10; not 200 |
| App instances | 2–3 | Scale after measuring |
| Postgres `max_connections` | ≥ \(instances \times pool + 20\) | Headroom for admin/migrate |
| Chat poll | 4s on chat UI; 15–30s elsewhere | Biggest RPS saver |
| Notif poll | 10s | Keep |

Revisit after load test — **raise pool only if metrics show connection wait, not by habit**.

---

## 6. How to load test (assume already deployed)

Goal: prove how many **foreground users** / **concurrent APIs** your **deployed** stack can handle before latency or errors break.

### 6.1 What you need ready

| Item | Why |
|------|-----|
| Base URL of API (staging preferred, not blind prod) | Safe place to hammer |
| Auth: way to get JWTs for many test users | Almost all routes need auth |
| Seeded data: users, chats, messages, notifications | Empty DB under-tests indexes/data size |
| Metrics: app CPU, Hikari active/pending, Postgres connections/CPU, Redis, p95 latency, 4xx/5xx | Know *what* broke |
| Rate limits understood | Default `@RateLimit` is **50 req/60s per user per method** — polling at 4s is fine (15/min); aggressive scripts per single user will 429 |

**Prefer staging** that mirrors prod size (same instance count, similar DB). Load-testing prod risks real user impact.

### 6.2 Tools (pick one)

| Tool | Good for |
|------|----------|
| **k6** | Scripted scenarios, thresholds, easy CI later |
| **Grafana k6 Cloud / Locust** | Same idea; Locust is Python |
| **hey / ab** | Quick single-endpoint smoke only — not enough for full app |

Recommended: **k6**.

### 6.3 Scenarios to run (in order)

**A — Smoke (sanity)**  
1–5 VUs (virtual users), 1–2 minutes.  
Login + 1 poll + 1 send message.  
Must be green before scaling up.

**B — Polling realism (main test)**  
Each VU = one foreground mobile user:

1. Login (or use pre-issued token)  
2. Loop until test ends:  
   - every **4s**: chat sync/list + unread (whatever mobile will call)  
   - every **10s**: notification sync/unread  
3. Optional: ~5–10% of VUs also `POST /api/messages/send` occasionally  

Ramp:

| Stage | VUs | Duration |
|-------|-----|----------|
| Warmup | 50 | 2 min |
| Step | 100 | 3 min |
| Step | 250 | 5 min |
| Step | 500 | 5 min |
| Step | 1000 | 5 min |
| Cool | 0 | 2 min |

Stop early if error rate spikes or p95 collapses.

**C — Spike concurrent APIs**  
Many requests at once (less about poll intervals, more about in-flight):

- Sudden jump 0 → 200 → 500 → 1000 concurrent requests hitting a cheap GET (e.g. unread-count)  
- Shows Tomcat/pool behavior under burst  

**D — Write-heavy (shorter)**  
Mixed send-message + polls at 100–300 VUs.  
Finds DB write/lock issues polling alone misses.

### 6.4 Example k6 shape (sketch)

```javascript
import http from 'k6/http';
import { sleep, check } from 'k6';

export const options = {
  stages: [
    { duration: '2m', target: 50 },
    { duration: '3m', target: 100 },
    { duration: '5m', target: 250 },
    { duration: '5m', target: 500 },
    { duration: '5m', target: 1000 },
    { duration: '2m', target: 0 },
  ],
  thresholds: {
    http_req_failed: ['rate<0.01'],           // <1% errors
    http_req_duration: ['p(95)<500'],         // p95 < 500ms (tune to your SLO)
  },
};

const BASE = __ENV.BASE_URL; // e.g. https://api.staging.example.com

export default function () {
  const token = __ENV.TOKEN; // or login per VU once in setup()
  const headers = { Authorization: `Bearer ${token}` };

  // chat poll (~every 4s iteration)
  let res = http.get(`${BASE}/api/messages/unread-count`, { headers });
  check(res, { 'unread 200': (r) => r.status === 200 });

  res = http.get(`${BASE}/api/chats?page=0&size=20`, { headers });
  check(res, { 'chats 200': (r) => r.status === 200 });

  // notification poll less often: only some iterations
  if (__ITER % 3 === 0) {
    res = http.get(`${BASE}/api/notifications/unread-count`, { headers });
    check(res, { 'notif 200': (r) => r.status === 200 });
  }

  sleep(4);
}
```

**Better than one shared token:** `setup()` creates/logs in **N distinct users** (or reads a token file). One user + 1000 VUs will hit **rate limits** and lie about capacity.

Replace list URLs with **sync endpoints** once they exist (`REST_POLLING_MIGRATION_PLAN.md`).

### 6.5 What to watch while the test runs

| Signal | Healthy | Broken |
|--------|---------|--------|
| HTTP p95 | Under your SLO (e.g. 300–500ms) | Climbing with VU count |
| Error rate | &lt; 1% | 5xx, pool timeouts, 429 floods |
| Hikari active | &lt; max pool most of the time | Stuck at max |
| Hikari pending/waiting | ~0 | Sustained &gt; 0 → need pool/instances/faster SQL |
| Postgres connections | &lt; `max_connections` | Approaching max |
| Postgres CPU | Not pegged 100% | DB is the wall — bigger DB or less/cheaper queries |
| App CPU | Not pegged while DB idle | App/thread issue |
| Redis | Stable memory/CPU | Unlikely first failure at MVP scale |

### 6.6 How to read the result

Find the **largest VU level** where:

- p95 still OK  
- errors &lt; 1%  
- pool pending not sustained  

That VU count ≈ **max comfortable simultaneous foreground users** on this deployment.

Example:
- OK at 250 VUs, fails at 500 → capacity band **~250 online** on this setup  
- Then apply Phase 1/2 (cheaper polls, pool 20–30, more instances) and **re-test**

### 6.7 Safety checklist

- [ ] Use staging (or prod only with approval + off-peak)  
- [ ] Many test users/tokens (avoid one-user rate-limit false fail)  
- [ ] Don’t upload huge S3 files in the main poll test (separate upload test)  
- [ ] Cap max VUs; have a kill switch  
- [ ] Save k6 summary + metric screenshots per run  
- [ ] Re-run after each scaling change (pool, instances, sync APIs)

### 6.8 Minimal pass/fail for “ready for ~1000 online”

- Scenario **B** holds **1000 VUs** for 5 minutes  
- `http_req_failed < 1%`  
- p95 &lt; agreed SLO  
- Hikari pending not stuck high  
- Postgres connections stable  

If it fails, note **which signal broke first** (pool vs CPU vs 429 vs DB) — that tells you the next fix.

---

## 7. Success criteria

1. Load test: **1,000 foreground users** polling + light chat, p95 API under your SLO (define e.g. 300–500ms), error rate &lt; 1%  
2. Hikari **pending** not sustained near max during that test  
3. Postgres connections stable under `max_connections`  
4. Clear runbook: how to add an instance and what pool math to re-check  
5. Sync polls dominate; no full inbox download every 4s  

---

## 8. Order of work (shortest path)

1. Measure (Phase 0) — run **§6 load test**  
2. Cheap sync polls + smarter poll intervals (Phase 1)  
3. Set Hikari + Postgres connection limits deliberately (Phase 1)  
4. Add instances behind LB (Phase 2)  
5. Harden limits/alerts (Phase 3)  
6. **Re-run §6** after each change  

**Do not** start by setting pool size to hundreds — that often makes Postgres slower and burns `max_connections`.

---

## 9. Bottom line

- **Pool** = reusable DB lanes; you have **10/instance** by Boot default.  
- **API concurrency today:** ~**200** HTTP in-flight / instance, but only ~**10** DB ops at once.  
- Thousands of **accounts** ≠ thousands **online** ≠ thousands **DB queries at the same ms**.  
- Path to thousands of simultaneous API requests: **faster queries → pool ~20–30 → more instances behind LB → sized Postgres** (see §0.1).  
- Path to thousands online: same, plus **cheap polls** and smarter intervals.  
- Prove every step with a **deployed load test** (§6); don’t scale blind.
