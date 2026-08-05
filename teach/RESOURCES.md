# MessageService Resources

## Knowledge

- [Spring: Transaction Management](https://docs.spring.io/spring-framework/reference/data-access/transaction.html)
  Official overview of why Spring wraps DB work in transactions. Use for: what class-level `@Transactional` on `MessageService` means at deploy time.
- [Spring: Using @Transactional](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/annotations.html)
  Annotation settings and defaults (rollback on runtime exceptions). Use for: “will this error roll back the send?”
- [Spring Data JPA: Query Methods](https://docs.spring.io/spring-data/jpa/reference/jpa/query-methods.html)
  How repository method names become queries. Use for: `findByChatId…`, `existsByMediaId`, etc.
- Source of truth: [`MessageService.java`](../fauna/src/main/java/com/example/fauna/chat/service/impl/MessageService.java)
  The class under study. Prefer this over any summary when unsure.
- Tests: [`MessageServiceTest.java`](../fauna/src/test/java/com/example/fauna/chat/service/impl/MessageServiceTest.java) and [`MessageControllerIntegrationTests.java`](../fauna/src/test/java/com/example/fauna/chat/controller/MessageControllerIntegrationTests.java)
  Executable contracts for send/read/delete/react. Use for: “is this behavior intentional?”
- [IETF draft: Idempotency-Key Header](https://datatracker.ietf.org/doc/html/draft-ietf-httpapi-idempotency-key-header/)
  Why clients send a key on create/retry so POST does not duplicate work. Use for: mental model of `clientMessageId` (ours is body field, same idea).

## Wisdom (Communities)

- [Spring Framework GitHub Discussions](https://github.com/spring-projects/spring-framework/discussions)
  High-signal for transaction / JPA surprises. Use for: weird `@Transactional` or persistence-context issues.
- Prefer asking your teammate / agent with a failing test over Stack Overflow for this module — the business rules are product-specific.

## Gaps

- No official “chat idempotency” standard — `clientMessageId` is a product design; learn it from this codebase and tests.
- Concurrent `clientMessageId` race is not covered by a test; infer risk from check-then-insert + [V43 unique index](../fauna/src/main/resources/db/migration/V43__message_client_message_id.sql).
- Block vs mark-read: no dedicated integration test; read [`markMessagesRead`](../fauna/src/main/java/com/example/fauna/chat/service/impl/MessageService.java) (no `BlockGuard`) vs [`BlockedChatWriteIntegrationTests`](../fauna/src/test/java/com/example/fauna/chat/controller/BlockedChatWriteIntegrationTests.java).
