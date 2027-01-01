#!/bin/sh
set -e
cd "$(dirname "$0")"; E=../../../mod/effects/src; o=${TMPDIR:-/tmp}/laws-lead-weight; mkdir -p $o; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
javac -nowarn -d $o $E/base/java/ua/zentix/base/api/Shock.java $E/blast/java/ua/zentix/blast/law/Harm.java Weight.java; exec java -cp $o Weight
