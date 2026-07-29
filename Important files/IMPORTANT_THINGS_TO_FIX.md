# Important things to fix

- **JWT “me” flows** — skip redundant `existsById` when user id comes from JWT.
- **Notifications list index** — add `(recipient_id, created_at DESC)` if inboxes get large.
- **Pet delete → soft-delete partner notifications** — payload still has `petId` after pet soft-delete; enrichment can NPE. Clean those notifs on pet delete; keep `pet != null` guard.
