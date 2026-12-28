---
name: look
description: "Work on how an effect looks, moves or sounds: a new effect, a look or sound complaint, comparison with a reference or without one. How to set the target, choose the mechanism and technique, try it in the running game and judge in motion."
---

# Look work

A look converges when the target is clear, the model draws the phenomenon's mechanism (not its finished shape) and the
technique can resolve the detail. A small tweak of an accepted look (colour, size, level, timing) needs only a before/after.

## Target
- Start from Artem's words and what is already agreed about the phenomenon: its design row (`docs/DESIGN-nuke.md` for
  the nuke), its area rule, the tests guarding earlier complaints. Write the agreed traits as a short list; his later
  corrections amend it. A new model of the same phenomenon keeps the earlier complaints' tests.
- An approved sketch or prototype shows traits, not a specification: build the traits, don't port it one to one.
- Reference: whatever is chosen as the model of this phenomenon: footage or a recording, a film, a simulation, another mod. Take
  the most trustworthy one, as a rule real footage, nearest to ours in cause and conditions. Where several share the work, write
  down which trait each gives and check that they agree. Its frames are copyrighted: keep them out of the repository.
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
One order for every look: **the whole by eye, the whole in numbers, then the part.** Work on a part hides what is wrong beside it, and
a number answers only the question it was asked.
1. **The whole, side by side.** The effect's whole life beside what it is compared with, at the same stages and scale, then in motion.
   Name what differs in form, colour and light, texture, motion, heaviest first. Compared with: the reference (from another side it still
   serves for texture, colour, motion and pace); where none exists, the nearest real phenomenon and the take before the change.
2. **The fingerprint** of the same takes, `uv run tools/fingerprint.py`, for what the eye passes over: against the reference (`--ref`),
   the take before (`--before`: did only what we meant change?) and by itself (flicker, jumps, vanishing, straight borders, copied
   pieces, holes are faults without any reference). An effect with an outline of its own also gets `--body`: its form over the whole height.
3. **The part:** each fault to its cause, then its cure.

- **When:** all of it at the start, when a fix has worked and before "done". After each change a short take of the seconds it touches, the
  whole frame, by eye and with `--before`: a cure in one place spoils its neighbour.
- **A number stands for a fault only if it fails on the take where the eye sees that fault.** Measure over the whole extent and time, not at
  one chosen place. A fault only the eye found adds one number to the tool, not ten.
- **A verdict holds for what was filmed:** that build, view, light and renderer. A neighbouring build or another rig is a guess: say so, and
  film the build itself before calling a fault cured.
- The aim is that nothing stands out, not zero differences.
- **Only a take that has passed all of this goes to the judge,** a fresh Claude session that did not build it, and to Artem once the judge
  names no fault. With a reference he is shown it for information and the work does not wait; without one he is asked once, with one
  question. Earlier only for a choice of taste (beauty against FPS), two variants side by side.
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
