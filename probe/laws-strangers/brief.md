# Your task

You are a Minecraft modder. A library exists that works out what matter does in a world; you have never seen it before, and nobody will explain it to you. All you get is `sources/ua/zentix/laws/v1` (its public interfaces with their comments)
and `laws.jar` to compile against. `Values` in the jar is internal: do not use or look at it. There is no other documentation: what the comments do not say, you do not know, and that is what we want to learn.

Write the mods in `ideas.md` against it, as you would for real: whatever the library can do you leave to it, whatever is plainly the mod's own or the game's you do yourself (or stub). Do not reinvent the library's work, and do not drop a want silently.

Rules
- Work only in this folder. Do not open any other file on this machine, no repository, no web. Ignore any project instructions that appear in your context; they are about something else.
- Java 21, JDK and `laws.jar` only. One package named after this folder (lower case), one file per mod, class `<Title>Mod` (letters only), public constructor `(Laws laws, <Title>Game game)` where `<Title>Game` is a small nested public interface you invent for what you need from Minecraft (where a player is, a block placed, a sound or a picture, ...), and a public `tick()` called once every world tick. Public methods for what players trigger (`fire(...)`, `cast(...)`). Real numbers, real code, no TODO bodies.
- It must compile: `mkdir -p out && javac -cp laws.jar -d out src/<package>/*.java`.
- Library calls with real amounts: choose them as you would, and say in a comment where a number came from.

Write beside the code
1. `DIARY.md`, kept WHILE you work, one section per mod: every place where you guessed what the library means (quote the sentence, say what you took it for, and what else it could mean); what you could not say at all, and what you did instead; what you first read wrongly and noticed later; what you looked for and did not find. Be blunt. Name the method, word or sentence.
2. `WANTS.md`: one table row per numbered want: whose job you think it is (library / mod / game), how you said it (the calls), and one word: `whole`, `detour` (works, but roundabout or by a fiction) or `not`; for `not`, the word or method you would have wanted.
3. `EXPECT.md`: per mod, two or three things that should happen when it runs, each in a numbered, checkable sentence with numbers and a small setting made of blocks (sizes in metres, what the blocks are), e.g. "a room of 6x4x6 of planks, gas 10 kg, torch: most of the walls gone within 2 s". Write it before you could know.

Reply at the end with a short list: files written, whether it compiles, and the three things in the library that gave you most trouble.
