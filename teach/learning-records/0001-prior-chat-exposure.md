# Prior chat exposure established

You already understand chat soft-delete, recreating a fresh chat after delete, `clientMessageId` idempotency for sends, and why mark-read uses `sent_at` plus `message_id`. Future lessons skip re-teaching those from scratch and go deeper into MessageService method contracts and deploy risks.

**Implications**: Lesson 1 can assume the chat entity exists; focus on MessageService’s public surface and shared guards.
