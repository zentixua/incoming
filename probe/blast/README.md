# Blast probe

A stand-alone mod that shows ordinary game explosions under the new law, in the game, beside today's. Not part of Incoming; thrown away
once the real parts exist. Takes over real primed TNT and a real creeper in `ExplosionEvent.Start`; knows only power and place.

```sh
cd mod && ./gradlew --daemon jar             # the probe runs beside Incoming's jar: its smoke, sound and laws
cd probe/blast
./film.sh house new film 6                   # field | house | creeper, now | new, film | sound, seconds after the blast
./all.sh                                     # every take, two at a time (about half an hour without a graphics card)
python3 cut.py house                         # joins now and new with their sound into run/house.mp4
```

| File | What | Goes on as |
|---|---|---|
| `Load` | what breaks and who is hurt: wave, gases of a room, harm | written anew in `mod/effects/src/blast` (`Blast`, `Wave`, `Room`, `Harm`) against destruction's `Break` and `Opening` |
| `Look` | flash, fireball, soot, dust, sound for any charge; call `Look` from a client with a charge and a place | the look to be agreed, then scene's sources |
| `Sim`, `Mat` | falling and flying blocks, taken from `probe/collapse` with `remove(list of broken blocks)` added | destruction |
| `Film`, `Scenes`, `film.sh`, `cut.py` | the scenes and the camera | lab scenes |

Found on the way:
- A cancelled `ExplosionEvent.Start` still sends the vanilla packet: clients draw the vanilla puff and play its sound (`Film.quiet` empties it).
- A block is met by the wave at its nearest face; aimed at its middle, neighbours in the same wall shade it and a creeper opens almost nothing.
- Counted as presentation: knockback four times the law's, dust of broken walls thinned, sparks and flame of a small charge lengthened.
- Not measured: frame rate on a graphics card, many charges at once, network.
