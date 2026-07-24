# Cloud / Media

**Complexity rank:** 3 / 11  
**Base path:** `/api/cloud/files`  
**Purpose:** File upload, validation, S3 storage, CDN URLs

---

## Architecture

```mermaid
flowchart LR
    ClC[CloudController] --> CS[CloudService]
    CS --> MR[(media)]
    CS --> S3[(S3)]
    CS --> MS[MediaService validate]
    MS -->|resolveUrl| CDN[CDN URL]
```

**Purposes:** `PROFILE_PICTURE`, `PET_GALLERY`, `VACCINE_RECORD`, `CHAT_ATTACHMENT`

**Validation:** magic-byte detection, size limits, blocked extensions — no decompress.

---

## Client → Backend flows

| Flow | Steps |
|------|-------|
| Upload | `POST /api/cloud/files` multipart `{ files, purpose }` → `{ mediaId, url }` |
| Attach | Pass `mediaId` in pet update, profile, or message send |
| Delete | `DELETE /api/cloud/files` `[mediaIds]` — owner or admin |

---

## Usage scenarios

1. **Profile picture** — upload → set on user profile.
2. **Pet gallery** — upload images → attach to pet DTO.
3. **Vaccine records** — PDF/image upload for pet health docs.
4. **Chat attachment** — upload with `CHAT_ATTACHMENT` → send message with `mediaId`.

---

## Issues

| Severity | Issue | Notes |
|----------|-------|-------|
| Fixed | S3 fail rolls back DB | `@Transactional` |
| Fixed | Delete removes DB before S3 | Done |
| Accepted | `resolveUrl` no ownership check | UUID secrecy + public profiles |
| Accepted | S3 not deleted on account soft-delete | Deferred |
| Low | Batch upload can orphan S3 on partial fail | Rare |
