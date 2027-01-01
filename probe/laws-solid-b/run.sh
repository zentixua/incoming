#!/bin/sh
# ./run.sh Scenes [pattern] [draw] - plain Java, no game. Jars once: see README.md.
set -e
cd "$(dirname "$0")"
b=../../mod/effects/src/base/java/ua/zentix/base/api
mkdir -p out
if [ -z "$(find out -name Solid.class -newer java/solidb -print -quit)" ] || [ -n "$(find java -name '*.java' -newer out/stamp 2>/dev/null)" ] || [ ! -f out/stamp ]; then
  javac -nowarn -d out -cp "lib/*" $b/Material.java $b/Shock.java java/solidb/*.java 2>&1 | grep -v JAVA_TOOL || true
  touch out/stamp
fi
c=$1; shift
exec java $OPT -Xmx6g -cp "out:lib/*" solidb.$c "$@" 2>&1 | grep -v JAVA_TOOL
