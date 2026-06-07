# AI agent rules

> Copy this file to the **repository root** as `AGENTS.md`.
> The Cursor CLI reads it automatically on every run and treats it as standing rules.

## Project facts
- Spring Boot 3.4.5, Java 21, Maven (single module).
- All application code lives in `fauna/` under the package `com.example.fauna`.
- Database: PostgreSQL with Flyway migrations in `fauna/src/main/resources/db/migration/`.
- Caching/queues: Redis. Tests run against H2 (no real DB needed for tests).
- Sample API request/response payloads live in `fauna/payload/` — use them as examples when implementing endpoints.

## How to make changes
- Make the **minimal** change that satisfies the issue. Do not refactor unrelated code.
- Follow the existing structure and conventions:
  - DTOs in `model/dto`, entities in `model/entity`, services in `service/_impl`,
    controllers in `controller`, repositories in `repository`.
  - Use Lombok and existing patterns already present in nearby files.
- Keep each change confined to the files the task actually needs.

## Hard limits (do NOT do these unless the issue explicitly asks)
- Do **not** run the build or tests (no `mvn`). Do not start any services.
- Do **not** edit files in `fauna/src/main/resources/db/migration/` (DB migrations).
- Do **not** edit `.env`, `init-db.sql`, or anything under `config/SecurityConfig`.
- Do **not** add or change dependencies in `pom.xml` unless the issue requires it.
- Do **not** delete tests.

## Pull request expectations
- The PR description must include `Closes #<issue-number>` so GitHub links and
  closes the issue automatically on merge.
- A human reviews and merges every PR. Never assume auto-merge.
