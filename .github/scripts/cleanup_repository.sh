#!/usr/bin/env bash
# Weekly repository cleanup:
#  1. Deletes head branches whose pull requests are all closed (merged or not), and stale
#     `verify-*` branches without a pull request, plus any branches passed in EXTRA_BRANCHES.
#  2. Shrinks the `screenshots` branch: keeps the newest runs of open PRs and of recently closed
#     PRs, drops the rest and old `verify/` output, and squashes the branch into one commit so the
#     removed images stop taking space. Image URLs use the branch path, so kept images still load.
#
# Env: GITHUB_TOKEN, GITHUB_REPOSITORY, EXTRA_BRANCHES (space separated, optional), DRY_RUN (true/false)
set -euo pipefail

REPO="$GITHUB_REPOSITORY"
DRY_RUN="${DRY_RUN:-false}"
KEEP_RUNS_PER_PR=2
CLOSED_PR_KEEP_DAYS=30
BRANCH_GRACE_DAYS=3
VERIFY_KEEP_DAYS=14
now=$(date -u +%s)
days_since() { echo $(( (now - $(date -u -d "$1" +%s)) / 86400 )); }
run() { if [ "$DRY_RUN" = "true" ]; then echo "[dry run] $*"; else "$@"; fi; }
SUMMARY=$(mktemp)
note() { echo "$*"; echo "$*" >> "$SUMMARY"; }
# One annotation with the whole plan, readable from the check run without the job log.
trap 'if [ -s "$SUMMARY" ]; then echo "::notice title=Cleanup (dry run: $DRY_RUN)::$(sed ":a;N;\$!ba;s/\n/%0A/g" "$SUMMARY")"; fi' EXIT

echo "== Branches"
gh api --paginate "repos/$REPO/branches?per_page=100" --jq '.[].name' | while read -r branch; do
  case "$branch" in main|screenshots) continue ;; esac
  prs=$(gh api "repos/$REPO/pulls?state=all&head=${REPO%%/*}:$branch&per_page=100" \
    --jq '[.[] | {state, closed_at}]')
  count=$(jq length <<<"$prs")
  delete=false
  if [ "$count" -gt 0 ]; then
    open=$(jq '[.[] | select(.state == "open")] | length' <<<"$prs")
    last_closed=$(jq -r '[.[].closed_at | select(. != null)] | max // empty' <<<"$prs")
    if [ "$open" -eq 0 ] && [ -n "$last_closed" ] && [ "$(days_since "$last_closed")" -ge "$BRANCH_GRACE_DAYS" ]; then
      delete=true
    fi
  elif [[ "$branch" == verify-* ]]; then
    committed=$(gh api "repos/$REPO/commits/$branch" --jq '.commit.committer.date')
    [ "$(days_since "$committed")" -ge "$VERIFY_KEEP_DAYS" ] && delete=true
  fi
  for extra in ${EXTRA_BRANCHES:-}; do [ "$extra" = "$branch" ] && delete=true; done
  if [ "$delete" = true ]; then
    note "delete branch $branch"
    run gh api -X DELETE "repos/$REPO/git/refs/heads/$branch" >/dev/null
  fi
done

echo "== screenshots branch"
WORK=$(mktemp -d)
git -C "$WORK" init -q
git -C "$WORK" remote add origin "https://x-access-token:${GITHUB_TOKEN}@github.com/${REPO}.git"
if ! git -C "$WORK" fetch -q --depth=1 origin screenshots; then
  echo "no screenshots branch"
  exit 0
fi
base=$(git -C "$WORK" rev-parse FETCH_HEAD)
git -C "$WORK" checkout -q --detach FETCH_HEAD
cd "$WORK"

for dir in pr-*; do
  [ -d "$dir" ] || continue
  number=${dir#pr-}
  read -r state closed_at < <(gh api "repos/$REPO/pulls/$number" --jq '"\(.state) \(.closed_at // "")"' 2>/dev/null || echo "missing ")
  if [ "$state" = "closed" ] && [ "$(days_since "$closed_at")" -ge "$CLOSED_PR_KEEP_DAYS" ] || [ "$state" = "missing" ]; then
    note "remove $dir (PR $state)"
    git rm -rq "$dir"
    continue
  fi
  # Run ids grow over time, so the numerically largest are the newest.
  ls "$dir" | sort -n | head -n -"$KEEP_RUNS_PER_PR" | while read -r old; do
    note "remove $dir/$old (older run)"
    git rm -rq "$dir/$old"
  done
done

if [ -d verify ]; then
  for dir in verify/*; do
    created=$(gh api "repos/$REPO/actions/runs/${dir#verify/}" --jq '.created_at' 2>/dev/null || echo "")
    if [ -z "$created" ] || [ "$(days_since "$created")" -ge "$VERIFY_KEEP_DAYS" ]; then
      note "remove $dir"
      git rm -rq "$dir"
    fi
  done
fi

git config user.name 'github-actions[bot]'
git config user.email '41898283+github-actions[bot]@users.noreply.github.com'
tree=$(git write-tree)
squashed=$(git commit-tree "$tree" -m "Screenshots after cleanup on $(date -u +%Y-%m-%d)")
# The lease makes the push fail instead of dropping images published while this job ran.
run git push -q --force-with-lease="screenshots:$base" origin "$squashed:refs/heads/screenshots"
note "screenshots branch squashed to $(git ls-tree -r --name-only "$squashed" | wc -l) files"
