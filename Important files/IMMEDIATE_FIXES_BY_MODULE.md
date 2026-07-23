# Immediate Fixes by Module

**Branch:** `introducing-soft-deletion`  
**Purpose:** Production blockers and module issues — triage applied.

**Severity**
- **P0** — security, auth bypass, data corruption / stuck state
- **P1** — correctness or reliability that will bite in prod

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
- [x] Notification/chat sync → `hasNew` + ETag only (no unread-count HTTP / Redis counter)
- [x] Partner feed: all eligible pets (no active-profile gate)
- [x] Block cancels pending partner requests
- [x] Account soft-delete soft-deletes activities/reactions; evicts pet + partner-feed cache
- [x] Message send idempotency via optional `clientMessageId`

---

## Accepted for MVP (do not treat as blockers)

| Item | Decision |
|------|----------|
| Password reset does not revoke sessions | Intended |
| Signup succeeds if verification email fails | OK — `resend-otp` exists; login blocked until verified |
| Deleted own chat → send blocked until re-open chat | Intended one-sided delete |
| Sync cursor/limit deltas for notif/chat lists | Removed — badge uses `hasNew`+ETag; lists use pagination |
| Message sync limit-hit skip | Not an issue while pagination is source of truth |
| Public followers/following lists | Intended |
| Public pet profiles / `resolveUrl` without ownership | Accepted for MVP |
| Mutual chat delete | Rejected — keep one-sided |
| Unread **count** endpoints + Redis counter | Removed — dot-only UX |
| Opt-in partner mode | Removed — all single pets in feed; profiles dropped (V44) |
| Activity react/view not limited to followers | Not an issue — public activities OK |
| Rate limit get-then-set race | Not an issue — same-user burst only; fine for MVP |
| S3 object delete on account soft-delete | Later (not needed now) |

---

## Still open (post-MVP / lower priority)

_(none)_


---

## Done when (production)

- [x] Refresh tokens cannot call protected APIs
- [x] `changePassword` requires current password
- [x] Blocked users rejected on every API call
- [x] Swagger locked down; `httpBasic` off; missing JWT → 401
- [x] Failed S3 upload cannot leave orphan media rows
- [ ] Password reset revokes old sessions — **N/A (accepted)**
