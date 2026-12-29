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
