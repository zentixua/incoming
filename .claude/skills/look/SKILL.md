---
name: look
description: "Work on how anything looks, moves or sounds: an effect, a flight, a collapse, the interface; a new one or a complaint, with a reference or without. How to set the target, choose the mechanism and technique, try it in the running game and judge it: the whole, the part, the whole again, by eye and by the digital fingerprint (tools/fingerprint.py, clip_metrics.py, audition_sounds.py)."
---

# Look work

A look converges when the target is clear, the model draws the phenomenon's mechanism (not its finished shape) and the
technique can resolve the detail. A small tweak of an accepted look (colour, size, level, timing) needs only a
before/after of the whole frame, by eye and with `--before`; the full order below is for the rest.

## Target
- Start from Artem's words and what is already agreed about the phenomenon: its design row (`docs/DESIGN-nuke.md` for
  the nuke), its area rule, the tests guarding earlier complaints. Write the agreed traits as a short list; his later
  corrections amend it. A new model of the same phenomenon keeps the earlier complaints' tests.
- An approved sketch or prototype shows traits, not a specification: build the traits, don't port it one to one.
- Reference: whatever is chosen as the model of this phenomenon: footage or a recording, a film, a simulation, another mod. Take
  the most trustworthy one, as a rule real footage, nearest to ours in cause and conditions, and sharp: a blurred
  one hides the very detail it is taken for. Of several, one leads
  for the whole form; write down which trait each of the others gives. Its frames are copyrighted: keep them out of the repository.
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
(`tools/see_through_gl.py`). Shape, motion or light of smoke and dust: many quick trials in the smoke lab (skill `smoke-lab`), then the game. What only a rig outside the game shows is a hint; a take from the game proves it, Photon beside Iris last.

## Judge in motion
The cycle, from the whole to the part and back:
1. **The whole by eye.** The whole life of an effect or a motion, the player's whole way through a screen, beside the reference and what was
   before. `uv run tools/fingerprint.py OUR --life S,S,… --ref CLIP --ref-at S --before CLIP --out DIR` lays them on one sheet (`--body` and
   `--ref-body` for an effect with an outline: outlines laid over, width by height); then the clips in motion. Name what differs in form (parts and their number, proportions), colour and
   light, texture, motion, heaviest first. A reference from another side still serves for texture, colour, motion and pace.
2. **The whole in numbers,** the same tool with `--window`, for what the eye passes over: against the reference of the same scene, against the take
   before, and by itself (flicker, jumps, vanishing, straight borders, copied pieces, holes are faults without any reference). Two real
   bursts never match pixel by pixel: form is compared by its outline, texture by its statistics.
3. **One change at a time, coarse before fine:** outline and proportions, large volumes, small ones, colour and detail. Close up only to find
   the cause and cure it.
4. **A step back after each:** a cheap rough run of the whole on the same sheet. What got better, what got worse? A change that spoils
   another part is not accepted.

- **In full,** 1 and 2 at the start, when a fix has worked and before "done". A fresh pair of eyes on the sheet along the way too, not only at the end.
- **A clean number never clears a fault the eye sees.** To prove a cure by a number, first show that it fails on the take with the fault,
  over the whole extent and time, not at one chosen place. A fault only the eye found adds one number to the tool, not ten.
- **A verdict holds for what was filmed:** that drawing code, view, light and renderer. Anything else is a guess: say so, and film the
  build that carries the cure before calling the fault cured.
- **Only a take that has passed all of this goes to the judge,** a fresh Claude session that did not build it, with the traits and the
  reference, and to Artem once the judge names no fault. With a reference he is shown it for information and the work does not wait;
  without one he is asked once, with one question. Earlier only for a choice of taste (beauty against FPS), two variants side by side.
- Show the conditions the change touches (sizes, water, several at once, the effect's whole life, server settings).
  Quality presets scale the model, never swap in an older one. Under a shader pack the effect works and looks at least
  as good.

## Sound
A sandbox WAV (`tools/sandbox.sh shot … --at none`) beside the state before the change at the same distance;
reference: a recording at a stated distance. Compare loudness over time (`ffmpeg -af ebur128`) and spectrograms
(`sox … spectrogram`); `tools/audition_sounds.py` for near/far and small speakers,
`tools/sound_judge/` for a blast that must be heard as one blow. Reach comes from `strike/Hearing`
and the recording spectra of `tools/build_sounds.py`, never a tuned gain.

## When it does not converge
A cure without effect: first see whether it was carried out wrongly or the approach is wrong, then change that. If a few rounds bring no measured progress, stop tweaking and find the cause with data (deep-debug skill; a wrong picture: a captured frame first); the
mechanism (something moving where the real thing stays) is the usual suspect.
