#!/usr/bin/env bash
# tools/craft_films.sh [start options] : films of a struck hull by the new law and by today's, the same four scenes: mod/run/sandbox/fx/out/craft-<scene>-<law>/.
# A card makes them in minutes (`gpu`), the processor at seconds a frame. STILLS=1: frames at a few moments instead. LAWS, SCENES: only these.
set -uo pipefail
cd "$(dirname "$0")/.."
for law in ${LAWS:-new old}; do
  ORG_GRADLE_PROJECT_law=$law tools/sandbox.sh start --beside sable,create,aeronautics --mods none "$@" || exit
  for s in ${SCENES:-inside struck beside hall}; do
    # the charge goes off two thirds of a second after the command
    if [ -n "${STILLS:-}" ]; then tools/sandbox.sh shot "craft-$s-$law" "lab craft-$s" --at 0.6,0.8,1.2,2,4
    else tools/sandbox.sh clip "craft-$s-$law" "lab craft-$s" 6; fi
  done
  tools/sandbox.sh stop
done
