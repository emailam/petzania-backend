# Notifications

**Complexity rank:** 2 / 11  
**Base path:** `/api/notifications`  
**Purpose:** In-app notification inbox (Postgres only)

---

## Architecture

```mermaid
flowchart LR
    subgraph Producers
        Social[SocialService]
        Partner[MatchmakingService]
        Activity[ActivityService]
    end
    NP[NotificationPublisher] --> NSS[NotificationSendingService]
    NSS --> NR[(notifications)]
    NC[NotificationController] --> NS[NotificationService] --> NR
    Social --> NP
    Partner --> NP
    Activity --> NP
```

**Types:** `NEW_FOLLOWER`, `PET_PARTNER_REQUEST`, `PET_PARTNER_MATCH`, `PET_PARTNER_ENDED`, `ACTIVITY_REACTION`

**Delivery:** Postgres inbox — no push, no WebSocket, no Redis counter.

---

## Client → Backend flows

| Flow | API |
|------|-----|
| Load inbox | `GET /api/notifications?page=&size=` |
| Mark read | `PUT /api/notifications/mark-read/{id}` |
| Mark all read | `PUT /api/notifications/mark-all-read` |
| Delete | `DELETE /api/notifications/{id}` |
| Poll | Re-fetch page 0 ~every 10s while app open |

---

## Usage scenarios

1. **Partner request** — `PET_PARTNER_REQUEST` → tap → requests screen.
2. **New follower** — `NEW_FOLLOWER` (best-effort notify).
3. **Activity reaction** — author gets `ACTIVITY_REACTION`.
4. **Badge** — client counts `UNREAD` rows from paginated list.

---

## Issues

| Severity | Issue | Notes |
|----------|-------|-------|
| Accepted | No unread count endpoint | Derive from list |
| Accepted | Old notifications from blocked users remain | By design |
| Accepted | Best-effort for follow/reaction | Main action still succeeds |
| Low | No push when backgrounded | Foreground polling only |
