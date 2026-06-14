# Environments

Use `.env.dev`, `.env.stg`, or `.env.prod` in the repo root. Each file sets `ENV_FILE` to its own path so Docker Compose loads the correct file into containers, and `SPRING_PROFILES_ACTIVE` so Spring loads the matching YAML.

## Run with Docker

```powershell
# Dev
docker compose --env-file .env.dev up -d --build

# Staging
docker compose --env-file .env.stg up -d --build

# Prod
docker compose --env-file .env.prod up -d --build

# Stop
docker compose down
```

You do **not** edit `docker-compose.yml` to switch environments — only swap `--env-file`.

## How it works

1. `--env-file .env.dev` supplies variables for Compose interpolation (e.g. `${DB_USERNAME}` on Postgres).
2. Each env file sets `ENV_FILE=.env.dev` (or `.env.stg` / `.env.prod`) so services load that same file via `env_file`.
3. `SPRING_PROFILES_ACTIVE` in the env file picks the Spring profile and YAML it loads.

## Profiles

| Env file | `SPRING_PROFILES_ACTIVE` | YAML loaded | Notes |
|----------|--------------------------|-------------|-------|
| `.env.dev` | `dev` | `application.yml` + `application-dev.yml` | Dev DB/creds, noop email |
| `.env.stg` | `stg` | `application.yml` + `application-stg.yml` | Currently identical to prod |
| `.env.prod` | (empty) | `application.yml` | Production defaults |

`application-stg.yml` is a full copy of `application.yml` so it can diverge later without touching prod. Staging and prod both use real SendGrid and AWS (`@Profile("!dev")`); dev uses `NoopEmailService` (`@Profile("dev")`).

## First-time Postgres

The init scripts only run on a fresh volume. If a database is missing, recreate the volume:

```powershell
docker compose down -v
docker compose --env-file .env.dev up -d postgres redis
```

Init scripts create `fauna`, `fauna_dev`, and `fauna_staging`.
