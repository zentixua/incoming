# Hard scenes for smoke, dust and haze

What the picture of smoke, dust and haze is judged by. Flat grass from one camera hides most faults; these scenes put
the matter against walls, openings, pits, distance, night and numbers. `scenes.json` holds each scene: what to look for
(`asks`), setup, effect, cameras and frame seconds. Every run plays the same strikes with the same seeds in the same air, so
two branches are compared frame by frame.

```sh
tools/sandbox.sh start --wait                          # in the tree under test (cloud: client-runs skill, sandbox.md)
uv run tools/matter_scenes/run.py --list
uv run tools/matter_scenes/run.py mybranch --core      # the short set; without --core every light view
uv run tools/matter_scenes/run.py mybranch --only pit,street/along
uv run tools/matter_scenes/run.py mybranch --only inside/downwind --clip 0 10 20   # film of one view
uv run tools/matter_scenes/run.py --compare main mybranch     # a row per label, one sheet per view
```

Output: `mod/run/matter_scenes/<label>/`. In the cloud (Mesa on 4 CPUs) a view takes about four minutes; run it in the background
and look at the sheets as they appear. To compare trees, copy a label folder from the other tree's
`mod/run/matter_scenes/`.

Two versions side by side, as film (needs ffmpeg; frames at their exact second, so a slow machine loses none):

```sh
uv run tools/matter_scenes/versus.py                          # every clip of clips.json: 3.15.2 | this tree, 1920x1080 a side, 30 frames/s
uv run tools/matter_scenes/versus.py --only street --again
uv run tools/matter_scenes/versus.py --cpu --size 640x360 --fps 6 --to 3 --only water    # a trial without a GPU
```

It builds the old version in a worktree of its own (`mod/run/versus/tree-v3.15.2`), lays this tree's sandbox over it and films both on the GPU under the
lease; the clips are `mod/run/versus/<clip>.mp4`. Cut short, the next run goes on where it stopped.

- **Judging.** Put the sheet beside footage of the same kind of event, not beside an earlier version. Stills show shape,
  colour, seams and what the walls do; flicker, crawl and abrupt appearance need `--clip` and
  `tools/clip_metrics.py`.
- **What repeats.** Two runs of one tree give the same picture from about 2 s on; before that a frame may come 0.1–0.2 s
  late (its real second is on the sheet) and the fireball looks different. Vanilla's sky clouds never repeat.
- **Nuclear scenes** (`heavy`) load the server for good: play one view per sandbox start, by name, with `INCOMING_SOFT_HEAP=4g` in the
  cloud.
- **Not here:** frame cost (`tools/stand/` on a real GPU; software rendering says nothing about it), views under a shader
  pack (sandbox `start shaders`, real GPU) and burning substations (the client scenario).
- A new scene must ask something no other scene asks, and its camera must keep the thing asked about in frame for all
  its seconds.
