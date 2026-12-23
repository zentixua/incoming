#!/usr/bin/env bash
# run.sh <name> [scenes]: one tools/parts_cost.sh run of this checkout with the card at 55 C or below, a CPU and card log beside it and the kernel log
# watched 65 s after the client; the result is kept in $COST_OUT/<name>. LAB_MODS, LAB_PACK as in parts_cost.sh. Exit 69: the card dropped out.
cd "$(dirname "$0")/../.."; H=tools/cost_compare; n=$1; O=${COST_OUT:-mod/run/partscost-out}/$n; mkdir -p "$O"
t() { timeout 10 nvidia-smi --query-gpu=temperature.gpu --format=csv,noheader | cut -d. -f1; }
Q=timestamp,temperature.gpu,power.draw,utilization.gpu,clocks.gr,memory.used,clocks_event_reasons.active
bash $H/idle.sh 2 || exit 1; tools/gpu_lease.sh take --wait; for i in $(seq 100); do T=$(t); [ "$T" -le 55 ] && break; sleep 5; done
echo "=== $n $(git rev-parse --short HEAD) start temp $T $(date +%T)"; T0=$(date '+%F %T')
{ uname -r; cat /proc/loadavg; nvidia-smi --query-gpu=driver_version,enforced.power.limit,clocks.max.gr,clocks.max.mem --format=csv; } > "$O/env.txt"
nvidia-smi --query-gpu=$Q --format=csv -l 5 > "$O/gpu.csv" 2>&1 & M=$!; bash $H/cpulog.sh "$O/cpu.txt" "cost-$n" & C=$!
tools/parts_cost.sh "$@" > "$O/out.txt" 2>&1; code=$?; tools/gpu_lease.sh take; kill $M $C; echo "exit $code"; sleep 65
journalctl -k --since "$T0" --no-pager | grep -E 'Xid|NV_ERR|NVRM' | tee "$O/fault.txt"; tools/gpu_lease.sh release
R=mod/effects/run/cost-$n; cp -r $R/report.md $R/cost $R/recording.jfr $R/log.txt $R/stand-observe "$O/" 2>/dev/null
if grep -qE 'Xid.*: (62|79),' "$O/fault.txt"; then journalctl -k -b --no-pager > "$O/kernel.txt"; echo "CARD LOST"; exit 69; fi
exit $code
