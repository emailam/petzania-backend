# Mission: MessageService before MVP deploy

## Why
You are about to deploy Petzania’s chat MVP. You need to own [`MessageService`](../fauna/src/main/java/com/example/fauna/chat/service/impl/MessageService.java) deeply enough that you can explain every public method, predict failure modes (403/404/400), and avoid shipping silent bugs under retries, blocks, and deletes.

## Success looks like
- Name every public method on `IMessageService` and what it does for the mobile client
- Trace send → read → delete → react without guessing
- Spot which checks run before any write (participant, block, ownership)
- Know which edge cases are already covered by tests vs still risky at deploy

## Constraints
- Prefer short lessons tied to this codebase, not generic Spring tutorials
- Prefer concise explanations (you asked for that in prior sessions)
- Teaching files live under `teach/` so they stay out of the Java module tree

## Out of scope
- Building WebSocket / push delivery
- Rewriting chat schema
- Full Spring Framework internals beyond what MessageService uses
