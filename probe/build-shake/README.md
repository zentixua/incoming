# The exam's 35 scenes of wind, shakes and standing pressure

`exam-scenes.patch` goes on `build-exam`'s branch (made on cb30b0b86): `git apply probe/build-shake/exam-scenes.patch`, then `python3 tools/exam.py run stirs --way new`. `stirs.md`: what came of each.
`Json.java` makes `exam/stirs.json` from the real cases and their bands (`Real.java` of #1699, in `mod/laws/src/law/test`); it is compiled beside the tests of `mod/laws`.
Pressure that lasts is said as a push for a time on each face; what lasts under a tick lasts a tick (the two waves of 0.05 s press twice as long as they should).
