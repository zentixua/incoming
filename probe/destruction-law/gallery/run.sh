#!/bin/sh
# Strikes on whole buildings, reference ones and the game's own structures: table, dumps and pictures in build/gallery.
set -e
cd "$(dirname "$0")/.."
jar=${MC_JAR:-$HOME/.gradle/caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar}
s="village/plains/houses/plains_big_house_1 village/plains/houses/plains_temple_3 village/taiga/houses/taiga_temple_1 village/desert/houses/desert_temple_1 village/savanna/houses/savanna_medium_house_1 village/snowy/houses/snowy_temple_1 pillager_outpost/watchtower igloo/top ancient_city/structures/barracks ancient_city/city_center/city_center_2 bastion/hoglin_stable/air_base end_city/ship shipwreck/with_mast woodland_mansion/entrance"
../../mod/gradlew -q testClasses 2>&1 | grep -v JAVA_ || true
rm -rf build/gallery && mkdir -p build/gallery
python3 gallery/nbt2txt.py "$jar" build/gallery/in $s
java -cp build/classes/java/main:build/classes/java/test ua.zentix.destruction.law.Gallery build/gallery/out build/gallery/in/*.txt 2>&1 | grep -v JAVA_ | tee build/gallery/table.txt
