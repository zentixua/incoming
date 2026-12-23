# The destruction laws without the game

The laws' tests run in `mod/` (`./gradlew :effects:test`). Here: a gallery and a bench on plain Java. First `cd mod && ./gradlew :effects:joltData`.

Bench of whole falls (copies of a nine-storey block at once): `../../mod/gradlew -q classpath`, then
`java -cp "$(cat build/classpath)" ua.zentix.destruction.run.Bench build/jolt 1 4 10`.

`gallery/run.sh` strikes whole buildings (the reference ones and the game's own structures, read from the client jar) with 20-450 kg and
prints what is lost; `uv run gallery/picture.py out.png build/gallery/out/flats@*.txt` draws before and after. The blast there is a
stand-in without room gases. A row that ends in HANGS is a defect: blocks left in the air.
