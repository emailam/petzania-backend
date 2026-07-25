# AWS Alerts — Starter Plan

Simple ops alerts for Petzania/Fauna. **No app code required** for the first three.

**SNS** = email **you** when something breaks.  
**SendGrid** (already in the app) = email **users** (OTP, verify, reset). Not the same thing.

---

## How to add an alert (console)

1. **CloudWatch** → **Alarms** → **Create alarm**
2. Choose a metric (examples below)
3. Condition: threshold + duration (e.g. `> 10 for 5 minutes`)
4. **Notification** → create **SNS topic** → add your email → confirm subscription
5. Save

Repeat per alert.

---

## Recommended starter alerts (3)

| # | Name | Metric | Condition | Why |
|---|------|--------|-----------|-----|
| 1 | API 5xx | ALB → `HTTPCode_Target_5XX_Count` | Sum **> 10** for **5 min** | Users hitting server errors |
| 2 | DB CPU | RDS → `CPUUtilization` | Average **> 80%** for **10 min** | Postgres under stress |
| 3 | Unhealthy app | ALB → `UnHealthyHostCount` | **≥ 1** for **2 min** | No healthy backend targets |

**If you don’t use ALB yet:** swap #1/#3 for ECS/EC2 **StatusCheckFailed** or **CPUUtilization > 85%** for 10 min.

---

## Optional next alerts (when ready)

| Name | Metric | Condition |
|------|--------|-----------|
| RDS disk low | RDS → `FreeStorageSpace` | Below **20%** of volume (or fixed GB) |
| RDS connections high | RDS → `DatabaseConnections` | Near your `max_connections` for 5 min |
| Redis CPU | ElastiCache → `CPUUtilization` | **> 80%** for 10 min |
| ALB latency | ALB → `TargetResponseTime` p95 | **> 2s** for 5 min (matters with polling) |

---

## Example: create “API 5xx” alarm

1. CloudWatch → Alarms → Create alarm → **Select metric**
2. **ApplicationELB** → your load balancer → **Per AppELB, per TG Metrics**
3. Metric: **`HTTPCode_Target_5XX_Count`**
4. Statistic: **Sum**, Period: **5 minutes**
5. Condition: **Greater than 10**
6. Alarm state trigger: **In alarm** when threshold breached
7. Notification: SNS topic `petzania-ops-alerts` → your email
8. Name: `petzania-api-5xx`

---

## Example: SNS email setup

1. SNS → **Topics** → **Create topic** (Standard) → name: `petzania-ops-alerts`
2. **Create subscription** → Protocol: **Email** → your address
3. Confirm the email AWS sends you
4. Use this topic when creating CloudWatch alarms

---

## What not to alert on yet

- Single 404 or one slow request
- CPU at 60% for 1 minute
- Every failed login attempt

Too noisy → you ignore real alerts.

---

## Quick checklist

- [ ] SNS topic + email confirmed
- [ ] Alarm: ALB 5xx
- [ ] Alarm: RDS CPU
- [ ] Alarm: unhealthy targets (or EC2/ECS health)
- [ ] One CloudWatch dashboard with those 3 metrics (optional, 5 min)

---

## Later (app metrics)

When you want feature-level alerts, add Spring **Micrometer → CloudWatch** custom metrics, e.g.:

- `sync.chat.errors`
- `sync.notifications.errors`
- `login.failures`

Not needed for day one.
