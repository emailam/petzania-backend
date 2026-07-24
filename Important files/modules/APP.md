# App (Status)

**Complexity rank:** 1 / 11 (simplest)  
**Base path:** `/api/status`  
**Purpose:** Public health + maintenance check on app launch

---

## Architecture

```mermaid
flowchart LR
    Client[Client on launch] --> AC[AppController]
    AC --> ACS[AppConfigService]
    ACS --> CFG[(app_config)]
    ACS --> MF[MaintenanceFilter reads same config]
```

---

## Client → Backend flows

| Flow | API |
|------|-----|
| App launch | `GET /api/status` — no auth |
| Response | `{ maintenance: true/false, ... }` |

If maintenance is on, `MaintenanceFilter` blocks other API routes.

---

## Usage scenarios

1. **Cold start** — client checks status before login/signup.
2. **Maintenance screen** — show UI when flag is true; poll until false.

---

## Issues

| Severity | Issue | Notes |
|----------|-------|-------|
| — | None open | Works as designed |
