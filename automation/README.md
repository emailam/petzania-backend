# AI Issue Automation — Setup Guide (from absolute zero)

This guide sets up a system that, **once every 3 hours**, automatically:

1. Looks at your GitHub issues.
2. Picks the **oldest** issue labelled `ai-ready`.
3. Has an AI agent **plan** the implementation (Plan mode, Max Mode).
4. Has the agent **implement** from that plan (Agent mode, Max Mode).
5. Runs **Maven tests** on the VM (results are logged; push proceeds even if tests fail).
6. Pushes a branch and opens a **Pull Request** with a test summary (you review & merge — never auto-merge).
7. Labels the issue and links the PR.
8. Sends **you a Telegram message** that a PR is ready (including test results).

> You don't need to be a DevOps expert. Follow the phases in order. Copy-paste the
> commands. Each phase ends with a "✅ Check" so you know it worked before moving on.

---

## How it works (the 30-second mental model)

```
            ┌─────────────────────── Your VM (a small Linux server) ───────────────────────┐
            │                                                                               │
[GitHub] ◄──┤  n8n (the "manager": runs every 3 hours, talks to GitHub & Telegram)        │
   ▲        │     │                                                                         │
   │        │     └─► implement.sh ─► plan (Plan mode) ─► implement (Agent mode)         │
   │        │                              │                                                │
   │        │                              └─► mvn test (Testcontainers)                   │
   └────────┼──────────────────────────────┘  git push branch                              │
            └───────────────────────────────────────────────────────────────────────────┘
   │
   └─► Telegram message to you  (via your bot)
```

- **n8n** = the orchestrator / manager. It decides *what* to do and *when*.
- **cursor-agent** (Cursor CLI) = runs in two steps: **Plan mode** writes
  `.ai/issue-N-plan.md`, then **Agent mode** implements from that plan.
- **Max Mode** = enabled via `~/.cursor/cli-config.json` on the VM (`maxMode: true`).
  Leave `MODEL` empty in `implement.sh` so the CLI uses that config.
- **implement.sh** = orchestrates plan → implement → `mvn test`. Test results are
  printed to stdout; the branch is pushed regardless of pass/fail.
- **PR and Telegram** = n8n parses `TEST_RESULTS` from the script output and includes
  pass/fail counts in the PR body and success notification.
- **Telegram** = free, reliable notifications to your phone via a small bot you create.

Both n8n and cursor-agent run on **one** small Linux server (the "VM").

## Phase 1 — Collect your credentials

Do this first so you have everything ready. Keep them in a private note (you'll paste them later).

### 1a. GitHub Personal Access Token (PAT)
This lets n8n read issues and open PRs.

1. Go to **GitHub → Settings → Developer settings → Personal access tokens → Fine-grained tokens → Generate new token**.
2. **Resource owner**: you. **Repository access**: *Only select repositories* → choose `petzania-backend`.
3. **Permissions** (Repository permissions):
   - **Issues** → Read and write
   - **Pull requests** → Read and write
   - **Contents** → Read and write
   - **Metadata** → Read-only (auto-selected)
4. Generate, then **copy the token** (starts with `github_pat_...`). You won't see it again.

result: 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
> 🔑 Save as: **GITHUB_PAT**

### 1b. Cursor API key
This lets the coding agent run.

1. Go to **cursor.com → Dashboard → API Keys** (sign in first).
2. Create a new key and copy it.

result: crsr_7dcbdc7b5560244b234edb633f3880e6bfc29bc9b049aaf0bf74242d3d026778
> 🔑 Save as: **CURSOR_API_KEY**

### 1c. Telegram bot (notifications to your phone)
Telegram is free, reliable, and has a built-in n8n node — no third-party capacity limits.

1. Open **Telegram** and message **@BotFather**.
2. Send `/newbot`, follow the prompts, and pick a name (e.g. `Petzania AI Alerts`).
3. BotFather replies with a **bot token** (looks like `123456789:ABCdefGHI...`). Copy it.

telegram_bot_token: 8735324010:AAFkmRK7wqUoV8UPzdIV_HOUXdVCbVJsHJo
> 🔑 Save as: **TELEGRAM_BOT_TOKEN**

4. In Telegram, find your new bot (the link BotFather gives you) and send it any message
   (e.g. `hi`). You must do this once so the bot is allowed to message you.

5. Open this URL in your browser (replace `TOKEN` with your bot token):
   ```
   https://api.telegram.org/botTOKEN/getUpdates
   ```
6. In the JSON response, find `"chat":{"id":123456789,...}` and copy that **id** number.
   (If the page is empty, send another message to your bot and refresh.)

telegram chat id: 1379499131
> 🔑 Save as: **TELEGRAM_CHAT_ID**

✅ **Check:** You now have everything saved: `GITHUB_PAT`, `CURSOR_API_KEY`, `TELEGRAM_BOT_TOKEN`, and `TELEGRAM_CHAT_ID`.

---

## Phase 2 — Create the VM on Bluehost (NVMe 4)

Bluehost’s **Self-Managed VPS** gives you a real Linux server with full root SSH access.
We use the **NVMe 4** plan — enough RAM and CPU for n8n + the AI coding agent.

### What to pick

| Setting | Choice |
|---|---|
| **Plan** | **NVMe 4** (2 vCPU, 4 GB DDR5 RAM, 100 GB NVMe) |
| **Billing** | **Monthly** (~$8.25/mo intro, renews ~$11/mo — confirm at checkout) |
| **Type** | **Self-managed** (you control the server; no cPanel needed) |
| **OS** | **Ubuntu 24.04** — select during setup, **not** AlmaLinux default |
| **Datacenter** | Closest to you |
| **Authentication** | SSH key (recommended) — see box below |

> Do **not** pick any one-click n8n/Docker marketplace add-on. Our guide installs n8n
> on the server directly so `cursor-agent` and `implement.sh` run on the same machine.

### Step-by-step

1. Go to **[bluehost.com/vps-hosting](https://www.bluehost.com/vps-hosting)** and sign up / log in.
2. Under **Self-Managed VPS Hosting**, select the **NVMe 4** plan (the one marked
   “Docker, AI agents, and growing applications”).
3. Set billing to **MONTHLY** (top toggle) so you’re not locked into a long contract.
4. Click **Buy Now** and complete checkout.
5. After purchase, open your **Bluehost account dashboard** → **VPS** (or **Servers**).
6. **Provision / configure** your new VPS:
   - **Operating system** → **Ubuntu 24.04**
   - **Server location** → pick the datacenter nearest you
   - **SSH key** → paste your public key (recommended), or set a root password
   - **Hostname** → `n8n-workflows`
7. Finish provisioning. Wait a few minutes until the server status is **Running**.
8. Copy the server’s **public IP address** from the VPS dashboard (also check your email
   for root login details if you used a password).

> **No SSH key yet?** On your computer (PowerShell):
> ```bash
> ssh-keygen -t ed25519
> ```
> Press Enter for all prompts. Then:
> ```powershell
> Get-Content $env:USERPROFILE\.ssh\id_ed25519.pub
> ```
> Copy that whole line into Bluehost when adding the SSH key.

### Connect to your VPS

From your computer:

```bash
ssh root@YOUR_VPS_IP
```

- First time: type `yes` when asked to trust the host.
- If you used a **password**, use the root password from Bluehost’s email or dashboard
  (nothing appears as you type — that’s normal).

✅ **Check:** Your prompt looks like `root@n8n-workflows:~#`. Continue with **Phase 3**.

---

## Phase 3 — Basic VM setup & safety

Run these on the VM (you're logged in as `root`).

### 3a. Update the system
```bash
apt update && apt upgrade -y
```

### 3b. Create a non-root user to run the automation
Running everything as `root` is dangerous, especially since an AI will execute code here.

```bash
adduser --gecos "" automation        # set a password when prompted
usermod -aG sudo automation
```

### 3c. (Recommended) Basic firewall
```bash
apt install -y ufw
ufw allow OpenSSH
ufw allow 5678/tcp          # n8n web UI
ufw --force enable
```

### 3d. Switch to the new user for the rest of the guide
```bash
su - automation
```

✅ **Check:** Run `whoami` → it prints `automation`.

---

## Phase 4 — Install the tools (git, Node.js, Cursor CLI, n8n)

Run all of these as the `automation` user.

### 4a. git, curl, jq, base64 utilities
```bash
sudo apt install -y git curl jq coreutils
```

### 4b. Node.js (needed by n8n) — via nvm
```bash
curl -o- https://raw.githubusercontent.com/nvm-sh/nvm/v0.40.1/install.sh | bash
export NVM_DIR="$HOME/.nvm" && source "$NVM_DIR/nvm.sh"
nvm install 22
node -v        # should print v22.x
```

### 4c. Cursor CLI (the coding agent)
```bash
curl https://cursor.com/install -fsS | bash
```
Then make it available in this session:
```bash
export PATH="$HOME/.local/bin:$PATH"
cursor-agent --version
```

### 4d. n8n (the orchestrator)
```bash
npm install -g n8n
```

### 4e. Java, Maven, and Docker (for tests)

`implement.sh` runs `mvn test` after the agent edits code. Tests use Testcontainers,
which requires Docker. Install these as the `automation` user (use `sudo` where noted):

```bash
sudo apt install -y openjdk-21-jdk maven
sudo apt install -y docker.io
sudo usermod -aG docker automation
```

Log out and back in (or run `su - automation` again) so the `docker` group takes effect.
Then verify:

```bash
java -version    # should print openjdk 21
mvn -v           # should print Apache Maven
docker ps        # should list containers (empty table is fine)
```

> Tests set `TESTCONTAINERS_RYUK_DISABLED=true` in the script to avoid Ryuk cleanup
> issues on a small VPS. Docker must be running (`sudo systemctl enable --now docker`).

### 4f. Max Mode for cursor-agent (required)

Headless runs do not support `/max-mode on` interactively. Instead, configure the
`automation` user's CLI config:

```bash
mkdir -p ~/.cursor
nano ~/.cursor/cli-config.json
```

Example (adjust `modelId` after running `cursor-agent models`):

```json
{
  "version": 1,
  "model": {
    "modelId": "composer-2.5",
    "displayModelId": "composer-2.5",
    "displayName": "Composer 2.5",
    "displayNameShort": "Composer 2.5",
    "maxMode": true
  },
  "hasChangedDefaultModel": true
}
```

**Verify before going live** — copy `automation/scripts/verify-max-mode.sh` to the VM
(or clone the repo), then:

```bash
export CURSOR_API_KEY="paste-your-cursor-key"
bash verify-max-mode.sh
```

Confirm Max Mode usage in the Cursor dashboard billing/usage for your API key. If billing
shows non-max usage, fix `cli-config.json` and **leave `MODEL=""` in `implement.sh`**
(passing `--model` on the command line may override Max Mode).

✅ **Check:** `cursor-agent --version`, `n8n --version`, `mvn -v`, `docker ps`, and
`verify-max-mode.sh` all succeed.

---

## Phase 5 — Give the VM access to your private repo

The coding agent must be able to **clone and push** your private repo. We use an SSH
**deploy key** that only works for this one repo.

### 5a. Create the key on the VM
```bash
ssh-keygen -t ed25519 -C "petzania-ai-agent" -f ~/.ssh/id_ed25519 -N ""
cat ~/.ssh/id_ed25519.pub
```
Copy the printed line (starts with `ssh-ed25519 ...`).
ssh key: ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIL163FDWQDcqI8zjrZ3zYvazn+eUvSzWja+jkmgkmed7 petzania-ai-agent
### 5b. Add it to GitHub as a deploy key
1. GitHub → your `petzania-backend` repo → **Settings → Deploy keys → Add deploy key**.
2. Title: `AI agent VM`. Key: paste the line.
3. **Tick "Allow write access"** (needed to push branches). Save.

### 5c. Test the connection
```bash
ssh -T git@github.com        # type "yes"; you should see a welcome message
git clone git@github.com:emailam/petzania-backend.git ~/test-clone
```

✅ **Check:** The clone succeeds. Then clean up: `rm -rf ~/test-clone`.

---

## Phase 6 — Add the helper files to your repo

These two files teach the AI how to behave. Do this from **Cursor on your own computer**
(or any way you normally edit the repo), then commit & push:

1. Copy `automation/templates/AGENTS.md` → repo root as **`AGENTS.md`**.
2. Copy `automation/templates/ai-ready-task.md` → **`.github/ISSUE_TEMPLATE/ai-ready-task.md`**.
3. Commit and push to `main`.

> The agent clones `main`, so these files must be on `main` to take effect.

✅ **Check:** `AGENTS.md` is visible in your repo on github.com.

---

## Phase 7 — Create the GitHub labels

In your repo on github.com → **Issues → Labels → New label**, create these four:

| Label | Suggested color | Meaning |
|---|---|---|
| `ai-ready` | green | "Go" signal — agent may implement this |
| `ai-in-progress` | yellow | Agent is currently working on it (auto-applied) |
| `pr-created` | blue | A PR was opened (auto-applied) |
| `ai-failed` | red | The agent run failed (auto-applied) |

✅ **Check:** All four labels exist.

---

## Phase 8 — Install the implement script on the VM

Back on the VM (as `automation`):

```bash
sudo mkdir -p /srv/scripts /srv/ai-runs
sudo chown -R automation:automation /srv
```

Now create the script file. The contents are in `automation/scripts/implement.sh` in
this repo. The easiest way to get it onto the VM is:

```bash
# It's already in your repo, so just pull it from a clone:
git clone git@github.com:emailam/petzania-backend.git ~/repo-tmp
cp ~/repo-tmp/automation/scripts/implement.sh /srv/scripts/implement.sh
cp ~/repo-tmp/automation/scripts/verify-max-mode.sh ~/verify-max-mode.sh
rm -rf ~/repo-tmp
chmod +x /srv/scripts/implement.sh ~/verify-max-mode.sh
```

Complete **Phase 4f** (Max Mode + `verify-max-mode.sh`) before running a real issue.

### What the script does

For each issue, `implement.sh`:

1. Clones `main` into `/srv/ai-runs/issue-<number>/`.
2. Creates branch `ai/issue-<number>`.
3. **Plan step:** `cursor-agent --mode=plan` writes `.ai/issue-N-plan.md` (15 min timeout).
4. **Implement step:** `cursor-agent --force` implements from the plan (30 min timeout).
5. Runs **`mvn -f fauna/pom.xml test`** (30 min, via Docker/Testcontainers).
6. Commits and pushes product changes — **even if tests fail**; plan file is **not** committed.

Configurable variables at the top of the script:

| Variable | Default | Purpose |
|---|---|---|
| `REPO_SSH` | `git@github.com:emailam/petzania-backend.git` | Repo to clone |
| `MODEL` | *(empty)* | Optional `--model` flag; leave empty for cli-config + Max Mode |
| `PLAN_TIMEOUT_SECS` | `900` | Max seconds for plan step |
| `IMPLEMENT_TIMEOUT_SECS` | `1800` | Max seconds for implement step |
| `TEST_TIMEOUT_SECS` | `1800` | Max seconds for Maven tests |

Edit with `nano /srv/scripts/implement.sh` if you need to change the repo URL or timeouts.

**Stdout signals** (n8n reads these):

- `Plan written to .ai/issue-N-plan.md` — plan step succeeded
- `TEST_RESULTS passed=X failed=Y skipped=Z total=N` — test summary
- `TESTS_FAILED` — present when any test failed (push still happens)
- `PUSHED ai/issue-<number>` — success
- `NO_CHANGES` — agent made no product-code edits (exit code 3)

Artifacts: plan at `/srv/ai-runs/issue-<number>/.ai/issue-N-plan.md`; test log at
`mvn-test.log` and `fauna/target/surefire-reports/`.

### Test the script by hand (very important!)

First make an `ai-ready` test issue on GitHub (e.g. "Add a one-line comment to FaunaApplication.java"). Note its number, then:

```bash
export CURSOR_API_KEY="paste-your-cursor-key"
ISSUE_NUM=THE_ISSUE_NUMBER ISSUE_TITLE="test" ISSUE_BODY_B64="" bash /srv/scripts/implement.sh
```

A full run can take up to ~15 min plan + ~30 min implement + ~30 min tests (~75 min).

✅ **Check:** stdout includes `TEST_RESULTS ...` then `PUSHED ai/issue-THE_ISSUE_NUMBER`,
and you can see the new branch on github.com. (If it says `NO_CHANGES`, the agent didn't
edit anything — try a clearer test issue.)

---

## Phase 9 — Run n8n as a always-on service

So n8n keeps running after you disconnect, set it up as a systemd service.

### 9a. Find your paths
```bash
which n8n        # note this path, e.g. /home/automation/.nvm/versions/node/v22.x/bin/n8n
echo $HOME       # e.g. /home/automation
```

### 9b. Create the service file
```bash
sudo nano /etc/systemd/system/n8n.service
```
Paste this (replace `EXECPATH` with the `which n8n` result, and check the PATH line
includes both your node bin folder and `~/.local/bin`):

```ini
[Unit]
Description=n8n
After=network.target

[Service]
Type=simple
User=automation
Environment=N8N_PORT=5678
Environment=CURSOR_API_KEY=PASTE_YOUR_CURSOR_API_KEY
Environment=PATH=/home/automation/.local/bin:/home/automation/.nvm/versions/node/v22.0.0/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin
Environment=N8N_SECURE_COOKIE=false
ExecStart=EXECPATH
Restart=always
RestartSec=5

[Install]
WantedBy=multi-user.target
```

> Why `CURSOR_API_KEY` here? The n8n service passes this to the `implement.sh` it runs,
> so you never have to put the Cursor key inside the workflow.
> Adjust the node version in the PATH (`v22.0.0`) to match `node -v`.

### 9c. Start it
```bash
sudo systemctl daemon-reload
sudo systemctl enable --now n8n
sudo systemctl status n8n      # should say "active (running)"
```

✅ **Check:** Open `http://YOUR_VM_IP:5678` in your browser. The n8n setup screen loads.
Create your owner account when prompted.

---

## Phase 10 — Import & configure the workflow in n8n

### 10a. Import
1. In n8n (the browser UI) → top-right menu **⋮ → Import from File**.
2. Upload `automation/n8n/workflow.json` from this repo.

### 10b. Create the GitHub credential
1. In n8n → **Credentials → New → "Header Auth"**.
2. Name it exactly **`GitHub PAT`**.
3. **Name** field: `Authorization`
4. **Value** field: `Bearer github_pat_xxx`  (your token from Phase 1a, keep the word `Bearer `).
5. Save.

### 10c. Create the Telegram credential
1. In n8n → **Credentials → New → "Telegram API"**.
2. Name it exactly **`Telegram Bot`**.
3. **Access Token** = your bot token from Phase 1c (`TELEGRAM_BOT_TOKEN`).
4. Save.

### 10d. Link credentials to the nodes
Open the workflow:
- Each **GitHub HTTP** node → pick **GitHub PAT** (~10 nodes).
- Each **Telegram** node → pick **Telegram Bot** (2 nodes: success + failure).

> After importing, credential display names in the JSON may differ (e.g. "Header Auth account").
> Re-link each node to your **GitHub PAT** and **Telegram Bot** credentials as above.

### 10e. Fill in the Config node
Open the **Config** node and set:
- `owner` = your GitHub username
- `repo` = `petzania-backend`
- `telegramChatId` = your chat id from Phase 1c (e.g. `123456789`)

### 10f. Understand the claim flow

When an issue is picked, the workflow:

1. **Removes** the `ai-ready` label (so the same issue is not picked again mid-run).
2. **Adds** `ai-in-progress`.
3. Runs `implement.sh`, then opens a PR or marks failure.

If a run fails without opening a PR, the issue will **not** have `ai-ready` anymore.
Re-add `ai-ready` (and remove `ai-failed` if present) to retry.

### 10g. Test it manually
1. Make sure you have an open issue labelled `ai-ready`.
2. Click **"Test workflow"** (or "Execute Workflow") in n8n.
3. Watch the nodes light up green one by one.

✅ **Check:** A PR appears on GitHub with a **Tests:** line in the body, the issue gets
`pr-created`, and you receive a Telegram message from your bot (including test results). 🎉

### 10h. Turn it on
Flip the **Active** toggle (top-right) to ON. It now runs **every 3 hours** automatically
(the **Every 3 hours** trigger node).

> **Important n8n settings:** Open the workflow's **Settings (⋮ → Settings)** and:
> - Set **Concurrency / "this workflow"** so only one execution runs at a time (the Guard
>   node also protects against overlap).
> - Set **Execution timeout** to **7200** seconds (2 hours). Plan + implement + test runs
>   can take up to ~75 min; increase further if you raise timeouts in `implement.sh`.

> **Test results in PR/Telegram:** The **Create PR** and **Notify success (Telegram)** nodes
> parse `TEST_RESULTS` from the **Run AI agent** node stdout. No separate test node is needed.

---

## How you use it day-to-day

1. Write a clear, small issue using the **AI-ready task** template.
2. Add the `ai-ready` label.
3. Within **3 hours** (or on the next scheduled run), the agent implements it and you get a Telegram ping.
4. Open the PR, **review the code and the Tests: line**, and merge if good. Failing tests
   do not block the PR — use your judgment. Because the PR body says `Closes #<n>`,
   merging closes the issue automatically.

**Golden rule:** the quality of the PR depends entirely on the quality of the issue.
Be specific. Vague issue → bad PR.

---

## Troubleshooting

| Symptom | Likely cause / fix |
|---|---|
| Nothing happens at all | Workflow not **Active**; or no open issue has `ai-ready`. |
| `cursor-agent: command not found` in n8n | The `PATH` in `n8n.service` is missing `~/.local/bin`. Fix it, `sudo systemctl daemon-reload && sudo systemctl restart n8n`. |
| `mvn: command not found` | Maven not installed. Complete Phase 4e. |
| Docker permission denied during tests | Install Docker; add `automation` to the `docker` group; log out and back in. |
| Agent runs but `NO_CHANGES` | Issue too vague, or the agent decided nothing was needed. Make the issue clearer. |
| Tests fail but PR still opens | Expected — tests are informational only. Check `/srv/ai-runs/issue-N/mvn-test.log`. |
| Workflow times out before finish | Set execution timeout to **7200** (Phase 10h) or reduce plan/implement timeouts. |
| `ERROR: plan file missing` | Plan step failed; check n8n logs and `/srv/ai-runs/issue-N/.ai/`. Re-run `verify-max-mode.sh`. |
| Max Mode not billing correctly | Fix `~/.cursor/cli-config.json`; leave `MODEL=""` in `implement.sh`. |
| Issue lost `ai-ready` but no PR | Claim step removed the label; re-add `ai-ready` or fix failure and remove `ai-failed`. |
| Push fails / permission denied | Deploy key missing **write access** (Phase 5b), or wrong repo URL in `implement.sh`. |
| `CURSOR_API_KEY is required` | Not set in the `n8n.service` file (Phase 9b). |
| GitHub calls return 401 | The `GitHub PAT` credential value must be `Bearer <token>`, and the PAT needs Issues+PRs+Contents write. |
| Telegram message never arrives | Send a message to your bot first (Phase 1c step 4); double-check `telegramChatId` in the Config node; verify the **Telegram Bot** credential token. |
| An issue is stuck on `ai-in-progress` forever | A run crashed. Manually remove `ai-in-progress` from that issue so the pipeline unblocks. |

### Watching logs
```bash
sudo journalctl -u n8n -f          # live n8n logs
ls -la /srv/ai-runs/               # leftover clones from runs (safe to delete)
```

---

## Maintaining the automation files (repo ↔ server)

The canonical copies in git are:

| File | Local path | On the VM |
|---|---|---|
| Implement script | `automation/scripts/implement.sh` | `/srv/scripts/implement.sh` |
| Max Mode verify | `automation/scripts/verify-max-mode.sh` | `~/verify-max-mode.sh` (optional) |
| n8n workflow | `automation/n8n/workflow.json` | n8n database (export to get a JSON file) |

**Pull from server to your PC** (run in local PowerShell):

```powershell
scp root@YOUR_VPS_IP:/srv/scripts/implement.sh "C:\path\to\petzania-backend\automation\scripts\implement.sh"
```

For the workflow: in n8n UI → open workflow → **⋮ → Download**, then save over
`automation/n8n/workflow.json`. Or on the VM (as `automation`):

```bash
n8n export:workflow --all --published --separate --output=/tmp/n8n-export/
```

**Push from repo to server** after editing locally:

```powershell
scp "C:\path\to\petzania-backend\automation\scripts\implement.sh" root@YOUR_VPS_IP:/srv/scripts/implement.sh
```

Re-import `automation/n8n/workflow.json` in n8n (**⋮ → Import from File**), re-link
credentials, and confirm the workflow is **Active**.

---

## What we intentionally kept simple (v2) and can add later

- **Plan then implement** in two cursor-agent steps (both use Max Mode via cli-config).
  Plan file stays in the clone only — not committed to the PR branch.
- **Tests run on the VM** after implement; results appear in the PR body and Telegram
  but **do not block push or PR creation**. You still decide whether to merge.
- **No GitHub Actions merge gate.** Optional future improvement: add `mvn verify` on every
  PR and branch protection that blocks merging until CI passes.
- **No auto-reset of stuck issues.** If a run dies mid-way, remove `ai-in-progress` by hand.
  Later, add a step that auto-resets issues stuck > 2h.
- **One issue at a time.** Deliberate — keeps it predictable and cheap (Guard node).
- **3-hour schedule.** Change the **Every 3 hours** trigger node if you want a different interval.
- **Chat ID in the Config node.** Fine for personal use. The bot token lives in the
  n8n credential; only your numeric `telegramChatId` is in the workflow Config node.

---

## Security reminders

- The AI executes code on your VM. That's why we run it as the non-root `automation`
  user and the deploy key is limited to one repo. Don't put unrelated production
  secrets on this VM.
- Keep `5678` (n8n) behind the firewall; ideally put it behind a reverse proxy with a
  password or restrict the port to your own IP once you're done testing.
- Every change goes through a **human-reviewed PR**. Never enable auto-merge.

---

That's the whole system. Start at Phase 1 and go in order — each ✅ Check confirms you're
ready for the next phase.
