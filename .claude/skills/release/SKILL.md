---
name: release
description: "Cut a release, a test build (rc) or move main to the next -dev version: version bump, release notes, the release workflow, store upload, the pack update, pinned Create/Sable/Aeronautics versions. Only on Artem's explicit word (a public step)."
---

# Release

A release is a public step: only on Artem's explicit word (AGENTS.md, "How we work"). CI and workflows: `tools.md`.

## Steps
1. Bump `mod_version` in `mod/gradle.properties`.
2. Write `docs/releases/<version>.md`: English, then the same in Russian under `## Русский` (the preflight requires
   it); no HTML comments, one line per paragraph, the compatibility line first.
   Remove the line "version in development" from the top of README, the guide's README and their Russian versions.
3. On a clean installation: `python3 tools/clean_install.py <jar> --client`, in the cloud, and once more with `--sodium`: our hooks into it must be on in the built jar (more of it: `libraries.md`). A world of the last release opens in it with nothing lost: `uv run tools/old_world.py <last released jar> <jar> --client` (about 15 minutes; it prints what differs, you judge). Then in an ordinary game, once: CI's jar beside Sodium, then with Iris and Photon, the city under a nuke among the
   strikes; FPS of a change that could have cost some comes from `tools/dev_client.sh probe` (skill `client-runs`).
   A release with a large diff first gets one audit of the whole diff since the last one, by a fresh session.
   Every release: the long unit tests CI leaves out, `cd mod && ./gradlew test -PallTests --continue`, and the sets of AGENTS.md, "The mod is tested by itself", once more; no modpack.
4. Merge into `main` and run the `release` workflow on `main`. It builds, tests and releases
   `v<version>` with the jar (friends take it from there), and `publish` uploads the same jar to Modrinth and
   CurseForge by itself (step `release`; a manual `publish release` re-sends a version and skips stores that already
   have the jar).
   If `main` has moved on from the commit checked in the game: a branch `claude/release-…` from that commit with only
   the notes, and the run on it.
5. The open-skies-friends build takes the jar by itself (its `update` workflow runs every 3 hours; start it manually on
   its `main` to run at once), checks it and releases it. For 4.0.0 a PR there first takes
   our pinned test jars away: `incoming.pw.toml` goes to the release file without the pin (its `jars/README.md`). Players with auto-update get it on their next launch.
6. A PR moves `mod_version` on `main` to the next `X.Y.Z-dev`.

## A fix for the released version
While `main` holds an unfinished next version, a fix for players goes by PR into `claude/release-<X.Y>` (3.15.3:
`claude/release-3.15`) with its version bump and notes; the `build` workflow runs on that branch with `release=true`. Stores
and packs follow as in steps 4 and 5, but the friends' pack is left alone while it holds the 4.0.0 test jars (a 3.15.x would be a step back); step 6 and the README line do not apply.

## Test builds and pins
- A test build for players or a server is `X.Y.Z-rc.N` (the next N for every rebuild; the release preflight refuses
  any pre-release label: a release is plain X.Y.Z).
- After a release `main` moves to the next `X.Y.Z-dev` at once: a released `X.Y.Z` never labels changed sources.
- Create, Sable and Aeronautics are pinned in the pack: a new version of them is a PR in open-skies-friends together
  with the pins here (`gradle.properties`, `otherMods` in `build.gradle`).
