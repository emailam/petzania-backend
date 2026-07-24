# Common — Security & Infrastructure

**Complexity rank:** 11 / 11 (most complex — cross-cutting)  
**Package:** `_common`  
**Purpose:** JWT auth, filters, rate limiting, presence, revoked tokens

---

## Architecture

```mermaid
flowchart LR
    Req[HTTP Request] --> RIF[RequestIdFilter]
    RIF --> JWT[JWTFilter]
    JWT --> MF[MaintenanceFilter]
    MF --> Ctrl[Controllers]
    JWT -->|load user| UDS[MyUserDetailsService]
    JWT -->|revoked?| RTS[RefreshTokenService]
    JWT -->|online| PS[PresenceService / Redis]
    Ctrl --> RL[RateLimitAspect / Redis]
```

**Key classes:** `JWTService`, `JWTFilter`, `SecurityConfig`, `RefreshTokenService`, `RevokedToken`, `RateLimitService`, `PresenceService`

---

## Client → Backend flows

| Flow | Client | Backend |
|------|--------|---------|
| Protected API | `Authorization: Bearer <access JWT>` | Checks `typ=access`, not revoked, user enabled + not blocked |
| Refresh | `POST /api/user/auth/refresh-token` | Requires `typ=refresh`; returns new access token |
| Logout | `POST /api/user/auth/logout` + access header | Revokes refresh + access in `revoked_tokens` |
| Rate limit | Any `@RateLimit` endpoint | Redis counter per user + method |

---

## Usage scenarios

1. **Every authenticated request** — JWT filter runs before controllers.
2. **Blocked or soft-deleted user** — next API call returns 401.
3. **Refresh token on API route** — rejected (401); must use refresh endpoint only.
4. **Presence** — successful user auth touches Redis (online tracking).

---

## Issues

| Severity | Issue | Notes |
|----------|-------|-------|
| Ops | CORS hardcoded to `https://localhost:5173` | Set prod origin(s) before deploy |
| Accepted | Rate limit get-then-set race | Fine for MVP burst limits |
| Accepted | No `@RateLimit` on public auth endpoints | OK for now |
