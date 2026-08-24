# Production MVP blocker audit

Date: 2026-08-22  
Reviewed revision: `4344ab4` plus the current uncommitted working tree  
Decision: **Not ready for production yet.**

This was a report-only audit. No tracked product code was changed. The target is a production MVP used by the mobile client; browser CORS was intentionally excluded.

## P0 code blockers

### P0-01 — Public user responses expose private email addresses

`UserProfileDTO` contains `email`, and the same DTO is returned by profile lookup, username search, and suggested-user endpoints. A real two-user request confirmed that one user receives other users' emails.

Minimum release condition:

- Use a public-user DTO that has no email.
- Return email only from an authenticated "my profile" response where it is needed.
- Test get-by-ID, search, suggestions, followers, and following as two different users.

Relevant code: `user/model/dto/user/UserProfileDTO.java`, `user/service/impl/UserConversionService.java`, `user/controller/UserController.java`.

### P0-02 — Password changes do not revoke existing sessions

Changing or resetting a password only changes the BCrypt hash. Previously issued access and refresh tokens remain valid. This was reproduced against the packaged app: an old refresh token still returned `200` after the password changed.

Minimum release condition:

- Revoke every refresh token after password change/reset.
- Add a credential/session version (or password-changed timestamp) that invalidates old access tokens too.
- Prove both old token types return `401` after change and reset.

Relevant code: `user/service/impl/UserService.java`, `_common/service/impl/JWTService.java`.

### P0-03 — Missing reset-OTP validation reaches an NPE and is mislabeled as 401

The OTP fields allow `null`, the verify controller does not apply `@Valid`, and the service calls `otp.equals(...)`. A real request with an existing email and omitted OTP produced an NPE at `UserService.java:261`; the client received a misleading empty `401` because the error dispatch is secured.

Minimum release condition:

- Require a nonblank, correctly shaped OTP and apply `@Valid`.
- Compare null-safely in the service.
- Allow/handle `/error` consistently so malformed input returns a controlled `400`, not a fake `401`.
- Test missing, null, blank, malformed, expired, incorrect, and correct OTPs through HTTP.

Relevant code: `user/model/dto/user/OTPValidationDTO.java`, `user/model/dto/user/ResetPasswordDTO.java`, `user/controller/UserController.java`, `user/service/impl/UserService.java`, `_common/config/SecurityConfig.java`.

### P0-04 — Account deletion and emergency blocking depend on SendGrid

User deletion sends email before deletion. System blocking sends email inside its database transaction. If SendGrid is unavailable, users cannot delete their account and an admin cannot block a compromised account.

Minimum release condition:

- Commit the critical database action independently of email.
- Send the email after commit with retry/outbox or as best effort.
- Test deletion and system blocking while the email provider throws an error.

Relevant code: `user/service/impl/UserService.java`, `_common/service/impl/EmailService.java`.

### P0-05 — Deleting the configured superadmin can break the next startup

Admins are soft-deleted and hidden from normal lookup, but the hidden row retains its unique username. Startup sees no active configured superadmin and tries to insert the same username, which can violate the unique constraint.

Minimum release condition:

- Either forbid deleting the configured bootstrap superadmin, or make startup find and safely restore the soft-deleted row.
- Add an integration test that deletes it and restarts the application context.

Relevant code: `admin/service/impl/AdminService.java`, `_common/config/DataConfig.java`, `admin/model/entity/Admin.java`.

### P0-06 — Blocking a user races with social, partner, and chat writes

Block cleanup occurs before the block row is inserted. Other transactions perform unlocked block checks, so a follow, partner request/match, chat, or message can commit during the gap and survive the block.

Minimum release condition:

- Make block and every relationship/message creation use one shared, ordered lock or equivalent database invariant for the two users.
- Add concurrent HTTP/integration tests whose final rule is: once blocked, no follow, pending request, match, new chat, or new message exists between the pair.

Relevant modules: `social`, `partner`, `chat`, and their shared `BlockGuard`.

### P0-07 — Pet deletion races with partner request creation/acceptance

Partner acceptance locks both pets, but pet deletion does not use the same lock. Interleaving these operations can leave a request/match referring to a deleted pet or leave the surviving pet stuck in an invisible active match.

Minimum release condition:

- Pet deletion must acquire the same ordered pet locks used by partner transitions.
- Re-check the pet state while holding those locks.
- Add concurrent delete-vs-create and delete-vs-accept tests; exactly one operation may win and the final database state must be valid.

Relevant modules: `pet` and `partner`.

### P0-08 — Deleting a pending partner notification can orphan the request

The UI currently relies on the notification to expose the request ID. Deleting that notification leaves the partner request `PENDING`, but the user has no incoming-request endpoint or other way to accept/reject it. This was reproduced and verified directly in the database.

Minimum release condition:

- Keep pending requests independently discoverable, or define notification deletion to close the request safely.
- Test delete-notification followed by the expected request action.

Relevant modules: `notification` and `partner`.

### P0-09 — Cloud metadata and object storage can disagree

S3 and PostgreSQL do not share a transaction. In a multi-file delete, S3 object 1 may be deleted and then object 2/DB commit may fail; the database rolls back and revives metadata for an object that is already gone. Media attachment can also race with deletion.

This is different from accepted stale-object cost: it can create live application references to missing files.

Minimum release condition:

- Use a recoverable deletion state plus retry/outbox, or another explicit compensation strategy.
- Serialize media attach and delete for the same media IDs.
- Test provider failure on every batch position, DB commit failure, duplicate deletion, and attach-vs-delete concurrency.

Relevant code: `cloud/service/impl/CloudService.java`, `cloud/service/impl/MediaService.java`.

### P0-10 — Populated-database notification migration is unsafe

`V48__notification_payload_and_picture_order.sql` adds an empty payload and removes the old entity identifier without backfilling historical partner notifications. An upgraded database can therefore contain notifications that the current inbox cannot enrich and may return `500` for.

Minimum release condition:

- Repair/backfill or explicitly expire historical actionable notifications before dropping their old identifier.
- Run the complete migration against a restored staging copy of the oldest production-like database and exercise the inbox.

Relevant migration: `db/migration/V48__notification_payload_and_picture_order.sql`.

### P0-11 — Message encryption needs an upgrade procedure, not only a converter

New seeded messages are encrypted correctly, but existing plaintext rows are not migrated. Legacy plaintext that literally starts with the reserved `enc:v1:` prefix would be treated as ciphertext and fail to read. Losing or changing `MESSAGE_ENCRYPTION_KEY` also makes every encrypted message unreadable.

Minimum release condition before upgrading any populated environment:

- Back up and keep one stable, high-entropy encryption key across restarts and replicas.
- Audit and migrate every legacy row before enabling encrypted reads; do not rely only on the prefix to classify historical data.
- Test a restored database, restart, multiple replicas, wrong-key failure, ordinary plaintext, and prefix-looking plaintext.

Current local evidence: the seeded database contains `0` non-prefixed message rows.

Relevant code: `chat/persistence/MessageContentConverter.java`; configuration: `application.yml`.

## P0 deployment gates

These can be satisfied by production infrastructure instead of application code, but deployment must not proceed until they are proven.

### DEP-01 — Do not deploy the current Compose network/secrets as-is

- PostgreSQL and unauthenticated Redis are published on `0.0.0.0`/`[::]`.
- Redis is configured with no password, `protected-mode=no`, and wildcard binding.
- The full application `.env` is injected into the Fauna, PostgreSQL, and Redis containers; inspection confirmed AWS, SendGrid, JWT, message-encryption, superadmin, and DB secrets inside containers that do not need them.
- HTTPS termination/private networking are not provided by this Compose file.

Required: private DB/cache networking, per-service secrets, Redis authentication/TLS when crossing a trust boundary, firewalling, and trusted HTTPS termination.

Relevant file: `docker-compose.yml`.

### DEP-02 — Block the demo endpoint at the production boundary

Demo data no longer runs at startup. It is created only by `POST /api/demo/seed`, and application security limits that endpoint to `SUPER_ADMIN`. This is appropriate for staging, but the route is deliberately always registered; a production super admin could still create 40 verified accounts that share one configured password.

Required before production: deny `/api/demo/**` at the production gateway/deployment boundary (or add an environment guard later), never configure the staging demo password in production, and use the endpoint only in an isolated staging/demo database.

Relevant files: `demo/DemoDataSeedController.java`, `demo/DemoDataSeedService.java`, `_common/config/SecurityConfig.java`.

### DEP-03 — Align dependency families

The application starts, but the resolved graph mixes Spring Framework 6.2.6/6.2.8/6.2.9, Spring Security 6.4.5/6.5.1, Tomcat core 11.0.8 with Tomcat websocket/EL 10.1.40, and Flyway 11.10/11.7 while Boot 3.4.5 manages different versions. Mixed Tomcat major versions are especially unsafe.

Required: remove direct version overrides and use one compatible Spring Boot BOM, or upgrade Boot and all managed families together. Re-run full tests and image boot afterward.

Relevant file: `fauna/pom.xml`.

### DEP-04 — Add readiness/recovery and decide Redis outage behavior

Compose uses only `service_started`, has no health checks, and the app has no restart policy. Redis is in every request path through maintenance caching and authenticated presence logic. During the audit, one request stalled beyond 30 seconds while Redis was stopped; after Redis restarted the endpoint returned `200` again.

Required: production health/readiness checks, healthy dependency ordering, restart policy/orchestrator recovery, Redis timeouts, and either highly available Redis or deliberate fail-safe behavior.

Relevant files: `docker-compose.yml`, `app/filter/MaintenanceFilter.java`, `_common/service/impl/PresenceService.java`.

### DEP-05 — Configure the real client IP before enabling proxy traffic

Rate limiting uses `request.getRemoteAddr()` and intentionally ignores forwarded headers. Behind a reverse proxy/load balancer, every user can share one proxy IP bucket.

Required: configure trusted proxy forwarding at the edge/framework and verify two devices receive independent limits. Never trust arbitrary client-supplied `X-Forwarded-For`.

Relevant code: `_common/aop/RateLimitAspect.java`; note: `DEPLOYMENT_NOTES.md`.

### DEP-06 — Prove the real migration/provider path in staging

- The target DB role must be allowed to create `pg_trgm` for V41.
- `FAUNA_SERVER_PORT` is used as the internal Spring port while Compose maps to container port 8080; a non-8080 value can make the service unreachable.
- Compose variable interpolation and `env_file` are different mechanisms; use one documented staging command/configuration.
- Run Flyway against a restored snapshot, including a case-only username-duplicate preflight before V53.

Local evidence: PostgreSQL 14.23, `pg_trgm` installed, Flyway through V53, packaged prod image booted. A real authenticated S3 upload returned `200` and its delete returned `204`; an existing CDN object returned `200`. SendGrid OTP delivery was previously confirmed. Integration tests still mock both providers, so repeat smoke tests in the actual staging account.

## P1 — fix soon, but not standalone blockers

- Concurrent duplicate message retries can return `500` to the loser even though the unique row protects data.
- Concurrent first reaction/share operations can return unhandled uniqueness `500` responses; existing green tests tolerate this failure.
- The rate limiter performs GET/check then SET/INCR non-atomically. A real burst starting at 119 allowed four requests instead of one. It remains approximate protection at the deliberately generous MVP limit, but should use an atomic Redis script.
- Profile update lacks `@Valid`; a real request stored latitude `91`. The test value was restored.
- Partner feed cache can return old distance results for up to 60 seconds after location change. This was reproduced; `refresh=true` corrected it immediately and the location was restored.
- Concurrent pet creation can bypass the 10-pet application check.
- Concurrent match ending can duplicate notifications.
- Concurrent chat sends can move `lastMessageTimestamp` backward.
- Redis `hasKey()` returns nullable `Boolean`; three sites unbox it directly in `PresenceService`.
- Production error responses include messages and binding errors unconditionally.
- AWS SDK v1 is past end of support. It still works and is not an immediate functional blocker; migrate after the P0s.

## Module-by-module result

| Module | Result |
|---|---|
| User | Blocked by P0-01 through P0-04. Sequential registration/login/profile/delete logic otherwise passed its current tests. |
| Admin/App | Blocked by P0-04/P0-05 and deployment configuration. Existing RBAC tests passed. |
| Pet | No separate sequential CRUD blocker found; blocked cross-module by P0-07. |
| Social | No separate sequential blocker found; blocked cross-module by P0-06. |
| Partner | Core sequential feed/request/accept/reject paths passed; blocked by P0-06 through P0-08. |
| Chat | New-write encryption works locally; blocked by P0-06/P0-11. Retry concurrency is P1. |
| Activity | Sequential paths passed; duplicate reaction/share race is P1. |
| Notification | Blocked by P0-08/P0-10. |
| Cloud | Happy-path real upload/delete passed; blocked by P0-09 failure/concurrency behavior. |
| Demo/Deployment | Blocked by DEP-01 through DEP-06. |

## Verification performed

- Full Maven suite: **823 tests, 0 failures, 0 errors, 0 skipped**.
- Additional focused audit runs: user/admin/app (109 tests), domain integrations (116 tests), and domain units (90 tests), all green; these overlap the full suite.
- Real Docker image built and booted with Java 21 and the prod profile.
- Real HTTP/database reproductions: email leak, null-OTP NPE, old refresh token after password change, invalid coordinates, stale feed, and orphaned pending request.
- Temporary test changes to password, coordinates, and notification deletion state were restored.
- Real S3 happy-path upload/delete completed; its temporary media record is soft-deleted as designed.
- SpotBugs ran under Java 21: 187 medium findings, 0 high. Most are Lombok/Spring representation warnings; the nullable Redis Boolean findings are listed under P1.
- OWASP dependency-check did not finish its initial vulnerability-data synchronization during the audit. Add a cached, repeatable dependency scan to CI before the production release decision.

## Explicitly accepted deferments

These were not counted as blockers: mobile CORS, unused/stale S3 object cleanup cost, storage-abuse hardening, AWS SDK v2/GCP migration, partner 100 km direct-request enforcement, reverse simultaneous partner requests, account hard-purge scheduling, and scaling optimizations.

## Release order

1. Fix privacy/authentication P0-01 to P0-05.
2. Fix cross-module invariants P0-06 to P0-09 and add concurrency/failure tests.
3. Repair and rehearse database upgrades P0-10/P0-11.
4. Close DEP-01 to DEP-06 in a clean staging deployment.
5. Re-run the full suite, migration snapshot test, provider smoke tests, Redis outage/recovery test, dependency scan, and a short two-user end-to-end flow.
