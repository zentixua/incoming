# The front of a nuclear wave at the player, before and after

Films from the running game (sandbox, burst on the ground, day, default style, standing player with a sword, 24 frames a second, drawn on the
processor). Never merge this branch: it only holds the proof of the pull request.

- `far-100kt-5500m-*`: 100 kt at 5.5 km, 1.3 psi; the front at 2.9-3.0 s of the film.
- `near-15kt-1000m-*`: 15 kt at 1 km, 6.3 psi; the front at 1.5 s.
- `*-half-second.jpg`: every frame from the last before the front to half a second after it; above the red line before, below it after.
- `track.py <clip> <second of the front>`: the shift of the view and of the hand, pixels, added up from frame to frame. It is wrong where dust
  covers the picture or a dust edge stands still on the screen.

The sound is the game's own of `main`, one take for each scene, laid under both films by the onset of the front: the processor draws slower than
real time, so sound and picture cannot be taken together.

## Second round

- `second-far-*`, `second-near-*`: build `d4a4501e`, with the concussion of the picture at 6 psi. The near film's dark edges stand still on the
  screen, so `track.py` finds no shift in it: judge it by eye.
- `dust-edge-turned.jpg`: the straight edge in the dust, one frozen moment, the view turned 30° to the left, straight on, 30° to the right: it moves
  against the turn, so it stands in the world.
- `land-jump-compared.jpg`: the far scene at -.08, +.25, +.5, +.63 and +.83 s of the front. Top: the build as it is; middle: the haze on surfaces switched off;
  bottom: `land-jump-cure.diff`, a trial that is not in the pull request.

## Third round (build `b546fc3d`)

- `third-far.mp4`: 100 kt at 5.5 km, .2 s before to 1.5 s after the front; `third-near.mp4`: 15 kt at 1 km, to 2.5 s. No sound.
- `third-blur-full-and-half.jpg`: the concussion at full strength on one standing picture at 2560x1600: made at full size (left) and at half (right).
