# Activity

**Complexity rank:** 6 / 11  
**Base path:** `/api/activities`  
**Purpose:** Opt-in social posts + following feed

---

## Architecture

```mermaid
flowchart LR
    AC[ActivityController] --> AS[ActivityService]
    AS --> AR[(activities)]
    AS --> ARR[(activity_reactions)]
    AS --> FR[(follows)] --> Feed[Following feed]
    AS --> NP[NotificationPublisher]
```

**Share types:** `NEW_PET`, `MATCHED`, `RELATIONSHIP_ENDED` — user opt-in, not automatic.

---

## Client → Backend flows

| Flow | API |
|------|-----|
| Share | `POST /api/activities/share` `{ type, matchId or subjectPetId }` |
| Feed | `GET /api/activities/feed?page=` — following only |
| React | `PUT /api/activities/{id}/reactions` |
| Remove reaction | `DELETE /api/activities/{id}/reactions` |
| Delete own | `DELETE /api/activities/{id}` |

---

## Usage scenarios

1. **Share new pet** — post `NEW_PET` → followers see in feed.
2. **Share match** — after accept, optionally post `MATCHED`.
3. **Engage** — react → author gets notification.
4. **End relationship** — optionally share `RELATIONSHIP_ENDED`.

---

## Issues

| Severity | Issue | Notes |
|----------|-------|-------|
| Accepted | Anyone in feed can react | Public activities OK |
| Fixed | Activities soft-deleted on account delete | Done |
