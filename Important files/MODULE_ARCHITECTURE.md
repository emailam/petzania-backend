# Module Architecture — Index

**Branch:** `introducing-soft-deletion`  
**Stack:** Spring Boot · Postgres · Redis · S3 · SendGrid  
**Auth:** JWT (`typ=access` / `typ=refresh`) · REST + client polling

---

## System overview

```mermaid
flowchart TB
    Client[Mobile / Web Client]
    API[Spring REST API]
    JWT[JWTFilter + SecurityConfig]
    PG[(Postgres)]
    Redis[(Redis)]
    S3[(S3 + CDN)]

    Client -->|Bearer JWT| JWT --> API
    API --> PG
    API --> Redis
    API --> S3
    API -->|email| SendGrid[SendGrid]
```

---

## Module overview (simplest → most complex)

Ranked by: endpoint count, state/rules, cross-module coupling, and infra surface.

| # | Module | Base path | Why this rank |
|---|--------|-----------|---------------|
| 1 | App | `/api/status` | 1 public read; no auth |
| 2 | Notifications | `/api/notifications` | Inbox CRUD only; others write to it |
| 3 | Cloud / Media | `/api/cloud/files` | Upload/delete pipeline; few rules |
| 4 | Social | `/api/friends` | Follow/block; moderate side effects |
| 5 | Pet | `/api/pet` | CRUD + cache + delete cleanup |
| 6 | Activity | `/api/activities` | Share types + following feed + reactions |
| 7 | Chat & Messages | `/api/chats`, `/api/messages` | Two APIs; message lifecycle + block rules |
| 8 | Partner | `/api/partner` | Ranked feed, requests, matches, cache |
| 9 | User / Auth | `/api/user/auth` | JWT, OTP, email, deletion orchestrator |
| 10 | Admin | `/api/admin` | Second auth realm + maintenance config |
| 11 | Common | filters, JWT, rate limit | Wraps every request; not a feature module |

**Also see:** [IMMEDIATE_FIXES_BY_MODULE.md](IMMEDIATE_FIXES_BY_MODULE.md) · [AWS_ALERTS.md](AWS_ALERTS.md)

---

## Client polling (MVP)

| Screen | Interval | Endpoint |
|--------|----------|----------|
| Notifications | ~10s | `GET /api/notifications?page=0` |
| Chat list | ~5s | `GET /api/chats` |
| Open thread | ~3–5s | `GET /api/messages/chat/{id}?page=0` |
| Partner feed | on demand | `GET /api/partner/feed` (`refresh=true` to bust cache) |
| Activity feed | on tab focus | `GET /api/activities/feed` |

---

## Global ops (before prod)

| Item | Action |
|------|--------|
| CORS | Add production frontend origin in `SecurityConfig` |
| Flyway V42–V46 | Run on staging/prod DB |
| Secrets | JWT, DB, AWS, SendGrid via env |
| HTTPS + RDS backups | Infra |
| CloudWatch | See `AWS_ALERTS.md` |
