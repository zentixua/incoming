#!/usr/bin/env bash
# pack_run.sh <name> <incoming jar>: a copy of the pack's instance (tools/prod_client.py) with that jar plays pack_plan.py's scenes through the bench's
# director (tools/stand); the result goes to $COST_OUT/pack-<name>, which must not exist yet. PACK: a shader pack's file in the instance (photon_v1.4.zip). Tables: pack_report.py. Build first:
#   mod/gradlew -p tools/stand jar; (cd mod && ./gradlew jar)
cd "$(dirname "$0")/../.."; H=tools/cost_compare; n=$1; O=$(realpath -m "${COST_OUT:-mod/run/partscost-out}/pack-$n"); D=$PWD/mod/run/prod; jar=$(realpath "$2") || exit 2; M= C=
[ -e "$O" ] && { echo "$O is there already: take another name"; exit 2; }
trap 'kill $M $C 2>/dev/null; tools/gpu_lease.sh release' EXIT; trap 'exit 130' INT TERM
t() { timeout 10 nvidia-smi --query-gpu=temperature.gpu --format=csv,noheader | cut -d. -f1; }
Q=timestamp,temperature.gpu,power.draw,utilization.gpu,clocks.gr,memory.used,clocks_event_reasons.active
bash $H/idle.sh 2 || exit 1; python3 tools/prod_client.py --copy-only --dir "$D" || exit 1
sed -i -e "s/^fullscreen:.*/fullscreen:false/" -e "s/^enableVsync:.*/enableVsync:false/" -e "s/^maxFps:.*/maxFps:260/" "$D/options.txt"  # the same for every version
printf 'enableShaders=true\nshaderPack=%s\ndisableUpdateMessage=true\n' "${PACK:-photon_v1.4.zip}" > "$D/config/iris.properties"
cp tools/stand/build/libs/stand*.jar "$D/mods/" || exit 1; rm -rf "$D/stand-out"; python3 $H/pack_plan.py "$D/stand-plan.json"; mkdir -p "$O"
tools/gpu_lease.sh take --wait || exit 1; for i in $(seq 100); do T=$(t); [ "$T" -le 55 ] && break; sleep 5; done; [ "$T" -le 55 ] || echo "WARM START: $T C after 8 minutes" | tee "$O/warm.txt"; echo "=== $n $(basename "$jar") start temp $T $(date +%T)"; T0=$(date '+%F %T')
{ uname -r; nvidia-smi --query-gpu=driver_version,enforced.power.limit,clocks.max.gr,clocks.max.mem --format=csv; sha256sum "$jar"; } > "$O/env.txt"
nvidia-smi --query-gpu=$Q --format=csv -l 5 > "$O/gpu.csv" 2>&1 & M=$!; bash $H/cpulog.sh "$O/cpu.txt" "$D" & C=$!
INCOMING_JFR=profile tools/laptop_job.sh --gpu --wait --full --acceptance "cost-pack-$n" -- env INCOMING_JFR=profile python3 tools/prod_client.py --no-copy --dir "$D" --incoming-jar "$jar" --size 2560x1600 --seconds 1200 > "$O/run.txt" 2>&1; code=$?
tools/gpu_lease.sh take; kill $M $C; M= C=; echo "exit $code $(date +%T)"; sleep 65; journalctl -k --since "$T0" --no-pager | grep -E 'Xid|NV_ERR|NVRM' | tee "$O/fault.txt"; tools/gpu_lease.sh release
cp -r "$D/stand-out" "$D/logs" "$D/crash-reports" "$O/" 2>/dev/null
if grep -qE 'Xid.*: (62|79),' "$O/fault.txt"; then journalctl -k -b --no-pager > "$O/kernel.txt"; echo "CARD LOST"; exit 69; fi
exit $code
