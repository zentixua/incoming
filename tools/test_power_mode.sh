#!/usr/bin/env bash
# tools/power_mode.sh check (CI and manual) with a stand-in for powerprofilesctl: ok/FAIL lines, exit 1 for any error
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
W="$(mktemp -d)"; trap 'rm -rf "$W"' EXIT
FAILS=0
is() { if [ "$2" = "$3" ]; then echo "ok   $1"; else echo "FAIL $1: '$2', not '$3'"; FAILS=$((FAILS + 1)); fi; }
mkdir "$W/bin"
# as on the laptop: the kernel file says "low-power" where powerprofilesctl says "power-saver"
cat > "$W/bin/powerprofilesctl" <<EOF
#!/usr/bin/env bash
if [ "\$1" = get ]; then sed 's/low-power/power-saver/' "$W/profile"; exit; fi
[ -e "$W/refuse" ] && exit 1
echo "\$2" | sed 's/power-saver/low-power/' > "$W/profile"
EOF
chmod +x "$W/bin/powerprofilesctl"
export PATH="$W/bin:$PATH" INCOMING_POWER_FILE="$W/profile" INCOMING_POWER_SETTLE=0
p() { "$ROOT/tools/power_mode.sh" "$1" "$W/was" > "$W/out" 2>&1; }

echo low-power > "$W/profile"
p begin; is "begin sets balanced" "$?/$(cat "$W/profile")" 0/balanced
p check; is "balanced passes the check" $? 0
p end; is "end puts the owner's mode back" "$(cat "$W/profile")" low-power
p end; is "a second end changes nothing" "$?/$(cat "$W/profile")" 0/low-power

p begin; echo performance > "$W/profile"
p check; is "a changed mode fails the check" $? 1
p end; is "a mode chosen during the job stays" "$(cat "$W/profile")" performance

touch "$W/refuse"
p begin; is "a refused mode is said" "$?/$(grep -c 'do not count' "$W/out")" 1/1
rm "$W/refuse" "$W/was" "$W/profile"
p begin; is "a machine without modes goes on" $? 0
p check; is "and passes the check" $? 0
exit $((FAILS > 0))
