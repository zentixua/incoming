#!/usr/bin/env bash
# smoke-film-run.sh: run the smoke-film task (tools/missions/smoke-film.md) on the laptop through the laptop-agents
# `executor`, on one account (default claude3), until the task writes DONE. A plain `executor run` ends after one turn,
# so this loop resumes the session with "continue" after every turn, waits while the unit named in WAITING is active,
# and pauses and retries while the account is out of quota. Started detached by full/LAPTOP-START.md:
#
#   run.sh accounts          the executor's account pool here (is claude3's token on this machine?)
#   run.sh add [ACCOUNT]     store ACCOUNT's token (from `claude setup-token`, pasted at the prompt)
#   run.sh [ACCOUNT]         the loop (inside `systemd-run --user --unit smoke-film`)
#
# Task dir M=~/missions/smoke-film: MISSION.md, WAITING, DONE, events.md, run.log. Worktree: M/wt, detached at the rig
# branch; the task pushes with `git push origin HEAD:claude/project-thread-skwxs5-rig`.
set -uo pipefail
REPO=/mnt/data/projects/incoming
BR=claude/project-thread-skwxs5-rig
NAME=smoke-film
M=$HOME/missions/smoke-film
PLUGIN=laptop-agents@zentixua-claude-plugins
export PATH="$HOME/.local/bin:$HOME/bin:$PATH"
mkdir -p "$M"

find_executor() {  # PATH, then the installed plugin of the main or the claude2 CLI, then any synced copy, newest first
  local c f p
  c=$(command -v executor 2>/dev/null) && [ -f "$c" ] && { echo "$c"; return; }
  for f in "$HOME/.claude/plugins/installed_plugins.json" "$HOME/.claude-2/plugins/installed_plugins.json"; do
    p=$(jq -r --arg p "$PLUGIN" '.plugins[$p][0].installPath // empty' "$f" 2>/dev/null)
    [ -n "$p" ] && [ -f "$p/skills/delegate-agents/scripts/executor" ] && { echo "$p/skills/delegate-agents/scripts/executor"; return; }
  done
  find "$HOME/.claude" "$HOME/.claude-2" -path '*laptop-agents*/skills/delegate-agents/scripts/executor' -type f \
    -printf '%T@ %p\n' 2>/dev/null | sort -rn | head -1 | cut -d' ' -f2-
}
EXE=$(find_executor)
[ -n "$EXE" ] || { echo "smoke-film: executor script not found (laptop-agents plugin)" >&2; exit 2; }
ex() { bash "$EXE" "$@"; }

case "${1:-}" in
  accounts) ex accounts; exit ;;
  add) ex add "${2:-claude3}"; exit ;;
esac
ACCT=${1:-claude3}
log() { printf '%s %s\n' "$(date -Is)" "$*" | tee -a "$M/run.log"; }

git -C "$REPO" fetch -q origin "$BR" || { log "git fetch failed"; exit 1; }
git -C "$REPO" show "origin/$BR:tools/missions/smoke-film.md" > "$M/MISSION.md"
if [ ! -d "$M/wt" ]; then git -C "$REPO" worktree add -q --detach "$M/wt" "origin/$BR" || { log "worktree failed"; exit 1; }; fi

PROMPT="Do the task in $M/MISSION.md (a copy of tools/missions/smoke-film.md from origin/$BR), on the laptop, to its end.
You run under \`executor\` on account $ACCT, not under the \`mission\` loop. Your task dir is $M (the mission's
MISSION_DIR: PR, events.md, WAITING, DONE). Your worktree $M/wt is detached at origin/$BR: fetch and rebase onto it
before each push, push with \`git push origin HEAD:$BR\`, never to any other branch. Nobody posts events.md to the PR
for you: with every results push also commit the full events.md to the rig branch as media/smoke-film-events.md, so the
task owner reads it there; if \`gh\` works, also open the draft PR of step 1, else skip it. A runner resumes your session
with \"continue\" after every turn until $M/DONE exists; to wait (step 7, or a GPU job waiting for Artem's game to
close), start a systemd user unit, write its unit name to $M/WAITING and end the turn: the runner waits while that unit
is active, deletes WAITING and resumes you. Keep every Bash call under 10 minutes: long jobs (raid_rig takes) run as
their own systemd user units in agents.slice, waited for through WAITING. Read $M/run.log only if something seems off."

state() { jq -r --arg k "$1" '.[$k] // empty' "${XDG_STATE_HOME:-$HOME/.local/state}/executor/$NAME.json" 2>/dev/null; }

fails=0 turns=0 msg=continue
while [ ! -f "$M/DONE" ]; do
  turns=$((turns + 1))
  if [ -z "$(state session)" ]; then
    log "turn $turns: start on $ACCT"; ex run "$ACCT" "$NAME" --dir "$M/wt" -- "$PROMPT" >> "$M/run.log" 2>&1; rc=$?
  else
    log "turn $turns: $msg"; ex send "$NAME" "$msg" >> "$M/run.log" 2>&1; rc=$?
  fi
  msg=continue
  [ -f "$M/DONE" ] && break
  case $rc in
    0) fails=0 ;;
    75) log "out of quota on $ACCT: retry in 15 min"; sleep 900; continue ;;
    *) fails=$((fails + 1)); log "turn failed (exit $rc, $fails in a row)"
       [ $fails -ge 5 ] && { log "STALLED after 5 failed turns: see executor log $NAME"; echo "failed turns" > "$M/STALLED"; exit 1; }
       sleep 300; continue ;;
  esac
  if [ -s "$M/WAITING" ]; then
    u=$(head -1 "$M/WAITING" | tr -d '[:space:]')
    log "waiting for unit $u"
    while case $(systemctl --user show -p ActiveState --value "$u" 2>/dev/null) in active|activating|deactivating|reloading) true ;; *) false ;; esac; do sleep 60; done
    rm -f "$M/WAITING"; msg="continue: unit $u has ended"
  else
    sleep 60
  fi
  [ $turns -ge 300 ] && { log "STALLED: 300 turns without DONE"; echo "turn limit" > "$M/STALLED"; exit 1; }
done
log "DONE: $(head -1 "$M/DONE")"
