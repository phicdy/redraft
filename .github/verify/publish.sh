#!/usr/bin/env bash
# Pushes everything in $1 to the screenshots branch under verify/<run id>/<job>/.
set -euo pipefail
SRC=$1
DEST="verify/${GITHUB_RUN_ID}/$2"
WORK=$(mktemp -d)
git -C "$WORK" init -q
git -C "$WORK" remote add origin "https://x-access-token:${GITHUB_TOKEN}@github.com/${GITHUB_REPOSITORY}.git"
git -C "$WORK" config user.name 'github-actions[bot]'
git -C "$WORK" config user.email '41898283+github-actions[bot]@users.noreply.github.com'
git -C "$WORK" sparse-checkout set --no-cone "/${DEST}/"
for attempt in 1 2 3 4 5; do
  git -C "$WORK" fetch -q --depth=1 --filter=blob:none origin screenshots
  git -C "$WORK" checkout -q -B screenshots FETCH_HEAD
  mkdir -p "$WORK/$DEST"
  cp -r "$SRC"/. "$WORK/$DEST/"
  git -C "$WORK" add --sparse "$DEST"
  git -C "$WORK" commit -q -m "Verification output for run ${GITHUB_RUN_ID} ($2)"
  if git -C "$WORK" push -q origin HEAD:refs/heads/screenshots; then exit 0; fi
  sleep $((attempt * 3))
done
exit 1
