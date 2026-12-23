#!/bin/sh
# fetch.sh: the parts' own probes at the commits this scene was built with, into ext/ (never copied into this branch).
set -e; cd "$(dirname "$0")"; rm -rf ext; mkdir -p ext
VOLUME=d239c6876 COLLAPSE=7d462c3
git fetch -q origin claude/project-thread-rq987c claude/project-thread-sd1j9e
(cd ../.. && git archive $VOLUME mod/src/matter) | tar x -C ext
(cd ../.. && git archive $COLLAPSE probe/collapse/src) | tar x -C ext
J=ext/probe/collapse/src/main/java/ua/zentix/collapseprobe
rm $J/P.java $J/Film.java $J/SimTest.java; rm -r ext/probe/collapse/src/main/resources
