#!/usr/bin/env bash
# The laptop's power mode for a measurement: balanced (the white light), and the owner's own mode back afterwards. A quiet
# mode cuts the card from 80 to 50 W without a word, so numbers of two modes do not compare.
#
#   tools/power_mode.sh begin <file>   ← remember the present mode in <file>, set balanced, print mode and the card's limit
#   tools/power_mode.sh check <file>   ← code 1 with a reason when the mode is no longer balanced
#   tools/power_mode.sh end <file>     ← print mode and limit, put the remembered mode back
#
# laptop_job.sh --gpu does all three by itself. No root: powerprofilesctl. A machine without power modes (a server, a
# cloud container) says so and goes on. A mode the owner chose during the job is his choice and stays.
set -u

profile=${INCOMING_POWER_FILE:-/sys/firmware/acpi/platform_profile}
mode() { cat "$profile" 2>/dev/null; }
limit() { timeout 10 nvidia-smi --query-gpu=enforced.power.limit --format=csv,noheader 2>/dev/null || echo unknown; }
file=${2:?usage: power_mode.sh begin|check|end <file>}

case "${1:-}" in
  begin)
    was=$(mode)
    [ -n "$was" ] || { echo "power mode: this machine has none"; exit 0; }
    { timeout 10 powerprofilesctl get 2>/dev/null || echo "$was"; } > "$file"   # its own name of the mode: low-power is power-saver there
    # the card takes the new limit only 5-6 s after the switch
    [ "$was" = balanced ] || { timeout 10 powerprofilesctl set balanced 2>/dev/null; sleep "${INCOMING_POWER_SETTLE:-7}"; }
    now=$(mode)
    if [ "$now" != balanced ]; then echo "power mode: $now, balanced could not be set: measurements of this job do not count"; exit 1; fi
    echo "power mode: balanced (was $was), card limit $(limit)"
    ;;
  check)
    [ -s "$file" ] || exit 0
    now=$(mode)
    [ "$now" = balanced ] || { echo "power mode changed to $now at $(date +%T): measurements of this job do not count"; exit 1; }
    ;;
  end)
    [ -s "$file" ] || exit 0
    read -r was < "$file"; now=$(mode)
    echo "power mode at the end: $now, card limit $(limit)"
    if [ "$now" = balanced ] && [ "$was" != balanced ]; then
      timeout 10 powerprofilesctl set "$was" 2>/dev/null
      echo "power mode: back to $(mode)"
    fi
    rm -f "$file"   # last: an interrupted end is repeated by the job's stop hook
    ;;
  *) echo "usage: $0 begin|check|end <file>" >&2; exit 2 ;;
esac
