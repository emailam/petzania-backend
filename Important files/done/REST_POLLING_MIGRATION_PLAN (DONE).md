# Plan: Replace WebSockets with Foreground REST Polling

**Branch:** `introducing-soft-deletion`  
**Status:** Planning document (not implemented yet)  
**Scope:** Notifications + Chat realtime delivery

---

## 1. Goal

Stop using WebSockets for notifications and chat.  
Use **REST only**, with the **mobile app polling while in the foreground**.

When the app is backgrounded or closed: **no live updates** until the user opens the app again.

---

## 2. Decisions (with why / pros / cons / better alternatives)

### Decision A — Remove WebSockets entirely (chat + notifications)

**Choice:** Delete WS endpoints, config, send paths, and related tests. No `/ws/chat`, no `/ws/notifications`.

**Why this is good**
- Removes the multi-instance “socket lives on one server” problem.
- Removes unauthenticated `/ws/**` surface area.
- One delivery model (REST) is easier for MVP and ops.

| Pros | Cons |
|------|------|
| Simpler backend | No instant push while app is open |
| Works the same on 1 or N instances | Chat feels slightly delayed (poll interval) |
| Fewer moving parts / fewer bugs | Mobile must own polling lifecycle |
| Safer (no public WS topics) | Re-adding WS later is extra work |

**Better alternative (later, not now)**  
Shared STOMP broker (Redis/Rabbit) + authenticated WS, if chat must feel realtime at larger scale.

---

### Decision B — Foreground polling only (no background polling)

**Choice:** Poll only while the app is open/visible. Stop timers on background/lock. No updates until open.

**Why this is good**
- Background polling drains battery and is often killed by iOS/Android.
- Matches OS reality: reliable background delivery needs push (FCM/APNs), not timers.

| Pros | Cons |
|------|------|
| Battery-friendly vs background timers | User sees nothing new until app opens |
| Predictable / allowed by OS | Missed “come back” engagement for now |
| Simple mobile implementation | — |

**Better alternative (phase 2)**  
Add FCM/APNs for background alerts; on tap/open, fetch via REST once.

---

### Decision C — Poll intervals

**Choice:**
- Notifications: **every 10 seconds** (foreground)
- Chat: **every 3–5 seconds** (foreground), app-wide (not only chat screen)

**Why this is good**
- Notifications are rare → 10s is enough.
- Chat needs faster refresh → 3–5s feels acceptable for MVP without WS.

| Pros | Cons |
|------|------|
| Simple mental model | Chat polling app-wide at 3–5s increases API traffic |
| Snappier chat than 10s | Most polls return “nothing new” |
| Easy to tune later | — |

**Better alternative (recommended optimization later)**  
Keep notifications at 10s app-wide, but:
- Chat **fast poll (3–5s) only on chat screens**
- Chat **slow poll (15–30s) elsewhere** (badges only)

Same UX where it matters, less waste elsewhere.

**Suggested starting values**
- Notifications: `10s`
- Chat: `4s` (middle of 3–5)

---

### Decision D — Performance-efficient sync APIs (do not naively re-fetch full lists every poll)

**Choice:** Add lightweight **delta/sync** endpoints so polls are cheap. Keep existing full list endpoints for screens/history.

**Why this is good**
- Full `GET /api/notifications?page=0&size=10` every 10s and full chat lists every 4s will not scale cleanly.
- Polls should ask: “Anything new since X?” and often return **304 / empty / tiny payload**.

| Pros | Cons |
|------|------|
| Low DB/CPU cost per poll | New endpoints + mobile sync state |
| Scales to more online users | Slightly more design work upfront |
| Clear contract for clients | Must define cursor/`since` carefully |

**Worse alternative (avoid)**  
Reuse only today’s heavy list endpoints for every tick.

**Also good**  
HTTP caching headers (`ETag` / `If-None-Match`) on sync endpoints for free 304s.

---

### Decision E — Backend removes all WS code in the same effort

**Choice:** Not “leave dead WS code.” Remove send calls, config, deps usage, interceptors used only by WS, and tests that exist only for WS.

**Why this is good**
- Dead code still needs maintenance and confuses future readers.
- Security config currently permits `/ws/**`; removing WS removes that hole.

| Pros | Cons |
|------|------|
| Clean architecture | Larger PR / more test updates |
| No accidental WS reliance | — |

**Weaker alternative**  
Leave WS code unused. Faster short-term, messier long-term.

---

### Decision F — No push notifications in this phase

**Choice:** Document FCM/APNs as a later phase. This plan does not implement them.

**Why this is good**
- Unblocks MVP without mobile push infra.
- Keeps scope small.

| Pros | Cons |
|------|------|
| Faster delivery | No alerts when app closed |
| Less vendor/config work | Users must open app to see updates |

**Better later**  
Push for “new message / new notification” → app opens → REST sync.

---

## 3. Target architecture

```
Mobile app (foreground)
  │
  ├─ every ~10s → GET notification sync (since cursor)
  ├─ every ~4s  → GET chat sync (since cursor)
  ├─ on app open / resume → immediate sync both
  └─ on background → stop all polling

Backend
  │
  ├─ Postgres = source of truth (notifications, messages)
  ├─ REST write APIs unchanged (send message, follow, etc.)
  └─ NO WebSocket broker / endpoints
```

**Realtime model after this change**
- Write path saves to DB.
- Read path is polling/sync.
- Sync answers a simple question: **"anything new since X?"** (boolean flag), not exact counts.
- No server→client push channel.

---

## 4. Current state (what exists today)

### WebSocket
- Endpoints: `/ws/notifications`, `/ws/chat` (`WebSocketConfig`)
- Broker: in-memory `enableSimpleBroker` (multi-instance unsafe)
- Security: `/ws/**` is `permitAll`
- Notification pushes: `/user/{id}/queue/notifications`, `.../notification-count`
- Chat pushes: `/topic/{userId}/messages`, `.../unread-count`, reactions/events

### REST already available (keep / reuse)
**Notifications**
- `GET /api/notifications`
- `GET /api/notifications/unread-count`
- `PUT /api/notifications/mark-read/{id}`
- `PUT /api/notifications/mark-all-read`
- `DELETE /api/notifications/{id}`

**Chat / messages**
- `GET /api/chats`
- `GET /api/messages/unread-count`
- `GET /api/messages/chat/{chatId}`
- `POST /api/messages/send`
- status / edit / reaction / delete endpoints

These remain for screens and actions. Polling should prefer **new sync endpoints** below. The `unread-count` endpoints are no longer needed for the UI (we show a "new" dot, not a number) and can be dropped or left unused.

---

## 5. Proposed efficient sync API design

### 5.1 Notification sync

`GET /api/notifications/sync?since={isoInstant}&limit={n}`

**Returns (example shape)**
```json
{
  "hasNew": true,
  "items": [
    {
      "notificationId": "...",
      "type": "NEW_FOLLOWER",
      "status": "UNREAD",
      "message": "...",
      "createdAt": "...",
      "deleted": false
    }
  ],
  "nextSince": "2026-07-20T16:00:00Z"
}
```

**Rules**
- `since` optional → first open returns recent window or empty + `hasNew` only.
- `hasNew` = "there is at least one unread notification" → mobile shows a **dot/badge, not a number**.
- Include soft-deleted / read changes if mobile must reconcile inbox (or return tombstones with `deleted: true`).
- Support `ETag` based on `(userId, hasNew, latestNotifTimestamp)` → `304 Not Modified` when unchanged.

**Why**  
One cheap call replaces “list + unread-count” every 10s. No exact count to keep in sync — just "new or not".

**Indexes to verify/add**
- `(recipient_id, created_at DESC)`
- existing recipient index may be enough initially; measure under load.

---

### 5.2 Chat sync (app-wide)

`GET /api/chats/sync?since={isoInstant}`

**Returns (example shape)**
```json
{
  "hasNew": true,
  "chats": [
    {
      "chatId": "...",
      "userChatId": "...",
      "hasNew": true,
      "updatedAt": "...",
      "lastMessage": {
        "messageId": "...",
        "content": "...",
        "senderId": "...",
        "createdAt": "...",
        "status": "SENT"
      }
    }
  ],
  "nextSince": "2026-07-20T16:00:00Z"
}
```

**Rules**
- Return only chats changed since `since` (new message, edit, delete, reaction, read change, chat metadata).
- Top-level `hasNew` = "any chat has unread" → app-wide dot on the Chat tab.
- Per-chat `hasNew` = "this chat has unread" → dot on that row, **not a number**.
- Empty `chats` + unchanged `hasNew` → ideally `304` via ETag.
- Do **not** return full message history here.

**Why**  
App-wide 3–5s polling needs a tiny payload. Full per-chat history would be too heavy.

---

### 5.3 Open-chat message sync (when a chat thread is open)

`GET /api/messages/sync?chatId={id}&afterId={uuid}`  
or `...&since={isoInstant}`

**Returns**
- New/edited/deleted messages + reaction changes since cursor
- Prefer `afterId`/monotonic ordering if available; otherwise `since` + stable sort

**Why**  
App-wide sync updates badges/previews; thread sync updates the open conversation cheaply.

**Mobile behavior**
- App foreground: always run chat **list sync** every 3–5s.
- Additionally, if a thread is open: run **message sync** for that `chatId` every 3–5s (can share the same timer).

---

### 5.4 Optional combined poll (advanced, maybe phase 1.1)

`GET /api/realtime/sync?notifSince=...&chatSince=...`

One round-trip for both domains.

| Pros | Cons |
|------|------|
| Half the connections vs two polls | Couples modules |
| Good for mobile radio use | Harder caching/ETag granularity |

**Recommendation:** ship separate sync endpoints first; combine only if profiling shows connection overhead matters.

---

## 6. Backend removal checklist

### 6.1 Config / security / deps
- [ ] Delete `WebSocketConfig`
- [ ] Delete WS-only interceptors if unused elsewhere:
  - `MaintenanceHandshakeInterceptor`
  - `MaintenanceChannelInterceptor`
  - Keep HTTP `MaintenanceFilter` behavior intact
- [ ] Remove `/ws/**` from `SecurityConfig` permit list
- [ ] Remove `spring-boot-starter-websocket` (and websocket-only bits) from `pom.xml` if nothing else needs them
- [ ] Confirm maintenance mode still blocks HTTP APIs as intended

### 6.2 Notification module
- [ ] Remove `NotificationWebSocketService` + `INotificationWebSocketService`
- [ ] Remove WS calls from `NotificationSendingService` (keep DB save + Redis incr)
- [ ] Remove WS count pushes from `NotificationService` (mark read/delete)
- [ ] Delete `WebSocketServiceTest`; update unit tests that mock WS
- [ ] Keep `NotificationPublisher` + persist path

### 6.3 Chat module
- [ ] Remove `SimpMessagingTemplate` from `MessageService` and `ChatService`
- [ ] Remove helper methods that only publish WS events
- [ ] Keep unread increments/decrements in DB
- [ ] Update `MessageServiceTest`, `ChatServiceTest`, integration tests that mock `SimpMessagingTemplate`
- [ ] Remove `MessageEventDTO` / reaction event DTOs **only if** unused after WS removal (or keep if sync API reuses shapes)

### 6.4 Add sync APIs
- [ ] Notification sync controller/service/repo queries
- [ ] Chat sync controller/service/repo queries
- [ ] Message sync for open thread
- [ ] ETag / 304 support
- [ ] Indexes + explain plans for sync queries
- [ ] Rate limits tuned for poll frequency (see §8)

---

## 7. Mobile client plan

### 7.1 Lifecycle
1. App enters foreground → sync notifications + chats **immediately**
2. Start timers:
   - notifications every **10s**
   - chats every **3–5s** (start with **4s**)
3. App backgrounds / screen off → **cancel timers**
4. On resume → immediate sync again, then restart timers

### 7.2 Local state
- Store `notifSince`, `chatSince`, and per-open-chat message cursor
- Apply deltas to local cache/UI
- On auth logout: clear cursors

### 7.3 Write path UX
- `POST /api/messages/send` response should update UI immediately (optimistic or use response body)
- Do not wait for next poll to show the sender’s own message

### 7.4 Error handling
- Transient poll failure → keep old UI, retry next tick
- `401` → stop polling, re-auth
- Backoff if server returns `429`

---

## 8. Performance & capacity notes

### Rough traffic
- 1,000 online users:
  - notif 10s → ~100 req/s
  - chat 4s → ~250 req/s
  - total ~350 req/s if both always run
- Early MVP: fine if sync endpoints stay cheap
- Make sync queries indexed and allocation-light (no giant joins, no full history)

### Rate limiting
Current controllers use `@RateLimit`. Polling will hit limits if thresholds are low.

**Plan**
- Raise limits for sync GETs, or
- Dedicated higher budget for `/sync` endpoints, still protected against abuse

### Efficiency rules for implementation
1. Prefer `304` when nothing changed
2. Compute `hasNew` with a cheap `EXISTS(... WHERE status = 'UNREAD')` query, not a full count
3. Cap `limit` on sync responses
4. Avoid N+1 queries (batch last messages for changed chats)
5. Log poll p95 latency; alert if sync endpoints slow down

---

## 9. Implementation phases

### Phase 0 — Agree & baseline
- Confirm this plan
- Measure current WS usages in mobile (to remove)
- Note current rate-limit thresholds

### Phase 1 — Backend: add sync APIs (WS still present temporarily OK)
- Ship sync endpoints + tests
- Mobile can start dual-running (WS + poll) if needed for a short migrate window  
  **This plan prefers a hard cut**, but dual-run is a safer rollout alternative:

| Hard cut | Dual-run |
|----------|----------|
| Faster cleanup | Safer migrate |
| Risk if mobile not ready | Temporary complexity |

**Recommended:** hard cut only if mobile ships in the same release. Otherwise dual-run for one release.

### Phase 2 — Mobile switches to polling
- Foreground timers only
- Immediate sync on resume
- Remove WS client code

### Phase 3 — Backend deletes WebSocket
- Remove config, sends, deps, tests
- Verify CI green

### Phase 4 — Later (out of scope now)
- FCM/APNs for background
- Optional adaptive polling (fast on chat screen, slow elsewhere)
- Optional shared WS broker if product demands true realtime again

---

## 10. Testing plan

### Backend
- Unit: sending notification no longer touches WS
- Unit: message send updates unread without messaging template
- Integration: sync returns only deltas after `since`
- Integration: ETag 304 path
- Integration: soft-deleted notifications appear as tombstones (if designed)
- Load smoke: sync endpoint under concurrent polls
- Ensure maintenance mode still works over HTTP

### Mobile
- Foreground polling starts/stops correctly
- Resume triggers immediate sync
- Own sent message appears without waiting for poll
- "New" dot/badge matches sync `hasNew` payloads
- Airplane mode → recovery on next successful poll

---

## 11. Risks & mitigations

| Risk | Mitigation |
|------|------------|
| Chat feels laggy | 3–5s poll + optimistic send UI |
| Too much traffic app-wide | Cheap sync + 304; later slow poll off chat screens |
| Rate limit blocks polls | Tune `@RateLimit` for sync GETs |
| Cursor clock skew | Prefer server `nextSince` / IDs over raw client clocks |
| Missed deletes/edits | Sync must include edit/delete/reaction events or tombstones |
| Team forgets WS leftovers | Phase 3 checklist + search CI for `SimpMessagingTemplate` |

---

## 12. Success criteria

1. No `/ws/**` endpoints in the running app
2. No `SimpMessagingTemplate` usage in main code
3. Notifications "new" indicator updates in foreground within ~10s
4. Chat list / "new" indicator updates in foreground within ~3–5s
5. Open thread stays consistent via message sync
6. App background uses no polling
7. Multi-instance deployments behave correctly (REST only)
8. Sync endpoints stay fast under expected online-user load

---

## 13. Concrete file touch list (expected)

**Remove / gut**
- `fauna/src/main/java/com/example/fauna/_common/config/WebSocketConfig.java`
- `fauna/src/main/java/com/example/fauna/app/websocket_interceptors/*` (if WS-only)
- `fauna/src/main/java/com/example/fauna/notification/service/impl/NotificationWebSocketService.java`
- `fauna/src/main/java/com/example/fauna/notification/service/contract/INotificationWebSocketService.java`
- WS mocks/tests under notification + chat + app interceptors

**Edit**
- `NotificationSendingService`, `NotificationService`
- `MessageService`, `ChatService`
- `SecurityConfig`
- `pom.xml`
- Related unit/integration tests

**Add**
- Notification sync API (controller/service/dto/repo query)
- Chat sync API
- Message sync API
- Tests for sync + 304 behavior

---

## 14. Open points to confirm during implementation

1. Exact chat interval: **3, 4, or 5 seconds**? (plan default **4s**) answer = 4
2. Hard-cut WS vs one release dual-run?
3. Should notification sync return tombstones for deletes, or should mobile refetch inbox when `hasNew` flips?
4. Rate-limit numbers for sync endpoints in each environment

---

## 15. Summary

We will make Petzania’s chat and notifications **REST + foreground polling**, fully remove WebSockets, and invest in **cheap sync APIs** so 10s / 3–5s polling stays efficient. Background delivery is deferred to a future push-notification phase. This trades instant push for **reliability, simplicity, and correct multi-instance behavior**, which is the right MVP tradeoff.
