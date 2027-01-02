#!/bin/sh
# Once, some five minutes: the laws this trial was run on (claude/laws-lead at f7cf58494) with the trials under them, laid out and built in lead/. Needs the network.
set -e
cd "$(dirname "$0")"; C=f7cf58494; rm -rf lead; mkdir lead
git fetch -q origin claude/laws-lead claude/laws-trial-force
(cd ../.. && git archive $C probe mod && :) | tar x -C lead
(cd ../.. && git archive origin/claude/laws-trial-force probe/laws-trial-force) | tar x -C lead
cd lead && git init -q . 2>/dev/null; (cd mod && ./gradlew --daemon -q :effects:joltData)
J=probe/laws-solid-c/build/jars; mkdir -p $J
(cd probe/destruction-law && ../../mod/gradlew -q classpath)
tr ':' '\n' < probe/destruction-law/build/classpath | grep fastutil | xargs -I{} cp {} $J/
cp $(find "${GRADLE_USER_HOME:-$HOME/.gradle}/caches" -name 'annotations-24.1.0.jar' | head -1) $J/
probe/laws-fast/run.sh Today 5000 110 0 3 > /dev/null
probe/laws-solid-c/run.sh Run > /dev/null
echo ready
