#!/bin/sh
# Old jars beside new words: the strangers' classes, compiled against the language as it stands, run on the language with the nine methods of more.py; every scene must say the same, letter for letter (but "stars": Felix draws his own lots). Run all.sh first.
set -e
cd "$(dirname "$0")"; b=${TMPDIR:-/tmp}/laws-strangers; m=$b/more; rm -rf $m; mkdir -p $m/o; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
python3 more.py ../laws-one/core/ua/zentix/laws/v1 $b/Rough.java $m
javac -nowarn -d $m/o $m/ua/zentix/laws/v1/*.java $m/Rough.java ../laws-one/air/*.java Facts.java 2>&1 | grep -v ^Note || true
# only the strangers' and the scenes' old classes, as they were compiled
mkdir -p $m/old; cp -r $b/o/anna $b/o/boris $b/o/clara $b/o/dmitri $b/o/edith $b/o/felix $b/o/Runs*.class $m/old/
mkdir -p $m/new; cp More.java.txt $m/new/More.java; javac -nowarn -cp $m/o:$m/old -d $m/new $m/new/More.java
for s in ${*:-firedamp gasway guns magic quench boulder ages clock weather fences filled spared rail warehouse tornado pairs}; do echo $s; done | xargs -P 4 -I{} sh -c "java -cp $m/o:$m/old Runs {} > $m/{}.txt 2>&1"
same=0; for s in ${*:-firedamp gasway guns magic quench boulder ages clock weather fences filled spared rail warehouse tornado pairs}; do cmp -s $m/$s.txt results/$s.txt && same=$((same+1)) || echo "differs: $s"; done
echo "scenes the same, old classes on the new language: $same"
java -cp $m/o:$m/old:$m/new More
