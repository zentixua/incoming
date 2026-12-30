---
paths:
  - "mod/src/main/resources/assets/incoming/shaders/**"
  - "mod/src/test/java/ua/zentix/incoming/client/**/ShaderSourceTest.java"
---

# Our GLSL under Veil

Veil, carried by Sable, recompiles our `shaders/core` programs through its own GLSL parser (glsl-processor 0.2.3, a jar
inside Veil's jar inside Sable's). Failures show only in game, never in AMD's compiler check (`tools.md`).
- `n++;` / `x--;` as a statement loses its `;`: every client log shows ERROR "Failed to recompile vanilla shader" and
  the shader stays unrecompiled. Write `n += 1;`; `i++` in a `for` header is fine.
- A `?:` nested in an expression loses its parentheses: `a * (c ? x : y)` prints as `a * c ? x : y` and silently
  computes something else (neighbour weights stopped being bilinear). Use `?:` only as a
  whole right-hand side, a return value or a call argument; inside an expression use `if` or `mix`.
- `smooth` is a reserved word: a variable so named fails the program in game.
- A `#` in a comment ("review #441") is a node label; with a label, printing hashes each function and a value-less
  `return;` hashes to an NPE (`GlslReturnNode.hashCode`). A function prototype fails the same way (`this.body` null):
  define a function before its first call. A parse failure or crash logs ERROR "Couldn't load vanilla shader …
  skipping" and Veil leaves the shader as is.
- Imports only as `#moj_import <incoming:name>` from `shaders/include` (`everyImportIsAnInclude`): NeoForge looks for a
  quoted import next to the shader, Forgified Fabric API (Fabric Rendering, in the pack) prefixes the namespace again
  (`incoming:incoming:…`, the program is not created), and Veil glues it to the file's own path.
- Every `uniform` of a `core` program is declared in its JSON and the JSON has nothing extra (except `sampler3D`, whose
  layer the engine sets): the engine does not set undeclared uniforms, so a map forgotten in one pass reads another
  texture or zero.
- Veil puts the new program in place of ours inside `ShaderInstance.apply`, or at a frame's end, at the start and again as a world comes: what was written into the program before is lost, and the
  driver has to finish it once more. So a program of ours is an `OwnShader`: it writes the units of samplers the game does not bind (`LayerUnits`) after `apply`, never who draws, and the
  warm-up repeats a pass whose program was replaced. A `sampler3D` left on unit 0 beside a flat one: the draw is refused (`LayerUnitsTest`). Check: `JAVA_TOOL_OPTIONS=-Dincoming.gl.errors=true tools/sandbox.sh start --beside create,sable`: no `GL ERROR` in the log.
- `ShaderSourceTest` checks the rules above and `veilPrintsEveryProgram` runs every program through
  `GlslParser.parse(…).toSourceString()` (glsl-processor is in the tests): do the same to see what a shader became.
- Write float literals in `clamp` and `mix`: the language allows an int there, and Mesa (the cloud) takes `clamp(f, 0, 1.0)`,
  but NVIDIA refused it. No test catches this.
