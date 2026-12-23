---
name: look
description: "Work on how an effect looks, moves or sounds: a new effect, a look or sound complaint, matching reference footage or recordings. How to set the target, choose the mechanism and technique, iterate in the dev client and judge in motion."
---

# Look work

A look converges when the target is clear, the model draws the phenomenon's mechanism (not its finished shape), the
technique can resolve the detail, and takes are judged in motion beside the reference. Use what helps; a small tweak of
an accepted look (colour, size, level, timing) needs only a before/after beside `claude/modules` (or `main`,
the released 3.15.2, when the question is whether players gain).

## Target
- Start from Artem's words and what is already agreed about the phenomenon: its design row (`docs/DESIGN-nuke.md` for
  the nuke), its area rule, the tests guarding earlier complaints. Write the agreed traits as a short list; his later
  corrections amend it. A new model of the same phenomenon keeps the earlier complaints' tests.
- An approved sketch or prototype shows traits, not a specification: build the traits, don't port it one to one.
- Reference: real footage or recordings first, then plausible film VFX; never another renderer's look. Reference frames
  are copyrighted: keep them out of the repository.
- Match the reference scene (distance, camera height, framing, time of day) before judging a change.

## Mechanism before shape
For each visible feature know its cause, where and when it is born, what it is anchored to (ground, air, moving front,
camera), how its matter moves against its pattern, and how it ends. A moving front is usually a moving line of births:
features are born where the front passes and stay there. A shape number (height, contrast, spacing) checks the
mechanism; it is not the model. `tools/clip_metrics.py change` measures apparent feature speeds in footage and takes.

## Technique
Name what in the mod or the community already draws the nearest phenomenon (`client-fx.md`, `client-pall.md`, `client-plume.md`, `client-blast-fx.md`) and check its resolution
against the feature size. If it cannot draw the target, try an alternative briefly and pick by clip and frame cost,
recording why in the PR. Physics, sound and gameplay read the law, never the drawing.

## Iterate in the dev client
The live sandbox (skill `sandbox`) comes first; the dev client is for what needs a real map or world.
The standard modder loop (docs/dev-pipeline.md, section 2): one dev client in a saved world, each change in seconds. It
runs wherever the agent works, a cloud container included (vanilla on the CPU).
- `tools/dev_client.sh start <save> --from <world>`; a terrain-dependent defect runs in a copy of that real map.
- Set the scene with vanilla commands (`tools/dev_client.sh cmd`): `/tp`, `/time set`, `/weather`, the strike; hold a
  moment with `/tick freeze`, move it with `/tick step <ticks>` (nuclear show and particles hold; ordinary strike smoke
  keeps running).
- `tools/dev_client.sh swap` compiles and hot-swaps Java and reloads shaders/textures (F3+T); restart only for
  registrations, static initializers, packet formats or mixins. Numbers tuned by eye live in the config file.
  A held burst keeps what was built at its birth: changes there need a new burst.
- `tools/dev_client.sh shot <name>` for frames; the live sandbox (skill `sandbox`) for any part or strike on flat ground: frames, clips
  and WAV at exact effect seconds, against another commit too; Mesa harnesses (`tools/pall_resolve_gl.py`, `tools/see_through_gl.py`) for a shader term alone.
- The laptop GPU, shader packs and whole-pack takes (`laptop_job.sh --full --acceptance`) are for the final check or
  when Artem asks.

## Judge in motion
- Compare frames at fixed times and a clip beside the reference and the version Artem last saw. Stills don't judge
  motion; `tools/clip_metrics.py` (`change`, `flicker`, `period --edge`) measures our take and the reference alike.
- A fresh Claude session that did not build it judges the result against the traits (Codex reviews code only).
- Show the conditions the change touches (sizes, water, several at once, the effect's whole life, server settings).
  Quality presets scale the model, never swap in an older one. Under a shader pack the effect works and looks at least
  as good.

## Sound
A sandbox WAV (`tools/sandbox.sh shot … --at none`) or a scenario's `audio.wav` beside the state before the change at the same distance;
reference: a real recording at a stated distance. Compare loudness over time (`ffmpeg -af ebur128`) and spectrograms
(`sox … spectrogram`); `tools/audition_sounds.py` for near/far and small speakers. Reach comes from `strike/Hearing`
and the recording spectra of `tools/build_sounds.py`, never a tuned gain.

## When it does not converge
If a few rounds bring no measured progress, stop tweaking and find the cause with data (deep-debug skill); the
mechanism (something moving where the real thing stays) is the usual suspect.
