---
paths:
  - "mod/matter/src/main/java/**"
  - "mod/src/main/java/ua/zentix/incoming/client/matter/**"
  - "mod/src/main/java/ua/zentix/incoming/client/ClientStall.java"
  - "mod/src/test/java/ua/zentix/matter/**"
  - "mod/src/test/java/ua/zentix/incoming/client/matter/**"
---

# Time of matter: its clock and what a frame may take

The engine: `matter.md`. Lab: skill `smoke-lab`.

## Time
- A step is 0.05 s, 0.1 s where nothing young bursts (`Event.steady`: a fire's breath) nor blows under a roof (`rushes`), or what bursts is far off (`Matter.calm`: by the cells the setting gives it at that distance, 8 m and wider, in a room too, whatever the zoom; `-Dmatter.calm=0`: never; one step serves all smoke, so a strike by the eye has short ones for all), shared out over the frames (`begin`, `work`). The picture lies between the last two
  solutions (`Pairs`, halves of the volumes in z), so nothing seen jumps when a new one comes. The drawn lumps belong to
  parcels of the gas (`parcel.glsl`) and no clock ever begins one again: whatever is renewed, however smoothly, is seen as smoke worked out anew (`picture.md`; check: `run.sh fire … scene=vent`, `beat.py`).
- An event ages by the air's clock (`BlastTime`), or by its own (`Event.clock`: a detonation's motion age M). Nuclear fires burn by the strike
  clock S but give their smoke per second of M (`Event.emitting`, `Release.of(…, real)`): released by S alone, a fast day floods the sky. A step is solved up to 0.05 s before its time, and a clock like S
  knows nothing past the present: `Matter.ahead` goes on at its last pace, or nothing is given. `Event.given` is the age
  up to which its matter was given: nothing is lost or given twice. A wave is steered to the
  same age (`engine.wave(handle, until, dt)`).
  Where the air's clock and a great burst's own part (a client that stood still: `ClientStall` moves the first at once, the second comes up slowly), the engine's time is the burst's (`Matter.apart`; `run.sh clocks`).
- A step is cut into parts by the fastest gas against its cells. In a great burst's air the few smallest cells, round an eye or in a room, do not set that for all: no more parts than levels with steps of their own would cost (`MatterEngine.shared`), but for some seconds after a source threw hard in small cells. Check: `run.sh mushroom … quarter= hearths= tally=`.
- A step takes `MatterEngine.MOST` sources. In a raid the strikes it has no place for wait with their `given` where it was and go first in the next
  one (`Matter.fits`); parts of a source the step cannot give are `owed` (`MatterEngine.share`): matter comes later, it is never lost (`MatterRaidTest`).
- Smoke is as old as the clock says at any frame rate (`PairsTest`): a late step is as long as the time it owes (`Matter.longer`), and, unseen and for a while after a hidden time or a gap, until something bursts in sight (`After`), as long as it takes where ordinary ones bring less, by the card or the thread, in cells as wide as the wind needs (`slips`, `covers`). Never so in other play in sight: a near great burst had a flat haze for its streaks. There a slow card's time is let go (`letGo`): after such a burst some .7 s for good on a quick card too, on an RTX 3050 none in a raid (`run.sh slow … weighs=1`). Time is never made up in sight: where a client only ticks the matter goes on in its ticks (`Matter.Hidden`; who draws says `drawn`). A leap of the
  clock (`ClientStall`, a counted jump) is crossed unseen in `strides`, a few long steps, so every law must hold for a step of any length: as many a frame as the card does in `Load.FULL` ms by its own fences, the picture standing meanwhile; a card that would need over a second for them takes fewer (`fewer`), none over 6 s, or smoke is made (after a burst in sight less than 10 s ago all of them, for 3 s at most); cells too fine for a step over .4 s go before it too (`widen`; `run.sh slow … bursts=.15`); past their reach (`Matter.parts`) all begins anew. The picture never goes on from what it showed before a gap or a hidden time (`before`): the solver waits for it. Check: `run.sh gap`, on a weak card `run.sh slow`.
- What is known to come is prepared by the same works that prepare every step, never in a state of its own that asks for an empty sky: a step (with no matter in the air, a tick) goes through what the
  events of `Matter.expect(events, in)` give in their first half second, makes the bricks not there yet and keeps the rest (`MatterEngine.look`, `LOOKS` ms). Another place or
  burst is asked for from the next step on; what is asked for no more goes as any empty brick does. The cells grow for it before the flash. While steps go on a brick costs the card
  in each, so it begins as long before as the work takes, measured (`leads`). A burst nobody knew of does it all in its own steps. Check: `run.sh foretold`.
- `Matter.again` starts anew at the present ages: a counted jump past that reach (`CountedJump` → `MatterGame.jump`). There and after Effects OFF live detonations are read
  again from `ClientNuclear`; a wave past its end comes back as `GroundWave.left`.
- A joiner's past (`Matter.PAST`: of 600 s at most, no older cloud comes back) runs unseen, then is shown at once, or fades in where it took 3 s or longer (`atOnce`) or where something of its user's stands in for it (`Event.relieves`, asked by `Event.seen`: the nuclear ball, `NukeBall.left`; with no ball left the loading screen waits up to 3 s, `Arrival`; check: `mp_scenario.sh burst <s>`). Where that is looked for and nothing stands there, a past of over 1 s is shown as it goes (`opens`). It begins again only for an event that should have given matter before it (`missed`), never by an event's age alone: walls that a great burst breaks later go by its clock. While a cloud is young (`Matter.YOUNG`) in the steps and cells of a live client, for a rise on
  cells of 2 m ends 18 % higher; the rest on coarse cells. These frames do not count for the size of the cells (`MatterCost`). One young strike makes the
  whole step fine. Fine steps go on only while they run `PACE` times faster than the clock (`keepsUp`), and its frames take as many steps as `Load` lets them (at 250 ms `GpuWatch` coarsens the matter): a card that cannot catch up gets the coarse past,
  and one that is `hopeless` even so lets it go and gives only what is left of the events. The live height depends on the eye's distance (300 m against 90: 6 % at 15 s); the first matter waits up to `PATIENCE` for the chunks.
- Every random choice comes from the event's seed: clients agree without messages.

## Time of a frame
- No frame may be made about 8 ms longer (`docs/design/matter-engine.md`, section 8). The thread's own work is measured here: `JAVA_TOOL_OPTIONS=-Dmatter.calls=true tools/sandbox.sh start --size 320x180`,
  then `columns`, `estimate`, `waves`, `records`, `sky` of the `CALLS of` lines (the names of the card's work are the CPU renderer's time). A new engine takes some frames (`Matter.Start`,
  its memory four volumes a frame by `MatterEngine.stock`; one made afresh in an unseen past does not wait, or that past is judged again each frame). What prepares a step (bricks, waves, blocks, records)
  runs in pieces by a clock (`Matter.SLICE`, `MatterEngine.enough`) and goes on in the next frame. Until all is there nothing of the step is on the card: a new brick's cells wait in `Brick.cells`
  while another is still shown from its slot. The matter is the same to the last bit (`StrikeLab pieces`). New work of a step asks `enough()` too.
  An unseen past has no clock: it would never catch up; frames over 0.05 s take whole steps, two due as one, prepared by a clock too (`through`). `behind=` in the log: how far it lags, s; long over 0.1: too much work.
  A great burst's first matter goes by time, not frames (`Matter.blind`, `volumes`; logged).
  Surfaces are kept between frames, longer for wide cells (`GameBlocks.columns`), distant ones until their chunk changes. Code first run as a strike lands is 20 to 100 times slower:
  it belongs into `MatterWarm`, a small unseen engine.
- `Card.able` is the one answer whether programs that compute may be given to this driver (OpenGL 4.3, and not nouveau): smoke, `Flames` and `Sweep` ask it before they compile any.
- A driver finishes a program at its first run and holds the frame for it. Every dispatch goes through `MatterGl.run`; in the rehearsal it lets `Firsts.FEW` new programs a frame, without a world (`MatterWarm.NOWHERE`: from the menu on, and on in the world until all have run), and the first
  event waits for the rest (`MatterWarm.waits`: then 25 ms of each frame are its own), so a new program needs a run in the rehearsal: the log line `rehearsal over` names what never ran, and the longest frame. The programs that lay
  the cloud on the frame run there too (`MatterLay`), and a view's pictures are made ahead (`MatterDraw.stock`). A `long frame` line of `CALLS` ends with its causes: `first:` what was made or run for the first
  time, and `frames the card had to do A -> B`: a drop means the thread waited for the card's queue, whatever part it was in.
- What a step asks of the blocks for every event (`Matter.walls`, `GameBlocks.open`) is remembered for a while: rays for a raid's hundreds at every step held the frame.
- Frame cost is judged on a real card (`rigs.md`), never by the CPU renderer.
