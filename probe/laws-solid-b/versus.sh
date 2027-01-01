#!/bin/sh
# This law beside today's Frame, which is compiled from the mod's own sources.
cd "$(dirname "$0")"; e=../../mod/effects/src; mkdir -p out/vs
javac -nowarn -d out/vs -cp "lib/*" $e/base/java/ua/zentix/base/api/Material.java $e/base/java/ua/zentix/base/api/Shock.java $e/destruction/java/ua/zentix/destruction/law/*.java $e/test/java/ua/zentix/destruction/law/Town.java $e/test/java/ua/zentix/destruction/law/Stuffs.java java/solidb/*.java java/door/*.java java/versus/*.java 2> /dev/null
exec java -Xmx5g -cp "out/vs:lib/*" ua.zentix.destruction.law.Versus "$@"
