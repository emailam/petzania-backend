# Deployment learning plan (Petzania / Fauna)

This document is a **learning roadmap**, not a click-ops checklist.  
Goal: understand *why* each piece exists, how they connect, and what “production” means for **this** backend.

Your app today (facts from the repo):

| Piece | What you already have |
|--------|------------------------|
| App | Spring Boot (`fauna`), Java 21 |
| DB | PostgreSQL + **Flyway** migrations |
| Cache | Redis |
| Local run | `docker-compose.yml` + `.env.dev` / `.env.stg` / `.env.prod` |
| Image | Multi-stage `fauna/Dockerfile` (Maven build → JRE Alpine) |
| Cloud hints in config | AWS S3/CDN keys, SendGrid, ECS-style JSON logs |
| CI | GitHub Actions runs tests only (`.github/workflows/ci.yml`) — **no deploy step yet** |

---

## 0. Answer these (so we can refine this plan later)

Reply with short answers; there are no wrong ones.

1. **Cloud preference:** Stay on **AWS** (your YAML already assumes it), or are you open to another provider (DigitalOcean, Railway, Render, GCP)?
2. **Budget:** Free-tier / learning budget only, or okay with ~$20–50/month for a small staging + prod?
3. **Who uses staging/prod:** Only you, or also a mobile/web client team that needs a stable URL?
4. **Domain:** Do you already own a domain (e.g. `api.petzania.com`)? Want HTTPS from day one?
5. **Deploy style you want first:**  
   - **A)** Manual: you SSH / click “deploy” when ready  
   - **B)** Semi-auto: push to `main` → GitHub Actions builds image → you approve  
   - **C)** Full CD: push → tests → auto deploy to staging (and later prod with approval)
6. **What “done” means for v1 deploy:**  
   - App reachable on the internet  
   - Plus Postgres + Redis managed (not on the same cheap VM)  
   - Plus file uploads (S3) working  
   - Plus real email (SendGrid)  
7. **Prior experience (honest):** Docker Compose? Linux CLI? Any AWS console? DNS? Nginx?
8. **Mobile app:** Is the client already pointing at localhost, or do you need a public API soon?

---

## 1. Mental model: what “deployment” actually is

Forget tools for a moment. Deployment = **running your program somewhere that is not your laptop**, with:

1. **Compute** — a process that runs the JAR (or container) 24/7  
2. **Data stores** — Postgres + Redis that survive restarts  
3. **Config/secrets** — DB passwords, JWT secret, AWS keys (never commit these)  
4. **Network** — a URL (or IP) clients can call; usually HTTPS  
5. **Release process** — how a new git commit becomes the running version  
6. **Observability** — logs (and later metrics/alerts) when it breaks  
7. **Migrations** — schema changes applied safely (you already use Flyway)

```text
  Developer laptop                 "The cloud" / a server
  ----------------                 ----------------------
  write code  --->  git push  --->  CI tests
                                      |
                                      v
                               build Docker image
                                      |
                                      v
                               run container(s)
                                      |
                    +-----------------+------------------+
                    |                 |                  |
                 Postgres          Redis              S3/CDN
                 (data)           (cache)           (media)
```

**Learn this sentence until it’s boring:**  
*CI proves the code; CD (or you) puts a build onto infrastructure; infrastructure must already have DB, Redis, secrets, and networking.*

---

## 2. Learning path (order matters)

Do **not** jump to ECS/Kubernetes first. Climb this ladder.

### Stage A — Foundations (1–2 weeks, local)

**Why:** Everything in the cloud is the same ideas with more buttons.

| Topic | What to learn | How it maps to Petzania | Practice |
|--------|----------------|-------------------------|----------|
| Processes & ports | A server listens on a port (8080). Clients open TCP to that port. | `FAUNA_SERVER_PORT` | `curl localhost:8080/api/status` |
| Env vars | Config outside the JAR | `.env.*`, `${DB_PASSWORD}` in YAML | Change Redis host via env, restart, see it fail/succeed |
| Profiles | Same binary, different behavior | `dev` / `stg` / default | Read `ENVIRONMENTS.md` and the three YAML files |
| Docker images vs containers | Image = recipe; container = running instance | Your `Dockerfile` | `docker build`, `docker run`, `docker logs` |
| Compose | Multi-container local “mini cloud” | `postgres` + `redis` + `fauna` | `docker compose --env-file .env.dev up -d --build` |
| Volumes | Disk that outlives the container | `postgres_data` | Create data, `down`, `up` again — data stays; `down -v` — data gone |
| Networks | Containers talk by service name | `REDIS_HOST=redis` (typical pattern) | From app container, why `localhost` Redis is wrong |
| Multi-stage builds | Build heavy tools not shipped to prod | Maven stage → JRE stage | Compare image size if you ever build single-stage |

**Skills to be able to explain out loud:**

- Difference between *build* and *run*  
- Why secrets belong in env / secret store, not git  
- Why Postgres needs a volume  
- What Flyway does on startup (`ddl-auto: none` + migrations)

**Milestone A:** You can bring the stack up, hit an API, stop it, bring it up again, and explain every service in `docker-compose.yml`.

---

### Stage B — Linux & networking basics (few days)

**Why:** Cloud VMs and containers are Linux.

| Topic | Learn | Why you care |
|--------|--------|--------------|
| SSH | Login to a remote machine | Manual deploy / debug |
| Processes | `ps`, kill, restart | App died — is the process gone? |
| Disk & logs | Where stdout goes | “No logs” debugging |
| Firewall | Open only 80/443 (and maybe SSH) | Security |
| DNS | Domain → IP / hostname | `api.yourdomain.com` |
| TLS/HTTPS | Certificates, HTTP vs HTTPS | Mobile apps expect HTTPS |
| Reverse proxy | Nginx/Caddy in front of Spring | Terminate TLS, forward to `:8080` |

**Milestone B:** You can draw: Client → DNS → Load balancer / Nginx → Spring → Postgres/Redis.

---

### Stage C — Data & migrations in “real” environments (critical)

Your app is **not** safe with `ddl-auto: update` in prod (you already chose Flyway — good).

| Topic | Learn | Petzania reality |
|--------|--------|------------------|
| Migrations as releases | Schema change = code change | `V37__...sql` ships with the JAR |
| Order of deploy | New code that needs new columns → migrate first (or migrate on boot before traffic) | Flyway runs at startup |
| Backups | Snapshots / `pg_dump` | Without backups, one mistake = data loss |
| Staging DB ≠ prod DB | Separate databases | You already have `fauna_dev` / `fauna_staging` naming in init scripts |
| Redis | Cache is disposable; DB is not | Flushing Redis is OK; deleting Postgres is not |
| Connection strings | Host, port, DB name, SSL mode | Managed Postgres often requires SSL |

**Dangerous ideas to unlearn:**

- “I’ll just SSH and edit the schema by hand forever”  
- “Staging and prod can share one database to save money” (learning trap)

**Milestone C:** You can describe a safe release that includes a new Flyway file, without guessing.

---

### Stage D — Secrets & identity (AWS-shaped, because your app is)

Your YAML expects:

- DB credentials  
- JWT secret  
- SendGrid  
- AWS access key / secret / region / bucket / CDN URL  

| Topic | Learn | Prefer long-term |
|--------|--------|------------------|
| IAM | Users vs roles vs policies | Least privilege |
| Access keys | Easy but leakable | Prefer **IAM role** on the compute (no keys in env) later |
| Secret storage | GitHub Secrets, AWS Secrets Manager / SSM | CI injects; app reads at runtime |
| Buckets | S3 private vs public; CDN in front | Matches `cdn-url` in config |
| Regions | Latency + where data lives | Pick one region and stick to it for v1 |

**Milestone D:** You know which secrets exist, who can read them, and where they must **not** appear (chat logs, git, screenshots).

---

### Stage E — First real deploy (choose one path)

For learning, pick **one** path and finish it end-to-end. Don’t mix three tutorials.

#### Path 1 — Single VM (simplest learning, cheapest) ★ recommended first cloud deploy

Run Docker Compose (or Docker + managed DB later) on **one** Linux VM (AWS EC2, DigitalOcean Droplet, etc.).

```text
Internet → (optional Nginx + TLS) → fauna:8080
                ↓
         postgres + redis on same VM
         (OK for learning; not ideal for serious prod)
```

**You will learn:** SSH, firewall, Docker on a server, env files on the server, restarting after reboot, reading logs.

**You will not learn yet:** autoscaling, zero-downtime, fancy networking.

#### Path 2 — AWS “managed pieces” (closer to real prod)

```text
Internet → ALB (HTTPS) → ECS/Fargate service (your container)
                              ↓
                    RDS Postgres   ElastiCache Redis
                              ↓
                            S3 (+ CloudFront CDN)
```

**You will learn:** VPC, security groups, task definitions, how CI pushes to ECR, how ECS pulls images.

**Harder:** More AWS concepts at once. Do Path 1 first unless you specifically want AWS resume keywords now.

#### Path 3 — PaaS (Railway / Render / Fly.io)

Less infrastructure learning, faster “URL on the internet.”  
Good for motivation; weaker for understanding AWS/VPC.

**Milestone E:** A phone (or Postman) can call your API over the public internet with HTTPS.

---

### Stage F — CI vs CD (you’re halfway)

| Term | Meaning | You today |
|------|---------|-----------|
| **CI** | Continuous Integration — every push builds/tests | GitHub Actions `test` job |
| **CD** | Continuous Delivery/Deployment — ship the build | **Not implemented yet** |

Learning sequence for CD:

1. CI already green (you know this pain from 400-vs-404 handler ordering).  
2. CI **builds** Docker image and pushes to a registry (GHCR or ECR).  
3. Deploy job **pulls** that image tag onto staging.  
4. Prod deploy only from tags / manual approval.

**Milestone F:** Pushing to `main` updates **staging** without you SSHing — and you can still stop prod from auto-updating.

---

### Stage G — Production hygiene (after it works)

| Topic | Learn when |
|--------|------------|
| Health checks | App “up” vs “ready” (DB connected) |
| Zero-downtime | Rolling deploy; drain old tasks |
| Rollback | Previous image tag ready |
| Rate limits / WAF | After abuse appears |
| Alerts | When ERROR spikes or health fails |
| Cost | Turn off unused staging at night |

---

## 3. Concept deep-dives (study notes)

### 3.1 Docker: the minimum vocabulary

- **Image:** Immutable layers (your Dockerfile result). Tagged e.g. `fauna:1.2.0` or `fauna:git-sha`.  
- **Container:** Running process from an image + env + mounts + network.  
- **Registry:** Place that stores images (Docker Hub, GHCR, ECR).  
- **Compose:** Local orchestration file — not the same as Kubernetes.

**Exercise:** Read `fauna/Dockerfile` line by line. Explain why tests are skipped in the image build (`-DskipTests`) while CI runs tests separately.

### 3.2 Environments: dev / stg / prod

| | Dev | Staging | Prod |
|--|-----|---------|------|
| Purpose | Fast feedback | Dress rehearsal | Real users |
| Data | Fake / disposable | Realistic but not real users | Sacred |
| Secrets | Local `.env` | Shared team secrets | Strict access |
| Deploy | Laptop / compose | Automatic OK | Careful / approved |

Your repo already models this with env files + Spring profiles. Learn *that* pattern before inventing a new one.

### 3.3 Twelve-factor ideas (worth knowing the names)

1. Config in environment  
2. Backing services (DB, Redis) as attached resources  
3. Build / release / run stages separated  
4. Processes are disposable  
5. Logs as event streams (stdout → platform collects)

You don’t need the whole manifesto memorized — these five show up everywhere.

### 3.4 Networking diagram for *your* future AWS deploy

```text
                    +-------------+
   Users/App -----> |   DNS + TLS |
                    +------+------+
                           |
                    +------v------+
                    | Load balancer|
                    +------+------+
                           |
                    +------v------+
                    |  App tasks  |  (ECS or EC2 Docker)
                    +--+------+---+
                       |      |
               +-------v--+  +v---------+
               | RDS      |  | Redis    |
               | Postgres |  | (cache)  |
               +----------+  +----------+
                       |
               +-------v--+
               | S3/CDN   |
               +----------+
```

Security groups = firewall rules between these boxes.  
**Learn:** “App can talk to RDS on 5432; the public internet cannot.”

### 3.5 What can go wrong (and what skill fixes it)

| Symptom | Likely layer | Skill |
|---------|--------------|--------|
| Connection refused | Process / port / SG | Linux + networking |
| 502 Bad Gateway | Proxy → app down | Reverse proxy + health |
| Migration failed on boot | Flyway / bad SQL | Migrations + rollback plan |
| Works locally, fails in cloud | Env / secrets / region | Config discipline |
| Uploads broken | S3 IAM / bucket policy / CDN | AWS IAM + S3 |
| Intermittent slow | DB connections / Redis | Observability + pooling |

---

## 4. Recommended curriculum for *you* (concrete)

### Week 1 — Own your local stack

- [ ] Read `ENVIRONMENTS.md` and both Dockerfiles/compose until boring  
- [ ] Start stack with `.env.dev`; call a few APIs  
- [ ] Break Redis host on purpose; read logs; fix  
- [ ] Add a trivial Flyway migration on a branch; watch it apply  
- [ ] Learn: `docker compose logs -f fauna`, `docker compose ps`, `docker compose exec`

**Resources (concepts, not copy-paste):**

- Docker official “Get Started” (images/containers/compose only)  
- Spring docs: externalized configuration & profiles  

### Week 2 — One public URL (Path 1)

- [ ] Create one small Linux VM  
- [ ] Install Docker Engine (+ Compose plugin)  
- [ ] Copy env file securely (scp / paste into a root-only file)  
- [ ] Run compose; open firewall for 80/443 only  
- [ ] Put Caddy or Nginx with Let’s Encrypt in front of `:8080`  
- [ ] Point a subdomain DNS A/AAAA or CNAME at the VM  

**Success:** HTTPS URL returns your API. Phone can hit it.

### Week 3 — Separate data (still learning AWS)

- [ ] Create managed Postgres (RDS or equivalent)  
- [ ] Point app `FAUNA_DB_URL` at it; keep Redis local or managed  
- [ ] Practice restore from backup once (even a manual dump/restore)  
- [ ] Move S3 credentials to proper secrets; verify media upload  

### Week 4 — CI → image → staging

- [ ] Extend GitHub Actions: after tests, build & push image tagged with commit SHA  
- [ ] Staging server / ECS pulls that tag  
- [ ] Document rollback: redeploy previous SHA  

### Later — “Real” AWS shape (optional)

- [ ] ECR + ECS Fargate  
- [ ] ALB + ACM certificate  
- [ ] ElastiCache  
- [ ] IAM roles instead of long-lived access keys  
- [ ] CloudWatch logs (you already emit ECS JSON structure)

---

## 5. Glossary (keep this open while learning)

| Term | Plain meaning |
|------|----------------|
| Artifact | The thing you ship (JAR, Docker image) |
| Registry | Image warehouse |
| Orchestrator | Thing that keeps N containers running (Compose, ECS, K8s) |
| Ingress / LB | Front door for HTTP |
| VPC | Private network in the cloud |
| Security group | Cloud firewall rules |
| Secret | Password/key injected at runtime |
| Health check | Probe “are you alive?” |
| Rollback | Run the previous good artifact |
| Staging | Pre-prod environment |
| Idempotent migrate | Running Flyway twice doesn’t break |

---

## 6. Anti-patterns (avoid these while learning)

1. **Deploying from your laptop with no image tag** — “it works on my machine” forever.  
2. **One database for staging and prod.**  
3. **Committing `.env.prod`.**  
4. **Skipping staging because “it’s just a small change.”**  
5. **Learning Kubernetes before you can explain Docker Compose.**  
6. **Turning on every AWS service** — bill shock + confusion.  
7. **No backups** until “later.” Later is when the disk dies.

---

## 7. How this repo should evolve (when you’re ready)

Suggested end state (aligned with your code):

1. Keep Compose for **local** and maybe **cheap staging**.  
2. CI: test → build image → push registry.  
3. Staging: auto-deploy image.  
4. Prod: deploy on git tag + manual approval.  
5. Managed Postgres + Redis for prod.  
6. S3 + CDN already modeled in config.  
7. Logs already ECS-structured — wire them to CloudWatch when on AWS.

You do **not** need Terraform on day one. Learn manually in the console once, then automate.

---

## 8. Self-check questions (know these without notes)

1. What starts first: container or database migration? Who runs Flyway?  
2. If Redis dies, which features break? Does the whole API die?  
3. What’s the difference between rebuilding an image and restarting a container?  
4. Where does a JWT secret live in prod, and who can rotate it?  
5. How do you undo a bad deploy in under 10 minutes?  
6. Why is `localhost` inside a container not your laptop’s localhost?  
7. What’s CI doing today that CD is not?

If you can answer these, you’re no longer “deploying by accident.”

---

## 9. Next step after you answer Section 0

Once you reply to the questions in **Section 0**, we can narrow this into a **single chosen path** (e.g. “EC2 + Docker Compose + Caddy for 30 days, then RDS”) with:

- exact service list  
- estimated monthly cost band  
- a week-by-week checklist tied to *your* domain and AWS account  
- when to add the GitHub Actions deploy job  

Until then, start **Week 1** — mastery of your existing Compose setup is the highest-ROI learning you can do this week.
