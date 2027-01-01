#!/bin/sh
set -e
cd "$(dirname "$0")"; out=${TMPDIR:-/tmp}/laws-lead-liquid; mkdir -p $out; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
javac -nowarn -d $out *.java; exec java -cp $out Liquid "$@"
