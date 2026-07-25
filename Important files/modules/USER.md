# User / Auth

**Complexity rank:** 9 / 11  
**Base path:** `/api/user/auth`  
**Purpose:** Registration, login, JWT sessions, profile, account lifecycle

---

## Architecture

```mermaid
flowchart TB
    UC[UserController] --> US[UserService]
    US --> UR[(users)]
    US --> JWT[JWTService]
    US --> RTS[RefreshTokenService]
    US --> ES[EmailService / SendGrid]
    US --> UDO[UserDeletionOrchestrator]
    US --> UCC[UserCoreCache / Redis]
    UDO -->|soft-delete cascade| All[Chat, Partner, Pet, Social, ...]
```

**Entity:** `User` — email, password, OTP, verified, blocked, lat/long, soft-delete

---

## Client → Backend flows

| Flow | Steps |
|------|-------|
| Signup | `POST /signup` → OTP email → `PUT /verify` → login |
| Login | `POST /login` → `{ accessToken, refreshToken, userId }` |
| Profile | `PATCH /{id}` — set location (needed for partner feed) |
| Change password | `PUT /change-password` — requires `currentPassword` |
| Reset password | send OTP → verify → reset |
| Delete account | `DELETE /delete` → orchestrator soft-deletes all user data |

---

## Usage scenarios

1. **Onboarding** — register → verify email → update profile + location → create pet.
2. **Session refresh** — access expires (~15m) → `POST /refresh-token`.
3. **Admin block** — `POST /block` (admin); user's JWT fails on next request.
4. **Account deletion** — cascades to pets, chats, matches, activities, notifications.

### Account deletion cascade

```mermaid
flowchart TD
    Del[DELETE /delete] --> UDO[UserDeletionOrchestrator]
    UDO --> Chat[Chats + messages]
    UDO --> Partner[End matches, cancel requests]
    UDO --> Pet[Soft-delete pets]
    UDO --> Act[Soft-delete activities]
    UDO --> Soc[Follows + blocks]
    UDO --> Notif[Notifications]
    UDO --> Cache[Evict pet + partner feed cache]
```

---

## Issues

| Severity | Issue | Notes |
|----------|-------|-------|
| Accepted | Password reset does not revoke sessions | By design |
| Accepted | Signup succeeds if verification email fails | Use `resend-otp` |
| Accepted | `changePassword` does not revoke refresh tokens | By design |
