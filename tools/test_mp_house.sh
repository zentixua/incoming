#!/usr/bin/env bash
# The verdicts of `mp_scenario.sh` (`house`, `burst`) on logs whose answer is known, no game: bash tools/test_mp_house.sh
set -uo pipefail
cd "$(dirname "$0")"
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
fail=0
# case <what> <expected: ok or a piece of the refusal> <pieces when Bravo left> <four lines after the fall …>
case_() {
  local what=$1 want=$2 left=$3 out rc; shift 3
  for k in 0 1; do
    { echo "x: SCENARIO mp house built: 29000 blocks, aa, ${BUILT:-stand 7047 fell 0 hang 0}"
      echo "x: SCENARIO mp house after the fall: ${1}"; echo "x: SCENARIO mp left with $left pieces in the air"; echo "x: SCENARIO mp house entered anew: ${2}"; } > "$tmp/$k"; shift 2
  done
  out=$(bash mp_scenario.sh judge "$tmp/0" "$tmp/1" 2>&1); rc=$?
  if [ "$want" = ok ] && [ $rc = 0 ] || { [ "$want" != ok ] && [ $rc = 1 ] && [[ $out == *"$want"* ]]; }; then echo "ok: $what"; else echo "FAIL: $what: $rc $out"; fail=1; fi
}
same() { echo "$1"; echo "$1"; echo "$1"; echo "$1"; }
of() { mapfile -t four < <(same "$1"); }
of "28100 blocks, 3f, stand 3800 fell 2178 hang 0"; case_ "a section falls" ok 40 "${four[@]}"
of "28600 blocks, 3f, stand 6000 fell 0 hang 0"; case_ "the largest hole of a blast alone is no fall" "no section fell" 40 "${four[@]}"
of "28600 blocks, 3f"; case_ "a log that does not say it" "no section fell" 40 "${four[@]}"
of "28100 blocks, 3f, stand 3800 fell 2178 hang 0"; BUILT="stand 4000 fell 2000 hang 0" case_ "a house that was never whole" "not whole" 40 "${four[@]}"
BUILT="stand 5000 fell 0 hang 0" case_ "a house without its lower storeys" "not whole" 40 "${four[@]}"
of "28100 blocks, 3f, stand 3800 fell 2178 hang 3"; case_ "blocks left in the air" "hang" 40 "${four[@]}"
of "28100 blocks, 3f, stand 3800 fell 2178 hang 0"; case_ "nobody left while it fell" "did not leave" 0 "${four[@]}"
case_ "one client has another house" "same house" 40 "${four[@]:0:3}" "28099 blocks, 40, stand 3799 fell 2179 hang 0"
# sky_ <what> <exit code> <lines of the log …>
sky_() {
  local what=$1 want=$2 rc; shift 2; printf 'x: %s\n' "$@" > "$tmp/sky"
  bash mp_scenario.sh sky "$tmp/sky" > /dev/null 2>&1; rc=$?
  if [ $rc = "$want" ]; then echo "ok: $what"; else echo "FAIL: $what: $rc"; fail=1; fi
}
there="SCENARIO mp burst 14.50 s after the flash: ball 0.0 cloud 0.6, screen none"; none="SCENARIO mp burst 14.50 s after the flash: ball 0.0 cloud 0.0, screen none"; gone="[matter] the past of a cloud is let go: 4 s of it in 30 s"
soft="GL info: llvmpipe (LLVM 20.1.2, 256 bits)"; card="GL info: NVIDIA GeForce RTX 4060/PCIe/SSE2"; done="SCENARIO mp done"
sky_ "a cloud at every moment" 0 "$card" "$there" "$done"
sky_ "a cloud at every moment, on a processor too" 0 "$soft" "$there" "$gone" "$done"
sky_ "an empty sky" 1 "$soft" "$none" "$there" "$done"
sky_ "an empty sky on a processor too slow to tell" 3 "$soft" "$none" "$there" "$gone" "$done"
sky_ "an empty sky on a card that was too slow" 1 "$card" "$none" "$there" "$gone" "$done"
sky_ "nobody told the client of the burst" 1 "$card" "SCENARIO mp burst 20.10 s after the flash: no burst, screen none" "$done"
sky_ "a client that died on the way" 1 "$card" "$there"
sky_ "nobody came back" 1 "$soft" "$gone" "$done"
exit $fail
