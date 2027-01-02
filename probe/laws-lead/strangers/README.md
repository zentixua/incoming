# Three mods by a stranger: ideas 18, 8, 21 (seed 20270101)
Read: the interface, section 5, the Core and Scenes parts named in the task. Output: `out.txt`.
Run: `EXTRA="<absolute paths of the three .java>" sh ../../laws-one/core/run.sh HydraulicPress | WhisperGallery | BlockCannon`.
(a) the language cannot say it; (b) it can, the rough core does not act on it; (c) my fault.

| Idea | Verdict | By the laws | By the mod itself |
|---|---|---|---|
| 8 hydraulic press | works partly | pumped gas gives one pressure in both cylinders; the piece breaks at its own strength (stone 40 kPa, iron 300) | platen's force = pressure x 9 blocks, given as `push` |
| 21 block cannon | works partly | powder throws a crate 5 to 8 m; 6 kg bursts the iron barrel, 2 kg a plank one; the wall falls in the player's name | the ball's blow on the wall |
| 18 whisper gallery | cannot be said | nothing useful: the far focus hears 0.8 to 1.3 x the middle of the hall | all of it: own rays over `read().text("matter")`, 52 % at the focus, 21 % in the middle, 9 % behind a screen |

## 8 Hydraulic press
- Wanted: "this lid slides in its frame and presses what is on it". Said `times("pull", 0).times("shear", 0).sticks()`. 1242 kN under a 690 kN platen: nothing moved,
  nothing broke, no news. **(b)** With "bears" x 0.05 the lid flew off in pieces and the glass stayed whole.
- Wanted: "this closed vessel is full of water, press it". `put("water")` throws in the core **(b)**, and "standing water's by its depth" knows no water under a piston **(a)**. I used gas.
- Wanted: "these nine blocks, not the one above". A ball of 1.5 takes the piece too; I made nine rules **(a)**, a box is foreseen.
- "load" is always NaN **(b)**, so no gauge on the piece; "pressure" served as the gauge.
- My fault **(c)**: first I pumped too little to lift 9 blocks of iron.
- Unclear: "Amounts are for each second": that a steady push of N·s each second is a force in N I worked out myself. A plain "N" there would do.

## 21 Cannon of blocks
- Wanted: "what flies breaks what it meets, by weight and speed". A stone pushed with 960 kN·s (400 m/s) bounced off planks, and off glass in a trial not in `out.txt`. **(b)** if the contract means it, but no comment says so:
  "What is loose flies, what is joined bears it" ends at the flight.
- Instead I gave the wall the same N·s, said ahead by the flight time. `in` is good for this. Five blocks fell for 3, 24, 30 and 240 kN·s alike, none for 0.3: a threshold, no measure of the blow.
- Wanted: "where is my ball, how fast, tell me when it hits". A flying piece has no id, no reading and no news until "laid" **(a)**. So the powder's speed is unknown to the mod, and my blow is not
  joined to the powder: in those shots the mod pushes the ball and no powder burns.
- Wanted: "how heavy is this block". `Reading` has "matter" but no kg or density **(a)**; I wrote 2400 and 300 by hand.
- A stone ball jams: torn loose 17 times and laid again in the same cell **(b)**; a crate leaves.
- Powder lying in the breech until lit: I put "tnt", which goes off as it is put. A substance of my own that becomes it is data, and I did not get it to shoot; (b) or (c), not known.

## 18 Whisper gallery
- Wanted: "a voice of this loudness is here; how loud is it there?" There is no word for sound in gifts, readings or news **(a)**.
- Nearest: a breath of heat, "At once it is a blast". The core's air answers 1e-5 J with 0.04 to 0.15 Pa, thousands of times too much, as noise **(b)**; its cells in the open are so coarse that the middle and 6 m on read the same.
- `read` gives "the last finished step"; sound crosses 17 m in a tick, so peaks fall between: at 1e6 J `read` saw 228 Pa where "struck" told 2060. Wanted: "the highest since I last asked" **(a)**.
- "struck" does tell a peak, but the comment names neither what strikes nor from what size on. It was silent at 1e4 J.

## What would have to change in the interface
- Signatures: **0 lines**. Everything missing is a new word or method: "sound", a peak, "kg", news or an id for a flying piece, closed water, a box.
- Comments to reword, **3 lines**: `Gift.push` (does what flies break what it meets; steady push = N), `Gift.steady` (the same unit), `Laws.hear` ("struck": by what, from what size).
- Liked: causes carried the player through by themselves; `change` on a steady push made the ram one line; `in` timed the blow.
