#!/usr/bin/env bash
#
# verify-max-mode.sh - Smoke test that cursor-agent headless runs use Max Mode.
#
# Run on the VM as the automation user AFTER configuring ~/.cursor/cli-config.json
# with "maxMode": true. See automation/README.md Phase 4f.
#
# Usage:
#   export CURSOR_API_KEY="your-key"
#   bash ~/verify-max-mode.sh
#
set -euo pipefail

: "${CURSOR_API_KEY:?ERROR: set CURSOR_API_KEY first}"

CLI_CONFIG="${HOME}/.cursor/cli-config.json"
if [ ! -f "$CLI_CONFIG" ]; then
  echo "ERROR: missing ${CLI_CONFIG}"
  echo "Create it with maxMode: true — see README Phase 4f."
  exit 1
fi

if ! grep -q '"maxMode"[[:space:]]*:[[:space:]]*true' "$CLI_CONFIG"; then
  echo "WARNING: ${CLI_CONFIG} does not contain \"maxMode\": true"
  echo "Edit the file and re-run this script."
  exit 1
fi

echo "=== CLI config (model section) ==="
grep -A6 '"model"' "$CLI_CONFIG" || cat "$CLI_CONFIG"
echo

echo "=== Available models ==="
cursor-agent models 2>/dev/null || cursor-agent --list-models 2>/dev/null || true
echo

WORKDIR="$(mktemp -d)"
PLAN_STDOUT="$(mktemp)"
trap 'rm -rf "$WORKDIR" "$PLAN_STDOUT"' EXIT
cd "$WORKDIR"
git init -q

echo "=== Headless plan smoke test (writes plan.md) ==="
set +e
cursor-agent -p --trust --force --output-format text \
  "Do not write any code except plan.md. Write a one-paragraph plan to plan.md describing how you would add a hello.txt file. Do not ask questions." \
  | tee "$PLAN_STDOUT"
AGENT_EXIT=${PIPESTATUS[0]}
set -e

if [ "$AGENT_EXIT" -ne 0 ]; then
  echo "ERROR: cursor-agent exited with code ${AGENT_EXIT}"
  exit 1
fi

if [ ! -s plan.md ] && [ -s "$PLAN_STDOUT" ]; then
  cp "$PLAN_STDOUT" plan.md
  echo "NOTE: plan saved from agent stdout"
fi

if [ ! -s plan.md ]; then
  echo "ERROR: plan.md was not created and stdout was empty"
  exit 1
fi

echo "=== plan.md (first 5 lines) ==="
head -5 plan.md
echo
echo "OK: headless plan step completed."
echo "Next: confirm Max Mode billing/usage in cursor.com dashboard for this API key."
