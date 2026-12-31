---
paths:
  - "mod/effects/src/destruction/java/ua/zentix/destruction/client/{Drawn,GameSections,FallsShown}.java"
  - "mod/effects/src/destruction/java/ua/zentix/destruction/client/sodium/**"
---

# A piece and its hole are drawn in one frame (`client/Drawn`)

- The blocks go at once, their picture later: the game builds a changed section anew on other threads, a frame or two late, on a slow processor many. Till then the old wall is on the screen.
- So all that let go in one tick is drawn whole where it stood, a hair nearer to the eye, until the last section it touched is on the card (one second at most), then catches up in as long as it waited. A wait
  under 50 ms adds nothing. Never piece by piece: halves of a tower pass through each other.
- A block that comes to rest keeps its body until its section is drawn with it.
- Whose build is drawn: `GameSections` for the game's renderer, `client/sodium` for Sodium (`SodiumHooks`: applied only with a Sodium that has all it reads, else nothing waits). A section out of sight is not waited for, it is not built until seen.
- How long the waits are: `LAB_LIVE=true tools/parts_shots.sh cut 1,8`. A paced scene and a film (`Film.catchUp`) hide them.
