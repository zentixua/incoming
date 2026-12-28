---
name: look
description: "Work on how an effect looks, moves or sounds: a new effect, a look or sound complaint, comparison with a reference or without one. How to set the target, choose the mechanism and technique, try it in the running game and judge in motion."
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
- Reference: whatever is chosen as the model of this phenomenon: footage or a recording, a film, a simulation, another mod. Take
  the most trustworthy one, as a rule real footage; it is for comparison, not a source of code or files. Its frames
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
One way for every look, with a reference or without: **the fingerprint, then the eye.** `uv run tools/fingerprint.py` puts the whole
picture and the whole clip into numbers, because the eye finds only what it already suspects.
- **A reference exists:** the take against it (`--ref`). The same phenomenon from another side is still a reference for texture,
  colour, motion and pace. An effect with an outline of its own (a mushroom, a column, a fireball) also gets `--body` and `--ref-body`: its form in
  numbers, the cut checked on `form.jpg`. Whether smoke looks real no texture number tells, ready-made ones included; that is the eye's.
- **None exists:** look first for the nearest real phenomenon. Then the take against the one before the change (`--before`: did only
  what we meant change?) and by itself: flicker, jumps, vanishing, straight borders, copied pieces, holes are faults without any reference.
- **When:** the whole effect at the start (all faults, heaviest first, each to its cause), again when a fix has worked, and before
  "done". After each change a short take of the seconds it touches, but the whole frame, also against the take before it (`--before`):
  a cure in one place spoils its neighbour, and the tool measures everything anyway.
- **The eye, last and in motion:** the clip beside what it is compared with. Numbers know only what they were taught and never say
  "beautiful". A fault only the eye found adds one number to the tool, not ten. The aim is that nothing stands out, not zero differences.
- A fresh Claude session that did not build it judges the result against the traits.
- **Artem sees only a finished take:** fingerprint passed, no fault left to the eye, none named by the fresh judge. With a reference he is
  shown it for information and the work does not wait; without one he is asked once, with one question. Earlier only for a choice of
  taste (beauty against FPS), two variants side by side.
- Show the conditions the change touches (sizes, water, several at once, the effect's whole life, server settings).
  Quality presets scale the model, never swap in an older one. Under a shader pack the effect works and looks at least
  as good.

## Sound
A sandbox WAV (`tools/sandbox.sh shot … --at none`) beside the state before the change at the same distance;
reference: a recording at a stated distance. Compare loudness over time (`ffmpeg -af ebur128`) and spectrograms
(`sox … spectrogram`); `tools/audition_sounds.py` for near/far and small speakers. Reach comes from `strike/Hearing`
and the recording spectra of `tools/build_sounds.py`, never a tuned gain.

## When it does not converge
If a few rounds bring no measured progress, stop tweaking and find the cause with data (deep-debug skill; a wrong picture: a captured frame first); the
mechanism (something moving where the real thing stays) is the usual suspect.
