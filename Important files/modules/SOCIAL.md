# Social (Follow & Block)

**Complexity rank:** 4 / 11  
**Base path:** `/api/friends`  
**Purpose:** Follow graph + user blocking

---

## Architecture

```mermaid
flowchart TB
    SC[SocialController] --> SS[SocialService]
    SS --> FR[(follows)]
    SS --> BR[(blocks)]
    SS --> BG[BlockGuard]
    SS --> NP[NotificationPublisher]
    SS --> PPR[Cancel pending partner requests]
```

---

## Client → Backend flows

| Flow | API |
|------|-----|
| Follow | `POST /api/friends/follow/{userId}` |
| Unfollow | `PUT /api/friends/unfollow/{userId}` |
| Block | `POST /api/friends/block/{userId}` |
| Unblock | `PUT /api/friends/unblock/{userId}` |
| Followers / following | `GET /api/friends/get-followers/{userId}` etc. |
| Check block | `GET /api/friends/is-blocking-exists/{id}` |

---

## Usage scenarios

1. **Build activity feed** — follow users → their shares appear in activity feed.
2. **Block harasser** — block unfollows, cancels partner requests, blocks chat writes.
3. **Discover users** — suggested users by follower count.

**Block side effects:** unfollow both ways, cancel pending partner requests, `BlockGuard` on chat/partner writes.

---

## Issues

| Severity | Issue | Notes |
|----------|-------|-------|
| Accepted | Public follower/following lists | By design for MVP |
| Fixed | Block cancels pending partner requests | Done |
