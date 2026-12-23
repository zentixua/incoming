#!/bin/sh
# fetch.sh: the common scene and the parts it is built from, at pinned commits, into ext/ (never copied into this branch).
set -e; cd "$(dirname "$0")"; rm -rf ext; mkdir -p ext
VOLUME=d239c6876 COLLAPSE=7d462c3 TOGETHER=e598c9a
git fetch -q origin claude/project-thread-rq987c claude/project-thread-sd1j9e claude/project-thread-iv771i
(cd ../.. && git archive $VOLUME mod/src/matter) | tar x -C ext
(cd ../.. && git archive $COLLAPSE probe/collapse/src) | tar x -C ext
(cd ../.. && git archive $TOGETHER probe/together/src) | tar x -C ext
J=ext/probe/collapse/src/main/java/ua/zentix/collapseprobe T=ext/probe/together/src/main/java/ua/zentix/together
rm $J/P.java $J/Film.java $J/SimTest.java; rm -r ext/probe/collapse/src/main/resources
rm $T/fire/Blaze.java $T/Film.java   # the stand-in for this part, and the blast's film
# falling pieces stay as dark as their blocks were
sed -i 's/Vec3 low, Vec3 cam) {/Vec3 low, Vec3 cam, float k) {/; s/setColor(s, s, s, 1)/setColor(s * k, s * k, s * k, 1)/; s/quad(bb, m.face\[i\], b.rot, p, low, cam)/quad(bb, m.face[i], b.rot, p, low, cam, site.blaze.dark(m.block[i]))/; s/quad(bb, f, q, p, low, cam)/quad(bb, f, q, p, low, cam, site.blaze.dark(s.v))/' $T/scene/Pieces.java
# sparks only: flames are drawn as one body, never a picture for each
sed -i "s/rnd.nextInt(4) == 0 ? ParticleTypes.LAVA : ParticleTypes.FLAME/ParticleTypes.LAVA/; s@h.watts() / 6e5) level@h.watts() / 4e6) level@; s/kg \* .018/kg * .028/" $T/scene/Picture.java
