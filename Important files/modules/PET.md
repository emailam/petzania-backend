# Pet

**Complexity rank:** 5 / 11  
**Base path:** `/api/pet`, `/api/user/{userId}/pets`  
**Purpose:** Pet CRUD — core entity for partner matching

---

## Architecture

```mermaid
flowchart LR
    PC[PetController] --> PS[PetService]
    PS --> PR[(pets)]
    PS --> Cache[Redis pet cache]
    PS --> MS[MediaService]
    PS --> AR[ActivityRepository]
    PS --> PFC[PartnerFeedCache evict]
```

**Key fields:** species, breed, gender, dateOfBirth, description, gallery media IDs, owner `userId`

---

## Client → Backend flows

| Flow | API |
|------|-----|
| Create | `POST /api/pet` |
| View | `GET /api/pet/{petId}` — any authenticated user |
| List by owner | `GET /api/user/{userId}/pets` |
| Update | `PATCH /api/pet/{petId}` — owner only |
| Delete | `DELETE /api/pet/{petId}` — soft-delete + cleanup |

---

## Usage scenarios

1. **Add pet after signup** — create pet → upload gallery (Cloud) → if single, appears in partner feed.
2. **Pick pet for matching** — list own pets → open partner feed for one.
3. **Update bio/breed** — changes ranking; evicts partner feed cache.
4. **Delete pet** — ends active matches, cancels pending requests, soft-deletes related activities.

---

## Issues

| Severity | Issue | Notes |
|----------|-------|-------|
| Accepted | Public pet profiles | Any logged-in user can read |
| Accepted | Soft-deleted pet may linger in Redis briefly | Evicted on delete |
| Ops | Location is on **User**, not Pet | Owner must set lat/long for distance matching |
