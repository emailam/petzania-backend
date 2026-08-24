# Deep module quality and long-run audit

Date: 2026-08-22  
Revision: `4344ab4` on `main`, including the current uncommitted working tree  
Scope: every backend module, its tests, cross-module flows, Flyway upgrades, Docker/runtime configuration, and long-running behavior  
Decision: **the normal MVP flows work, but this codebase is not yet safe for production or long-running unattended operation.**

This was a read-only product audit. No application code was changed. The local API-flow UI is outside this backend audit.

## What was verified

- The complete Maven suite passed against real PostgreSQL 14 and Redis 8 Testcontainers: **823 tests, 0 failures, 0 errors, 0 skipped**.
- The suite has strong sequential coverage for registration/login, RBAC, pet CRUD, block cleanup, partner feed and request lifecycle, chats/messages, activities, notifications, media rules, caching, and rate-limit thresholds.
- The partner query has focused database tests, and partner accept has meaningful concurrency tests.
- Email and S3 are mocked in automated integration tests. Earlier real-provider smoke tests proved the happy S3 upload/delete and SendGrid OTP paths, but provider failure/latency is not covered in CI.
- The current seeded database had no live messages under deleted chats, no active match/pending request involving deleted pets, no live activity/reaction/notification owned by a deleted user, and no plaintext message rows. This proves the current snapshot is clean; it does not prove concurrent safety.
- The final test run emitted real PostgreSQL unique-constraint errors from activity concurrency threads while still passing. Those tests ignore one thread's exception, so they prove final-row uniqueness but not a successful HTTP contract for both callers.

## Overall module status

| Area | Sequential quality | Production status | Main reason |
|---|---|---|---|
| `_common` security/cache | Good | Blocked | Revocation-cache race, Redis hard dependency/exposure, proxy IP and error handling |
| User | Good | Blocked | Email privacy leak, old sessions, OTP null failure, deletion race/provider coupling |
| Admin | Good | Blocked | Bootstrap-superadmin deletion/startup failure and authentication namespace collision |
| App config | Good | Deployment-blocked | Redis dependency; arbitrary public keys and unvalidated maintenance JSON |
| Pet | Good | Blocked cross-module | Delete/request/accept race; concurrent PATCH/quota weaknesses |
| Social | Good | Blocked | Block is not atomic against new interactions |
| Partner | Strongest domain module | Blocked cross-module | Deletion/block races and pending requests reachable only through notifications |
| Chat | Good | Blocked for populated production | Encryption upgrade/key procedure and lifecycle races |
| Activity | Good | Fix soon | Retry/concurrency `500`s, notification spam, unstable paging, query amplification |
| Notification | Good normal flow | Blocked | One bad historical reference can break an inbox; actionable notification deletion |
| Cloud | Good happy path | Blocked | PostgreSQL/S3 consistency cannot be rolled back atomically |
| Demo data | Good local tool | Forbidden in production | No prod/staging guard and shared known password |
| Flyway/data model | Fresh install is good | Blocked for upgrade | Destructive/unsafe populated-database migrations are not rehearsed |
| Docker/operations | Works locally | Blocked | Public data services, broad secret injection, no health/restart/backups/monitoring |
| Automated tests | Strong sequential suite | Incomplete risk coverage | Missing deterministic races, outages, populated upgrades, and real-provider failures |

## Consolidated P0 production blockers

Related findings are grouped so they can be designed and tested together.

### P0-01 - Separate private and public user data

`UserProfileDTO` contains `email`, and `UserConversionService` fills it for every profile. The same DTO is returned by profile lookup, username search, suggestions, followers, and related flows. One user can therefore receive another user's email.

Required result:

- Introduce a public profile DTO without email.
- Return email only from an authenticated "my profile" response.
- Test every endpoint as two different users, including nested/social responses.

Evidence: `user/model/dto/user/UserProfileDTO.java:27-30`, `user/service/impl/UserConversionService.java:33-45,53-65`, `user/controller/UserController.java:208-270`.

### P0-02 - Make token invalidation monotonic and account-wide

There are two related authentication failures:

1. `isTokenRevoked()` caches both `true` and `false`. A database lookup returning `false` can finish after logout cached `true` and overwrite it. A logged-out token can then work again for the one-day cache TTL.
2. Password change/reset only changes BCrypt. Old access and refresh tokens remain valid. A system block temporarily rejects old tokens, but those same pre-block tokens work again after unblock.

Required result:

- Never cache a negative revocation answer.
- Add one user session/credential version to access and refresh JWTs.
- Increment it on password reset, password change, and emergency system block.
- Make token revocation insertion idempotent under concurrent logout.
- Prove old access and refresh tokens remain `401`, including after block then unblock.

Evidence: `_common/service/impl/RefreshTokenService.java:28-43`, `_common/filter/JWTFilter.java:60`, `_common/service/impl/JWTService.java:50-61`, `user/service/impl/UserService.java:272-292,335-365`.

### P0-03 - Validate OTP input and make public errors truthful

OTP DTOs allow `null`; `/verify-reset-otp` does not use `@Valid`; the service calls `otp.equals(...)`. Missing OTP can throw an NPE. Because `/error` is secured, a public endpoint's internal failure can be redispatched as a misleading empty `401`.

Required result:

- OTP must be nonblank and exactly six numeric characters.
- Apply `@Valid` on all DTO-bearing controller methods, especially reset flows and profile update.
- Compare OTPs null-safely and handle missing expiration/code.
- Permit and sanitize `/error`; malformed public input must return controlled `400`, not fake `401`.

Evidence: `user/model/dto/otp/OTPValidationDTO.java`, `user/model/dto/password/ResetPasswordDTO.java`, `user/controller/UserController.java:168-187`, `user/service/impl/UserService.java:257-292`, `_common/config/SecurityConfig.java:46-72`.

### P0-04 - Introduce one account-lifecycle boundary

Account deletion soft-deletes each table sequentially without locking the user lifecycle. A request authenticated just before deletion can commit a pet, follow, chat, message, activity, media row, or partner request after that table was cleaned. The database then contains live data owned by a deleted user.

Deletion and emergency blocking also call SendGrid/Redis inside the database transaction. SendGrid failure can prevent deletion/blocking; Redis failure can roll back deletion after a confirmation email was already sent.

Required result:

- Deletion and every user-owned write must share a user/lifecycle lock and recheck active state while holding it.
- Commit critical database state independently of email, presence, and cache availability.
- Publish email/cache work after commit with best-effort retry or an outbox.
- Deterministically race deletion against every kind of owned write.

Evidence: `user/service/impl/UserService.java:135-145,335-343`, `user/service/impl/UserDeletionOrchestrator.java:57-109`.

### P0-05 - Make block atomic with every guarded write

Blocking cleans relationships before inserting/restoring the block row. `BlockGuard` performs unlocked existence reads. Between cleanup and block commit, another transaction can follow, create a chat, send a message, create/accept a partner request, or react; both transactions can commit, leaving a block plus a forbidden interaction.

Required result:

- Use one canonical ordered user-pair lock for block and every cross-user write.
- Recheck the block while holding that lock.
- Race block against follow, chat create, message send, activity reaction, partner create, and partner accept; after block commits, none may remain.

Evidence: `social/service/impl/SocialService.java:68-77,142-166`, `social/util/BlockGuard.java:16-27`.

### P0-06 - Give pet deletion and partner transitions one lock order

Accept locks pets then the request. Pet/user deletion updates matches and requests before updating pets. Request creation takes no pet lock. This permits deadlocks, pending requests created after deletion cleanup, and an active match whose deleted partner is filtered from `getMatches()` and cannot be ended normally.

Required result:

- Pet delete, user delete, request create, and request accept must acquire the same pet rows in the same order before checks/updates.
- Recheck that both pets and owners are active while locked.
- Race pet/user deletion against create/accept and assert the final database invariant, not only the response.

Evidence: `partner/service/impl/MatchmakingService.java:123-160,171-218`, `pet/service/impl/PetService.java:118-130`, `user/service/impl/UserDeletionOrchestrator.java:65-89`.

### P0-07 - Make partner requests independently reachable and repair old notifications

The only user-visible incoming request ID is stored in its notification payload. A supported notification delete leaves the request `PENDING`, but there is no incoming-request list or cancel/recovery endpoint. The pair then remains excluded from the feed forever.

The same failure affects upgrades: V48 adds an empty payload and drops the old `entity_id` without backfilling historical request IDs.

Required result:

- Restore a pending-incoming endpoint, or atomically close a pending request when its actionable notification is deleted.
- Backfill/expire old actionable notifications before dropping their identifiers.
- Test create -> delete notification -> discover/act, plus a populated V47 -> current migration.

Evidence: `notification/service/impl/NotificationPublisher.java:40-48`, `notification/service/impl/NotificationService.java:71-76`, `partner/controller/PartnerController.java:42-63`, `db/migration/V48__notification_payload_and_picture_order.sql:1-2`.

### P0-08 - Make notification enrichment tolerant of history

Enrichment assumes every referenced user, pet, and request still exists. Missing payload IDs, malformed UUIDs, soft-deleted references, or old V48 rows can cause an NPE/exception and one bad notification can break the user's entire inbox page.

Required result:

- Validate/version payloads at write time.
- Enrich defensively: omit or mark one stale action rather than failing the whole page.
- Add malformed, missing-user, missing-pet, missing-request, deleted-reference, and mixed-good/bad page tests.

Evidence: `notification/service/impl/NotificationEnrichmentService.java:64-170`, `notification/util/NotificationPayloadUtil.java:11-29`.

### P0-09 - Define recoverable PostgreSQL/S3 consistency

S3 cannot participate in the database transaction. A multi-delete can delete object 1, fail on object 2, roll the database back, and revive metadata for the already-missing object. Attachment and deletion can also race, producing a live entity pointing to deleted metadata/object. This is different from accepted stale-object cost because the application can expose broken live references.

Required result:

- Introduce a deletion state plus retry/outbox/compensation.
- Serialize attachment and deletion for the same media IDs.
- Test each batch failure position, DB commit failure, duplicate delete, and attach-vs-delete.

Evidence: `cloud/service/impl/CloudService.java:58-74`, `cloud/service/impl/MediaService.java:117-150`.

### P0-10 - Rehearse message-encryption upgrades and key recovery

New writes encrypt/decrypt correctly, but there is no populated-database migration. Plaintext beginning with the reserved `enc:v1:` prefix is misclassified, and a lost/changed key makes every encrypted message unreadable. One corrupt ciphertext can currently break a whole chat/page conversion.

Required result:

- Back up one stable high-entropy key and keep it identical across replicas/restarts.
- Add explicit key/version metadata and a controlled plaintext backfill.
- Rehearse restart, multi-replica, legacy plaintext, prefix-looking plaintext, corruption, wrong key, rotation, and restore.

Evidence: `chat/persistence/MessageContentConverter.java:14-36`, `main/resources/application.yml:84-86`.

### P0-11 - Make bootstrap administration safe

A soft-deleted configured superadmin still owns its unique username, while startup only sees active admins and tries to insert another row. The next startup can fail. Multiple replicas starting against an empty database can also race the same check-then-insert.

Required result:

- Forbid deletion of the configured bootstrap account, or safely restore it.
- Make bootstrap an atomic database upsert/leader operation.
- Test delete -> restart and simultaneous multi-instance startup.

Evidence: `admin/service/impl/AdminService.java:129-136`, `user/config/DataConfig.java:20-32`, `admin/model/entity/Admin.java:27-35`.

### P0-12 - Close Redis security and availability together

Redis is involved before nearly every request through maintenance, revocation, rate limiting, caching, and presence. An outage can stall/fail the API. Compose publishes unauthenticated Redis on the host. Cached values use permissive polymorphic deserialization; a party able to write Redis can tamper with security/cache state and plant arbitrary type metadata.

Required result:

- Keep Redis private; use authentication/TLS across any trust boundary.
- Replace `LaissezFaireSubTypeValidator` with explicit serializers/allowed types.
- Configure short connection/command timeouts and readiness.
- Let presence fail open as offline; define safe DB fallback for revocation; explicitly choose rate-limit/cache outage behavior.
- Test stop, timeout, restart, poisoned value, and recovery through packaged HTTP.

Evidence: `docker-compose.yml:19-24`, `_common/config/RedisCacheConfig.java:52-69`, `_common/filter/JWTFilter.java:60,98-101`, `app/filter/MaintenanceFilter.java:33`.

### P0-13 - Align the runtime dependency families

The resolved application mixes Spring Framework, Spring Security, Tomcat major versions, Redis starter versions, and Flyway versions outside the Spring Boot 3.4.5 BOM. It starts today, but this combination is unsupported and unsafe to upgrade/debug.

Required result:

- Remove direct framework/container version overrides and use one Boot BOM, or upgrade Boot and all managed families together.
- Re-run all tests, packaged-image startup, security contracts, and Flyway after alignment.

Evidence: `fauna/pom.xml:45-89,174-182` and the resolved dependency tree from the earlier blocker audit.

### P0-14 - Keep the demo endpoint outside production

The seeder no longer runs automatically and the explicit endpoint requires `SUPER_ADMIN`, which is suitable for staging. The route is nevertheless always registered. Calling it in production would create 40 verified accounts that share `DEMO_DATA_PASSWORD` and upload 120 demo images.

Required result:

- Deny `/api/demo/**` at the production gateway/deployment boundary, or add an environment guard before production.
- Do not configure the staging demo password in production.
- Keep demo accounts and bundled pictures limited to an isolated staging/demo database.

Evidence: `demo/DemoDataSeedController.java`, `demo/DemoDataSeedService.java`, `_common/config/SecurityConfig.java`, `DEMO_DATA_SEEDING.md`.

### P0-15 - Make historical upgrades and deployment ordering safe

Fresh V1 -> V53 databases pass, but that is not enough for an existing environment. V52 adds a validated constraint that permits only `SENT` and `READ` before converting historical `DELIVERED` rows, so a valid predecessor database can fail startup during migration. V48 also loses notification action identifiers, while V50-V52 destructively remove structures that an older running replica still expects. A rolling deployment can therefore break both old and new replicas.

Required result:

- Convert or explicitly archive `DELIVERED` rows before validating the V52 constraint.
- Repair/backfill V48 notification payloads before dropping `entity_id`.
- Migrate restored populated snapshots from the important predecessor versions, not only an empty database.
- Use downtime for the current destructive migrations, or replace them with expand/contract migrations before multi-instance rolling deployment.
- Add preflight checks and an explicit backup/rollback procedure for every destructive migration.

Evidence: `V48__notification_payload_and_picture_order.sql:1-2`, `V50__remove_user_chats.sql:1-2`, `V51__move_reaction_to_messages.sql:1-7`, `V52__remove_replies_and_delivered_status.sql:1-5`.

### P0-16 - Establish a recoverable production runtime

The supplied Compose stack is a local-development stack, not a safe production definition. PostgreSQL and unauthenticated Redis are host-published, the complete application environment is injected into all services, and there are no health/readiness checks, restart policies, resource limits, or backup/restore proof. PostgreSQL recovery alone is insufficient: restoring an older database may revive media metadata after its S3 object was permanently deleted, and losing the message key makes restored chat data unreadable.

Required result:

- Keep PostgreSQL and Redis private and give each service only the secrets it needs.
- Add health/readiness, restart behavior, bounded provider timeouts, and operational alerts.
- Define PostgreSQL point-in-time recovery together with S3 versioning/reconciliation and encryption-key escrow.
- Perform and time a full restore drill; record acceptable RPO/RTO before production traffic.
- Fix the internal/host `FAUNA_SERVER_PORT` mismatch before using a non-8080 port.

Evidence: `docker-compose.yml:4-39,47-48`, `main/resources/application.yml:36-41,84-95`, `cloud/service/impl/CloudService.java:58-74`.

## Module-by-module deep review

### `_common`: JWT, security, cache, rate limits, presence, errors

What is good:

- Signed access/refresh JWTs have expiry, `jti`, and explicit token type.
- Refresh tokens cannot authenticate protected endpoints.
- Current deleted/blocked users and deleted admins are rejected.
- Admin authorities are loaded from the current database principal.
- Stateless bearer security, CSRF choice, request-ID cleanup, positive revocation caching, and sequential rate thresholds are covered.

Issues after the P0s:

- Rate limiting is GET/check/INCREMENT rather than atomic; bursts can exceed the limit.
- `username-exists` is public but is the only public auth route without the shared IP rate limit.
- Trusted proxy forwarding is not configured, so all devices can share the proxy's IP bucket.
- `PresenceService` unboxes nullable Redis `Boolean` values and still performs Redis reads/writes on every authenticated request.
- `AccessDeniedException` and `BadCredentialsException` use incorrect `400` statuses instead of `403`/`401`; validation uses unusual `406`.
- Raw internal messages and binding details are always exposed in production.
- Revoked-token rows/cache keys contain complete bearer tokens rather than hashes/`jti`; expiration cleanup lacks an index.
- Cache keys have no environment namespace; staging and production must never share Redis.
- A token expiring between initial parse and later validation can escape the filter as an unhandled JWT exception.

Missing tests:

- Logout racing a revocation lookup; concurrent logout; cache poisoning.
- Exactly 120 successes under a real concurrent burst.
- Two real client IPs through the actual proxy.
- Redis timeout/stop/restart and packaged `/error` dispatch.
- Near-expiry token crossing expiry during the filter.

### User

What is good:

- Signup validates the current username/password rules, lowercases email, BCrypt-hashes the password, and creates an unverified user.
- Sequential duplicate username/email checks, login gates, OTP success/expiry, ownership, media purpose, cache eviction, and broad deletion cleanup are heavily tested.
- Username casing is preserved while V53 enforces case-insensitive uniqueness.

Issues after the P0s:

- Search/suggestions do not exclude unverified or system-blocked accounts.
- Profile update lacks `@Valid`; invalid coordinates were previously stored through real HTTP.
- OTPs have no per-email cooldown, attempt counter, or one-time atomic consume; concurrent sends invalidate each other and concurrent resets can reuse the same OTP with last-password-wins.
- Registration/OTP flows reveal whether an email exists through response differences.
- Cache eviction occurs before transaction commit; a concurrent read can repopulate a deleted/old profile for 180 seconds.
- Search/suggestion mapping loads full pets/media/presence per user, causing query and Redis amplification.
- Client-controlled page size and sort field are unbounded.
- User passwords are described as "at least 8" but DTOs still enforce a maximum of 32; clarify the contract.

Missing tests:

- Public DTO privacy on every nested endpoint.
- Unverified/blocked visibility.
- Simultaneous OTP send/verify/reset and attempt exhaustion.
- Delete vs every user-owned write and cache repopulation before commit.
- Provider failure after email succeeds but before DB commit.

### Admin

What is good:

- SUPER_ADMIN-only create/delete rules and ordinary admin/user separation have integration coverage.
- Password hashes are never returned; deleted admins lose authentication.
- Logout/refresh validate token type, role family, and subject sequentially.

Issues after the P0s:

- Authentication tries a user email before an admin username. An email-shaped admin username equal to a user email can fail login or cause `AdminService` to cast `UserPrincipal` to `AdminPrincipal` and return `500`.
- Admin case-insensitive uniqueness exists only as check-then-insert application logic; concurrent/case-variant creation is not database-safe.
- `AdminDTO` uses `@Size`/`@Pattern` without `@NotBlank`; missing username/password can reach a DB failure.
- Admin list is unbounded, and critical admin/config actions have no durable audit trail.

Missing tests:

- User-email/admin-username collision with same and different passwords.
- Concurrent case-only admin creation.
- Missing/null create fields through HTTP.
- Bootstrap delete/restart and two-instance startup.

### App configuration and maintenance

What is good:

- Read is public, write is SUPER_ADMIN-only, maintenance bypass for admins works, and updates evict the normal cache.
- Structured `503` maintenance responses and ordinary enable/disable behavior are tested.

Issues:

- Every arbitrary config key is public and exposes `updatedBy` admin UUID. This becomes a future secret leak if a private key is ever stored here.
- Maintenance JSON has no schema. A string/object/wrong fields silently disable or blank maintenance behavior.
- Cache eviction occurs before DB commit and can be repopulated with stale state.
- Every request depends on the maintenance Redis lookup; there is no deliberate outage policy.
- Concurrent updates are last-write-wins and there is no config change history.

Missing tests:

- Malformed/oversized values and private-key allowlisting.
- Cache repopulation during rollback/commit.
- Redis outage while maintenance is on/off.
- Concurrent config updates and audit history.

### Pet

What is good:

- The authenticated owner overrides any client owner ID.
- Sequential create/update/delete ownership is correct.
- Media owner/purpose/count/null/duplicate validation and picture ordering are strong.
- PATCH semantics are correct: omitted lists stay unchanged; empty lists replace/clear; removed unreferenced media is cleaned.
- Sequential deletion ends matches, cancels requests, removes linked activity/notification state, evicts cache, and soft-deletes.

Issues after P0-06:

- No `@Version` or update lock: two disjoint PATCH requests can silently overwrite each other.
- The ten-pet limit is count-then-insert; two creates at nine pets can produce eleven.
- DTO allows a one/two-character breed while the DB check requires at least three, producing a DB-level error.
- Species/gender can change while a request/match exists, and acceptance does not revalidate compatibility.
- A new pet does not invalidate partner-feed caches, so it can appear up to 60 seconds late.
- Pet and media cleanup inherits the PostgreSQL/S3 rollback problem.

Missing tests:

- Two disjoint concurrent PATCHes and concurrent tenth-pet creates.
- DB/DTO breed boundary through HTTP.
- Update compatibility while pending/matched.
- New-pet feed visibility without manual refresh.

### Social

What is good:

- Directional follows/blocks, self-operation rejection, both-direction block guard, restore after soft delete, counts, ownership, and sequential cleanup are covered.
- Sequential block removes follows both ways, cancels requests, ends matches, hides users/feed entries, and blocks new writes in both directions.
- Social DTOs are concise and do not expose email.

Issues after P0-05:

- Duplicate follow/block is check-then-write; concurrent calls can return an uncontrolled uniqueness `500`.
- Relationship page sort fields/sizes are unbounded and conversion performs per-row user lookups.
- Existing chat history intentionally remains readable after block; the chat list can also reveal current online presence. Confirm that this privacy behavior is intentional.
- Feed/cache eviction occurs inside the DB transaction and globally clears all partner feed keys.

Missing tests:

- Block against every write with controlled latches.
- Duplicate follow/block and restore/unfollow races with explicit HTTP outcomes.
- Blocked-user chat-list/presence policy.
- Large-page query-count/performance budget.

### Partner matchmaking

What is good:

- This is the strongest domain module.
- Feed SQL excludes self, same gender, wrong species, deleted/blocked/zero-location/out-of-radius/matched/pending candidates and has a deterministic pet-ID tie-breaker.
- Ownership and lifecycle validation are solid sequentially.
- Accept locks both pets in deterministic UUID order and locks the request; existing tests prove one winner for competing accepts and accept-vs-reject.
- Acceptance cancels other pending requests and strict notifications share the DB transaction.

Issues after P0-05/P0-06/P0-07:

- V37's separate unique indexes on `pet_a_id` and `pet_b_id` do not enforce one active match across both columns. `(low,middle)` and `(middle,high)` can coexist. Current service locks usually prevent it, but the database invariant is incomplete.
- Duplicate/reverse request checks race; same-direction loser may return `500`, and simultaneous reverse requests can both exist (explicitly deferred for MVP).
- `endMatch` has no row lock/conditional update; two callers can both end it and send duplicate notifications.
- Location changes do not invalidate cached candidate IDs, so results can violate the 100 km filter for the 60-second TTL.
- `refresh=true` and normal mutations clear the entire partner cache; any user can cause global cache churn.
- Cache eviction occurs before commit and can be repopulated with old IDs.
- Page/size are unbounded and `page * size` can overflow.

Missing tests:

- Delete/block races listed in the P0s.
- Raw DB cross-column active-match invariant.
- Duplicate/reverse requests and double end with explicit responses/event counts.
- Location update and cache repopulation races.
- Feed pagination under simultaneous request/match/block changes.

### Chat and messages

What is good:

- Participant authorization, block checks for writes, text/file validation, media ownership/purpose, stable message ordering, read boundaries, live-chat uniqueness, and sequential delete/update/react flows are well covered.
- Chat list avoids DB N+1 for users/latest messages/media URLs.
- New message content is encrypted at rest, and current converter unit tests are good for normal round-trips/tampering.

Issues after encryption and lifecycle P0s:

- Chat delete and send do not share a lock. A sender that loaded the live chat can commit a live message after chat cleanup, leaving a hidden orphan.
- Concurrent sends/deletes can move `lastMessageTimestamp` backward or leave it pointing at a deleted message because it is a last-commit-wins denormalized field.
- Concurrent retries with the same `clientMessageId` can make one caller return `500`; current tests ignore the losing thread's exception.
- The unique idempotency index excludes soft-deleted messages. A delayed retry after the original was deleted can recreate the supposedly deleted message.
- Chat list is unbounded and performs one Redis presence lookup per participant; a large inbox or Redis latency grows linearly.
- One corrupt/wrong-key message can fail conversion for an entire chat/page.
- File-message deletion does not clean the attachment object/metadata (accepted storage-cost debt).

Missing tests:

- Chat delete vs send, send vs send ordering, send vs delete-latest, and two concurrent deletes.
- Duplicate idempotency request must give both callers a controlled successful/same result.
- Retry after message deletion must follow a defined non-resurrection policy.
- Corrupt one row in a mixed page and test graceful behavior.
- Large chat-list presence latency/outage.

### Activity

What is good:

- The 46-test controller suite covers ownership, share eligibility, feeds, reactions, counts, restore, blocks, deletion, pagination, and timestamps.
- Reactor loading is bulk-oriented and block-aware.
- Sequential share idempotency and reaction replacement work.

Issues:

- Concurrent first share/reaction tests swallow thread exceptions; the full run logged SQLState `23505` while remaining green. A real caller can get `500`.
- Feed ordering uses only `createdAt`; equal timestamps can duplicate/skip rows between pages. `my-activities` correctly adds ID but the main feed does not.
- Converting each feed item performs author/pet/owner/reaction queries; large pages cause substantial N+1 amplification.
- Repeating the same reaction sends a new notification even when state did not change, allowing notification spam.
- Share/reaction checks race with match end, pet deletion, activity deletion, and user deletion; live referencing rows can be committed after cleanup.
- Reaction counts include blocked users while the visible reactor page excludes them.

Missing tests:

- Concurrent share/reaction must assert every caller's HTTP outcome, not ignore errors.
- Equal-timestamp multi-page stability.
- Same-reaction retry produces at most one side-effect notification.
- Share/react vs delete/end/block races.
- Query-count budget for a full feed page.

### Notification

What is good:

- Normal creation, ownership, read/delete, unread status, type payloads, partner action status, images, and enrichment have broad unit/integration coverage.
- Enrichment batches its top-level user/pet/request fetches.
- Partner notifications are strict and normally commit with the request/match transaction.

Issues after P0-07/P0-08:

- `sendNotificationBestEffort` catches errors around `save`, but JPA may defer the real error until the outer transaction commits, outside the catch. A supposedly best-effort notification can still roll back the main action.
- Strict sending silently returns if actor/recipient is absent, so a lifecycle race can commit a request without its only discovery notification.
- Empty pages return `204` while other pages return a `Page`, complicating stable clients.
- Arbitrary sort/page values can produce uncontrolled errors or resource use.
- Mark-read/delete semantics are not idempotent and use `400` for already-completed actions.
- There is no payload schema version or retention policy.

Missing tests:

- Mixed good/stale/malformed notification page.
- Deferred flush failure with a real DB constraint.
- Recipient deletion race during strict publish.
- Delete actionable notification and recover request.
- Idempotent read/delete retries and retention cleanup.

### Cloud/media

What is good:

- Owner/admin delete authorization, purpose/type/count/size checks, batch preauthorization, attachment checks, stable UUID object keys, ordered URL resolution, and S3 upload rollback at the DB level are covered.
- A real authenticated S3 upload/delete happy path previously succeeded.
- Streaming `MultipartFile` input to S3 is appropriate for current file sizes.

Issues after P0-09:

- S3 calls execute while a DB transaction/connection is open. Slow uploads/deletes can exhaust the connection pool and stall unrelated endpoints.
- Batch upload validates as it iterates; a later invalid/failing file leaves earlier S3 objects after DB rollback (accepted stale-object cost, but test/document it).
- A successful S3 upload followed by DB commit failure also leaves a stale object.
- Null delete body can produce an uncontrolled NPE; missing max-size config keys fail only on first upload.
- Config uses permanent static AWS credentials, has no startup validation, explicit provider timeouts, permission check, or retry/circuit policy.
- Declared MIME is trusted and objects are publicly served. The project explicitly deferred byte inspection, storage-abuse controls, private chat attachments, stale-object cleanup, and AWS SDK v2/GCP migration.

Missing tests:

- S3 latency with a small Hikari pool and simultaneous ordinary DB requests.
- Batch failure at every index and DB commit failure.
- Attach vs delete and cleanup rollback.
- Missing/invalid config, null/duplicate delete, and provider timeout/recovery.
- One real staging provider smoke test in the release pipeline.

### Demo data

What is good:

- It runs only through an explicit `SUPER_ADMIN` endpoint, uses an advisory lock/marker for the core graph, and exercises real domain services where practical.
- Bundled pictures are uploaded through the real cloud service and attached through user/pet services; the image phase is resumable after failure.
- It verifies dataset and media invariants without sending real email from tests.

Issues:

- The endpoint is still registered in production unless deployment blocks it (P0-14).
- All accounts share one password; this is acceptable only in a disposable isolated demo environment.
- The completion marker intentionally skips a partially modified demo world, so it is not a repair/reconciliation tool.
- The core graph uses one large transaction; image uploads commit individually so retry can resume. Neither path should run on production traffic.

Missing tests:

- Production gateway denial is deployment behavior and is not proven by application tests.
- Two simultaneous seed requests across different application replicas.

### Persistence and Flyway

What is good:

- Fresh PostgreSQL startup successfully applies all 53 migrations, and JPA uses `ddl-auto: none` in production.
- Important live uniqueness constraints exist for usernames, chats, follows/blocks, requests, activities, reactions, and message retry IDs.
- Current feed queries have meaningful integration coverage.

Issues:

- Only fresh V1 -> V53 is exercised. There is no populated historical fixture.
- V48 drops notification action identifiers without backfill.
- V31 drops old profile/pet URL storage, V51 drops message reactions without copying values, and V52 drops reply/delivery state. Whether intentional or not, an upgrade loses data.
- V52 can fail before that data loss is even accepted: predecessor databases may contain the formerly valid `DELIVERED` status, but the new validated constraint permits only `SENT` and `READ` without first transforming those rows.
- V50-V52 are not compatible with old replicas, so the current migrations require deployment downtime; they are unsafe in a rolling mixed-version release.
- V53 can fail on existing case-only username duplicates; V41 requires permission to create `pg_trgm`.
- `baseline-on-migrate: true` can silently accept an unmanaged nonempty schema as a baseline.
- Most temporal columns are `TIMESTAMP` while Java uses `Instant`; only some use `TIMESTAMPTZ`. Enforce UTC everywhere or migrate consistently.
- No entity uses `@Version`; concurrent user/profile/pet/config changes are last-write-wins.
- Long-run indexes are missing for revoked-token expiry and common recipient/chat chronological reads.

Missing tests:

- Restored/populated fixtures at critical versions (V30, V37, V47, V50) migrated to current.
- Preflight duplicates, missing `pg_trgm` privilege, and rollback/restore rehearsal.
- Time-zone/DST behavior with DB and JVM in different zones.
- Database invariant tests that use raw SQL, not only services.

### Build, Docker, and operations

Deployment blockers/gates:

- PostgreSQL and unauthenticated Redis are host-published; HTTPS/private networking are not provided.
- The full `.env` is injected into PostgreSQL and Redis, exposing AWS, SendGrid, JWT, encryption, superadmin, and DB secrets to containers that do not need them.
- Compose has no health checks, readiness, restart policy, resource limits, or immutable image digest.
- The app runs as root in the runtime container.
- `FAUNA_SERVER_PORT` controls Spring's internal port while Compose always targets container port 8080; a non-8080 value can make it unreachable.
- `init-db.sql` unconditionally creates `fauna`; this conflicts if PostgreSQL already creates a database with that name. Prefer explicit `POSTGRES_DB`.
- No automated DB backup, point-in-time/restore drill, encryption-key backup, or secret-rotation procedure exists.
- Restoring PostgreSQL alone can revive media metadata whose S3 object was deleted after the restore point. Recovery needs S3 versioning/reconciliation and the matching message-encryption key.
- No Actuator health/readiness, metrics, tracing, provider/pool alerts, or admin audit log exists.
- `spring.jpa.open-in-view` remains enabled; external provider calls inside transactions can hold Hikari connections.
- CI runs only `mvn test` on push. It does not build/boot the image, migrate a restored snapshot, run dependency/SpotBugs gates, exercise providers, test outages, or trigger explicitly on pull requests.
- SpotBugs previously reported 187 medium findings and no high findings. OWASP dependency data synchronization did not complete, so dependency risk is still unverified.

Required production proof:

- Private data network, least-privilege per-service secrets, TLS at the edge, trusted client-IP forwarding, and locked-down provider IAM.
- Health/readiness/restart and short DB/Redis/S3/SendGrid timeouts.
- Backup plus successful restore and encryption-key recovery drill.
- Restored-snapshot Flyway run, packaged-image boot, real SendGrid/S3 smoke, Redis outage/recovery, and dependency scan.
- Basic load test focused on Hikari saturation, partner feed, chat list, activity feed, and global cache eviction.

## Cross-module scenarios that are not adequately tested

| Scenario | Current possible result | Priority |
|---|---|---|
| Logout races an authenticated request | Stale cached `false` makes revoked token usable | P0 |
| Password change/reset then old-device refresh | Old access and refresh sessions remain valid | P0 |
| System block then unblock | Pre-block tokens become valid again | P0 |
| User delete vs pet/follow/chat/message/activity/media/request write | Live ghost data owned by deleted user | P0 |
| Block vs follow/chat/message/reaction/request/accept | Block and forbidden interaction both commit | P0 |
| Pet/user delete vs request create/accept | Deadlock, pending request, or active invisible match | P0 |
| Delete request notification | Permanent pending request with no UI/API recovery | P0 |
| Upgrade V47 notifications | Action IDs lost; inbox/action can fail | P0 |
| Attach/remove media vs object delete/provider failure | Live reference points to missing S3 object | P0 |
| Restart with wrong/lost encryption key | Existing chat history unreadable | P0 |
| Redis outage | Authentication/config/presence/rate-limit paths stall/fail | P0 gate |
| SendGrid outage during delete/block | Critical account action fails/rolls back | P0 |
| Slow S3/SendGrid under concurrent traffic | Hikari pool exhausted by external calls in transactions | P1 |
| Double-tap follow/request/share/react/end/logout | One caller may get uncontrolled `500`; duplicate notification | P1 |
| Message retry after message deletion | Deleted message may reappear | P1 |
| Location/profile update during cached feed | Stale or out-of-radius candidates for TTL | P1 |
| Two app replicas start on empty DB | Bootstrap admin uniqueness can fail one replica | P1/P0 when scaling |
| High page size / long-lived account | Query, memory, Redis, and N+1 amplification | P1 |
| Years of soft deletes/history | Tables/indexes/backups grow without bound | P2, operationally mandatory later |

## Minimum high-value test backlog

These tests provide more value than adding more ordinary happy-path examples:

1. Revocation lookup vs logout, plus old-token tests after password change/reset/block-unblock.
2. User deletion vs each write family, using controlled barriers and final SQL invariants.
3. Block vs every guarded cross-user write.
4. Pet/user deletion vs partner request create/accept.
5. Notification deletion vs pending-request discovery/action.
6. V47 populated notification database migrated to current; then open inbox and accept/reject.
7. Stable encryption-key restart/replica/wrong-key/plaintext/backfill fixture.
8. S3 batch-position, commit-failure, and attach/delete races.
9. Redis stop/timeout/restart through packaged HTTP.
10. Concurrent duplicate follow/block/request/chat/message/share/reaction/logout with explicit response assertions.
11. Double end-match and exactly-one notification.
12. Concurrent pet/profile PATCH and tenth-pet quota.
13. Same-timestamp activity/message pagination stability.
14. Malformed/stale notification mixed with valid rows.
15. SendGrid failure during registration/delete/block and S3 latency while DB pool is busy.
16. Two-instance bootstrap and trusted-proxy IP rate limiting.
17. Query-count/load budgets for search, activity feed, chat list, notification list, and partner feed.
18. Backup/restore plus all Flyway migrations and encryption-key recovery.

## Long-run outlook

The application will behave well for a small controlled demo or staging environment while PostgreSQL, Redis, SendGrid, S3, and the encryption key are healthy. The domain model and sequential tests are materially better than a typical early MVP.

It will **not** run safely for the long term as currently written. The first risks are not scale optimizations; they are security/session correctness, lifecycle concurrency, recoverable storage state, historical migration safety, and dependency/operations discipline. After those are closed, the next limits will be unbounded pagination, N+1 conversion work, global cache clears, external calls holding DB connections, and indefinite soft-delete/history growth.

Recommended order:

1. Fix P0-01 through P0-05 (privacy, authentication, OTP, account lifecycle, block atomicity).
2. Fix P0-06 through P0-10 (pet/partner/notification/cloud/encryption invariants).
3. Fix P0-11 through P0-16 and close the deployment, migration, and recovery gates.
4. Add the 18 high-value tests above, then run a restored-snapshot migration and two-user end-to-end staging flow.
5. In the first production month, add retention jobs and query/index budgets; metrics, alerts, provider timeouts, and restore proof must already exist before real traffic.

## Explicitly accepted deferments

The following were reviewed but are not reclassified as immediate blockers because the product explicitly deferred them: mobile-only CORS, byte-level upload inspection, storage quotas/abuse controls, unused S3-object cleanup cost, private chat attachments, AWS SDK v2/GCP migration, partner direct-request distance enforcement, simultaneous reverse partner requests, hard purge scheduling, and broad scale optimization.

They still need owners before the app accumulates meaningful traffic/data.
