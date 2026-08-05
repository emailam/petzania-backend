# Important things to fix

- **JWT “me” flows** — skip redundant `existsById` when user id comes from JWT.
- **Notifications list index** — add `(recipient_id, created_at DESC)` if inboxes get large.
- **Pet delete → soft-delete partner notifications** — payload still has `petId` after pet soft-delete; enrichment can NPE. Clean those notifs on pet delete; keep `pet != null` guard.
- **Rate-limit public auth** — fix key first (not shared `"anonymous"`; use username/email or trusted LB IP), then `@RateLimit` login/refresh/signup/OTP.
- get chats for users is not paginated
- we gotta cache the user's profile picture bro
- the online indicator in the chat is just a snapshot, doesn't indicate that the user is currently online.
- for entities that store pair of users, can we just store them in an order (lowest_user_id, biggest_user_id), to avoid making two queries to check if a row exists between them (follow, chat, etc..).
- file messages aren't updateable
- idempotency is optional in the messages
- getting messages by chat id doesn't have an index by sentAt, which might be slower when the number of messages grow huge.
- watchout for data increase in chat & messages specially.
