# Module Architecture — Petzania Backend

**Branch:** `introducing-soft-deletion`  
**Stack:** Spring Boot · Postgres · Redis (cache + rate limit) · S3 · SendGrid  
**Auth:** JWT Bearer (`typ=access` on API, `typ=refresh` on refresh routes)  
**Updates:** REST + client polling (no WebSockets, no sync endpoints)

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

| Module | Base path | Purpose |
|--------|-----------|---------|
| App | `/api/status` | Maintenance flag |
| User | `/api/user/auth` | Signup, login, profile |
| Pet | `/api/pet`, `/api/user/{id}/pets` | Pet CRUD |
| Partner | `/api/partner` | Breeding matchmaking |
| Social | `/api/friends` | Follow + block |
| Activity | `/api/activities` | Social feed posts |
| Chat | `/api/chats` | 1:1 chat threads |
| Message | `/api/messages` | Messages in a chat |
| Notification | `/api/notifications` | In-app inbox |
| Cloud | `/api/cloud/files` | Media upload/delete |
| Admin | `/api/admin` | Admin auth + config |
| Common | filters, JWT, rate limit | Cross-cutting |

---

## 1. Common (Security & infra)

### Architecture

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

**Components:** `JWTService`, `JWTFilter`, `SecurityConfig`, `RefreshTokenService`, `RevokedToken`, `RateLimitService`, `PresenceService`

### Client flows

| Flow | Client | Backend |
|------|--------|---------|
| Call protected API | `Authorization: Bearer <access JWT>` | Filter checks `typ=access`, not revoked, user enabled + not blocked |
| Refresh session | `POST /api/user/auth/refresh-token` with refresh JWT | Must have `typ=refresh`; returns new access token |
| Logout | `POST /api/user/auth/logout` + access header | Revokes refresh + access in `revoked_tokens` |
| Rate limited | Any `@RateLimit` endpoint | Redis counter per user + method |

### Scenarios

- **Every authenticated request** goes through JWT filter before hitting business logic.
- **Blocked or soft-deleted user** → 401 on next API call.
- **Refresh token on API route** → treated as unauthenticated (401).

### Issues

| Severity | Issue | Notes |
|----------|-------|-------|
| Ops | CORS hardcoded to `https://localhost:5173` | Set prod origin(s) before deploy |
| Accepted | Rate limit get-then-set race | Fine for MVP burst limits |
| Accepted | No `@RateLimit` on public auth endpoints | OK for now |

---

## 2. User / Auth

### Architecture

```mermaid
flowchart TB
    UC[UserController] --> US[UserService]
    US --> UR[(users)]
    US --> JWT[JWTService]
    US --> RTS[RefreshTokenService]
    US --> ES[EmailService / SendGrid]
    US --> UDO[UserDeletionOrchestrator]
    US --> UCC[UserCoreCache / Redis]
    UDO -->|soft-delete cascade| AllModules[Chat, Partner, Pet, ...]
```

**Entities:** `User` (soft-delete, OTP, blocked flag, lat/long for matching)

### Client flows

| Flow | Steps |
|------|-------|
| **Signup** | `POST /signup` → OTP email → `PUT /verify` → login |
| **Login** | `POST /login` → `{ accessToken, refreshToken, userId }` |
| **Profile** | `PATCH /{id}` — location required for partner feed |
| **Change password** | `PUT /change-password` — needs `currentPassword` |
| **Reset password** | send OTP → verify → reset (does **not** revoke other sessions) |
| **Delete account** | `DELETE /delete` → orchestrator soft-deletes all user data |

### Scenarios

1. **New user onboarding** — register, verify email, set profile + location, create pet.
2. **Session refresh** — access expires (~15m), client calls refresh endpoint.
3. **Admin block** — `POST /block` (admin only); user's existing JWT stops working on next request.
4. **Account deletion** — user deletes self; all pets, chats, matches, activities soft-deleted.

### Issues

| Severity | Issue | Notes |
|----------|-------|-------|
| Accepted | Password reset does not revoke sessions | By design |
| Accepted | Signup succeeds if verification email fails | Use `resend-otp` |
| Accepted | `changePassword` does not revoke refresh tokens | By design |

---

## 3. Pet

### Architecture

```mermaid
flowchart LR
    PC[PetController] --> PS[PetService]
    PS --> PR[(pets)]
    PS --> Cache[Redis pet cache]
    PS --> MS[MediaService]
    PS --> AR[ActivityRepository]
    PS --> PFC[PartnerFeedCache evict]
```

**Key fields:** species, breed, gender, DOB, description, gallery media IDs, owner `userId`

### Client flows

| Flow | API |
|------|-----|
| Create pet | `POST /api/pet` |
| View any pet | `GET /api/pet/{petId}` — public to authenticated users |
| List user's pets | `GET /api/user/{userId}/pets` |
| Update | `PATCH /api/pet/{petId}` — owner only; evicts partner feed cache |
| Delete | `DELETE /api/pet/{petId}` — soft-delete; ends matches, cancels requests, cleans activities |

### Scenarios

1. **Add pet after signup** — create pet → optionally upload gallery via Cloud → pet appears in partner feed if single.
2. **Browse own pets** — pick one to open partner feed.
3. **Update bio/breed** — affects ranking in partner feed after cache evict.

### Issues

| Severity | Issue | Notes |
|----------|-------|-------|
| Accepted | Public pet profiles | Any logged-in user can read |
| Accepted | Soft-deleted pet may linger in Redis briefly | Evicted on delete; TTL bounds staleness |
| Ops | Owner location on **User**, not Pet | User must set lat/long for distance matching |

---

## 4. Partner / Matchmaking

### Architecture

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
    PR -->|ranked SQL| Feed[Species, gender, distance, breed, bio score]
```

**Rule:** Single pet (no active match) + owner has location → in feed automatically. No opt-in profile.

### Client flows

| Flow | API |
|------|-----|
| Browse candidates | `GET /api/partner/feed?petId=&page=&refresh=` |
| Send request | `POST /api/partner/requests` `{ fromPetId, toPetId }` |
| Incoming / outgoing | `GET .../requests/incoming` / `outgoing` |
| Accept / reject | `POST .../requests/{id}/accept` or `reject` |
| Active match | `GET /api/partner/matches?petId=` |
| End partnership | `POST /api/partner/matches/{id}/end` |

### Scenarios

1. **Find a breeding partner** — open feed for single pet → swipe/list candidates → send request.
2. **Receive request** — notification → accept → both pets matched → both leave feed.
3. **Coordinate after match** — client creates chat with other owner (`POST /api/chats/user/{id}`).
4. **End match** — either owner ends → pets return to feed (after cache evict).
5. **Block user** — pending requests between owners cancelled; cannot send new requests.

### Issues

| Severity | Issue | Notes |
|----------|-------|-------|
| Accepted | Rejected pets can reappear in feed | OK for MVP |
| Accepted | Duplicate request race | Rare; DB constraints help |
| Accepted | Feed page cached 60s | Use `refresh=true` to bypass |
| Low | Matched pet cannot browse until match ended | By design |

---

## 5. Chat & Messages

Two controllers, one domain: **1:1 conversations**.

### Architecture

```mermaid
flowchart TB
    subgraph Chat
        CC[ChatController] --> CS[ChatService]
        CS --> CR[(chats)]
        CS --> UCR[(user_chats)]
    end
    subgraph Messages
        MC[MessageController] --> MSg[MessageService]
        MSg --> MR[(messages)]
        MSg --> MRR[(message_reactions)]
        MSg --> Cloud[MediaService for attachments]
    end
    CS --> BG[BlockGuard]
    MSg --> BG
```

**Models:** `Chat` (user1, user2) · `UserChat` (per-user inbox: pin, mute) · `Message` (text/file, status, `clientMessageId`)

### Client flows

| Flow | API |
|------|-----|
| Start chat | `POST /api/chats/user/{otherUserId}` |
| List inbox | `GET /api/chats` |
| Thread history | `GET /api/messages/chat/{chatId}?page=&size=` |
| Send text | `POST /api/messages/send` `{ chatId, content, clientMessageId? }` |
| Send file | Upload media → send with `{ isFile: true, mediaId }` |
| Read receipt | `PATCH /api/messages/{id}/status` → `READ` |
| Hide chat (one-sided) | `DELETE /api/chats/user/{userChatId}` |
| Poll for updates | Re-fetch `GET /api/chats` + `GET /api/messages/chat/{chatId}?page=0` |

### Scenarios

1. **Post-match messaging** — accept partner request → create chat with other owner → send messages.
2. **Message from profile** — tap Message → `POST /api/chats/user/{id}` → open thread.
3. **Foreground refresh** — poll chat list + first page of open thread every few seconds.
4. **Blocked user** — can still read old thread; send/edit/delete/react blocked.
5. **Deleted own chat** — thread hidden; must `POST /api/chats/user/{id}` again before sending.

### Issues

| Severity | Issue | Notes |
|----------|-------|-------|
| Accepted | No unread badge API | Unread column removed (V46) |
| Accepted | One-sided delete blocks send until re-open | By design |
| Accepted | No sync/ETag endpoints | Use pagination polling |
| Low | Read status only; no server-side unread count | Client tracks locally if needed |

---

## 6. Notifications

### Architecture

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

**Delivery:** Postgres inbox only (no push, no WebSocket, no Redis unread counter).

### Client flows

| Flow | API |
|------|-----|
| Load inbox | `GET /api/notifications?page=&size=` |
| Mark read | `PUT /api/notifications/mark-read/{id}` |
| Mark all read | `PUT /api/notifications/mark-all-read` |
| Delete | `DELETE /api/notifications/{id}` |
| Poll | Re-fetch page 0 periodically while app open |

### Scenarios

1. **Partner request** — recipient sees `PET_PARTNER_REQUEST`; tap → requests screen.
2. **New follower** — `NEW_FOLLOWER` (best-effort; follow still succeeds if notify fails).
3. **Activity reaction** — author gets `ACTIVITY_REACTION`.
4. **Badge** — client counts rows with `status=UNREAD` from paginated list (no dedicated count API).

### Issues

| Severity | Issue | Notes |
|----------|-------|-------|
| Accepted | No unread count endpoint | Derive from list or track client-side |
| Accepted | Old notifications from blocked users remain | By design |
| Accepted | Best-effort notify for follow/reaction | Main action succeeds if notify fails |
| Low | No push when app backgrounded | Foreground polling only for MVP |

---

## 7. Social (Follow & Block)

### Architecture

```mermaid
flowchart TB
    SC[SocialController] --> SS[SocialService]
    SS --> FR[(follows)]
    SS --> BR[(blocks)]
    SS --> BG[BlockGuard]
    SS --> NP[NotificationPublisher]
    SS --> PPR[(cancel pending partner requests)]
```

### Client flows

| Flow | API |
|------|-----|
| Follow | `POST /api/friends/follow/{userId}` |
| Unfollow | `PUT /api/friends/unfollow/{userId}` |
| Block | `POST /api/friends/block/{userId}` — also unfollows + cancels partner requests |
| Lists | `GET /api/friends/get-followers/{userId}` etc. — **public** to any authenticated user |
| Check block | `GET /api/friends/is-blocking-exists/{id}` |

### Scenarios

1. **Build feed** — follow users → their activities appear in `/api/activities/feed`.
2. **Block harasser** — block → cannot follow, partner request, or chat write.
3. **Discover users** — suggested users via follower count.

### Issues

| Severity | Issue | Notes |
|----------|-------|-------|
| Accepted | Public follower/following lists | By design for MVP |
| Fixed | Block cancels pending partner requests | Done |

---

## 8. Activity

### Architecture

```mermaid
flowchart LR
    AC[ActivityController] --> AS[ActivityService]
    AS --> AR[(activities)]
    AS --> ARR[(activity_reactions)]
    AS --> FR[(follows)] --> Feed[Following feed query]
    AS --> NP[NotificationPublisher]
```

**Types:** `NEW_PET`, `MATCHED`, `RELATIONSHIP_ENDED` — user opt-in share, not automatic.

### Client flows

| Flow | API |
|------|-----|
| Share event | `POST /api/activities/share` `{ type, matchId or subjectPetId }` |
| Home feed | `GET /api/activities/feed?page=` — **following only** |
| React | `PUT /api/activities/{id}/reactions` |
| Delete own | `DELETE /api/activities/{id}` |

### Scenarios

1. **Share new pet** — user posts `NEW_PET` → followers see in feed.
2. **Share match** — after accept, optionally share `MATCHED`.
3. **Engage** — react → author gets notification.

### Issues

| Severity | Issue | Notes |
|----------|-------|-------|
| Accepted | Anyone in feed can react (not followers-only) | Public activities OK |
| Fixed | Activities soft-deleted on account delete | Done |

---

## 9. Cloud / Media

### Architecture

```mermaid
flowchart LR
    ClC[CloudController] --> CS[CloudService]
    CS --> MR[(media)]
    CS --> S3[(S3)]
    CS --> MS[MediaService validate]
    MS -->|resolve URL| CDN[CDN URL]
```

**Purposes:** `PROFILE_PICTURE`, `PET_GALLERY`, `VACCINE_RECORD`, `CHAT_ATTACHMENT`  
**Validation:** magic-byte check, size limits, blocked extensions — no decompress.

### Client flows

| Flow | Steps |
|------|-------|
| Upload | `POST /api/cloud/files` multipart `{ files, purpose }` → `{ mediaId, url }` |
| Attach to pet/profile/chat | Pass `mediaId` in pet update / message send |
| Delete | `DELETE /api/cloud/files` `[mediaIds]` — owner or admin |

### Scenarios

1. **Profile picture** — upload → set on user profile.
2. **Pet gallery** — upload up to N images → attach to pet.
3. **Chat photo** — upload with `CHAT_ATTACHMENT` → send message with `mediaId`.

### Issues

| Severity | Issue | Notes |
|----------|-------|-------|
| Fixed | S3 fail rolls back DB (`@Transactional`) | Done |
| Fixed | Delete removes DB row before S3 | Done |
| Accepted | `resolveUrl` has no ownership check | UUID secrecy + MVP public profiles |
| Accepted | S3 objects not deleted on account soft-delete | Deferred |
| Low | Batch upload can orphan S3 if later file fails | Rare |

---

## 10. Admin & App

### Admin

```mermaid
flowchart LR
    AdC[AdminController] --> AdS[AdminService]
    AdS --> AD[(admins)]
    AdS --> JWT[JWTService]
    AdC --> ACS[AppConfigService]
    ACS --> CFG[(app_config)]
```

**Endpoints:** login, logout, CRUD admins (super-admin), `PUT /api/admin/config/**` (maintenance)

### App (status)

- `GET /api/status` — public; returns maintenance flag from `app_config`.
- Client checks on launch → show maintenance screen if enabled.

### Issues

| Severity | Issue | Notes |
|----------|-------|-------|
| Ops | Admin routes require strong creds in env | `SUPER_ADMIN_*` |
| — | Payment routes in SecurityConfig | No payment module implemented yet |

---

## Cross-module: Account deletion

```mermaid
flowchart TD
    Del[DELETE /api/user/auth/delete] --> UDO[UserDeletionOrchestrator]
    UDO --> Chat[soft-delete chats/messages]
    UDO --> Partner[end matches, cancel requests]
    UDO --> Pet[soft-delete pets]
    UDO --> Act[soft-delete activities]
    UDO --> Soc[soft-delete follows/blocks]
    UDO --> Notif[soft-delete notifications]
    UDO --> Cache[evict pet + partner feed cache]
```

---

## Client polling cheat sheet (MVP)

| Screen | Poll | Endpoint |
|--------|------|----------|
| Notifications | ~10s | `GET /api/notifications?page=0` |
| Chat list | ~5s | `GET /api/chats` |
| Open thread | ~3–5s | `GET /api/messages/chat/{id}?page=0` |
| Partner feed | on demand | `GET /api/partner/feed` (+ `refresh=true` to bust cache) |
| Activity feed | on pull / tab focus | `GET /api/activities/feed` |

---

## Global issues (ops)

| Item | Action |
|------|--------|
| CORS | Add production frontend origin |
| Flyway V42–V46 | Run before deploy |
| Secrets | JWT, DB, AWS, SendGrid via env |
| HTTPS + RDS backups | Infra |
| CloudWatch | See `AWS_ALERTS.md` |
