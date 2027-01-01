#!/bin/bash
# The libraries' own laws in the trial's cave: walls' gas (blast/law/Room) and a fire's smoke (fire/law/Rooms). First: cd mod && ./gradlew :effects:testClasses
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd) root=$here/../../mod/effects/build/classes/java out=${TMPDIR:-/tmp}/air-today-$(id -u)
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
fast=$(find ~/.gradle/caches/modules-2 -name 'fastutil-8.5.*.jar' ! -name '*sources*' | sort | tail -1)
jb=$(find ~/.gradle/caches/modules-2 -name 'annotations-2*.jar' ! -name '*sources*' | head -1)
cp=$root/base:$root/blast:$root/destruction:$root/fire:$root/test:$fast:$jb
mkdir -p "$out"
javac -nowarn -d "$out" -cp "$cp" "$here"/today/ua/zentix/fire/law/Today.java
exec java -cp "$out:$cp" ua.zentix.fire.law.Today
