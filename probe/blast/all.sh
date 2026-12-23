#!/usr/bin/env bash
# all.sh: every take of every scene, two at a time
cd "$(dirname "$0")" || exit 1
{ for s in field house creeper; do echo "$s now film 3.5"; echo "$s now sound 3.5"; echo "$s new sound 6"; done; for s in house creeper field; do echo "$s new film 6"; done; } | xargs -P 2 -L 1 bash -c './film.sh "$@"; echo "$* $?"' _
