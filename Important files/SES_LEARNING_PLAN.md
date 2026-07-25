# Amazon SES learning plan (Petzania / Fauna)

This is a **learning roadmap**, not a “click until it works” checklist.  
Goal: understand *what email on the internet really is*, what SES does, how to set it up **correctly**, and how it will replace SendGrid in this backend.

Your app today (facts from the repo):

| Piece | What you already have |
|--------|------------------------|
| Email interface | `IEmailService` + `EmailRequestDTO` (to / from / subject / body) |
| Prod-ish bean | `EmailService` (`@Profile("!dev")`) — SendGrid wired, **send path disabled** |
| Dev bean | `NoopEmailService` — logs only, sends nothing |
| Config | `EmailConfig` builds a `SendGrid` client from `spring.sendgrid.key` |
| AWS already | S3 + CloudFront region/keys in `spring.aws.*` (same AWS world SES lives in) |
| Emails you send | OTP verify, password reset, account deactivation (transactional, not marketing) |

When this plan is done, you should be able to explain SES to a friend **without notes**.

---

## 0. Answer these first (write short answers)

1. What domain will send mail? (e.g. `petzania.com` → from `noreply@petzania.com`)
2. Same AWS account/region as your S3 bucket? (yours looks like `eu-north-1`)
3. Early traffic estimate: tens / hundreds / thousands of emails per day?
4. Do you want HTML emails later, or plain text OTP is enough for v1?
5. Comfortable creating IAM users/policies in AWS console? (yes / a little / no)

---

## 1. Mental model: what “sending email” actually is

Forget AWS for a minute.

When your backend “sends an email”, this is the real chain:

```text
  Your Spring app
       |
       |  API call: "please deliver this message"
       v
  Email provider (SES / SendGrid / ...)
       |
       |  SMTP / internet mail protocols
       v
  Recipient's inbox provider (Gmail, Outlook, ...)
       |
       v
  User's inbox (or spam, or bounce)
```

**Important:** your Java code does **not** talk to Gmail directly.  
It asks a **mail service** to deliver on your behalf. That service has reputation, IPs, and rules with the big inbox providers.

### Transactional vs marketing (know the difference)

| Type | Examples | What SES is for (for you) |
|------|----------|---------------------------|
| **Transactional** | “Here’s your OTP”, “Password reset”, “Account blocked” | **Yes — this is you** |
| **Marketing** | Newsletters, promos, “come back” campaigns | Not needed for v1 |

Transactional email is expected by users (they triggered it). Marketing needs unsubscribe laws, etc. Stay transactional for now.

### Why you cannot just “SMTP from your EC2”

You *could* run your own mail server. Almost nobody should.  
Inbox providers distrust random servers → your OTP lands in spam or is rejected.  
SES/SendGrid exist because **deliverability is a specialty**.

---

## 2. What is Amazon SES? (simple definition)

**Amazon Simple Email Service (SES)** = AWS’s “send (and receive) email” product.

Think of it as:

> “An API where you say: from, to, subject, body — and AWS tries to deliver it.”

For Petzania you care about **sending only** (outbound).

### SES vs SendGrid in one sentence each

- **SendGrid:** email product with dashboards, templates, nicer onboarding — you pay for convenience.  
- **SES:** cheaper AWS infrastructure email — you do more setup yourself, same core job.

You already pay for AWS thinking (S3). SES fits that mental model.

### Where SES lives in AWS

Same account as S3. Often same **region** as the rest of the app (`eu-north-1` if that is your home region).

**Rule of thumb:** create SES in the region your app runs in (or the region AWS documents for your SES setup). Keep it consistent so IAM, logs, and mental load stay simple.

```text
  AWS account
  ├── S3 (pet photos)
  ├── CloudFront (CDN URLs)
  ├── SES (OTP / reset emails)   <--- new piece
  ├── IAM (who is allowed to call SES)
  └── (later) SNS (bounce/complaint notifications)
```

---

## 3. The words you must know (glossary)

Learn these once; everything else is details.

| Term | Plain meaning |
|------|----------------|
| **From address** | Who the email appears to be from (`noreply@yourdomain.com`) |
| **Domain** | `petzania.com` — you prove you own it |
| **DNS** | Public records for your domain (at your registrar: Namecheap, Cloudflare, Route53, …) |
| **SPF** | DNS record: “these servers are allowed to send mail *as* my domain” |
| **DKIM** | Cryptographic signature: “this message really came from my domain and wasn’t altered” |
| **DMARC** | Policy: “if SPF/DKIM fail, what should receivers do?” (start gentle: `p=none`) |
| **Verified identity** | In SES: a domain (or single email) you proved you control |
| **Sandbox** | SES beginner mode: strict limits; often can only send **to verified addresses** |
| **Production access** | SES after AWS approves you: send to *any* real user email |
| **Bounce** | Delivery failed (bad address, full mailbox, blocked) |
| **Complaint** | User hit “this is spam” |
| **Suppression list** | SES won’t keep emailing addresses that hard-bounced / complained |
| **IAM** | AWS permissions — your app needs `ses:SendEmail` (and related) |
| **Region** | SES is regional; identities and sandbox status are **per region** |

If SPF/DKIM sound scary: you are not writing crypto. SES gives you **exact DNS records to paste**. Your job is copy carefully and wait for DNS to propagate.

---

## 4. The correct setup path (order matters)

Do this order. Skipping steps is why people get “Email address not verified” or spam folder forever.

### Step A — Pick the sending identity

**Best practice for an app:** verify a **whole domain**, not one Gmail address.

- Good: domain `petzania.com`, send as `noreply@petzania.com` or `security@petzania.com`
- Bad long-term: `yourname@gmail.com` as From (looks sketchy; limited)

You already said you will verify your own domain — correct.

### Step B — Open SES in the AWS console (correct region)

1. Log into AWS  
2. Switch region to your app region (e.g. **Stockholm `eu-north-1`**)  
3. Open **Amazon SES**  
4. Go to **Identities** → **Create identity** → **Domain**

### Step C — Prove domain ownership (DKIM)

SES will show DNS records (usually CNAME records for Easy DKIM).

At your DNS provider:

1. Add the records **exactly** as SES shows  
2. Wait (minutes to 72 hours; often &lt; 1 hour)  
3. SES identity status becomes **Verified**

**Learning check:** Why does AWS make you do this?  
So random people cannot send email that pretends to be `@petzania.com`.

### Step D — Add SPF (and later DMARC)

Depending on SES / DNS wizard, you may also publish:

- **SPF** `TXT` on the domain (or subdomain you send from), including SES  
- **DMARC** `TXT` on `_dmarc.yourdomain.com` — start with monitoring only:

```text
v=DMARC1; p=none; rua=mailto:dmarc-reports@yourdomain.com
```

`p=none` = “don’t reject yet, just report” — safe while learning.

### Step E — Understand sandbox (you start here)

New SES accounts are in **sandbox**:

- Low sending quotas  
- Often: you may only send **to** addresses you also verify  
- Perfect for testing OTP to *your* Gmail  
- **Not** enough for real users signing up with arbitrary emails

To leave sandbox: request **production access** in SES (AWS asks what you send, how you handle bounces, etc.). Be honest: transactional OTP/password reset for a pet social app, low volume, you’ll process bounces.

### Step F — IAM permissions for the app

Your Spring app must call SES with credentials that allow sending.

**Correct learning mindset:**

- Do **not** use the AWS root user  
- Prefer an IAM user/role with **least privilege**

Minimum idea (conceptual):

```text
Allow:
  ses:SendEmail
  ses:SendRawEmail
On:
  your verified identity / account resources (tighten later)
```

You already use access key + secret for S3. Options:

1. **Same IAM user** — add SES permissions (simple early on; less ideal isolation)  
2. **Separate IAM user** for email (cleaner)  
3. **Later (best on EC2/ECS):** instance/task **role** — no long-lived keys in `.env`

For learning + current repo style (keys in env): extending IAM on the existing app user is OK **if** you understand the risk (one leaked key = S3 + email).

### Step G — Send a test from the console

Before writing Java:

1. SES → your identity → **Send test email**  
2. Send to your own inbox  
3. Open the message → confirm From domain looks right  
4. Check spam once; fix DNS if needed

**Only after console works** should you wire the app. Otherwise you debug DNS and Java at the same time.

---

## 5. How SES fits *this* codebase

Today:

```text
  UserService (OTP / reset / deactivate)
       |
       v
  IEmailService.sendEmail(EmailRequestDTO)
       |
       +-- @Profile("dev")  → NoopEmailService   (local: no real mail)
       |
       +-- @Profile("!dev") → EmailService       (SendGrid client, send disabled)
```

Target:

```text
  UserService  (unchanged ideally)
       |
       v
  IEmailService.sendEmail(...)
       |
       +-- dev  → NoopEmailService  (keep)
       |
       +-- !dev → SesEmailService   (AWS SES SendEmail)
```

### What should NOT change

- Controllers / OTP logic  
- `EmailRequestDTO` shape (to, from, subject, body)  
- The idea that **dev never spams real inboxes**

### What should change

| Remove / stop using | Replace with |
|---------------------|--------------|
| `sendgrid-java` dependency (when ready) | AWS SDK SES client (v2 preferred long-term; match how you do S3) |
| `EmailConfig` SendGrid bean | SES client bean (region + credentials) |
| `SPRING_SENDGRID_KEY` | reuse `spring.aws` credentials **or** SES-specific config |
| `spring.email.sender` | must be an address on your **verified SES domain** |

### Correct “from” address

Your app already has something like `spring.email.sender`.  
That value **must** be allowed by SES (e.g. `noreply@your-verified-domain.com`).  
If From is wrong, SES rejects the API call even if the code is perfect.

### Failure handling (correct product behavior)

Decide explicitly:

| Situation | Good app behavior |
|-----------|-------------------|
| SES down / throttle | Don’t crash the whole signup blindly; log error; maybe retry later |
| Invalid recipient | Bounce later via SNS — don’t loop forever |
| User typos email | OTP “sent” but never arrives — UX problem; rate-limit resends |

For v1 learning: **log failures clearly**; don’t pretend success if SES returned an error.  
(Your current disabled SendGrid path silently does nothing — that is *not* correct for prod.)

---

## 6. Bounces and complaints (the “100% correct” part people skip)

If you only `SendEmail` and ignore bounces, you can slowly destroy sending reputation.

**Correct production shape (learn the idea now, implement soon after first send works):**

```text
  SES sends email
       |
       +-- bounce / complaint event
       v
  Amazon SNS topic
       |
       v
  Your webhook or queue consumer
       |
       v
  Mark email unusable / stop OTP to that address
```

For early Petzania:

1. First milestone: domain verified + app can send OTP to real users (production access)  
2. Second milestone: SNS notifications for bounces/complaints  
3. Don’t buy a dedicated IP yet — shared SES IPs are fine at low volume

**Learning check:** Why does AWS care about complaints?  
Because if your domain spam-traps people, AWS’s IPs get hurt — they will throttle or pause you.

---

## 7. Security and secrets (do this correctly)

1. **Never commit** SES/AWS keys (`.env.prod` stays local / secret store only)  
2. Rotate keys if they ever leaked (chat logs, screenshots, git history)  
3. OTP in email = sensitive — short expiry (you already expire codes)  
4. Rate-limit “resend OTP” (you have rate limiting patterns elsewhere — use them)  
5. Don’t log full OTP codes in production logs

Also: hardcoded OTP in code for testing (if still present) must **never** ship to real prod. SES won’t save you from that.

---

## 8. Cost model (so “cheapest” is real to you)

SES is mostly **pay per email** (plus tiny data transfer). Rough intuition:

- 1,000 emails ≈ **$0.10** (order of magnitude; check current AWS pricing page)  
- Petzania early: verification + resets → often **far under** $1/month  

Compare: SendGrid-style plans often have a **monthly minimum** even at low volume.

You still pay for:

- DNS hosting (usually already paying)  
- Your time to set SPF/DKIM once  

---

## 9. Hands-on learning milestones (do in order)

Do not jump to coding the Spring client on day 1.

### Milestone 1 — Concepts (no AWS)

Explain on paper:

1. Why apps use SES instead of raw SMTP from a VPS  
2. Difference between sandbox and production access  
3. What SPF and DKIM each prove  

### Milestone 2 — Console only

1. Create domain identity in SES (correct region)  
2. Add DNS records  
3. Wait until **Verified**  
4. Send test email from console to yourself  
5. Read the email headers (optional curiosity: see DKIM pass)

### Milestone 3 — IAM

1. Attach least-privilege SES send permission to the principal your app uses  
2. From your laptop (AWS CLI) send one raw test *or* use console still — prove IAM isn’t blocking you  

### Milestone 4 — Request production access

1. Fill AWS form honestly (transactional, pet app, bounce handling plan)  
2. While waiting: keep testing with verified recipient addresses  

### Milestone 5 — App integration (code)

1. Keep `IEmailService`  
2. Implement SES-backed `EmailService` for `!dev`  
3. Remove SendGrid bean/dependency when SES path works  
4. Set `spring.email.sender` to `noreply@yourdomain`  
5. Integration test or manual: signup → real OTP email  

### Milestone 6 — Operability

1. CloudWatch metrics: send / bounce / complaint  
2. SNS for bounces (even a simple email-to-you notification is a start)  
3. Document “how to rotate keys” in your own notes  

---

## 10. Common failures (and what they mean)

| Symptom | Likely cause |
|---------|----------------|
| `Email address not verified` | Sandbox, or From/to not verified |
| `MessageRejected` / domain not verified | DNS/DKIM not done or wrong region |
| Works in console, fails in app | IAM missing `ses:SendEmail`, or app in different region |
| Lands in spam | New domain / no DMARC / bad content / links look phishy |
| User never gets OTP | Typo email, spam folder, or app still on Noop/disabled send |
| Sudden sending pause | High bounces/complaints — check suppression + content |

---

## 11. Suggested email content rules (deliverability hygiene)

For OTP / reset:

- Clear subject: `Your Petzania verification code`  
- Plain text is fine for v1  
- Include the code early  
- Short: who you are, why they got this, code, expiry, “ignore if not you”  
- Avoid huge HTML, URL shorteners, spammy words  

Example body shape:

```text
Hi,

Your Petzania verification code is: 123456

It expires in 10 minutes.

If you did not request this, you can ignore this email.

— Petzania
```

---

## 12. How this connects to your deployment plan

Email is not “deploy the JAR”. Email is:

1. **DNS** (domain proof)  
2. **AWS SES identity + sandbox exit**  
3. **IAM**  
4. **App config** (`sender`, region, credentials)  
5. **Runtime** that actually calls `SendEmail`  
6. Later: **bounce handling**

You can deploy the API without SES (Noop), but **real users cannot verify accounts** without a working mail path.

Update your mental “prod checklist”:

- [ ] API up  
- [ ] Postgres + Redis  
- [ ] S3 uploads  
- [ ] **SES domain verified + production access + app send works**  
- [ ] (Soon) bounce/complaint handling  

---

## 13. What “100% correct” means for Petzania v1

You do **not** need every enterprise email feature on day one.

**Correct v1:**

1. Own domain verified (SPF + DKIM; DMARC at least `p=none`)  
2. SES in the same AWS account/region strategy as the app  
3. Production access approved before public signup  
4. App sends via SES through `IEmailService` (dev stays noop)  
5. From address on your domain  
6. Failures logged (no silent no-op in prod)  
7. OTP rate limits + expiry  
8. Plan written for bounces (SNS) — implement right after first real traffic  

**Correct later (not blockers for first OTP):**

- Dedicated IP  
- Fancy HTML templates  
- Full preference center  
- Separate marketing SES configuration set  

---

## 14. When you’re ready to implement in this repo

After Milestones 1–4 (console + DNS + IAM + production request underway), ask to implement code:

1. SES client config next to existing AWS config style  
2. Replace SendGrid `EmailService` body with SES send  
3. Drop SendGrid dependency/config from prod env  
4. Keep `NoopEmailService` for `dev`  
5. One manual test path: register → inbox OTP  

Do **not** start that coding until a **console test email** already works. That is the professional order.

---

## 15. Self-test (no peeking)

Answer in your own words:

1. What problem does SES solve that your Spring app cannot solve alone?  
2. Why verify a **domain** instead of a personal Gmail?  
3. What is sandbox, and why is it dangerous to launch public signup while still in it?  
4. What do SPF and DKIM each prove?  
5. Why is a silent empty `sendEmail()` wrong in production?  
6. Why should bounce handling exist if OTP “usually works”?  
7. If console send works but the app fails, where do you look first?

If you can answer those, you understand SES well enough to implement it correctly.

---

## 16. Mini glossary recap

**SES** = AWS email sending API  
**Identity** = domain/address you proved you own  
**Sandbox** = training wheels  
**Production access** = send to real users  
**SPF/DKIM/DMARC** = “this mail is allowed to claim my domain”  
**Bounce/complaint** = delivery health signals you must respect  

---

*Next step for you:* fill Section 0, then do Milestone 2 (console + DNS) and tell me when the SES identity shows **Verified** and a test email arrived. After that we can swap SendGrid for SES in the code the correct way.
