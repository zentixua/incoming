# flipbook 6ca5e7a56: FAIL (gate passes; the frame check finds hard-edged cards)

The takes were filmed by `tools/raid_rig.py run --root smoke-rig flipbook 6ca5e7a56 --town volcano --view angle-2`
with no extra properties. The raid had 150 orders. The close-ups used `smoke-rig/close-{land,launch,water}`.
Numbers are in `gate.json`.

| take | smoke_pops | smoke_pop_p95 | fps p50 / 1 % low |
|---|---|---|---|
| raid day-angle-2, 130-178 s (gate) | 0.0 % | 0.0 | 71.0 / 11.8 (raid) |
| raid day-angle-2, whole | 0.15 % | 0.0 | |
| raid dusk-angle-2, whole | 0.11 % | 0.0 | |
| raid day-street, whole | 9.9 % | 0.97 | |
| close-land, whole | 0.17 % | 0.0 | 143.4 / 44.1 |
| close-launch, whole | 0.30 % | 0.0 | 123.1 / 38.2 |
| close-water, whole | 6.0 % | 0.72 | 140.0 / 43.4 |

## Defects (the defects that fail the take come first)
1. **Card edge, day-street 171.7-171.9 s** (frame `street-171.7-171.9-dark-quad-flash.jpg`). A flat, uniformly dark
   grey quad with straight edges crosses the top of the frame for a few frames. It has no texture, so it is not a
   debris block: it is a smoke card seen edge-on near the camera.
2. **Card edges, day-street 176-178 s** (frame `street-176.7s-ejecta-card-edges.jpg`). The ejecta of a near strike
   are drawn as translucent grey rectangles with hard straight edges ("planks" around the cloud). The same shapes
   appear at 30.4 s and 61.4 s as dark radial blades.
3. Ground dust, raid street from about 90 s (frame `street-113s-dust-wall.jpg`). The beige dust stands as a thick,
   opaque wall as high as the buildings. That is not light, thin dust.
4. Close-water 15.5 s (frame `close-water-15.5s.jpg`): a dark disc spreads on the water around the column foot.
   The column itself is fine: a white column with a soft top and no box.
5. The other street pop clusters, checked frame by frame, are not smoke twitches: the fireball and debris at 30.4 s
   and 59.3 s, a near blast at 61.4 s, and debris lines in close-water at 9-12 s.
6. Blue-grey pixel clumps above the burning buildings late in the street clip: by their look these are the
   vanilla block-fire smoke of burning blocks, which is not ours.

## Frame-check lines
- Twitch: no smoke twitch. The pops are fireballs, debris and blasts appearing.
- One-frame haze flash near the camera (street): none. (This head has no veil when the camera is inside smoke, as
  listed in its notes.)
- Squares and card edges: yes (defects 1 and 2).
- White or lit band: none. The water column has no box.
- Missing smoke: none seen. Every strike has a cloud, and there are no holes or cut edges in the raid smoke.
- take.log and film.log: no crash, no AIOOBE and no Incoming exceptions.

## Look against REQUIREMENTS
- Blast cloud: dark, billowy flipbook clouds with good detail from angle-2. The raid builds into a heavy dark mass.
- Ground dust: beige and too thick in the street view (defect 3). Close-land has a wide beige skirt at 10-15 s.
- Ejecta: visible as radial blades and planks, but they are hard-edged (defect 2).
- Fire columns: grey plumes rise and lean with the wind (close-land, raid).
- Launch clouds: close-launch shows a low sandy cloud that lifts and is gone by about 20 s.
- Trails: grey rocket trails at the top of close-launch.
- Water spray: a white column beside dark blast smoke. The mist is light and has no sheet or box.
- Haze: no shared haze layer. Old cards thin out by their law, as the head's notes say.
