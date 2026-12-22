# Review experiments

The measurements behind `docs/design/matter-engine-review.md`. They run the lab's own shaders; nothing here is part of the
engine. Setup as in `../README.md`; `edge.py` also needs scipy.

```sh
uv run --with moderngl --with numpy --with pillow --with scipy tools/matter_lab/review/<script>.py
```

| Script | Question |
|---|---|
| `count_reads.py` | texture reads a cell-step, counted by an atomic counter |
| `big_step.py [walk cells]` | is matter transport exact at large steps near walls |
| `first_second.py` | the same in the first 1.5 s of a small strike in 0.5 m cells |
| `vcycle.py` | what one V-cycle leaves in open air and in a town |
| `edge.py` | flow through the edge between two levels (2D, exact pressure) |
| `hill.py` | haze over a ridge with and without the pressure |
| `closed_house.py` | where the dust in the lab's closed house comes from |
| `resolution.py <cell> <step> [confinement]` | the same strike at other cell sizes; strain where the matter is |
| `near.py` | 1 m cells seen from 25 m |
| `budget.py` | cells needed by 300 clouds over 3 km |
| `old_smoke.py [N2]` | ten minutes of one cloud in 8 m cells |
| `late_wind.py asis\|noconf\|neutral` | why the air never calms |
