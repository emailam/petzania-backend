# Admin

**Complexity rank:** 10 / 11  
**Base path:** `/api/admin`  
**Purpose:** Admin authentication, user moderation, app config

---

## Architecture

```mermaid
flowchart LR
    AdC[AdminController] --> AdS[AdminService]
    AdS --> AD[(admins)]
    AdS --> JWT[JWTService]
    AdC --> ACS[AppConfigService]
    ACS --> CFG[(app_config)]
```

---

## Client → Backend flows

| Flow | API |
|------|-----|
| Login | `POST /api/admin/login` |
| Logout | `POST /api/admin/logout` — bound to authenticated admin |
| Block/unblock user | `POST /api/user/auth/block` (admin role) |
| Maintenance | `PUT /api/admin/config/**` (super-admin) |
| Admin CRUD | `POST /api/admin/create`, delete (super-admin) |

---

## Usage scenarios

1. **Ops login** — admin panel auth with separate JWT role.
2. **Maintenance mode** — toggle config → clients see `/api/status` maintenance screen.
3. **Moderation** — system-block abusive users.

---

## Issues

| Severity | Issue | Notes |
|----------|-------|-------|
| Ops | Strong `SUPER_ADMIN_*` env creds required | Before prod |
| — | Payment routes in SecurityConfig | No payment module yet |
