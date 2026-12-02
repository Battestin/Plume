#!/usr/bin/env bash
# Creates a GitHub repository for this project, pushes the code,
# waits for the APK build and downloads it into ./apk.
#
# Usage (from the project folder):
#   ./scripts/publish-to-github.sh [repo-name] [private|public]
set -euo pipefail

REPO_NAME="${1:-plume}"
VISIBILITY="${2:-private}"
cd "$(dirname "$0")/.."

if ! command -v git >/dev/null; then echo "Git is missing. Install it with: sudo apt install git"; exit 1; fi
if ! command -v gh >/dev/null; then echo "GitHub CLI is missing. Install it with: sudo apt install gh"; exit 1; fi

if ! gh auth status >/dev/null 2>&1; then
  echo "Sign in to GitHub (a browser window will open)..."
  gh auth login --web --git-protocol https
fi

# Commit identity for this repository only; global Git settings are left alone.
if [ ! -d .git ]; then git init -b main >/dev/null; fi
LOGIN="$(gh api user -q .login)"
ID="$(gh api user -q .id)"
git config user.name >/dev/null || git config user.name "$LOGIN"
git config user.email >/dev/null || git config user.email "${ID}+${LOGIN}@users.noreply.github.com"

chmod +x gradlew
git add -A
git commit -m "Initial commit: Plume v0.1" >/dev/null 2>&1 || echo "Nothing new to commit."

if git remote get-url origin >/dev/null 2>&1; then
  git push -u origin main
else
  gh repo create "$REPO_NAME" "--$VISIBILITY" --source . --remote origin --push
fi

URL="$(gh repo view --json url -q .url)"
echo
echo "Repository: $URL"
echo "Builds:     $URL/actions"
echo
echo "Waiting for the build to start..."
sleep 15
RUN_ID="$(gh run list --limit 1 --json databaseId -q '.[0].databaseId')"
if gh run watch "$RUN_ID" --exit-status; then
  rm -rf apk
  gh run download "$RUN_ID" --name plume-debug-apk --dir apk
  echo
  echo "Done. APK saved to: $(pwd)/apk/app-debug.apk"
else
  echo
  echo "The build failed. See the error with:"
  echo "  gh run view $RUN_ID --log-failed"
  exit 1
fi
