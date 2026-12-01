# Smoke comparison: heads to film (written by the task owner, smokelead; the smoke-film mission reads it)
One row per variant. A changed sha means: film that variant again (all its scenes), gate, frame-check, recompose the
groups it is in. `ready` = film now; `wait` = not yet (keep any older takes of it, do not compose with it).

| variant | branch | sha | state | groups |
|---|---|---|---|---|
| flipbook | claude/project-thread-skwxs5-flipbook | bae33cb0e | ready | 1 2 3 4 |
| ribbon | claude/project-thread-skwxs5-ribbon | 56e692b0e | ready | 4 |
| soft | claude/project-thread-skwxs5-soft | e58458c57 | wait | 1 2 3 4 |
| fullvol | claude/project-thread-skwxs5-fullvol | 339d78f69 | wait | 1 2 3 |

## Groups (each clip: the three variants listed, in this panel order)
| clip | title (the clip shows it in Russian) | panels | close-up scenes after the raid |
|---|---|---|---|
| G1 | Group 1: blast cloud and haze | fullvol, flipbook, soft | close-land |
| G2 | Group 2: ground dust and ejecta | soft, fullvol, flipbook | close-land |
| G3 | Group 3: fire smoke and launch clouds | flipbook, fullvol, soft | close-land, close-launch |
| G4 | Group 4: rocket trails, debris smoke, water | ribbon, flipbook, soft | close-launch, close-water |
