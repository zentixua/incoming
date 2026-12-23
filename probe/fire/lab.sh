#!/bin/sh
# lab.sh: the fire's law alone, without the game
cd "$(dirname "$0")"; mkdir -p build/lab; javac -d build/lab src/main/java/ua/zentix/together/fire/Burn.java lab/Lab.java && exec java -cp build/lab Lab "$@"
