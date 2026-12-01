# Smoke comparison: heads to film (written by the task owner, smokelead; the smoke-film mission reads it)
One row per variant. A changed sha means: film that variant again (all its scenes), gate, frame-check, recompose the
groups it is in. `ready` = film now; `wait` = not yet (keep any older takes of it, do not compose with it).

| variant | branch | sha | state | groups |
|---|---|---|---|---|
| flipbook | claude/project-thread-skwxs5-flipbook | b9e26b775 | ready | 1 2 3 4 |
| ribbon | claude/project-thread-skwxs5-ribbon | e2d8d55e4 | wait | 4 |
| soft | claude/project-thread-skwxs5-soft | d9e01e560 | wait | 1 2 3 4 |
| fullvol | claude/project-thread-skwxs5-fullvol | c8fea29c6 | ready | 1 2 3 |

## Groups (each clip: the three variants listed, in this panel order)
| clip | title (the clip shows it in Russian) | panels | close-up scenes after the raid |
|---|---|---|---|
| G1 | Group 1: blast cloud and haze | fullvol, flipbook, soft | close-land |
| G2 | Group 2: ground dust and ejecta | soft, fullvol, flipbook | close-land |
| G3 | Group 3: fire smoke and launch clouds | flipbook, fullvol, soft | close-land, close-launch |
| G4 | Group 4: rocket trails, debris smoke, water | ribbon, flipbook, soft | close-launch, close-water |

## Notes (known gaps per head, for the legends)
- flipbook b9e26b775: thin debris-trail strips soft across and rounded at free ends (the planks and dark quad), column
  and ejecta cards fade to zero at sides and foot, ground-dust side card at the layer's own opacity (the beige walls),
  water mist lies flat when seen from above (the dark disc; now a translucent white layer, check close-water 15 s). No
  veil when the camera is inside smoke.
- fullvol c8fea29c6: water strike capsules follow the matter smoothly (street 99.77 s haze clear), wave-lifted ground
  dust at its law (was 5 %); first raid clouds late = rig timing (first fireball at 48 s in that take), not fullvol.
- ribbon: waits for the merge of flipbook b9e26b775 (its own fixes are in 036104ef9: ribbons fade under the flipbook
  budget instead of vanishing; cheaper ribbons for the fps).
- soft d9e01e560: waits; the falling water column is still a box (fix in progress).
