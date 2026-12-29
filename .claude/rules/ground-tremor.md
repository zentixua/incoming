---
paths:
  - "mod/src/main/java/ua/zentix/incoming/nuclear/model/GroundTremor.java"
  - "mod/src/main/java/ua/zentix/incoming/client/nuclear/{GroundTremble,Pebble}.java"
---

# The ground before a nuclear wave

- One law, `GroundTremor`: the straight push (a burst on the ground only), then the wave's own, growing until the front. Strengths are measured ones (Jangle Sugar) by ∛W; what is `(est.)` is marked there.
  `GroundShock` is the law of charges of tonnes at tens of metres, never of kilotons.
- `GroundTremble` is the player's ground: jolt and tremble of the camera, trickles off eaves and ceilings, pebbles, drops on water. All read one tremor, the law's made `ground_tremor` times as strong once (a style's row; times never change); a new effect or
  the sound of the ground asks `now()`, never a distance. Pebbles hop where the ground's acceleration nears its weight: from 1.7 km at 15 kt, well seen at 1.
- A mine is no ray of the sky and 5 blocks of cover. The front's jolt (`CameraShake.tremor`) stays the strongest.
- An eye that gets no light of a ball has no veil before it (`NukeLight.reached`): the veil goes by the ball's place alone and shone through rock.
- No haze of the matter engine: a film off the ground (0.04 m² of extinction a m², three times the first guess) and threads in a mine were not seen in the game.
- Scenes: `nuke 15 ground near 1500 mine|yard` (skill `sandbox`); before a film `stance stand`, a flying player feels nothing.
