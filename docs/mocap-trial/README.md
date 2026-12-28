# Shielding the eyes: real motion capture

Cut from **100STYLE** (Ian Mason, Sebastian Starke, Taku Komura; https://doi.org/10.5281/zenodo.8127870), styles `ShieldedRight` and
`ShieldedLeft`, licence **CC BY 4.0** (https://creativecommons.org/licenses/by/4.0/). Changes: cut to the moments below, joints also given in the head's
space. Whoever ships anything derived from it names the authors, the source, the licence and that it was changed.

An actor raises one arm before the face, holds it there walking or standing, and lowers it. 60 frames a second, cm, Euler angles.
- `*_raise.bvh`: from 1 s before the wrist reaches the face to 6 s after (raise, then hold). The actor starts with the arms spread
  (calibration pose), so the first part of the way up from the hip has to be blended by us.
- `*_lower.bvh`: the last 2 s of the hold and the way down (about .2-.4 s, back to the calibration pose).
- `*_headspace.json`: elbow, wrist and fingertip seen from the head: origin the middle of the head, x to the person's LEFT, y up along the head,
  z ahead, cm. The head is bowed 20-40 degrees while the arm is up: turn that back when the view does not bow.
- Takes: `ID` stands still, `FW` walks, `BW` backs away, `SW`/`SR` sideways, `FR`/`BR` run, `TR1` changes between them. Right arm 8 takes, left arm 7.
- `trim.py`, `b.py`: how they were cut and a small BVH reader.
