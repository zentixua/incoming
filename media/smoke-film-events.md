# smoke-film events

- 2026-12-01T08:16:48+01:00 PR #850 opened (draft)
- 2026-12-01T08:17:18+01:00 filming soft a49f60422 (raid, close-land, close-launch, close-water)
- 2026-12-01T09:02:48+01:00 soft a49f60422: gate pass (day-angle-2 130-178 s 0.0 % / 0.0), frame check FAIL; defects: day-street 84.17 s near-camera veil drops in one frame and the ground turns flat white; close-water 18.87 s mist sheet reshapes in one frame (whole clip 3.7 % / 0.21); close-water mist is a flat white disc; day-street from 130 s flat beige fog. fps raid 70.1 / 11.2. Owner: soft needs a new head; media/smoke-soft-a49f60422/README.md
- 2026-12-01T09:53:28+01:00 heads changed: filming flipbook 6ca5e7a56 (raid + 3 close-ups), fullvol d206e5e41 (raid, close-land, close-launch), ribbon e2d8d55e4 (raid, close-launch, close-water)
- 2026-12-01T11:45:16+01:00 flipbook 6ca5e7a56: gate pass (0.0 % / 0.0), frame check FAIL; defects: hard-edged cards in day-street (dark flat quad 171.7-171.9 s, grey rectangular ejecta planks 176-178 s, also 30.4/61.4 s), thick opaque beige dust walls in street, dark disc on water at the column foot (close-water 15 s). fps raid 71.0 / 11.8. media/smoke-flipbook-6ca5e7a56/README.md
- 2026-12-01T11:45:16+01:00 fullvol d206e5e41: gate pass (0.0 % / 0.0), frame check FAIL; defects: day-street 99.77 s near-camera haze clears in one frame (same kind as soft 84.17 s), little ground dust/ejecta in close-land; first raid clouds 15-20 s later than other takes (timing). fps raid 119.1 / 10.8. media/smoke-fullvol-d206e5e41/README.md
- 2026-12-01T11:45:16+01:00 ribbon e2d8d55e4: gate pass (0.56 % / 0.0), frame check FAIL; defects: day-street 74.93 s big dark cloud vanishes in one frame; 177.5 s hard-edged card shards (flipbook base); fps raid 47.1 / 11.4 (flipbook base 71). media/smoke-ribbon-e2d8d55e4/README.md
- 2026-12-01T11:45:16+01:00 No group can be composed: every listed head failed the frame check. Waiting for new heads (owner: smokelead).
- 2026-12-01T11:45:27+01:00 filming soft d9e01e560 (raid + 3 close-ups)
- 2026-12-01T12:26:50+01:00 soft d9e01e560: gate pass (0.0 % / 0.0), frame check FAIL on one defect: close-water 13.7-14.3 s the falling spray column is a flat-topped straight-sided box. Earlier soft defects fixed (no veil drop, no mist twitch or disc, no beige fog). fps raid 67.8 / 12.9. media/smoke-soft-d9e01e560/README.md
- 2026-12-01T13:47:20+01:00 filming flipbook b9e26b775 (raid + 3 close-ups), fullvol c8fea29c6 (raid, close-land, close-launch)
- 2026-12-01T15:06:12+01:00 flipbook b9e26b775: gate pass (0.42 % / 0.0), frame check PASS (card edges, dust walls and water disc fixed). fps raid 236.5 / 19.1 (p50 jumped 3x from 6ca5e7a56 under the same options: laptop state during the take, not the variant; 1 % low steadier). media/smoke-flipbook-b9e26b775/README.md
- 2026-12-01T15:06:12+01:00 fullvol c8fea29c6: gate pass (0.14 % / 0.0), frame check PASS (no near haze jump, ground dust visible). fps raid 127.8 / 12.4. media/smoke-fullvol-c8fea29c6/README.md
- 2026-12-01T15:06:12+01:00 No group composable yet: G1-G3 need soft (wait, box water column), G4 needs ribbon and soft (wait).
- 2026-12-01T15:06:24+01:00 filming soft 97e168b5d (raid + 3 close-ups), ribbon 2216703d1 (raid, close-launch, close-water)
- 2026-12-01T16:21:34+01:00 soft 97e168b5d: gate pass (0.0 % / 0.0), frame check FAIL: day-street 156.9 s and 158.5-158.7 s the near-camera veil switches on/off in single frames while the camera stands in a near strike's cloud. Water column box fixed. fps raid 116.3 / 11.9. media/smoke-soft-97e168b5d/README.md
- 2026-12-01T16:21:34+01:00 ribbon 2216703d1: gate pass (0.56 % / 0.0), frame check PASS (no vanishing cloud, no card edges). fps raid 62.9 / 11.5. media/smoke-ribbon-2216703d1/README.md
- 2026-12-01T16:21:34+01:00 Passed heads: flipbook b9e26b775, fullvol c8fea29c6, ribbon 2216703d1. Every group also needs soft, so nothing is composable yet.
