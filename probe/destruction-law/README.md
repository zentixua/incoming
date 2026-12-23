# The destruction laws alone

Builds and tests `mod/effects/src/destruction/java/ua/zentix/destruction/law` without Minecraft: `../../mod/gradlew test` (a few seconds;
the numbers it prints are in `build/test-results/test/*.xml`). Goes away once the `:effects` subproject runs these tests.

`gallery/run.sh` strikes whole buildings (the reference ones and the game's own structures, read from the client jar) with 20-450 kg and
prints what is lost; `uv run gallery/picture.py out.png build/gallery/out/flats@*.txt` draws before and after. The blast there is a
stand-in without room gases. A row that ends in HANGS is a defect: blocks left in the air.
