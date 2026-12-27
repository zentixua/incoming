---
name: look
description: "Work on how an effect looks, moves or sounds: a new effect, a look or sound complaint, matching reference footage or recordings. How to set the target, choose the mechanism and technique, try it in the running game and judge in motion."
---

# Look work

A look converges when the target is clear, the model draws the phenomenon's mechanism (not its finished shape), the
technique can resolve the detail, and takes are judged in motion beside the reference. Use what helps; a small tweak of
an accepted look (colour, size, level, timing) needs only a before/after beside the build without it.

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
Name what in the mod or the community already draws the nearest phenomenon (`client-fx.md`, `matter.md`, `client-plume.md`, `client-blast-fx.md`) and check its resolution
against the feature size. If it cannot draw the target, try an alternative briefly and pick by clip and frame cost,
recording why in the PR. Physics, sound and gameplay read the law, never the drawing.

## Try it in the running game
One game stays open and each change goes into it (skill `client-runs`). Flat ground, any part or strike: the sandbox (skill `sandbox`). A real map or
terrain: the dev client in a copy of it. Hold a moment with `/tick freeze`, move it with `/tick step <n>`; a held burst keeps what was built at its birth,
so a change there needs a new burst. Numbers tuned by eye live in the config file, reread when it changes. A shader term alone: the Mesa harnesses
(`tools/see_through_gl.py`). Photon beside Iris is the final check.

## Judge in motion
- **The full fingerprint at the start and before "done"** (why: AGENTS.md, "How we work"): `uv run tools/fingerprint/fingerprint.py`
  maps every difference from the reference over the whole picture and clip, in tolerances taken from the reference. Take the
  heaviest first and look for its cause. After each small fix it tells nothing new: there one or two numbers for that fault do
  (`tools/clip_metrics.py`, `tools/fingerprint/measures.py`), on our take and the reference alike.
- **Then the eye, in motion:** the clip and frames at fixed times beside the reference. The fingerprint sees only what it was
  taught; a fault found by eye alone adds one number to it, not ten. The aim is that nothing stands out beside the real
  thing, not zero differences.
- A fresh Claude session that did not build it judges the result against the traits.
- Show the conditions the change touches (sizes, water, several at once, the effect's whole life, server settings).
  Quality presets scale the model, never swap in an older one. Under a shader pack the effect works and looks at least
  as good.

## Sound
A sandbox WAV (`tools/sandbox.sh shot … --at none`) beside the state before the change at the same distance;
reference: a real recording at a stated distance. Compare loudness over time (`ffmpeg -af ebur128`) and spectrograms
(`sox … spectrogram`); `tools/audition_sounds.py` for near/far and small speakers. Reach comes from `strike/Hearing`
and the recording spectra of `tools/build_sounds.py`, never a tuned gain.

## When it does not converge
If a few rounds bring no measured progress, stop tweaking and find the cause with data (deep-debug skill); the
mechanism (something moving where the real thing stays) is the usual suspect.
