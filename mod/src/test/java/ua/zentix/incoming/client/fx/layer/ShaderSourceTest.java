package ua.zentix.incoming.client.fx.layer;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.nuclear.GlslFunction;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import ua.zentix.scene.view.SceneDepth;
import ua.zentix.scene.view.OpenAir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
  * The mod's shaders, in the form that survives Veil: Sable carries it, and it rebuilds all {@code core} shaders with
  * its parsing of GLSL (glsl-processor 0.2.3), printing them again. A conditional expression nested in another it
  * prints without brackets: {@code a * (c ? x : y)} comes out as {@code a * c ? x : y} — a different expression (the
  * light of a dust wall on the pall became independent of density and came out thousands of times brighter: a white
  * frame). A condition is allowed only as a whole right-hand side, a return value or an argument of a call; inside an
  * expression, use {@code if} or {@code mix}. An increment as a separate statement ({@code n++;}) it prints without “;”
  * — the shader does not build (ERROR “Failed to recompile vanilla shader”, the previous one stays): only {@code n +=
  * 1;}.
 */
class ShaderSourceTest {
    private static final Pattern TOKEN = Pattern.compile(
            "[A-Za-z_]\\w*|\\d+\\.?\\d*(?:[eE][-+]?\\d+)?|\\.\\d+(?:[eE][-+]?\\d+)?|[-+*/%<>=!&|^]=|&&|\\|\\||\\+\\+|--|\\S");
    /** Where the conditional expression on the left ends: here it is whole. */
    private static final Set<String> WHOLE = Set.of(",", ";", "{", "}", "=", "+=", "-=", "*=", "/=", "return", "?", ":");

    /** Increment statement: {@code n++;}, {@code --k;} ({@code i++} in the header of {@code for} — no “;” after it). */
    private static final Pattern INCREMENT = Pattern.compile("(\\w\\+\\+|\\w--|\\+\\+\\w|--\\w)\\s*;");

    @Test
    void noConditionalInsideAnExpression() throws IOException, URISyntaxException {
        List<String> bad = everyShader(ShaderSourceTest::nested);
        bad.removeIf(b -> b.startsWith("matter/"));   // compiled by the matter engine itself, never through Veil
        assertTrue(bad.isEmpty(), "“?:” inside an expression (Veil loses the brackets): " + bad);
    }

    @Test
    void noEqualityWithBracketedEqualityOperand() throws IOException, URISyntaxException {
        List<String> bad = everyShader(ShaderSourceTest::bracketedEquality);
        assertTrue(bad.isEmpty(), "Veil drops parentheses around nested equality comparisons: " + bad);
    }

    @Test
    void findsBracketedEqualityOnEitherSide() {
        assertEquals(List.of(1, 2, 3), bracketedEquality("""
                if (pallSamePlace(there, here) != (pass == 0)) continue;
                bool left = (a != sample(i)) == c;
                bool nested = a == ((b != c));
                bool relational = a != (b < c);
                bool call = sample(b == c) != a;
                bool logic = a != (b == c && d);
                bool index = a == (values[b == c]);
                // a == (b == c)
                """));
    }

    private static boolean equality(String token) {
        return token.equals("==") || token.equals("!=");
    }

    private static List<Integer> bracketedEquality(String source) {
        String text = blankComments(source);
        var tokens = TOKEN.matcher(text).results().toList();
        var opens = new ArrayDeque<Integer>();
        int[] close = new int[tokens.size()];
        Set<String> lowerPrecedence = Set.of("&", "^", "|", "&&", "||", "?", ",", "=",
                "+=", "-=", "*=", "/=", "%=", "&=", "^=", "|=");
        List<Integer> found = new ArrayList<>();
        for (int i = 0; i < tokens.size(); i++) {
            String token = tokens.get(i).group();
            if (token.equals("(") || token.equals("[")) opens.push(i);
            if (!token.equals(")") && !token.equals("]")) continue;
            int open = opens.pop();
            close[open] = i;
            if (token.equals("]")) continue;
            String before = open == 0 ? "" : tokens.get(open - 1).group();
            String after = i + 1 == tokens.size() ? "" : tokens.get(i + 1).group();
            boolean call = before.matches("[A-Za-z_]\\w*") && !before.equals("return");
            boolean leftOperand = equality(after) && !call;
            if (!leftOperand && !equality(before)) continue;
            int first = open + 1, end = i;
            while (first < end && tokens.get(first).group().equals("(") && close[first] == end - 1) {
                first++;
                end--;
            }
            boolean comparison = false;
            for (int j = first; j < end; j++) {
                String operand = tokens.get(j).group();
                if (operand.equals("(") || operand.equals("[")) j = close[j];
                else if (lowerPrecedence.contains(operand)) {
                    comparison = false;
                    break;
                } else if (equality(operand)) comparison = true;
            }
            if (comparison) found.add(1 + (int) text.substring(0, tokens.get(open).start()).chars()
                    .filter(c -> c == '\n').count());
        }
        return found;
    }

    @Test
    void noIncrementStatement() throws IOException, URISyntaxException {
        List<String> bad = everyShader(ShaderSourceTest::increments);
        assertTrue(bad.isEmpty(), "“n++;” (Veil loses the “;”, write “n += 1;”): " + bad);
    }

    @Test
    void findsTheIncrementsVeilBreaks() {
        assertEquals(List.of(1, 3), increments("""
                n++;
                for (int i = 0; i < 4; i++) {
                    --k;
                    n += 1; // n++; in a comment
                }
                """));
    }

    /**
      * Every {@code uniform} variable of a {@code core} program (its vertex and pixel shader) is declared in its JSON:
      * a sampler goes in {@code samplers}, everything else in {@code uniforms}, and the JSON has nothing extra. An
      * undeclared vanilla uniform is not set or bound: a sampler would read someone else's texture from its own block,
      * a number would be zero (a new map or a layer number added in one pass and forgotten in another). Except {@code
      * sampler3D}: vanilla does not bind them, the layer sets them itself ({@code NukePass}). The variables of {@code
      * include} files that a shader takes via {@code #moj_import} are its too ({@code nuke.glsl}: the balls in
      * front of a point for the layer's quads and probes).
     */
    @Test
    void everyUniformIsBoundInItsProgram() throws Exception {
        Path core = Path.of(ShaderSourceTest.class.getResource("/assets/incoming/shaders/core").toURI());
        Pattern uniform = Pattern.compile("(?m)^\\s*uniform\\s+(\\w+)\\s+(\\w+)\\s*;");
        List<String> bad = new ArrayList<>();
        int programs = 0;
        try (Stream<Path> list = Files.list(core)) {
            for (Path json : list.filter(f -> f.toString().endsWith(".json")).sorted().toList()) {
                programs++;
                JsonObject program = JsonParser.parseString(Files.readString(json)).getAsJsonObject();
                Set<String> samplers = names(program, "samplers"), numbers = names(program, "uniforms"), used = new HashSet<>();
                String name = json.getFileName().toString();
                for (String[] stage : new String[][]{{"vertex", ".vsh"}, {"fragment", ".fsh"}}) {
                    String file = program.get(stage[0]).getAsString().replaceFirst("^incoming:", "") + stage[1];
                    String source = withImports(core.resolveSibling("include"), Files.readString(core.resolve(file)), new HashSet<>());
                    Matcher m = uniform.matcher(blankComments(source));
                    Set<String> declared = new HashSet<>();
                    while (m.find()) {
                        String type = m.group(1), u = m.group(2);
                        // declared both in an include and in the shader itself is a redefinition: the shader does not
                        // build
                        if (!declared.add(u)) bad.add(name + ": " + file + " declared twice " + u);
                        used.add(u);
                        // the layer binds these itself: 3D textures, the half-resolution tile cuts and quad
                        // rectangles (FxQuads.CUT_UNIT, RECT_UNIT), see-through surfaces (SceneDepth.GLASS_UNIT)
                        if (type.equals("sampler3D") || u.equals("HalfCut") || u.equals("HalfRect") || u.equals("TubeData") || u.equals("FxGlass") || u.equals("MatterSeen") || u.equals("MatterOthers")) continue;
                        if (!(type.startsWith("sampler") ? samplers : numbers).contains(u)) bad.add(name + ": " + file + " " + type + " " + u);
                    }
                }
                for (String u : samplers) if (!used.contains(u)) bad.add(name + ": extra sampler " + u);
                for (String u : numbers) if (!used.contains(u)) bad.add(name + ": extra number " + u);
            }
        }
        assertTrue(programs > 5, "programs " + programs);
        assertTrue(bad.isEmpty(), "uniform without JSON or JSON without uniform: " + bad);
    }

    /**
     * Every number a program's JSON declares is read by what its {@code main} reaches: the driver drops one that only an uncalled function of an include reads,
     * and the game warns of it at every start ({@code fx_heat} carried the shadow rays of {@code fx_heat_shadow}).
     */
    @Test
    void everyNumberIsReadByMain() throws Exception {
        Path core = Path.of(ShaderSourceTest.class.getResource("/assets/incoming/shaders/core").toURI());
        Pattern head = Pattern.compile("(?m)^\\w+[ \\t]+(\\w+)[ \\t]*\\([^;{]*\\)\\s*\\{"), word = Pattern.compile("[A-Za-z_]\\w*");
        List<String> bad = new ArrayList<>();
        try (Stream<Path> list = Files.list(core)) {
            for (Path json : list.filter(f -> f.toString().endsWith(".json")).sorted().toList()) {
                JsonObject program = JsonParser.parseString(Files.readString(json)).getAsJsonObject();
                Set<String> read = new HashSet<>();
                for (String[] stage : new String[][]{{"vertex", ".vsh"}, {"fragment", ".fsh"}}) {
                    String file = program.get(stage[0]).getAsString().replaceFirst("^incoming:", "") + stage[1];
                    String text = blankComments(withImports(core.resolveSibling("include"), Files.readString(core.resolve(file)), new HashSet<>()));
                    java.util.Map<String, String> bodies = new java.util.HashMap<>();
                    Matcher m = head.matcher(text);
                    while (m.find()) bodies.merge(m.group(1), body(text.substring(m.start()), m.group(1)), String::concat);
                    var next = new ArrayDeque<>(List.of("main"));
                    Set<String> seen = new HashSet<>(next);
                    while (!next.isEmpty()) {
                        Matcher w = word.matcher(bodies.getOrDefault(next.pop(), ""));
                        while (w.find()) {
                            read.add(w.group());
                            if (bodies.containsKey(w.group()) && seen.add(w.group())) next.add(w.group());
                        }
                    }
                    // what a macro or a constant outside the functions reads
                    Matcher global = Pattern.compile("(?m)^\\s*(?:#define|const)\\b.*$").matcher(text);
                    while (global.find()) word.matcher(global.group()).results().forEach(r -> read.add(r.group()));
                }
                for (String u : names(program, "uniforms")) if (!read.contains(u)) bad.add(json.getFileName() + ": " + u);
            }
        }
        assertEquals(List.of(), bad, "numbers nothing in the program reads");
    }

    /** Vanilla's {@code sobel} vertex shader needs {@code InSize} only for {@code oneTexel}: a program that does not read that must not ask for it. */
    @Test
    void flashEyeAsksForNoSizeItDoesNotRead() throws Exception {
        Path program = Path.of(ShaderSourceTest.class.getResource("/assets/incoming/shaders/program").toURI());
        assertFalse(blankComments(Files.readString(program.resolve("flash_eye.fsh"))).contains("oneTexel"));
        assertFalse(names(JsonParser.parseString(Files.readString(program.resolve("flash_eye.json"))).getAsJsonObject(), "uniforms").contains("InSize"));
    }

    /**
     * The first-person hand under Iris gets no dust and no pall shadow, but a fireball lights it as it lights the world:
     * skipped by the whole composite, it stayed dark in a world the night flash made bright (3.11.0 check, 09.11).
     */
    @Test
    void fireballLightsTheHand() throws IOException, URISyntaxException {
        Path core = Path.of(ShaderSourceTest.class.getResource("/assets/incoming/shaders/core").toURI());
        String main = blankComments(body(Files.readString(core.resolve("fx_nuke.fsh")), "void main("));
        int light = main.indexOf("ballLight(p, n, shades,"), hand = main.lastIndexOf("if (hand)");
        assertTrue(light >= 0 && hand > light, "the hand's pixel is written after the ball's light is known");
        assertTrue(main.substring(hand, main.indexOf("return;", hand)).contains("if (whole) fragColor = vec4(ballLit, 0.0);"), "the ball does not light the hand");
    }

    /**
      * A call to a function from {@code include} — with the number of arguments it is declared with. A shader with a
      * wrong call does not build only in the game (the build and GameTest do not compile shaders), and the pass
      * disappears entirely: after a merge that made an include's function take an argument, a call with the old number in
      * the pall's output to the frame would have removed the whole pall.
     */
    @Test
    void everyCallMatchesItsDeclaration() throws IOException, URISyntaxException {
        Path core = Path.of(ShaderSourceTest.class.getResource("/assets/incoming/shaders/core").toURI()), include = core.resolveSibling("include");
        Pattern decl = Pattern.compile("(?m)^\\w+\\s+(\\w+)\\s*\\(([^)]*)\\)\\s*\\{");
        List<Path> files;
        try (Stream<Path> b = Files.list(core)) {
            files = b.filter(f -> f.toString().endsWith(".fsh") || f.toString().endsWith(".vsh")).sorted().toList();
        }
        Set<String> found = new HashSet<>();
        List<String> bad = new ArrayList<>();
        // the whole program, with the include files in their places: a function's name is unique in the program, not in
        // all files (fx_depth has its own along, the pall has its own)
        for (Path f : files) {
            String text = blankComments(withImports(include, Files.readString(f), new HashSet<>()));
            java.util.Map<String, Integer> arity = new java.util.HashMap<>();
            Matcher d = decl.matcher(text);
            while (d.find()) arity.put(d.group(1), d.group(2).isBlank() ? 0 : d.group(2).split(",").length);
            found.addAll(arity.keySet());
            for (var e : arity.entrySet()) {
                Matcher m = Pattern.compile("(?<![\\w.])" + e.getKey() + "\\s*\\(").matcher(text);
                while (m.find()) {
                    // declaration of the function itself — not a call
                    int line = text.lastIndexOf('\n', m.start()) + 1;
                    if (decl.matcher(text.substring(line, Math.min(text.length(), text.indexOf('\n', m.end()) < 0 ? text.length() : text.indexOf('\n', m.end()) + 1))).lookingAt()) continue;
                    int depth = 1, args = 0, i = m.end();
                    boolean any = false;
                    for (; i < text.length() && depth > 0; i++) {
                        char c = text.charAt(i);
                        if (c == '(') depth++;
                        else if (c == ')') depth--;
                        else if (c == ',' && depth == 1) args++;
                        if (depth > 0 && !Character.isWhitespace(c)) any = true;
                    }
                    int n = any ? args + 1 : 0;
                    if (n != e.getValue()) bad.add(f.getFileName() + ": " + e.getKey() + " with " + n + " arguments, declared " + e.getValue());
                }
            }
        }
        assertTrue(found.contains("pallShown") && found.contains("nukeOpen"), "include functions not found: " + found);
        assertTrue(bad.isEmpty(), "calls not matching the declaration: " + bad);
    }

    /**
      * Each shader function is called after its declaration — in the program's text, as vanilla assembles it (files
      * {@code #moj_import} in their places): GLSL does not know a function declared below its call, and the shader does
      * not build — and the per-function parsing of the laws ({@code GlslFunction}) does not see this (the inflow at the
      * base of the stem called {@code mushStemSigma} above its definition: all eight programs with the mushroom did not
      * build).
     */
    @Test
    void everyFunctionIsDeclaredBeforeItsCall() throws IOException, URISyntaxException {
        Path core = Path.of(ShaderSourceTest.class.getResource("/assets/incoming/shaders/core").toURI());
        List<String> bad = new ArrayList<>();
        int files = 0;
        try (Stream<Path> list = Files.list(core)) {
            for (Path p : list.filter(f -> f.toString().matches(".*\\.(fsh|vsh)")).sorted().toList()) {
                files++;
                for (String call : beforeDeclaration(withImports(core.resolveSibling("include"), Files.readString(p), new HashSet<>()))) {
                    bad.add(p.getFileName() + ": " + call);
                }
            }
        }
        assertTrue(files > 5, "shaders " + files);
        assertTrue(bad.isEmpty(), "function called above its declaration: " + bad);
    }

    @Test
    void findsACallBeforeTheDeclaration() {
        assertEquals(List.of("b"), beforeDeclaration("""
                float c(float x);
                float a(float x) {
                    return b(x) + c(x) + exp(x);
                }
                float b(float x) {
                    return x;
                }
                float c(float x) {
                    return a(x); // b(x) in a comment
                }
                """));
    }

    /**
      * Names of functions of its own text called above the first declaration (definition or prototype): the top-level
      * declaration is written from the start of the line (as {@link #everyBodyIsClosed} checks).
     */
    private static List<String> beforeDeclaration(String source) {
        String text = blankComments(source);
        Matcher d = Pattern.compile("(?m)^[A-Za-z_]\\w*[ \\t]+([A-Za-z_]\\w*)[ \\t]*\\(").matcher(text);
        java.util.Map<String, Integer> declared = new java.util.HashMap<>();
        while (d.find()) declared.putIfAbsent(d.group(1), d.start(1));
        List<String> bad = new ArrayList<>();
        Matcher c = Pattern.compile("\\b([A-Za-z_]\\w*)\\s*\\(").matcher(text);
        while (c.find()) {
            Integer at = declared.get(c.group(1));
            if (at != null && c.start(1) < at && !bad.contains(c.group(1))) bad.add(c.group(1));
        }
        return bad;
    }

    /** Body of the function declared with {@code head}. */
    private static String body(String source, String head) {
        int at = source.indexOf(head);
        assertTrue(at >= 0, "no " + head);
        int open = source.indexOf('{', at), depth = 1, i = open + 1;
        for (; depth > 0; i++) {
            if (source.charAt(i) == '{') depth++;
            if (source.charAt(i) == '}') depth--;
        }
        return source.substring(open, i);
    }

    /**
      * A shader takes a file only as {@code #moj_import <incoming:name>} from {@code shaders/include}. An import in
      * quotes (relative to the file) the three loaders of the build read differently: NeoForge — as {@code
      * namespace:path} next to the shader, Forgified Fabric API (Fabric Rendering, {@code
      * ShaderProgramImportProcessorMixin}) adds to it the shader's namespace once more ({@code
      * incoming:incoming:fx_nuke.fsh} — the program is not created), and Veil on rebuild glues it to the path of the
      * file itself.
      * build: the light at the base of the stem went without the table (host log 3.8.0).
     */
    @Test
    void everyImportIsAnInclude() throws IOException, URISyntaxException {
        Path root = Path.of(ShaderSourceTest.class.getResource("/assets/incoming/shaders").toURI()), include = root.resolve("include");
        Pattern line = Pattern.compile("(?m)^\\s*#moj_import\\b.*$");
        List<String> bad = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path p : walk.filter(f -> f.toString().matches(".*\\.(fsh|vsh|glsl)")).sorted().toList()) {
                Matcher m = line.matcher(Files.readString(p));
                while (m.find()) {
                    Matcher i = INCLUDE.matcher(m.group());
                    if (!i.lookingAt()) bad.add(root.relativize(p) + ": " + m.group().trim());
                    else if (i.group(1) != null && !Files.isRegularFile(include.resolve(i.group(2)))) bad.add(root.relativize(p) + ": no include/" + i.group(2));
                }
            }
        }
        assertTrue(bad.isEmpty(), "import not <incoming:…> from include, or without a file: " + bad);
    }

    /**
      * Every {@code core} program as vanilla hands it out (the {@code #moj_import} files in their places) passes
      * parsing and printing by Veil (the glsl-processor of the version that is in the Sable build's Veil). Otherwise
      * Veil writes ERROR “Couldn't load vanilla shader” and leaves the shader without its rebuild. So it was with
      * “#” in a comment the parser counts as a node label, and with a label the printer takes the hash
      * of each function, and the hash of {@code return;} without a value throws ({@code GlslReturnNode.hashCode}, NPE).
     */
    @Test
    void veilPrintsEveryProgram() throws IOException, URISyntaxException {
        Path core = Path.of(ShaderSourceTest.class.getResource("/assets/incoming/shaders/core").toURI());
        List<String> bad = new ArrayList<>();
        int files = 0;
        try (Stream<Path> list = Files.list(core)) {
            for (Path p : list.filter(f -> f.toString().matches(".*\\.(fsh|vsh)")).sorted().toList()) {
                files++;
                String source = withImports(core.resolveSibling("include"), Files.readString(p), new HashSet<>());
                try {
                    io.github.ocelot.glslprocessor.api.GlslParser.preprocessParse(source, new java.util.HashMap<>()).toSourceString();
                } catch (Exception | Error e) {
                    bad.add(p.getFileName() + ": " + e);
                }
            }
        }
        assertTrue(files > 5, "shaders " + files);
        assertTrue(bad.isEmpty(), "Veil does not parse or print: " + bad);
    }

    /** {@code #moj_import <incoming:name>} — the mod's own file, {@code <name>} — vanilla ({@code light.glsl}). */
    private static final Pattern INCLUDE = Pattern.compile("\\s*#moj_import\\s*<(incoming:)?([\\w./]+)>");

    /** Shader text with the {@code #moj_import <…>} files in their places (each time — one, as in vanilla). */
    private static String withImports(Path include, String source, Set<String> seen) throws IOException {
        Matcher m = Pattern.compile("(?m)^" + INCLUDE.pattern()).matcher(source);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(out, "");
            if (m.group(1) == null) {
                if (!seen.add("minecraft:" + m.group(2))) continue;
                try (java.io.InputStream in = ShaderSourceTest.class.getResourceAsStream("/assets/minecraft/shaders/include/" + m.group(2))) {
                    assertTrue(in != null, "no vanilla include " + m.group(2));
                    out.append(withImports(include, new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8), seen));
                }
                continue;
            }
            Path file = include.resolve(m.group(2)).normalize();
            if (seen.add(file.toString())) out.append(withImports(include, Files.readString(file), seen));
        }
        m.appendTail(out);
        return out.toString();
    }

    private static Set<String> names(JsonObject program, String list) {
        Set<String> out = new HashSet<>();
        if (program.has(list)) for (JsonElement e : program.getAsJsonArray(list)) out.add(e.getAsJsonObject().get("name").getAsString());
        return out;
    }

    /**
      * Every function body is closed before the next top-level declaration (it is written from the start of the line):
      * an unclosed body is parsed neither by the driver nor by Veil, and a pall without its shader disappears entirely
      * (a merge lost a “}” — frames without the mushroom, the walls, and the pall).
     */
    @Test
    void everyBodyIsClosed() throws IOException, URISyntaxException {
        List<String> bad = everyShader(ShaderSourceTest::unclosed);
        assertTrue(bad.isEmpty(), "declaration inside an unclosed body (or a “{” without a pair): " + bad);
    }

    @Test
    void findsAnUnclosedBody() {
        assertEquals(List.of(4), unclosed("""
                float f(float x) {
                    return x;

                float g;
                void main() {
                }
                """));
        assertEquals(List.of(4), unclosed("void main() {\n    if (a) {\n}\n"));
        assertEquals(List.of(), unclosed("struct S {\n    float a;\n};\nvoid main() {\n}\n"));
    }

    /**
      * Every module-level variable that is not a constant, uniform or stage input/output starts with a value (#656): a
      * program whose main never assigns one reads whatever the register held — zero on NVIDIA, anything on other drivers.
      * Mesa reported 20 such globals read uninitialized in five nuclear programs (gMushes is a loop
      * bound, gSunK a cache key).
     */
    @Test
    void everyGlobalStartsWithAValue() throws IOException, URISyntaxException {
        List<String> bad = everyShader(ShaderSourceTest::uninitialized);
        assertTrue(bad.isEmpty(), "global without an initializer: " + bad);
    }

    @Test
    void findsAnUninitializedGlobal() {
        assertEquals(List.of(4, 5, 7), uninitialized("""
                uniform vec4 A;
                const int N = 4;
                in vec2 texCoord0;
                int gCount;
                vec2 gSpan[N];
                float gA = 1.0, gB = vec2(1.0, 2.0).x;
                vec3 gDir = vec3(0.0), gSun;
                float f(float x);
                struct S {
                    float a;
                };
                float f(float x) {
                    float local;
                    return x;
                }
                out vec4 fragColor;
                """));
    }

    /** Lines of module-level variable declarations with a declarator that has no initializer. */
    private static List<Integer> uninitialized(String source) {
        String text = blankComments(source);
        List<Integer> found = new ArrayList<>();
        int depth = 0, start = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '{') {
                if (depth++ == 0) start = -1;
            } else if (c == '}') {
                if (--depth == 0) start = i + 1;
            } else if (c == ';' && depth == 0) {
                if (start >= 0 && unsetDeclarator(text.substring(start, i))) {
                    int at = start;
                    while (Character.isWhitespace(text.charAt(at))) at++;
                    found.add((int) text.substring(0, at).chars().filter(ch -> ch == '\n').count() + 1);
                }
                start = i + 1;
            }
        }
        return found;
    }

    /** A compute shader's {@code shared} memory may not have an initializer in GLSL: its program sets it before a barrier. */
    private static final Pattern NOT_A_VARIABLE = Pattern.compile(
            "^(const|uniform|shared|in|out|inout|flat|smooth|noperspective|centroid|layout|precision|struct|varying|attribute)\\b");

    /** A top-level statement declaring variables, one of which has no {@code =}; prototypes and qualified names pass. */
    private static boolean unsetDeclarator(String statement) {
        String s = statement.strip();
        if (s.isEmpty() || NOT_A_VARIABLE.matcher(s).find()) return false;
        int eq = s.indexOf('='), paren = s.indexOf('(');
        if (paren >= 0 && (eq < 0 || paren < eq)) return false;
        String declarators = s.replaceFirst("^\\w+(\\s*\\[[^]]*])?\\s+", "");
        int level = 0, from = 0;
        for (int i = 0; i <= declarators.length(); i++) {
            char c = i < declarators.length() ? declarators.charAt(i) : ',';
            if (c == '(' || c == '[') level++;
            else if (c == ')' || c == ']') level--;
            else if (c == ',' && level == 0) {
                if (!declarators.substring(from, i).contains("=")) return true;
                from = i + 1;
            }
        }
        return false;
    }

    /** Lines of top-level declarations inside a body, and the last line if a “{” is left without a pair. */
    private static List<Integer> unclosed(String source) {
        String[] lines = blankComments(source).split("\n", -1);
        List<Integer> found = new ArrayList<>();
        int depth = 0;
        for (int i = 0; i < lines.length; i++) {
            if (depth > 0 && lines[i].matches("[A-Za-z_].*")) {
                found.add(i + 1);
                depth = 0;
            }
            for (char c : lines[i].toCharArray()) depth += c == '{' ? 1 : c == '}' ? -1 : 0;
        }
        if (depth != 0) found.add(lines.length);
        return found;
    }

    /** Lines of all the mod's shaders that the check found — “file:line”. */
    private static List<String> everyShader(Function<String, List<Integer>> check) throws IOException, URISyntaxException {
        Path root = Path.of(ShaderSourceTest.class.getResource("/assets/incoming/shaders").toURI());
        List<String> bad = new ArrayList<>();
        int files = 0;
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path p : walk.filter(f -> f.toString().matches(".*\\.(fsh|vsh|glsl)")).toList()) {
                files++;
                for (int line : check.apply(Files.readString(p))) bad.add(root.relativize(p) + ":" + line);
            }
        }
        assertTrue(files > 5, "shaders " + files);
        return bad;
    }

    /** Lines with an increment statement. */
    private static List<Integer> increments(String source) {
        String[] lines = blankComments(source).split("\n", -1);
        List<Integer> found = new ArrayList<>();
        for (int i = 0; i < lines.length; i++) if (INCREMENT.matcher(lines[i]).find()) found.add(i + 1);
        return found;
    }

    @Test
    void findsTheConditionalsVeilBreaks() {
        assertEquals(List.of(1, 2, 3, 8), nested("""
                wall += (a + b) * (burn > lit ? FIRE : H.rgb) * heat;
                float t = max((burn > lit ? x : y) + clump, 0.0);
                float w = (i == 0 ? 1.0 - f.x : f.x) * (j == 0 ? 1.0 - f.y : f.y);
                float d = depth >= 1.0 ? 1e9 : along(InvProj, ndc, depth * 2.0 - 1.0);
                float z = along(DhInvProj, ndc, DhDepth.y > 0.5 ? lod * 2.0 - 1.0 : lod);
                vec4 tex = n > 0.5 ? a : n < -0.5 ? b : c; // (x ? y : z) in a comment
                return ok ? v : vec4(0.0);
                return(c ? a : b) * y;
                """));
    }

    /** Lines where “?” stands inside expression brackets (not a call or a constructor). */
    private static List<Integer> nested(String source) {
        String s = blankComments(source);
        List<String> tokens = new ArrayList<>();
        List<Integer> at = new ArrayList<>();
        Matcher m = TOKEN.matcher(s);
        while (m.find()) {
            tokens.add(m.group());
            at.add(m.start());
        }
        List<Integer> lines = new ArrayList<>();
        for (int q = 0; q < tokens.size(); q++) {
            if (!tokens.get(q).equals("?")) continue;
            int depth = 0, i = q - 1;
            for (; i >= 0; i--) {
                String x = tokens.get(i);
                if (x.equals(")") || x.equals("]")) {
                    depth++;
                } else if (x.equals("(") || x.equals("[")) {
                    if (depth == 0) break;
                    depth--;
                } else if (depth == 0 && WHOLE.contains(x)) {
                    break;
                }
            }
            boolean group = i >= 0 && tokens.get(i).equals("(")
                    && (i == 0 || tokens.get(i - 1).equals("return") || !tokens.get(i - 1).matches("[A-Za-z_]\\w*"));
            if (group) {
                int line = (int) s.substring(0, at.get(q)).chars().filter(c -> c == '\n').count() + 1;
                if (!lines.contains(line)) lines.add(line);
            }
        }
        return lines;
    }

    /** Comments and preprocessor lines — as spaces (the lines stay in place). */
    private static String blankComments(String source) {
        StringBuilder b = new StringBuilder(source);
        Matcher m = Pattern.compile("//[^\n]*|/\\*.*?\\*/|(?m)^\\s*#[^\n]*", Pattern.DOTALL).matcher(source);
        while (m.find()) {
            for (int i = m.start(); i < m.end(); i++) if (b.charAt(i) != '\n') b.setCharAt(i, ' ');
        }
        return b.toString();
    }
}
