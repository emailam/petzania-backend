#!/usr/bin/env bash
#
# implement.sh - Runs ONE AI implementation for a single GitHub issue.
#
# It is called by n8n (Execute Command node). It:
#   1. Makes a fresh, isolated clone of the repo on the "main" branch.
#   2. Creates a new branch: ai/issue-<number>.
#   3. Runs the Cursor CLI agent (headless) to implement the issue.
#   4. Commits and pushes the branch (if the agent actually changed something).
#
# It does NOT build, test, or open the PR. n8n opens the PR after this succeeds.
#
# ---------------------------------------------------------------------------
# INPUTS (passed as environment variables by n8n):
#   ISSUE_NUM       (required)  e.g. 42
#   ISSUE_TITLE     (optional)  the issue title, plain text
#   ISSUE_BODY_B64  (optional)  the issue body, BASE64-encoded (safety, see below)
#   CURSOR_API_KEY  (required)  your Cursor API key (set on the VM, not in n8n)
#
# Why base64 for the body? An issue body is untrusted text written by anyone.
# If we pasted it raw onto a command line it could break the script or run
# arbitrary commands. Base64 makes it a single safe blob that we decode inside.
#
# EXIT CODES (n8n reads these to decide what to do next):
#   0  -> success, branch pushed   (stdout contains "PUSHED <branch>")
#   3  -> agent made no changes    (stdout contains "NO_CHANGES")
#   other / nonzero -> failure
# ---------------------------------------------------------------------------

set -euo pipefail

# ====== EDIT THESE TWO LINES FOR YOUR REPO =================================
REPO_SSH="git@github.com:emailam/petzania-backend.git"
BASE_BRANCH="main"
# ==========================================================================

MODEL="composer-2.5"        # change if you prefer another Cursor model
RUNS_DIR="/srv/ai-runs"     # where temporary clones live
AGENT_TIMEOUT_SECS=1800     # hard stop for the agent (30 min)
TEST_TIMEOUT_SECS=1800      # new: 30 min for tests
# ---- validate inputs ----
: "${ISSUE_NUM:?ERROR: ISSUE_NUM is required}"
: "${CURSOR_API_KEY:?ERROR: CURSOR_API_KEY is required}"
export CURSOR_API_KEY
ISSUE_TITLE="${ISSUE_TITLE:-(no title)}"

# Decode the issue body (empty if not provided)
ISSUE_BODY="$(printf '%s' "${ISSUE_BODY_B64:-}" | base64 -d 2>/dev/null || true)"

BRANCH="ai/issue-${ISSUE_NUM}"
WORKDIR="${RUNS_DIR}/issue-${ISSUE_NUM}"

echo "=== AI run for issue #${ISSUE_NUM}: ${ISSUE_TITLE} ==="

# ---- fresh, isolated checkout ----
mkdir -p "$RUNS_DIR"
rm -rf "$WORKDIR"
git clone --depth 1 --branch "$BASE_BRANCH" "$REPO_SSH" "$WORKDIR"
cd "$WORKDIR"
git checkout -b "$BRANCH"

# ---- build the prompt in a file (never inline untrusted text) ----
PROMPT_FILE="$(mktemp)"
trap 'rm -f "$PROMPT_FILE"' EXIT
{
  echo "Implement GitHub issue #${ISSUE_NUM}: ${ISSUE_TITLE}"
  echo
  echo "Issue description:"
  printf '%s\n' "$ISSUE_BODY"
  echo
  echo "Rules:"
  echo "- Follow AGENTS.md in this repository."
  echo "- App code lives in fauna/ (package com.example.fauna)."
  echo "- Make the MINIMAL change that satisfies the issue. Do not refactor unrelated code."
  echo "- Do NOT edit db migrations, .env, or security config unless the issue explicitly requires it."
} > "$PROMPT_FILE"

# ---- run the agent (headless, applies edits without prompting) ----
echo "=== Running Cursor agent (timeout ${AGENT_TIMEOUT_SECS}s) ==="
set +e
timeout "${AGENT_TIMEOUT_SECS}" cursor-agent \
  --print \
  --force \
  --trust \
  --model "$MODEL" \
  --output-format text \
  "$(cat "$PROMPT_FILE")"
AGENT_EXIT=$?
set -e

if [ "$AGENT_EXIT" -eq 124 ]; then
  echo "ERROR: agent timed out after ${AGENT_TIMEOUT_SECS}s"
  exit 1
elif [ "$AGENT_EXIT" -ne 0 ]; then
  echo "ERROR: agent exited with code ${AGENT_EXIT}"
  exit 1
fi

# ---- did the agent change anything? ----
git add -A
if git diff --cached --quiet; then
  echo "NO_CHANGES"
  exit 3
fi
# ---- run tests before pushing (does not block push) ----
export DOCKER_HOST=unix:///var/run/docker.sock
export JAVA_TOOL_OPTIONS="-Dapi.version=1.44"
export TESTCONTAINERS_RYUK_DISABLED=true
echo "=== Running Maven tests (timeout ${TEST_TIMEOUT_SECS}s) ==="
set +e
timeout "${TEST_TIMEOUT_SECS}" mvn -f fauna/pom.xml test -B -q \
  > "${WORKDIR}/mvn-test.log" 2>&1
TEST_EXIT=$?
set -e

SUM_TESTS=0; SUM_FAIL=0; SUM_ERR=0; SUM_SKIP=0
for f in fauna/target/surefire-reports/TEST-*.xml; do
  [ -e "$f" ] || continue
  line=$(grep -o '<testsuite [^>]*>' "$f" | head -1)
  t=$(echo "$line"  | grep -o 'tests="[0-9]*"'    | grep -o '[0-9]*')
  fl=$(echo "$line" | grep -o 'failures="[0-9]*"' | grep -o '[0-9]*')
  er=$(echo "$line" | grep -o 'errors="[0-9]*"'   | grep -o '[0-9]*')
  sk=$(echo "$line" | grep -o 'skipped="[0-9]*"'  | grep -o '[0-9]*')
  SUM_TESTS=$((SUM_TESTS + ${t:-0}))
  SUM_FAIL=$((SUM_FAIL + ${fl:-0}))
  SUM_ERR=$((SUM_ERR + ${er:-0}))
  SUM_SKIP=$((SUM_SKIP + ${sk:-0}))
done
FAILED=$((SUM_FAIL + SUM_ERR))
PASSED=$((SUM_TESTS - FAILED - SUM_SKIP))
echo "TEST_RESULTS passed=${PASSED} failed=${FAILED} skipped=${SUM_SKIP} total=${SUM_TESTS}"
[ "$FAILED" -gt 0 ] && echo "TESTS_FAILED"
# ---- end tests ----
# ---- commit and push ----
git -c user.name="AI Agent" -c user.email="ai-agent@users.noreply.github.com" \
  commit -m "AI: implement issue #${ISSUE_NUM} - ${ISSUE_TITLE}"
git push origin "$BRANCH"

echo "PUSHED ${BRANCH}"
exit 0