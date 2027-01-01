#!/usr/bin/env bash
# lab.sh <variant|main> <out> [words]: the smoke lab with a trial class laid over the built ones
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); v=$1; out=$here/out/$2; shift 2; mkdir -p "$out"; cd "$here/../.."
J=$HOME/.var/app/org.prismlauncher.PrismLauncher/data/PrismLauncher/java/java-runtime-delta/bin; cp=$(cat build/matter-lab.classpath)
if [ "$v" != main ]; then
  sed -i 's/@org.jetbrains.annotations.Nullable //' "$here/$v/src/Mushroom.java"; mkdir -p "$here/$v/classes"
  "$J/javac" -nowarn -proc:none -d "$here/$v/classes" -cp "$cp" "$here/$v/src/Mushroom.java"; cp="$here/$v/classes:$cp"; [ -d "$here/$v/res" ] && cp="$here/$v/res:$cp"
fi
export __NV_PRIME_RENDER_OFFLOAD=1 __GLX_VENDOR_LIBRARY_NAME=nvidia __VK_LAYER_NV_optimus=NVIDIA_only
S=10:15:25:40:60:90:150
exec "$J/java" -Xmx3g -Dmatter.exact=true -cp "$cp" ua.zentix.matter.StrikeLab mushroom "$out" kt=15 hob=0 dist=9000 stand=40 end=151 shape=$S shots=5,10,15,25,40,60,90,150 cams=700/14,700/14,900/18,1200/24,1700/32,2300/42,2900/50,3600/60 "$@"
