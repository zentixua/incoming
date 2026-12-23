#!/usr/bin/env bash
# idle.sh [quiet half minutes in a row, 4]: waits until the laptop is quiet: no game of Artem's, card under 15 % of its full clock and CPU under 50 % (a mission may work beside; its load is logged) on average for 2 minutes
cd "$(dirname "$0")/../.."; source tools/gpu_lease.sh; set +e; ok=0
cpu() { awk '/^cpu /{print $2+$3+$4+$7+$8, $2+$3+$4+$5+$6+$7+$8; exit}' /proc/stat; }
for i in $(seq 80); do
  read b0 t0 < <(cpu); u=0; for k in 1 2 3; do sleep 10; u=$((u + $(nvidia-smi --query-gpu=utilization.gpu,clocks.gr --format=csv,noheader,nounits | awk -F, '{printf "%d",$1*$2/2400}'))); done; read b1 t1 < <(cpu)
  c=$((100 * (b1 - b0) / (t1 - t0))); u=$((u / 3))
  if [ $u -lt 15 ] && [ $c -lt 50 ] && ! artem_playing; then ok=$((ok + 1)); else ok=0; [ $((i % 10)) = 1 ] && echo "$(date +%T) busy: card $u %, CPU $c %; $(top -b -n1 -w 200 | sed -n 8,10p | awk '{printf "%s %s%%; ",$12,$9}')$(pgrep -x haruna >/dev/null && echo "video player open")"; fi
  [ $ok -ge ${1:-4} ] && { echo "$(date +%T) quiet: card $u %, CPU $c %$(pgrep -x haruna >/dev/null && echo ", video player open")"; exit 0; }
done; echo "still busy after 40 minutes"; exit 1
