# Mark T2: is the outcome lawful?

This replaces row T2 of section 6 of the exam. It names no candidate and was written without seeing one. Everything is in-game blocks. PROVEN: the source was opened (the abstract only, where said).
EXCERPT: a search result quoted it, the source would not open. REASONED: argument. GUESS: a number chosen here.

## 1. Verdict on the old mark

- **Threads, shuffle, speed of the server, order of building, moves of whole chunks: identical.** Right, kept. Moves by 1 and 16 blocks were allowed 1 %: too lax, now identical.
- **Turns and mirrors, 1 % of the lost blocks:** right, kept, with a floor for small losses.
- **Half the step, 3 % of the lost blocks, one tower, one charge: measures the wrong thing.** It is a lottery. A lawful building that falls whole at 4.00 kg, or at 4.04 kg with half the step, fails it by 100 %
  if the charge tried is 4.02 and passes with 0 % at every other. A solver that jumps about passes if the one charge is lucky. It is too strict for a sharp law and too lax for a jagged one.
- **Missing:** no scene without a blast, no monotony, no proportion, no check that anything falls at all, and no difference between "sharp" and "does not converge".

The number 3 % stays; its unit changes, from blocks at one charge to **per cent of the cause over a sweep**. This is no pardon. Put into the formulas of section 4, the table already published for the
foundation (`probe/laws-one/house/results/edge.txt`, counted by blocks, not by regions, K from the counts) gives e = 9 to 39 % against a line of 3 %, and T = 17 to 37 against a line of 2. Its T takes the worse of
+1 % and −1 %, so the true T is between half of that and all of it. "A house near its limit is sharp" does not explain this: a law that is only sharp has T = 1, whatever its sharpness.

## 2. What is known

**How much do identical real specimens differ in the load at failure?**

| What | Number | Label |
|---|---|---|
| Brick walls in plane, same mason, units and mortar; 2 to 4 a set ([Gooch and others, table 9](https://researchonline.jcu.edu.au/87635/)) | CoV of peak load 2.9 % bending, 5.0 % sliding, 9.9 % diagonal cracks; crushing 2.0 % (two walls) | PROVEN |
| 18 full-size brick veneer walls, pushed out of plane ([Muhit and others](https://opus.lib.uts.edu.au/handle/10453/169545), abstract) | CoV of peak load 10 % inward, 19 % outward | PROVEN |
| The bond of one joint in bending, in the laboratory ([review in a bond wrench paper](https://link.springer.com/content/pdf/10.1617/s11527-023-02144-6.pdf)) | CoV 15 to 50 % | PROVEN |
| Three or five equal timber boxes on one shaking table ([AIJ 2021](https://www.jstage.jst.go.jp/article/aijs/86/785/86_1074/_article/-char/en), abstract) | movement differs by 7 % below the greatest load, **by 28 % where the greatest load is or is not passed** | PROVEN |
| Small wood wall frames | CoV of the change of peak load 12 %, of the movement after the peak 24 % | EXCERPT |
| Well-controlled blasts, same charge and distance ([Rigby and others](https://eprints.whiterose.ac.uk/81237/)) | pressure and impulse within ±6 to 8 % of the mean; others report much more | PROVEN |

**How well do people and solvers agree?** Blind predictions of the acceleration at which two masonry houses collapse: CoV 63 % and 39 %; 31 % among those with the right mechanism; the stone house predicted from 0.22
to 2.50 g, measured 1.07 g ([Mendes and others](https://infoscience.epfl.ch/record/221625), PROVEN). One crash model of a car run again on a parallel machine: nodes up to 14 cm apart, blamed mainly on
bifurcations (Thole and Mei 2003, EXCERPT). Whether a rocking block overturns depends "very sensitively" on the forcing, with fractal borders, so that the authors doubt repeatability
([Fielder and others](https://scholars.duke.edu/publication/680679), abstract, PROVEN). Yet the *distribution* over many shakings was predicted decently by several of 13 teams, where single motions are held unpredictable
([rocking contest](https://research-collection.ethz.ch/handle/20.500.11850/491979), abstract, PROVEN).

**Not found:** a test in which equal buildings were blown up and the lost pieces counted; a published figure for how the time step moves a count of fallen pieces. What follows on counts is therefore REASONED.

**What this implies.** Take 10 % as the ordinary scatter of the load at failure. A slow pressure grows with the charge, so that is 10 % of charge; a short blow's energy grows as charge^4/3, so it is some 7 to 8 %.
A real house whose limit is nominally 4 kg fails somewhere between about 3.6 and 4.4 kg in two cases of three. Inside that band the same charge leaves one house standing and fells its twin: the count has two
humps (few, or most), and its mean describes neither. Outside the band it is steady. So reality is sharp in the single case and smooth over many, and **the position of the limit is the only thing worth a tight line**.
A solver whose step moves the limit by a third of nature's scatter adds 5 % to that scatter (√(1 + 1/9)) and cannot be told from nature: hence 3 % of charge.

## 3. What a player can notice

| Can | Cannot |
|---|---|
| it stands or it falls; which corner or storey went; a hole, a part, half, all | the exact edge; whether 40 or 47 fell |
| the same world loaded twice, or two players seeing two ruins | which step the solver took: it is the same in every game of one version |
| his mirrored twin towers, one charge between them, falling differently | a shift of a limit by 3 % (TNT comes in whole blocks: from 4 to 5 is 25 %) |
| two TNT doing less than one | one charge among twenty that does 5 % less |
| a house that is untouchable, then gone, with nothing between, at every house | that one slender tower does so: real ones do |
| after an update his known trap or demolition works otherwise | that an old ruin was worked out by an older version, if it stays as it is |

The step matters to a player in two ways only: it decides what a version change does to him, and it tells whether there is a law at all. Without a limit, strengths tuned at one step mean nothing at another (H1).
Therefore **the step is a constant of the version: never chosen by load, distance, size of the building or settings.** A server that coarsens the step when it is late fails X2, whatever this trial says.

## 4. The procedure

**Words.** *Lost*: a block of the building that is not in its place when all rests (at most 120 s of game time; not at rest then: the run failed). N: blocks of the building. *Region*: a cube of 4 × 4 × 4 in the
building's own frame, counted from its lowest corner and carried along when it is moved or turned. *Step*: every number that buys only accuracy, in front, air and solid (time step, rounds, tolerance, cell), all refined
together; what cannot be refined is named, and that is a flaw. A material's number (strength, how far a joint stretches) is not one; if its value is tied to the step, that is fatal.

**Scenes.** Four buildings by somebody other than the solver's author: a wooden and a brick house of two storeys, a stone tower, concrete flats of at least four storeys and 2000 blocks; at least one without any
symmetry. The table of strengths is frozen before.
- *Blast, 16:* each building with four places of the charge: middle of the ground floor, at an inner wall, an upper floor, outside 2 to 4 m from a wall. The exact block is drawn.
- *No blast, 8:* each building (a) with a third of its ground-floor wall mined away in a row, strength of everything × 0.5 to 2; (b) whole, shaken sideways for 10 s by one recorded earthquake, peak 0.1 to 0.6 g (now 0.1 to 3 g, see the note).
- *Mined on, 4:* each building, the same row of wall mined in 12 nested lengths, strength × 1.

**Note, 1 January 2027, written before the draw it is used in** (the fourth judge asked for it so). A shake of 0.1 to 0.6 g does not reach the limit of three of the four buildings, so those rows could not say anything about the step, and F7 failed for that and not for the
solver. The sweep now goes from 0.1 to 3 g, δ = ln 30 / 12, so that every limit lies inside it. This makes nothing easier: rows that were "dead" are now judged by F3 to F5. That houses stand too strong a shake is a fault of the strengths, told in the foundation, and no business of this mark.
No other line, number or scene is changed.

**Sweeps.** Blast: 20 charges q_i = 19^((i + u) / 20) kg, i = 0 … 19, gaps of 16 %. No blast: 12 values in equal ratios, shifted by u in the same way. u in [0, 1) and the places are drawn for each scene **after the solver is frozen**, from a
number nobody chose (the hash of the frozen commit). δ is the gap in the logarithm of the cause: ln 19 / 20, ln 4 / 12, ln 6 / 12.

**Formulas.** a_r(i, h) is the number of blocks lost in region r at cause i with step h.
- Distance of two runs: `D = Σ_r |a_r − b_r|`, where a region that differs by **fewer than 3** counts 0. So 3 lost against 4 is no difference, and 3 against 40 is one.
- Size of the scene: `K = Σ_r (max_i a_r(i, 1) − min_i a_r(i, 1))`. It is the denominator, and never the loss of one run: a small loss cannot blow up a percentage. A scene is **live** if K ≥ max(40, N/20).
- Effect of the step, in per cent of the cause: `e(h, k) = δ · Σ_i D(run(i, h), run(i, k)) / K`; the mean over the live scenes.
- Roughness in the cause: `T = δ · Σ_i ½ [D(x_i, 1.01 x_i) + D(x_i, 0.99 x_i)] / (0.01 K)` at step 1; the mean over the live scenes.
- Greatest step back: `B = max_{i<j} (n_i − n_j)`, n all blocks lost, causes in order of harm (more charge, less strength, more wall mined).
- Greatest single gap: `P = max_i D(x_i, x_{i+1}) / K`.

**Why these two tell sharp from broken** (REASONED; tried on made-up curves, 16 scenes of 20 charges, 1000 times). If more charge only ever adds lost blocks, each block has one charge at which it goes, and moving the whole
sweep by 1 % changes exactly 1 % of K in the mean, whether the building crumbles or falls at one blow: **T = 1** (scatter of the estimate ±0.43). T above 1 counts blocks that go, come back and go again; at T = 3 that is every
block once. And a solver that only shifts all limits by 2 % has e = 2 %. So:

| T | e(1, ½) | e(½, ¼) | It is |
|---|---|---|---|
| ≤ 2 | small | smaller | lawful; single charges near a limit may still differ by half a house, and that is no fault |
| ≤ 2 | large | about half of it | a lawful solver with too coarse a step: refine, then sit again |
| ≤ 2 | large | not smaller | each step is lawful but there is no common limit: a material hangs on the step (H1) |
| > 2 | large | not smaller | no convergence: the answer is noise of the solver, fixed by the version |
| > 2 | small | small | converged, but the law itself is jagged: a fault of the law, not of the step |

If T fails, take T again at step ¼ on the four worst scenes: falling towards 1, the solver is at fault; staying, the law.

## 5. Pass lines

**Fatal**

| | Line | From |
|---|---|---|
| F1 | **Identical**, block for block, and the same pieces at the same places: 1, 2, 4, 8 workers; input shuffled twice; 7 and 20 ticks a second; order of building (3 for each scene, 10 for the tower); moved by 1, 16 and 10⁷ blocks. Done **at the charge beside the scene's largest jump**, where rounding shows | no cause differs; H3, H10, X2 |
| F2 | The three other turns and the four mirrors, at three charges a scene (both sides of the largest jump, one drawn): in **every** run blocks that differ ≤ max(2, 1 % of those lost in either). If strengths hold chance, each block takes its draw along | the grid turns onto itself: only rounding or a hidden direction can differ. 1 % is the old mark, 2 a GUESS |
| F3 | Step: e(1, ½) ≤ **3 %** and e(½, ¼) ≤ **2 %**, in the blast scenes and in the scenes without blast, each group by itself; no building over 6 % | a third of nature's 10 %; the second line and 6 % GUESS |
| F4 | Convergence: e(½, ¼) < e(1, ½), unless both are ≤ 1 % | what "converges" means |
| F5 | Roughness: T ≤ **3** in the blast scenes and in those with changed strength | at 3 the average block has come back once |
| F6 | Monotony: in at most 2 of the 24 rows (16 blast, 4 strength, 4 mined on) is B > max(20 blocks, 10 % of n_i), and in none B > max(20 blocks, 25 % of n_i) | a charge that opens a wall vents itself, so a little less is lawful; numbers GUESS |
| F7 | The trial says something: at least 12 of 16 blast scenes live, at least two for each building; at least 6 of the 8 without blast | a solver in which nothing, or always everything, falls would pass all the rest |

F3: if e(1, ½) lies between 3 and 4 %, and only then, one more sweep with u + ½ is run, and the mean of both must be ≤ 3 %. On the made-up curves one sweep passes a true shift of 1 % in 99 of 100 trials, of 2 % in 87, of 5 % in 5.

**A flaw, with a date and an owner**
- 2 < T ≤ 3.
- Proportion: the median of P over the live blast scenes > 0.6: more than half of the buildings go at one blow within 16 % of charge. For a single slender tower that is real.
- Shaking: steps back and T are written down, not judged. Rocking is not monotone in nature either (section 2).

**To be told to the players, in the guide and not only here**
1. "A building near its limit can stand or fall by a hundredth of the charge. The same event in the same world always gives the same ruin, on every machine."
2. The share of single runs *noticeably different* at half the step, beside the same share for 1 % of charge. Noticeably: totals differ by more than 20 blocks and by more than a quarter of the larger, or in one quarter
   of one storey more than half of its blocks, and at least 20, have another fate (GUESS; to be set by pairs of pictures shown to strangers, where three of four say "another ruin"). A first share much above the second means
   that F3 was passed by luck: look again.
3. "An update may change what the next blast does; it never changes a ruin that stands." Each release that touches a law or a strength runs the blast sweep at step 1 against the release before; more than 5 % of
   the runs noticeably different (GUESS) goes into its notes. A step is changed like a strength: on purpose, with a note.

## 6. Cost

| Part | Building-runs (half the step counts 2, a quarter 4) |
|---|---|
| Blast: 16 scenes × 20 charges × (1 + 2 + 4) | 2240 |
| Blast, ±1 % of charge: 16 × 20 × 2 | 640 |
| Turns and mirrors: 16 × 3 × 7 | 336 |
| Identity: 16 × (3 workers + 2 shuffles + 1 speed + 3 moves + 2 orders), 8 more orders for the tower | 184 |
| No blast: 8 × 12 × 7, and ±1 % of strength or shaking 8 × 12 × 2 | 864 |
| Mined on: 4 × 12 | 48 |
| No blast, identity: 8 × (1 worker, 1 shuffle, 1 move, 3 turns or mirrors) | 48 |
| **Together** | **4360; at 2 s on 4 threads 36 minutes** |

The second sweep of F3 (960 more) and the look at T with a quarter of the step come only when called for. If the clock runs out the trial is not over: a part left out is a part failed (X11). One scene of each building
is also run on a second machine with another processor and another Java, and must be identical; this stands outside the 36 minutes.

## 7. What it does not show

- **That the ruin is right.** A lawful solver can be wrong in every building. That needs known real buildings, a second solver (T9) and the eye.
- That the strengths are good, or that the limit lies where a real one would: only that it does not wander.
- Anything between the sweeps: 16 places, one shaking, four buildings. A shape nobody tried may be jagged.
- Fairness of the regions: a change that stays under 3 blocks in every cube of 4 is not seen. The plain number of blocks with another fate is printed beside D for this reason.
- The way down: two runs may end alike and fall differently; F1 covers it, F3 does not.
- Many blasts on one building, chains, cities, fire, unloaded land, a stop in the middle (T1, T3, T5 and others).
- That 3 % is invisible: this is reasoned from tests of walls, not asked of players, and no count of pieces from equal real buildings was found to hold against it.
