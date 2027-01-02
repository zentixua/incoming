# Tools

Nothing in this folder goes into the mod's jar. The jar is made only from `mod/src/main`, the licence, generated
metadata and one nested library, sable-companion.

What the rest is for:

- `tools/`: scripts that make the textures, models and sounds, run the game for checks, film it, and prepare releases.
- `mod/src/test`: unit tests. `mod/src/devtest`: GameTests and scripted scenes for a game started from the sources.
- `mod/src/sandboxAgent`: a small Java agent, loaded only by `tools/sandbox.sh`, that reloads edited classes in a
  developer's running game. Players never receive it.

Each script says in its header what it does and how to run it.
