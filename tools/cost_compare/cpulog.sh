#!/usr/bin/env bash
# cpulog.sh <file> [pattern of my client's command lines]: every 5 s the whole CPU's busy share, the share that is not my client, and the heaviest programs
P=${2:-cost-}; exec > "$1"; ticks() { awk '/^cpu /{print $2+$3+$4+$7+$8, $2+$3+$4+$5+$6+$7+$8; exit}' /proc/stat; }
mine() { local s=0 p; for p in $(pgrep -f -- "$P"); do s=$((s + $(awk '{sub(/.*\) /,"");print $12+$13}' /proc/$p/stat 2>/dev/null || echo 0))); done; echo $s; }
read b t < <(ticks); m=$(mine)
while sleep 5; do read b2 t2 < <(ticks); m2=$(mine); o=$(( (b2-b) - (m2>m ? m2-m : 0) )); echo "$(date +%T) busy $((100*(b2-b)/(t2-t))) others $((100*(o>0?o:0)/(t2-t))) | $(ps -eo comm,pcpu --sort=-pcpu | sed -n 2,4p | tr -s ' ' | tr '\n' ';') video $(pgrep -x haruna >/dev/null && echo open || echo no)"; b=$b2 t=$t2 m=$m2; done
