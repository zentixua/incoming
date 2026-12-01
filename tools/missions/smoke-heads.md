# Smoke comparison: heads to film (written by the task owner, smokelead; the smoke-film mission reads it)
One row per variant. A changed sha means: film that variant again (all its scenes), gate, frame-check, recompose the
groups it is in. `ready` = film now; `wait` = not yet (keep any older takes of it, do not compose with it).

| variant | branch | sha | state | groups |
|---|---|---|---|---|
| flipbook | claude/project-thread-skwxs5-flipbook | 6ca5e7a56 | ready | 1 2 3 4 |
| ribbon | claude/project-thread-skwxs5-ribbon | e2d8d55e4 | ready | 4 |
| soft | claude/project-thread-skwxs5-soft | d9e01e560 | ready | 1 2 3 4 |
| fullvol | claude/project-thread-skwxs5-fullvol | d206e5e41 | ready | 1 2 3 |

## Groups (each clip: the three variants listed, in this panel order)
| clip | title (the clip shows it in Russian) | panels | close-up scenes after the raid |
|---|---|---|---|
| G1 | Group 1: blast cloud and haze | fullvol, flipbook, soft | close-land |
| G2 | Group 2: ground dust and ejecta | soft, fullvol, flipbook | close-land |
| G3 | Group 3: fire smoke and launch clouds | flipbook, fullvol, soft | close-land, close-launch |
| G4 | Group 4: rocket trails, debris smoke, water | ribbon, flipbook, soft | close-launch, close-water |

## Notes (known gaps per head, for the legends)
- flipbook 6ca5e7a56: water column foot, soft layer/column cards, edge-on fades, one shared joint per strip (fixes for
  the bae33cb0e review: water box and pops, flat dust disc, edge-on bands, joint ticks, crater comb). No veil when the
  camera is inside smoke.
- ribbon e2d8d55e4: flipbook 6ca5e7a56 merged under the ribbon trails; trails stay ribbons, water stays flipbook.
- fullvol d206e5e41: fire plumes carry their law's full smoke (were 6-27 % downwind); screen tiles share one pool (the
  raid peak dropped volumes). Blast-cloud stems still draw about half their law's matter.
- soft d9e01e560: water mist keeps its frames and slots (the close-water and street 84 s twitches), mist thin as light dust; the fog-tint haze is removed (vanilla fog cannot follow the smoke along the view: it washed the street flat beige), old clouds stay soft puffs. Re-check street 84 s and 130 s on, close-water 12-25 s.
