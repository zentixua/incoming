## Playback
Frames: `pb/frames/{wave,spot,far}_pair.jpg` (left 3.14.0 replay, right fix replay), videos in
`pb/out-{before,after}/<shot>/*/video.mkv`, verdicts in `report.jsonl`.
- Wave at the first spot (+18…+22 s) and Artem's spot (+120…+124 s): the same picture in run-2's and run-a's
  replays (`wave_pair.jpg`, `spot_pair.jpg`); only the random white smoke puffs move between runs.
- Far shot from 1.7 km (+140 s): the same Voxy far ruins under the dust. 3.14.0 shows a dark billowing cloud at the
  base that the fix's replay lacks. To find where that comes from, run-2's own recording was played with three jars:
  3.14.0 (cloud), `main` at this branch's base 55b70b73d without this fix (no cloud), and this branch (no cloud), in
  `far_three.jpg`. So the cloud difference comes from client changes on `main` after 3.14.0 (#815 bounds the client
  tick during a nuclear front), not from this fix or from the recorded data. The lead may want the hotfix-pall/#815
  owners to look at it: in a replay, a dark ground cloud seen in 3.14.0 is gone.
- The new jar reads a 3.14.0 replay (old `voxy_chunk` through `VoxyChunkRaw`): no decode error in any playback; every
  shot passed replayscan's frame checks (`report.jsonl`).

## Review

## Take parameters (pb.sh, replayscan film)
- Replay: the 3.14.0 repro recording (run-2): 300 kt ground burst at 2475 73 -14, Zearth golden copy, recorded on a live server, Flashback quicksave.
- Client: full pack (Artem's instance copy), Photon high, nuke_dust_quality MEDIUM, 1600x1000 window, frames 1280x800 at 10 fps, 12 GB ZGC.
- "far" shot: fixed camera eye 900 400 -700, aim at ground zero 2475 73 -14, fov 50, ticks det+2800..det+2860 (+140..+143 s), warm 200 ticks, Voxy far terrain on.
- far_three.jpg: left 3.14.0 jar, middle main at 55b70b73d (with #815, without #814), right #814's branch.

## Lead's read of the frame
The 3.14.0 "dark cloud" at the base has hard straight edges and a rectangular outline (left third, lower half): it looks like the
survey's "blocky dust tiles" defect (hard-edged squares in the haze), not a billowing cloud. Its absence on main may be a fix, not
a loss. The bisect decides; live play checked separately.
