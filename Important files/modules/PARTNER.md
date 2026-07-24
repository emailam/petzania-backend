# Partner / Matchmaking

**Complexity rank:** 8 / 11  
**Base path:** `/api/partner`  
**Purpose:** Breeding partner discovery, requests, matches

---

## Architecture

```mermaid
flowchart TB
    PrtC[PartnerController] --> MS[MatchmakingService]
    MS --> PR[(pets)]
    MS --> UR[(users)]
    MS --> PPR[(pet_partner_requests)]
    MS --> PM[(pet_matches)]
    MS --> FC[PartnerFeedCache / Redis 60s]
    MS --> BG[BlockGuard]
    MS --> NP[NotificationPublisher]
    PR -->|ranked SQL| Feed[Species, gender, distance, breed, bio]
```

**Rule:** Single pet (no active match) + owner has location → in feed automatically.

---

## Lifecycle

```mermaid
flowchart LR
    A[Single pet] --> B[Feed]
    B --> C[Request]
    C --> D[Match]
    D --> E[End match]
    E --> A
```

---

## Client → Backend flows

| Flow | API |
|------|-----|
| Browse | `GET /api/partner/feed?petId=&page=&refresh=` |
| Send request | `POST /api/partner/requests` |
| Incoming / outgoing | `GET .../requests/incoming` / `outgoing` |
| Accept / reject | `POST .../requests/{id}/accept` or `reject` |
| Active matches | `GET /api/partner/matches?petId=` |
| End partnership | `POST /api/partner/matches/{id}/end` |

---

## Usage scenarios

1. **Find partner** — open feed for single pet → browse → send request.
2. **Receive request** — notification → accept → both pets matched, leave feed.
3. **Coordinate** — client creates chat with other owner (`POST /api/chats/user/{id}`).
4. **End match** — either owner ends → pets return to feed.
5. **Block** — pending requests cancelled; no new requests between owners.

---

## Issues

| Severity | Issue | Notes |
|----------|-------|-------|
| Accepted | Rejected pets can reappear in feed | OK for MVP |
| Accepted | Duplicate request race | Rare |
| Accepted | Feed cached 60s | Use `refresh=true` |
| Low | Matched pet cannot browse until match ended | By design |
