# Immediate Fixes by Module

**Branch:** `introducing-soft-deletion`  
**Purpose:** Blockers to fix before production and high-priority module issues.

**Severity**
- **P0** — security, auth bypass, data corruption / stuck state
- **P1** — correctness or reliability that will bite in prod

---

## Already fixed (recent work)

- [x] Hardcoded OTPs → `SecureRandom` in `UserService`
- [x] WebSockets removed (chat + notifications)
- [x] REST sync + ETag for chat/notifications
- [x] `resetPassword` checks OTP expiry
- [x] Soft-deleted users rejected in JWT (`isEnabled` / deleted account)
- [x] Partner match/request cleanup on user soft-delete
- [x] Matching upgrades (distance cap, location required, breed enums, bio score)
- [x] Tests: 478 passing (`Important files/done/TESTS_OUTPUT`)

---

## Production blockers (fix before deploy)

| # | Module | Issue | Where |
|---|--------|-------|-------|
| 1 | User/auth | Refresh JWT works as access token (no `typ` claim) | `JWTService`, `JWTFilter` |
| 2 | User/auth | `changePassword` needs current password | `UserService.changePassword` |
| 3 | User/auth | Blocked users still work with old JWT | `JWTFilter` (check `isBlocked`) |
| 4 | User/auth | Reset password does not revoke refresh tokens | `UserService.resetPassword` |
| 5 | Security | Swagger/OpenAPI `permitAll` in prod | `SecurityConfig` |
| 6 | Security | `httpBasic` enabled (extra auth path) | `SecurityConfig` |
| 7 | Cloud | S3 upload fails → media DB row may remain | `CloudService.uploadAndSaveMedia` |

**Ops (not code):** strong env secrets, HTTPS, RDS backups, CloudWatch alerts (`AWS_ALERTS.md`).

---

## Blockers by module (still open)

### 1. User / auth

| Sev | Issue | Where |
|-----|-------|-------|
| P0 | Refresh token usable as access token | `JWTService.generateToken`; `JWTFilter` |
| P1 | `changePassword` — no current password | `UserService.changePassword` |
| P1 | Blocked users — JWT filter ignores `isBlocked` | `JWTFilter` |
| P1 | Reset password — old refresh tokens still valid | `UserService.resetPassword` |
| P1 | Signup can succeed if verification email fails | `UserService.registerUser` |

### 2. Security / common

| Sev | Issue | Where |
|-----|-------|-------|
| P1 | Swagger `permitAll` | `SecurityConfig` |
| P1 | `httpBasic` enabled | `SecurityConfig` |
| P1 | Rate limit get-then-set race (non-atomic) | `RateLimitService.isAllowed` |

### 3. Chat

| Sev | Issue | Where |
|-----|-------|-------|
| P1 | Message sync can skip updates when `limit` hit + cursor advances | `MessageService`, `MessageRepository` |
| P1 | No send idempotency (double-tap / retry duplicates) | `SendMessageDTO`, `MessageService.sendMessage` |
| P1 | Sender who deleted own chat cannot send again | `MessageService.sendMessage` |

### 4. Notifications

| Sev | Issue | Where |
|-----|-------|-------|
| P1 | Sync is create-only — read/delete not in `/sync` | `NotificationService.getNotificationSync` |
| P1 | Redis unread can drift from DB | `NotificationUnreadCounterService` |
| P1 | ETag/`304` stale after read/delete | `NotificationController.sync`, `SyncETag` |
| P1 | Self-notify uses `==` on UUIDs | `NotificationSendingService` |
| P1 | Notify failures swallowed (`catch Exception`) | `NotificationSendingService` |

### 5. Cloud / media

| Sev | Issue | Where |
|-----|-------|-------|
| P0 | S3 fail after DB save — no rollback | `CloudService.uploadAndSaveMedia` |
| P1 | Soft-delete does not remove S3 objects | `UserDeletionOrchestrator` |
| P1 | `resolveUrl` serves CDN URL without ownership check | `MediaService` |

### 6. Partner / matchmaking

| Sev | Issue | Where |
|-----|-------|-------|
| P1 | Block user does not cancel pending partner requests | `MatchmakingService`, `SocialService.blockUser` |
| P1 | Deactivate profile — feed cache not evicted (~15 min stale) | `MatchmakingService.deactivateProfile`, `PartnerFeedCache` |
| P1 | Pet/user delete — partner profile not deactivated / cache not evicted | `PetService`, `UserDeletionOrchestrator` |

**Accepted for MVP (not blockers):**
- Rejected pets can appear in feed again
- Opt-in partner profile — **planned change:** auto-in breeding when pet has no active match

### 7. Social

| Sev | Issue | Where |
|-----|-------|-------|
| P1 | Block does not clean partner pending/matches | Cross-module with partner |
| P1 | Anyone can paginate anyone’s followers/following | `SocialController` |

### 8. Activity

| Sev | Issue | Where |
|-----|-------|-------|
| P1 | Account soft-delete does not soft-delete activities/reactions | `UserDeletionOrchestrator` |
| P1 | React/view not restricted to followers / author relationship | `ActivityService` |

### 9. Pet

| Sev | Issue | Where |
|-----|-------|-------|
| P1 | Soft-deleted pets may remain in Redis cache | `PetService.getPetById`, `UserDeletionOrchestrator` |

**Accepted for MVP:** any authenticated user can read any pet (public profiles).

---

## Fix order

### Before production
1. JWT `typ` + reject refresh on API routes  
2. `changePassword` requires current password  
3. Blocked users in JWT filter  
4. Revoke refresh tokens on password reset  
5. Disable Swagger + `httpBasic` in prod  
6. S3 upload rollback / compensating delete  

### Soon after launch
1. Chat sync cursor/limit fix  
2. Notification sync includes read/delete/tombstones  
3. Activity soft-delete on account delete  
4. Block → cancel partner requests  
5. Partner feed cache eviction on deactivate/delete  

---

## Done when (production)

- [ ] Refresh tokens cannot call protected APIs  
- [ ] `changePassword` requires current password  
- [ ] Blocked users rejected on every API call  
- [ ] Password reset revokes old sessions  
- [ ] Swagger locked down in prod; `httpBasic` off  
- [ ] Failed S3 upload cannot leave orphan media rows  
