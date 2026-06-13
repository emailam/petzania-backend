#!/usr/bin/env bash
#
# implement.sh - Runs ONE AI implementation for a single GitHub issue.
#
# It is called by n8n (Execute Command node). It:
#   1. Makes a fresh, isolated clone of the repo on the "main" branch.
#   2. Creates a new branch: ai/issue-<number>.
#   3. Runs cursor-agent to write .ai/issue-N-plan.md (plan-only prompt, Max Mode).
#   4. Runs cursor-agent in Agent mode (implements from the plan).
#   5. Runs Maven tests (results logged; push proceeds even if tests fail).
#   6. Commits and pushes the branch (if the agent changed product code).
#
# n8n opens the PR after this succeeds. Max Mode: set "maxMode": true in
# ~/.cursor/cli-config.json for the automation user (leave MODEL empty below).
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

# ====== EDIT THESE FOR YOUR REPO ===========================================
REPO_SSH="git@github.com:emailam/petzania-backend.git"
BASE_BRANCH="main"
# ==========================================================================

# Leave MODEL empty to use ~/.cursor/cli-config.json (required for Max Mode).
# Set MODEL only if you are NOT using maxMode in cli-config.
MODEL=""
RUNS_DIR="/srv/ai-runs"
PLAN_TIMEOUT_SECS=900         # plan step (15 min)
IMPLEMENT_TIMEOUT_SECS=1800   # implement step (30 min)
TEST_TIMEOUT_SECS=1800        # Maven tests (30 min)

# ---- validate inputs ----
: "${ISSUE_NUM:?ERROR: ISSUE_NUM is required}"
: "${CURSOR_API_KEY:?ERROR: CURSOR_API_KEY is required}"
export CURSOR_API_KEY
ISSUE_TITLE="${ISSUE_TITLE:-(no title)}"

# Decode the issue body (empty if not provided)
ISSUE_BODY="$(printf '%s' "${ISSUE_BODY_B64:-}" | base64 -d 2>/dev/null || true)"

BRANCH="ai/issue-${ISSUE_NUM}"
WORKDIR="${RUNS_DIR}/issue-${ISSUE_NUM}"
PLAN_FILE=".ai/issue-${ISSUE_NUM}-plan.md"

echo "=== AI run for issue #${ISSUE_NUM}: ${ISSUE_TITLE} ==="

# ---- optional --model flag (omit when using cli-config + Max Mode) ----
MODEL_ARGS=()
if [ -n "${MODEL:-}" ]; then
  MODEL_ARGS=(--model "$MODEL")
fi

# ---- fresh, isolated checkout ----
mkdir -p "$RUNS_DIR"
rm -rf "$WORKDIR"
git clone --depth 1 --branch "$BASE_BRANCH" "$REPO_SSH" "$WORKDIR"
cd "$WORKDIR"
git checkout -b "$BRANCH"
mkdir -p .ai

# ---- build prompts in temp files (never inline untrusted text) ----
PLAN_PROMPT_FILE="$(mktemp)"
IMPLEMENT_PROMPT_FILE="$(mktemp)"
trap 'rm -f "$PLAN_PROMPT_FILE" "$IMPLEMENT_PROMPT_FILE"' EXIT

{
  echo "Plan the implementation for GitHub issue #${ISSUE_NUM}: ${ISSUE_TITLE}"
  echo
  echo "Issue description:"
  printf '%s\n' "$ISSUE_BODY"
  echo
  echo "Instructions:"
  echo "- Read AGENTS.md in this repository."
  echo "- Do not write any product code. Only create ${PLAN_FILE} with your plan."
  echo "- Do NOT edit files under fauna/ or anywhere else in the product codebase."
  echo "- Do NOT ask clarifying questions; make reasonable assumptions and document them in the plan."
  echo "- Include: files to change, approach, and test considerations."
} > "$PLAN_PROMPT_FILE"

{
  echo "Implement GitHub issue #${ISSUE_NUM}: ${ISSUE_TITLE}"
  echo
  echo "Follow the implementation plan in ${PLAN_FILE} (read it first)."
  echo
  echo "Issue description (for reference):"
  printf '%s\n' "$ISSUE_BODY"
  echo
  echo "Rules:"
  echo "- Follow AGENTS.md in this repository."
  echo "- App code lives in fauna/ (package com.example.fauna)."
  echo "- Make the MINIMAL change that satisfies the issue. Do not refactor unrelated code."
  echo "- Do NOT edit db migrations, .env, or security config unless the issue explicitly requires it."
  echo "- Do NOT modify ${PLAN_FILE} or commit it."
} > "$IMPLEMENT_PROMPT_FILE"

PLAN_STDOUT="$(mktemp)"
trap 'rm -f "$PLAN_PROMPT_FILE" "$IMPLEMENT_PROMPT_FILE" "$PLAN_STDOUT"' EXIT

# ---- step 1: plan (agent mode, plan file only — Plan mode does not write files headless) ----
echo "=== Step 1: Planning (timeout ${PLAN_TIMEOUT_SECS}s) ==="
set +e
timeout "${PLAN_TIMEOUT_SECS}" cursor-agent \
  -p --trust --force --output-format text \
  "${MODEL_ARGS[@]}" \
  "$(cat "$PLAN_PROMPT_FILE")" | tee "$PLAN_STDOUT"
PLAN_EXIT=${PIPESTATUS[0]}
set -e

if [ "$PLAN_EXIT" -eq 124 ]; then
  echo "ERROR: plan step timed out after ${PLAN_TIMEOUT_SECS}s"
  exit 1
elif [ "$PLAN_EXIT" -ne 0 ]; then
  echo "ERROR: plan step exited with code ${PLAN_EXIT}"
  exit 1
elif [ ! -s "$PLAN_FILE" ]; then
  if [ -s "$PLAN_STDOUT" ]; then
    cp "$PLAN_STDOUT" "$PLAN_FILE"
    echo "NOTE: plan saved from agent stdout (file was not written directly)"
  else
    echo "ERROR: plan file missing or empty: ${PLAN_FILE}"
    exit 1
  fi
fi

echo "=== Plan written to ${PLAN_FILE} ($(wc -l < "$PLAN_FILE") lines) ==="

# ---- step 2: implement (Agent mode, applies edits) ----
echo "=== Step 2: Implementing (timeout ${IMPLEMENT_TIMEOUT_SECS}s) ==="
set +e
timeout "${IMPLEMENT_TIMEOUT_SECS}" cursor-agent \
  -p --force --trust --output-format text \
  "${MODEL_ARGS[@]}" \
  "$(cat "$IMPLEMENT_PROMPT_FILE")"
IMPLEMENT_EXIT=$?
set -e

if [ "$IMPLEMENT_EXIT" -eq 124 ]; then
  echo "ERROR: implement step timed out after ${IMPLEMENT_TIMEOUT_SECS}s"
  exit 1
elif [ "$IMPLEMENT_EXIT" -ne 0 ]; then
  echo "ERROR: implement step exited with code ${IMPLEMENT_EXIT}"
  exit 1
fi

# ---- did the agent change product code? (exclude plan artifact) ----
git add -A
git reset HEAD -- "$PLAN_FILE" .ai/ 2>/dev/null || true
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

# ---- commit and push ----
git -c user.name="AI Agent" -c user.email="ai-agent@users.noreply.github.com" \
  commit -m "AI: implement issue #${ISSUE_NUM} - ${ISSUE_TITLE}"
git push origin "$BRANCH"

echo "PUSHED ${BRANCH}"
exit 0
