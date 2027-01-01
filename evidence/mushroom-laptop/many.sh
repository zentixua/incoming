#!/usr/bin/env bash
# many.sh "<words>" v1 v2 ...: several trials at once in one job
here=$(cd "$(dirname "$0")" && pwd); w=$1; shift; for v in "$@"; do "$here/lab.sh" "$v" "$v" $w > "$here/$v.log" 2>&1 & done; wait
