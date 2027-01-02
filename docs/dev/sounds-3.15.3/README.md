# Sounds replaced in 3.15.3

Each pair is the game's own file decoded to 16-bit WAV: `_before` as in 3.15.2, `_after` as in 3.15.3. Loudness is the same within
0.1 LUFS, so compare them at one volume.

| Files | Sound in the game |
|---|---|
| `sam_launch_3`, `sam_launch_4`, `sam_launch_5` | air defense missile launch, variants 3–5 of 5 |
| `sam_engine` | air defense missile motor, a loop |
| `rocket_launch_4` | Grad rocket leaving its tube, variant 4 of 4 |

The recordings behind them: [sound credits](../../../SOUND-CREDITS.md); seconds used: `SAM_LAUNCHES` and `rocket()` in
[`build_sounds.py`](../../../tools/build_sounds.py).
