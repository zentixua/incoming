# Tools of the workshop

Nothing in this folder is in the mod's jar. The jar is built from `mod/src/main` and the libraries `mod/matter` and `mod/effects` (their `lab` and `test`
parts stay out).

- Generators make the textures, models and sounds that lie in `mod/` (`gen_*.py`, `build_sounds.py`, `bake_fx/`).
- Checks and measurements run the game from the sources, on the developer's own machine or in the cloud. Some of them replace classes in that
  running game (`hotswap.sh`, `sandbox.sh`) or stand between it and the graphics driver (`gl_calls/`, `gl_rubbish/`); players never get them.
- Film and release: `clips/`, `trailer/`, `media/`, `release_checks.py`, `clean_install.py`.

Every script by name: [.claude/rules/tools.md](../.claude/rules/tools.md); usage is in the header of each.
