# Chat & Messages

**Complexity rank:** 7 / 11  
**Base paths:** `/api/chats`, `/api/messages`  
**Purpose:** 1:1 conversations between two users

---

## Architecture

```mermaid
flowchart TB
    subgraph Chat
        CC[ChatController] --> CS[ChatService]
        CS --> CR[(chats)]
        CS --> UCR[(user_chats)]
    end
    subgraph Messages
        MC[MessageController] --> MSg[MessageService]
        MSg --> MR[(messages)]
        MSg --> MRR[(message_reactions)]
        MSg --> Cloud[MediaService]
    end
    CS --> BG[BlockGuard]
    MSg --> BG
```

**Models:**
- `Chat` — user1Id, user2Id
- `UserChat` — per-user inbox (pin, mute); one-sided delete
- `Message` — text/file, status, optional `clientMessageId`

---

## Client → Backend flows

| Flow | API |
|------|-----|
| Start chat | `POST /api/chats/user/{otherUserId}` |
| List inbox | `GET /api/chats` |
| Thread history | `GET /api/messages/chat/{chatId}?page=&size=` |
| Send text | `POST /api/messages/send` `{ chatId, content, clientMessageId? }` |
| Send file | Upload media → send `{ isFile: true, mediaId }` |
| Read receipt | `PATCH /api/messages/{id}/status` → `READ` |
| Hide chat | `DELETE /api/chats/user/{userChatId}` |
| Poll updates | Re-fetch chat list + message page 0 (~3–5s) |

---

## Usage scenarios

1. **Post-match chat** — accept partner request → create chat → send messages.
2. **Message from profile** — `POST /api/chats/user/{id}` → open thread.
3. **Foreground polling** — poll `GET /api/chats` + `GET /api/messages/chat/{id}?page=0`.
4. **Blocked user** — can read history; send/edit/delete/react blocked.
5. **Deleted own chat** — hidden from inbox; re-create chat before sending again.

---

## Issues

| Severity | Issue | Notes |
|----------|-------|-------|
| Accepted | No unread badge API | Unread removed (V46) |
| Accepted | One-sided delete blocks send until re-open | By design |
| Accepted | No sync endpoints | Use pagination polling |
| Low | No server-side unread count | Client tracks locally if needed |
