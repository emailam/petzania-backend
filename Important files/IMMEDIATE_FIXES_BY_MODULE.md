# Immediate Fixes by Module

**Branch:** `introducing-soft-deletion`  
**Purpose:** Production blockers and module issues — triage applied.

---

## Already fixed (this pass + recent work)

- [x] Hardcoded OTPs → `SecureRandom` in `UserService`
- [x] WebSockets removed (chat + notifications)
- [x] Soft-deleted users rejected in JWT (`isEnabled` / deleted account)
- [x] Partner match/request cleanup on user soft-delete
- [x] JWT `typ` claim (`access` / `refresh`); filter rejects non-access tokens
- [x] `changePassword` requires `currentPassword` (+ `@Valid`)
- [x] Blocked users rejected in `JWTFilter`
- [x] Swagger removed from `permitAll`; `httpBasic` removed; unauthenticated → **401**
- [x] S3 upload `@Transactional(rollbackOn = Exception.class)`
- [x] Notification self-skip uses `.equals()`; partner notify **strict**; follow + activity reaction **best-effort**
- [x] `ACTIVITY_REACTION` notification type (+ Flyway V42)
- [x] Notification/chat unread-count HTTP + Redis counter removed
- [x] Partner feed: all single pets (profiles dropped V44)
- [x] Block cancels pending partner requests
- [x] Account soft-delete soft-deletes activities/reactions; evicts pet + partner-feed cache
- [x] Message send idempotency via optional `clientMessageId`
- [x] Pet delete soft-deletes referencing activities/reactions; feed `toDto` tolerates missing pets
- [x] Soft-deleted user JWT in filter → unauthenticated 401 (not 500)
- [x] Refresh requires `typ=refresh` (user + admin)
- [x] Blocked users cannot verify OTP or reset password
- [x] Unique live `(chat_id, user_id)` on `user_chats` (V45)
- [x] REST sync endpoints removed (`/api/messages|notifications|chats/sync`)
- [x] Block vs chat: reads OK; write paths (send/edit/delete/react) gated
- [x] Partner feed: SQL LIMIT/OFFSET pages cached (key pet+page+size, 60s); `evictAll` on accept/end; evict on refresh/pet patch
- [x] `CloudService.deleteFiles` deletes DB row before S3
- [x] Logout revokes access + refresh into `revoked_tokens` (with `token_type`)
- [x] Admin logout bound to authenticated principal
- [x] User logout bound to authenticated principal (refresh JWT subject)
- [x] Chat `unread` column/API removed (V46)

---

## Accepted for MVP (do not treat as blockers)

| Item | Decision |
|------|----------|
| Password reset does not revoke sessions | Intended |
| Signup succeeds if verification email fails | OK — `resend-otp` exists; login blocked until verified |
| Deleted own chat → send blocked until re-open chat | Intended one-sided delete |
| Sync endpoints (notif/chat/message) | Removed — clients use list/pagination endpoints |
| Public followers/following lists | Intended |
| Public pet profiles / `resolveUrl` without ownership | Accepted for MVP |
| Mutual chat delete | Rejected — keep one-sided |
| Unread **count** (chat + HTTP/Redis) | Removed |
| Opt-in partner mode | Removed — all single pets in feed; profiles dropped (V44) |
| Activity react/view not limited to followers | Not an issue — public activities OK |
| Rate limit get-then-set race | Not an issue — same-user burst only; fine for MVP |
| S3 object delete on account soft-delete | Later (not needed now) |
| No `@RateLimit` on public auth/OTP/reset endpoints | Not an issue for now |
| `changePassword` does not revoke refresh tokens | Not an issue |
| Missing `@Valid` on some reset/refresh DTOs | Not an issue |
| Old notifications from blocked users still visible | Not an issue |
| Concurrent `clientMessageId` unique-violation | Not an issue — rare |
| Duplicate partner request race | Not an issue — rare |

---

## Awaiting decision

_(none)_

---

## Done when (production)

- [x] Refresh tokens cannot call protected APIs
- [x] `changePassword` requires current password
- [x] Blocked users rejected on every API call
- [x] Swagger locked down; `httpBasic` off; missing JWT → 401
- [x] Failed S3 upload cannot leave orphan media rows
- [ ] Password reset revokes old sessions — **N/A (accepted)**
