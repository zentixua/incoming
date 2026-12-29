# The B-2's roll after the drop, before and after (PR #1361)

Sandbox, `inbound bunker 600`, 30 frames a second at exact game time, drop about 1 s into the clip. Left before (main 5ca5c5c), right after.
`near`: the eye flies along with the aircraft; `side`: a fixed eye at 158 blocks; `below`: a fixed eye on the ground.
`trace/`: bank as drawn and on the server, tick by tick (`diag flown=1`).

`doors-near`, `doors-under`: the bay doors and the body near the camera, before (ccfba4c) left, after (e784853) right; the eye flies along. Doors open just before
the drop and close a second after it.

`edge-fog-180`: a still camera 180 blocks aside, 12 chunks of render distance, under `packs/HazePack` (a shadow map, haze by Photon's edge fog formula): before
(e784853) left, after (cbc222f) right. `packs/MarkPack` paints magenta what its entity program draws.

`crossfade-120`: 120 blocks aside, flying along, under `packs/MarkPack`: the entity is painted magenta, the far view's tile lies over it by its share. Before
(cbc222f) left, after (7321eac) right.
