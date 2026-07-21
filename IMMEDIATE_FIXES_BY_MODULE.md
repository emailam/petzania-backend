# Immediate Fixes by Module

**Purpose:** Issues to fix **now** so the current app is in a good/safe state — **before** scalability work, load testing, or polling migration polish.

**Severity**
- **P0** — security hole, auth bypass, or data corruption / stuck state. Fix first.
- **P1** — clear correctness bug or high-impact reliability issue. Fix next.

**Out of scope here:** pool sizing, horizontal scale, load-test tooling, “nice to have” refactors (see `SCALABILITY_PLAN.md`, `REST_POLLING_MIGRATION_PLAN.md`).

**Proof standard:** every item cites code location. Verified against the repo on branch `introducing-soft-deletion`.

---

## Priority order (do these first)

1. Hardcoded OTPs (user)
2. WebSocket open + public chat/notification destinations — **or delete WS entirely** (closes several P0s at once)
3. Refresh token usable like access token (auth)
4. Soft-delete leaves active partner matches (partner + user deletion)
5. S3 failure after media row save (cloud)
6. Notification/chat side-effect bugs (UUID `==`, swallowed errors, Redis races)

---

## 1. User / auth

| Sev | Issue | Why | Where |
|-----|-------|-----|-------|
| **P0** | Hardcoded verification OTP `780023` | Anyone can verify any unverified account. Real random OTP is commented out. | `UserService.sendVerificationCode` |
| **P0** | Hardcoded reset OTP `607234` | Anyone can reset any user’s password. Random OTP commented out. | `UserService.sendResetPasswordOTP` |
| **P0** | Refresh JWT works as access JWT | Access/refresh share same claims (no token type). Filter only rejects **revoked** tokens. Stolen/long-lived refresh can call APIs. | `JWTService.generateToken`; `JWTFilter.doFilterInternal` |
| **P1** | `resetPassword` ignores OTP expiry | `verifyResetOTP` checks expiry; `resetPassword` only checks code match → expired OTP still resets password. | `UserService.resetPassword` vs `verifyResetOTP` |
| **P1** | Blocked users keep working with existing JWTs | Login/refresh check `isBlocked`; `JWTFilter` does not. | `JWTFilter`; login paths in `UserService` |
| **P1** | `changePassword` needs no current password | Stolen access token can change password with only email + new password. | `UserService.changePassword` |
| **P1** | `httpBasic` enabled on the API | Extra auth surface alongside JWT; most routes are only `authenticated()`. | `SecurityConfig.securityFilterChain` |

---

## 2. Security / WebSocket / common

| Sev | Issue | Why | Where |
|-----|-------|-----|-------|
| **P0** | `/ws/**` is `permitAll` | Anyone can open SockJS/STOMP with no user auth. | `SecurityConfig` permitAll list |
| **P0** | Chat pushes to `/topic/{userId}/...` | Any connected client can subscribe to another user’s messages, reactions, unread. | `MessageService`, `ChatService` (`convertAndSend`) |
| **P0** | Notifications push to `/user/{userId}/queue/...` via `convertAndSend` | With simple broker + `/user` prefix, destinations are effectively publicly addressable; not bound to authenticated principal. | `NotificationWebSocketService`; `WebSocketConfig` |
| **P0** | `setAllowedOrigins("*")` on WS endpoints | Any website can open a WS client to your API origin. | `WebSocketConfig.registerStompEndpoints` |
| **P1** | Rate limit get-then-set race | `get` → maybe `set("1")` → `increment` is not atomic → limit can be bypassed under concurrency. | `RateLimitService.isAllowed` |
| **P1** | Failed JWT rate-limits share key `ANONYMOUS` | All bad/missing tokens share one bucket. | `JwtUtil` + `RateLimitAspect` |
| **P1** | Swagger/OpenAPI `permitAll` | Full API surface enumerable without auth (riskier in prod). | `SecurityConfig` |

**Note:** Shipping the “remove WebSocket” plan removes the WS P0 rows. Until then, treat them as live holes.

---

## 3. Notification

| Sev | Issue | Why | Where |
|-----|-------|-----|-------|
| **P1** | Self-notify guard uses `==` on UUIDs | Reference equality; equal values from different instances won’t skip. | `NotificationSendingService.sendNotification` |
| **P1** | Broad `catch (Exception)` swallows failures | Follow/partner succeed while notify/counter/WS silently fail. | `NotificationSendingService.sendNotification` |
| **P1** | Redis/WS side effects inside DB transaction | On rollback, Redis unread can drift; WS may already have pushed. | same method, `@Transactional` |
| **P1** | Unread `hasKey` then incr/sync race | Concurrent first increments can lose counts. | `NotificationUnreadCounterService.increment` |
| **P1** | Create path doesn’t push unread count | Clients listening only to count updates stay stale on new notifs. | `NotificationSendingService` vs `NotificationService` mark/delete |

---

## 4. Chat / messages

| Sev | Issue | Why | Where |
|-----|-------|-----|-------|
| **P0** | Public `/topic/{userId}` (see §2) | Private messages readable by anyone on the socket. | `MessageService` |
| **P1** | WS emit inside `@Transactional` | Clients can see messages/deletes that later roll back. | `MessageService` (class-level `@Transactional`) |
| **P1** | Soft-deleting a user soft-deletes shared chats/messages for both sides | Surviving user loses the conversation history. | `UserDeletionOrchestrator.softDeleteUserData` |
| **P1** | File message “content” is a permanent CDN URL | If CDN/bucket is world-readable, URL leak = file leak. | `MessageConversionService.resolveMessageContent` |
| **P1** | No send idempotency key | Client retry / double-tap can insert duplicate messages. | `SendMessageDTO` / `MessageService.sendMessage` |

---

## 5. Cloud / media / S3

| Sev | Issue | Why | Where |
|-----|-------|-----|-------|
| **P0** | Media DB row saved before S3; `IOException` may not roll back | Spring default `@Transactional` does not roll back on checked `IOException` → orphan media rows pointing at missing objects. | `CloudService.uploadAndSaveMedia` |
| **P1** | Account soft-delete soft-deletes media rows but does not delete S3 objects | Files remain in bucket; known keys/URLs may still work via CDN. | `UserDeletionOrchestrator` + `MediaRepository.softDeleteByUser` |
| **P1** | Any authenticated user can fetch any pet’s vaccine/gallery CDN URLs | `GET /api/pet/{id}` has no ownership/relationship gate. | `PetController.getPetById` → `PetConversionService` |

---

## 6. Partner / matchmaking

| Sev | Issue | Why | Where |
|-----|-------|-----|-------|
| **P0** | User/pet soft-delete does not end active `pet_matches` | Surviving pet can stay “already matched” forever (`existsActiveByPet` / unique active indexes). | `UserDeletionOrchestrator` (no partner cleanup); `PetMatchRepository` |
| **P1** | Partner entities have `deleted_at` but match queries ignore soft-delete | Soft-delete path for matches/profiles incomplete. | `PetMatch`, `PetPartnerProfile`, repositories |
| **P1** | Pending request create: rare race for opposite-direction pair | App checks both directions; unique index is per direction only. | `MatchmakingService.createRequest`; `V37` unique pending index |

---

## 7. Social

| Sev | Issue | Why | Where |
|-----|-------|-----|-------|
| **P1** | Re-follow always sends a new notification | Restore soft-deleted follow then always notify → unfollow/refollow spam. | `SocialService.followUser` |
| **P1** | Relies on notification sender that swallows errors | Follow succeeds; notify may silently fail (see notification P1). | `SocialService` → `NotificationPublisher` |

---

## 8. Pet

| Sev | Issue | Why | Where |
|-----|-------|-----|-------|
| **P1** | Any authenticated user can read any pet (incl. vaccine URLs) | See cloud/pet privacy above. | `PetController.getPetById` |
| **P1** | Soft-deleted pets may remain in Redis `@Cacheable` | User cascade soft-delete does not evict pet cache → stale pet served until eviction. | `PetService.getPetById`; `UserDeletionOrchestrator` |

---

## 9. Activity

| Sev | Issue | Why | Where |
|-----|-------|-----|-------|
| **P1** | Account soft-delete does not soft-delete activities/reactions | Users are soft-deleted so FK `ON DELETE CASCADE` never runs → orphan rows; DTO mapping can blow up with `UserNotFound`. | `UserDeletionOrchestrator`; `ActivityService.toDto` |

---

## 10. Admin / app

| Sev | Issue | Why | Where |
|-----|-------|-----|-------|
| **P1** | Swagger permitAll in security chain | See §2. Lock down in prod. | `SecurityConfig` |
| **P1** | Maintenance WS interceptor ≠ user authentication | Handshake only gates maintenance mode; does not bind user identity. | `MaintenanceHandshakeInterceptor` |

---

## Suggested fix batches

### Batch A — Auth/security (this week)
1. Restore random OTPs; remove hardcoded values  
2. Add token type claim (`access` vs `refresh`); reject refresh on API filter  
3. Check OTP expiry inside `resetPassword`  
4. Enforce `isBlocked` in `JWTFilter` (or UserDetails)  
5. Require current password for `changePassword`  
6. Disable `httpBasic` unless you truly need it  
7. Restrict Swagger in prod  

### Batch B — WebSocket (this week) — pick one
- **B1 (preferred if product agreed):** remove WS entirely (chat + notifications) → closes §2 P0s  
- **B2:** keep WS → require auth on connect, stop public `/topic/{userId}`, use authenticated user destinations only, lock origins  

### Batch C — Data integrity (this week)
1. Partner cleanup on user/pet soft-delete (end matches, cancel requests)  
2. Cloud upload: `rollbackFor = Exception.class` or upload-to-S3 before commit / compensating delete  
3. Soft-delete activities on account delete; evict pet cache  
4. Decide chat soft-delete policy for the *other* user (hide vs keep history)  

### Batch D — Notification/chat correctness (soon)
1. UUID `.equals` for self-skip  
2. Don’t swallow all notify exceptions (or metric + outbox); after-commit for Redis/WS  
3. Atomic Redis unread incr; push count on create  
4. Message client idempotency key  

---

## Done when

- [ ] No hardcoded OTPs in non-dev code paths  
- [ ] Refresh tokens cannot call protected APIs  
- [ ] Either no `/ws/**`, or WS is authenticated and not publicly subscribable by userId  
- [ ] Soft-delete user cannot leave partner pets permanently matched  
- [ ] Failed S3 upload cannot leave committed media rows  
- [ ] Critical unit/integration tests cover the above  

Then proceed to polling migration / scalability / load tests.
