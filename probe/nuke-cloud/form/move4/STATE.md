# move4: where it stands
Program `q10.py` (made by `python3 mk4.py base.py r0.py && python3 mk5.py r0.py q10.py`; defaults are the chosen numbers, one set for all eight; run with RES=384). `q.sh`: cards bd-N, cases.
Done: K/ stills of the eight at 5..150 s of the 15 kt clock; near15/22/40.png; P/*.log ms a step (4060 Ti).
Mends, for all: scorched ground warms the dust and a bed of air (DG, HG: air stem), clean drops dry under the cap's base (DRY, BASE), the cap's growth does not swell the skirt (SK), lift is mixed in the cap (LM), heat uneven by big lobes (UNL), eddies and sharpening stronger while it rises (SUB 1, CONF 2, CV, CO).
Films: still camera; 1/8 s steps, pictures between two steps mixed from both (`between`). Ready in films/ (young, whole): 15 kt ground, 15 kt air, 1 Mt ground; sizes in sizes.txt. Left: s100g s1g (broke off, out of memory) s100a s1a s1000a. One film a card of 16 GB; two on 24 GB only just fit, so one is safer. About 15-27 min a film. Cards are down.
Left, in this folder (rent first: `bash rent.sh`, edit the nodes in it):
1. films: in films.sh keep only the tags that are missing, `bash films.sh`
2. `uv run --with pillow --with numpy python compare.py compare.mp4`; `python enc.py` (films/*-young.mp4, *-whole.mp4); `python big.py morning.png`; `python sizes.py` (table)
3. seeds: `. ./q.sh; JJ=q10.py MK=22,60,150 SUB=1 q 1 seeds "" "15:0:11 15:0:12 15:592:11 15:592:12"`
Known faults: 1 kt and 15 kt ground stem pales and thins in the middle after 100 s; 15 kt air stem parts from the cap again after 100 s; 1 Mt at 350 s is a thin disc.
15 кт, у земли                0.99  0.78 |  2.19  1.41 |  3.49  2.05 |  5.85  3.46 | glow gone 12 s
1 Мт, у земли                 3.20  3.20 |  5.99  4.58 |  9.77  6.25 | 14.84  9.77 | glow gone 42 s
15 кт, в воздухе, 590 м       1.58  0.83 |  2.77  1.42 |  4.05  2.17 |  6.37  3.24 | glow gone 13 s
