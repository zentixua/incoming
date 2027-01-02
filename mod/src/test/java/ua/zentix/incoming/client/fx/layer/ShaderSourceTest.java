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
     * Every {@code uniform} variable that a {@code core} program (its vertex and pixel shader) can read is declared in its JSON:
     * a sampler goes in {@code samplers}, everything else in {@code uniforms}. An undeclared vanilla uniform is not set or
     * bound: a sampler would read someone else's texture from its own block, a number would be zero (a new map or a layer number
     * added in one pass and forgotten in another). Except {@code sampler3D}: vanilla does not bind them, the layer sets them
     * itself ({@code PallPass}). The variables of {@code include} files that a shader takes via {@code #moj_import} are its too
     * ({@code pall_front.glsl}: the pall in front of a point for the layer's quads and probes).
     * <p>
     * The JSON has nothing else: a name no function called from {@code main} mentions cannot change the picture, the driver drops it,
     * and vanilla writes a warning for it at every start (289 lines in 3.15.2).
     */
    @Test
    void everyUniformIsBoundInItsProgram() throws Exception {
        Path core = Path.of(ShaderSourceTest.class.getResource("/assets/incoming/shaders/core").toURI());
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
                    // what the program is after its #define and #ifdef lines (PALL_SINGLE, PALL_HERO_LIGHT and others)
                    source = io.github.ocelot.glslprocessor.api.GlslParser.preprocessParse(source, new java.util.HashMap<>()).toSourceString();
                    Reach reach = Reach.of(blankComments(source));
                    for (String u : reach.twice) bad.add(name + ": " + file + " declared twice " + u);
                    for (var e : reach.uniforms.entrySet()) {
                        String u = e.getKey(), type = e.getValue();
                        if (!reach.read.contains(u)) continue;
                        used.add(u);
                        // the layer binds these itself: 3D textures, the half-resolution tile cuts and quad
                        // rectangles (FxQuads.CUT_UNIT, RECT_UNIT), see-through surfaces (SceneDepth.GLASS_UNIT), the pall
                        // composite's dust read at the ray frame (PallPass.HALF_UNIT), the volumes' light cache
                        // (PallPass.HERO_LIGHT_UNIT), the screen grid's sums (PallPass.HERO_GRID_UNIT) and the strike smoke
                        // in front of the layer's quads (PallPass.HERO_FRONT_UNIT)
                        if (type.equals("sampler3D") || u.equals("HalfCut") || u.equals("HalfRect") || u.equals("FxGlass") || u.equals("DwHalfRead")
                                || u.equals("HeroLight") || u.equals("HeroFront")) continue;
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

    @Test
    void findsWhatAProgramReads() {
        Reach reach = Reach.of("""
                uniform float Direct;
                uniform vec2 Deep;
                uniform sampler2D Unread;
                uniform float Initial;
                uniform float Lost[4];
                float start = Initial;
                float deep() { if (true) { return Deep.x; } return 0.0; }
                float middle(float a) { return a * deep(); }
                vec4 never() { return texture(Unread, vec2(Lost[0])); }
                void main() { gl_FragColor = vec4(middle(Direct)); }
                """);
        assertEquals(Set.of("Direct", "Deep", "Unread", "Initial"), reach.uniforms.keySet());
        assertTrue(reach.read.containsAll(Set.of("Direct", "Deep", "Initial")));
        assertFalse(reach.read.contains("Unread"));
    }

    /**
     * A preprocessed shader's uniforms (type by name; arrays are the layer's own business, as before) and every name read by a function
     * that {@code main} reaches or by a global's own value. A name in a branch never taken still counts: too much here, never too little.
     */
    private record Reach(java.util.Map<String, String> uniforms, Set<String> read, List<String> twice) {
        private static final Pattern WORD = Pattern.compile("[A-Za-z_]\\w*"), FUNCTION = Pattern.compile("(\\w+)\\s*\\([^()]*\\)\\s*$"),
                UNIFORM = Pattern.compile("^\\s*uniform\\s+(?:(?:lowp|mediump|highp)\\s+)?(\\w+)\\s+(\\w+)\\s*$");

        static Reach of(String source) {
            var uniforms = new java.util.LinkedHashMap<String, String>();
            var functions = new java.util.HashMap<String, StringBuilder>();
            List<String> twice = new ArrayList<>();
            var todo = new ArrayDeque<String>(List.of("main"));
            int from = 0;
            for (int i = 0; i < source.length(); i++) {
                char c = source.charAt(i);
                if (c == ';') {
                    Matcher m = UNIFORM.matcher(source.substring(from, i).replaceAll("(?m)^\\s*#.*$", ""));
                    if (m.find()) {
                        if (uniforms.put(m.group(2), m.group(1)) != null) twice.add(m.group(2));
                    } else words(source.substring(from, i), todo);
                    from = i + 1;
                } else if (c == '{') {
                    int end = i + 1;
                    for (int depth = 1; depth > 0; end++) depth += source.charAt(end) == '{' ? 1 : source.charAt(end) == '}' ? -1 : 0;
                    Matcher m = FUNCTION.matcher(source.substring(from, i));
                    if (m.find()) {
                        functions.computeIfAbsent(m.group(1), k -> new StringBuilder()).append(source, i, end);
                        from = end;
                    }
                    i = end - 1;
                }
            }
            Set<String> read = new HashSet<>();
            while (!todo.isEmpty()) {
                String word = todo.pop();
                if (read.add(word) && functions.containsKey(word)) words(functions.get(word), todo);
            }
            return new Reach(uniforms, read, twice);
        }

        private static void words(CharSequence text, ArrayDeque<String> into) {
            WORD.matcher(text).results().forEach(r -> into.add(r.group()));
        }
    }

    /**
     * The eye inside a strike cloud sees its own crossing by the noise-free envelope as far as the dust at the eye makes it a fog
     * ({@code heroEyeDepth}): three billowed places over a 100-200 m crossing gave each pixel its own depth, a grey speckle over
     * trees and sky, and the history's mean transmittance drew dense dust see-through (six bunker-busters at one spot, eye 2 m
     * up, rung 10: luminance high-pass 8.4 of 255 with history against 1.3 for the cells). Outside a cloud the billows stay; the
     * blend follows the dust at the eye without a step; the dust at the eye is sampled at the eye, and only where the eye stands
     * within the crossing.
     */
    @Test
    void theEyesOwnCloudIsAFogNotSpeckle() throws IOException, URISyntaxException {
        Path include = Path.of(ShaderSourceTest.class.getResource("/assets/incoming/shaders/include").toURI());
        String hero = Files.readString(include.resolve("hero.glsl"));
        String source = (Files.readString(include.resolve("hero_list.glsl")) + hero).replaceAll("//[^\\n]*", "");
        GlslFunction eye = GlslFunction.parse(source, "heroEyeDepth");
        java.util.function.DoubleUnaryOperator at = sigma -> eye.call(java.util.Map.of("billowed", 3.0, "smoothDepth", 5.0, "eyeSigma", sigma));
        assertEquals(3.0, at.applyAsDouble(0), 1e-12, "outside a cloud the crossing keeps its billows");
        assertEquals(5.0, at.applyAsDouble(10), 1e-9, "in dense dust (visibility 0.4 m) the eye's crossing is its envelope");
        // visibility 3.9/σ: a fog of 40 m mostly smooth, haze of 400 m mostly billowed
        double fog = (at.applyAsDouble(3.9 / 40) - 3) / 2, haze = (at.applyAsDouble(3.9 / 400) - 3) / 2;
        assertTrue(fog > 0.5 && fog < 0.75, "40 m visibility: envelope share " + fog);
        assertTrue(haze > 0.05 && haze < 0.15, "400 m visibility: envelope share " + haze);
        // the steepest the blend may rise: (smooth − billowed) · HERO_EYE_SMOOTH per unit of σ, 0.02 per 0.001
        double last = at.applyAsDouble(0);
        for (int i = 1; i <= 1000; i++) {
            double v = at.applyAsDouble(i * 1e-3);
            assertTrue(v >= last && v - last <= 0.0201, "a step in the blend at sigma " + i * 1e-3 + ": " + last + " -> " + v);
            last = v;
        }
        String carve = body(hero, "void heroCarve(").replaceAll("\\s+", " ");
        assertTrue(carve.contains("int places = a > 0.0 ? 3 : 4;"), "heroCarve: the eye's sample only where the eye is within the crossing");
        assertTrue(carve.contains("float tq = q == 3 ? 0.0 :"), "heroCarve: the fourth sample is not at the eye");
        assertTrue(carve.contains("if (q == 3) { atEye = sq; atEyeLow = s3.z; } else { env += sq; envLow += s3.z; }"),
                "heroCarve: the eye's sample does not enter the envelope's mean, or the low parts' shares are not kept");
        // each part by the eye's own dust of that part: an eye in a calm strike's ground layer or skirt smoothed the whole crossing,
        // and the cap past it drew as a smooth dome with a hard rim (sandbox, cruise missile, 50 m, 3-10 s)
        assertTrue(carve.contains("own = heroEyeDepth(billowedLow, smoothLow, wgt * atEyeLow) + heroEyeDepth(billowed - billowedLow, smoothDepth - smoothLow, wgt * (atEye - atEyeLow));"),
                "heroCarve: the eye's crossing does not take heroEyeDepth part by part, the low parts by the low dust at the eye and the "
                        + "cap and stem by theirs");
        assertTrue(body(hero, "float heroCarveHere(").replaceAll("\\s+", " ").contains("low += (sq.z + sg) * open;"),
                "heroCarveHere: the low parts' billowed share is not kept");
        // the eye in a wide thin ground layer: one crossing from the eye to the cap gave the cap a sample or two, and its history
        // converged on the envelope (a smooth dark dome with a hard rim, sandbox, cruise missile at 50 m)
        assertTrue(carve.contains("if (part == 1 && gap.y <= gap.x) break;") && carve.contains("if (part == 0) b = gap.x; else a = gap.y;"),
                "heroCarve: a crossing parted by the low parts' gap is not carved as two");
        assertTrue(carve.contains("if (part == 0 || !counted) {"), "heroCarve: a crossing carved as two counts twice against GRID_ENVELOPED");
        // a matter row's billows sampled once a noise cell (its size, heroT(9).y) along the crossing: three places over a launch
        // cloud six cells deep drew it a flat grey box with straight edges
        String here = body(hero, "float heroCarveHere(").replaceAll("\\s+", " ");
        assertTrue(here.contains("if (gMatter && !gPlume) n = int(clamp(ceil((b - a) / max(heroT(9).y, 1.0)), 3.0, float(HERO_CARVE_MOST)));"),
                "heroCarveHere: a matter row's samples follow its crossing over its billows' cell");
        assertTrue(here.contains("float tq = mix(a, b, (float(q) + gJitter) / float(n));") && here.contains("return sum / float(n);"),
                "heroCarveHere: the samples stratified over the crossing, their mean");
    }

    /**
      * Pall dust is matter of outside air: the pall's ray ({@code fx_pall}: step {@code pallStep}), the pall in front
      * of the layer's quads and probes ({@code pall_front.glsl}: {@code pallThrough}) and the pall's shadow on the
      * world ({@code fx_pall_composite}) take the share of outside air at the point ({@code pallOpen}, {@link
      * OpenAir}). Without it the pall stood in a mine shaft and a cave below it — a ray of several blocks to a wall
      * went through thick dust (client scenario {@code pall-mine}).
     */
    @Test
    void pallKnowsWhereTheOpenAirIs() throws IOException, URISyntaxException {
        Path core = Path.of(ShaderSourceTest.class.getResource("/assets/incoming/shaders/core").toURI()), include = core.resolveSibling("include");
        assertTrue(body(Files.readString(core.resolveSibling("include").resolve("fx_pall.glsl")), "void pallStep(").contains("pallOpenHere("), "fx_pall: pallStep without pallOpen");
        assertTrue(body(Files.readString(include.resolve("pall_front.glsl")), "float pallThrough(").contains("pallOpenHere("), "pall_front: pallThrough without pallOpen");
        assertTrue(body(Files.readString(core.resolve("fx_pall_composite.fsh")), "void main(").contains("pallOpenHere("), "fx_pall_composite: shadow without pallOpen");
    }

    /**
      * The sun over the pall passes the mushrooms on its straight line, as over the world: the pall's step ({@code
      * fx_pall}: {@code pallStep}) takes the sunlight through the mushroom shadow map ({@code mushShadow}), the same as
      * the output to the frame for the world. Without this the cap shadowed the stem from the sun, and the dust carpet
      * under it glowed in full sun: a gray stem on a light brown carpet with a sharp border (host screenshots 3.6.0).
      * The sun's beam and its diffuse light in the step pass only through it.
     */
    @Test
    void pallUnderTheCapIsInItsShadow() throws IOException, URISyntaxException {
        Path core = Path.of(ShaderSourceTest.class.getResource("/assets/incoming/shaders/core").toURI());
        String pall = Files.readString(core.resolveSibling("include").resolve("fx_pall.glsl")), step = blankComments(body(pall, "vec4 pallSource("));
        assertTrue(blankComments(body(pall, "vec3 pallSunAt(")).contains("mushShadowFrom("), "fx_pall: sun over the pall without mushroom shadow");
        assertTrue(step.contains("pallSunAt("), "fx_pall: shared dust source without mushroom shadow");
        assertFalse(step.contains("PallSunLight"), "fx_pall: sun in pallStep — only through the mushroom shadow");
        assertTrue(Files.readString(core.resolve("fx_pall_composite.fsh")).contains("mushShadow("), "the world — in the same shadow");
    }

    /**
     * Past the drawn chunks a ray has no world depth: its floor search starts where it leaves the drawn cylinder on either axis
     * (Sodium culls sections up and down too) and runs to the map edge, so the mushroom ends on the terrain, not under it.
     */
    @Test
    void rayWithoutWorldEndsOnTheGround() throws IOException, URISyntaxException {
        Path include = Path.of(ShaderSourceTest.class.getResource("/assets/incoming/shaders/include").toURI());
        String floor = blankComments(body(Files.readString(include.resolve("pall.glsl")), "float pallFloor("));
        assertTrue(floor.contains("from / max(max(length(dir.xz), abs(dir.y)), 1e-3)"), "pallFloor: drawn chunks end up and down too");
        String march = blankComments(body(Files.readString(include.resolve("fx_pall.glsl")), "void main("));
        assertTrue(march.contains("PallFloorFrom, 1e6, FLOOR_STEPS"), "fx_pall: floor searched only within the pall's reach");
        String mushrooms = blankComments(body(Files.readString(include.resolve("fx_pall.glsl")), "vec2 mushSetup("));
        assertTrue(march.contains("mushSetup(dir, scene)"), "fx_pall: the ray's mushroom intervals end at its world distance");
        assertTrue(mushrooms.contains("sp.y = min(sp.y, body.base.y / dir.y)"), "fx_pall: mushroom under the ground without a terrain map");
    }

    /**
     * The first-person hand under Iris gets no dust and no pall shadow, but a fireball lights it as it lights the world:
     * skipped by the whole composite, it stayed dark in a world the night flash made bright (3.11.0 check, 09.11).
     */
    @Test
    void fireballLightsTheHand() throws IOException, URISyntaxException {
        Path core = Path.of(ShaderSourceTest.class.getResource("/assets/incoming/shaders/core").toURI());
        String main = blankComments(body(Files.readString(core.resolve("fx_pall_composite.fsh")), "void main("));
        int hand = main.indexOf("if (pallHand(depth))"), after = main.indexOf("return;", hand);
        assertTrue(hand >= 0 && after > hand, "composite: no hand branch");
        String branch = main.substring(hand, after);
        assertTrue(branch.contains("ballLight("), "composite: the fireball does not light the hand");
        assertFalse(branch.contains("froxelNear(") || branch.contains("upsample("), "composite: dust drawn over the hand");
    }

    /**
     * The rays take the pall beyond the near volume's far boundary only, and every reader of the volume ends it there: otherwise
     * near pall is counted twice or not at all.
     */
    @Test
    void nearVolumeEndsWhereTheRaysBegin() throws IOException, URISyntaxException {
        Path include = Path.of(ShaderSourceTest.class.getResource("/assets/incoming/shaders/include").toURI());
        Path core = include.resolveSibling("core");
        String march = blankComments(body(Files.readString(include.resolve("fx_pall.glsl")), "void main("));
        assertTrue(march.contains("nearT = PallFroxel.z / axis") && march.contains("t0 = max(t0, nearT)"),
                "fx_pall: rays do not begin at the volume's far boundary");
        String composite = blankComments(body(Files.readString(core.resolve("fx_pall_composite.fsh")), "void main("));
        assertTrue(composite.contains("nearEnd = PallFroxel.z") && composite.contains("min(depth, nearEnd)"),
                "composite: volume read past its far boundary");
        String mix = blankComments(body(Files.readString(core.resolve("fx_pall_mix.fsh")), "void main("));
        assertTrue(mix.contains("min(depth, PallFroxel.z)"), "fx_pall_mix: volume read past its far boundary");
    }

    /**
     * Ordinary ray steps have one layout on every ray; the storm frame adds a finer grid of its own on top of them. When a ray
     * through the frame took its steps from the rest of the ray, the pall behind the frame was sampled coarser than beside
     * it: coarse steps let more light through clumped dust, and from a hill the frame stood in the far pall as a lighter
     * rectangle with straight edges (3.11.0 check, 08.11).
     */
    @Test
    void stormFrameKeepsTheOrdinarySteps() throws IOException, URISyntaxException {
        Path include = Path.of(ShaderSourceTest.class.getResource("/assets/incoming/shaders/include").toURI());
        String pall = Files.readString(include.resolve("fx_pall.glsl"));
        String along = blankComments(body(pall, "float along("));
        assertTrue(pall.contains("float along(float u, float t0, float t1)"), "fx_pall: ordinary steps depend on the storm frame");
        assertFalse(along.contains("PallFire"), "fx_pall: ordinary steps depend on the storm frame");
        String march = blankComments(body(pall, "void main("));
        assertTrue(march.contains("storm.x <= ta && ta < storm.y"), "fx_pall: the storm frame is not a fine interval");
    }

    /**
     * The mean mushroom depth behind a point (view ray beyond it, away from a high sun) samples four points over kilometers; on a
     * downward path the samples under the ground count nothing and drop under it one by one as the ray tilts, so the light of the
     * haze below a viewer stepped in rings around the nadir. The path's samples end just under the ground plane; the stem's
     * column under it (its matter has no floor) is taken apart ({@code MushroomStemFloorTest}).
     */
    @Test
    void mushroomDepthPathEndsAtTheGround() throws IOException, URISyntaxException {
        Path include = Path.of(ShaderSourceTest.class.getResource("/assets/incoming/shaders/include").toURI());
        String tau = blankComments(body(Files.readString(include.resolve("fx_pall.glsl")), "float mushTauOf("));
        assertTrue(tau.contains("float plane = (p.y - m.base.y + 0.02 * m.capBot) / -v.y") && tau.contains("len = min(len, max(plane, 1.0));"),
                "mushTauOf: a downward path's samples must end at the ground plane");
        // (the stem's matter itself has no such floor: it stands on the real ground under it, MushroomStemFloorTest)
        String stem = blankComments(body(Files.readString(include.resolve("mushroom.glsl")), "float mushStemSigma("));
        assertFalse(stem.contains("capBot) return 0.0"), "the stem's matter is cut at no plane under the epicenter's ground");
    }

    /** Identical dust at a joint requires one shared light source, not two independent lighting solvers. */
    @Test
    void inflowAndCarpetUseOneLightingSource() throws IOException, URISyntaxException {
        Path core = Path.of(ShaderSourceTest.class.getResource("/assets/incoming/shaders/core").toURI());
        String pall = Files.readString(core.resolveSibling("include").resolve("fx_pall.glsl"));
        String layer = blankComments(body(pall, "void pallStep(")), stem = blankComments(body(pall, "vec4 mushAt("));
        assertTrue(layer.contains("pallSource(p, cone, vec4(0.0), dustLight)"));
        assertFalse(stem.contains("pallSource("), "the mushroom step has no built-in pall calculation");
        assertTrue(stem.contains("mushFootLight(k, m, q)"));
        assertTrue(pall.contains("pallSource(p, cone, vec4(m.base, sigma), light)"), "the pre-pass computes the same source");
        assertTrue(stem.contains("mushFootLightShare("));
        assertTrue(stem.contains("mix(source, carpetLight, fromCarpet)"));
        String dense = blankComments(body(pall, "vec4 mushDense("));
        assertTrue(dense.contains("mushInflowLobes("), "the inflow — by carpet puffs, not by jets stretched over the whole stem");
        assertFalse(dense.contains("mushStemLobes("), "the original stem pattern is not re-rendered");
        String slot = blankComments(body(pall, "void slot("));
        assertEquals(1, slot.split("carpetFlowAt\\(", -1).length - 1, "the flow map is shared by all offset samples of the slot");
        assertTrue(slot.contains("s.tau += f.column + liftedUp;") && slot.contains("s.slab += f.slab + liftedSlab;"), "lifted dust shades itself");
        assertTrue(slot.contains("mushFootRemoved(Sampler7, k, m, rho - r)"), "the column is limited by the radius of the narrowing band");
        assertTrue(slot.contains("mushFootColumn(Sampler7, k, m, q.y) - removed"));
        assertTrue(slot.contains("mushFootColumn(Sampler7, k, m, 0.0) - removed"), "the shared layer does not include dust outside the given radius");
        String flow = blankComments(body(pall, "vec4 carpetFlow("));
        assertFalse(flow.contains("for ("), "the step has no loop over the mushroom array");
        assertFalse(pall.contains("Mush gMush["), "constant parameters are not copied into each pixel's private memory");
        String mush = Files.readString(core.resolve("../include/mushroom.glsl"));
        String gap = blankComments(body(mush, "float mushGap("));
        assertTrue(gap.contains("mushFootBandAt(m, q.y)") && gap.contains("q.y < m.footMerge"));

    }

    /**
      * The pall's frame is smaller than the full one: at an object's edge against the pall, the background's pall does
      * not land on the object. Accumulation ({@code fx_pall_resolve}) takes the past in the lattice of rays ({@code
      * pallLattice}) and clamps it by the neighbors at the same distance to the world ({@code pallAlike}); the output
      * ({@code fx_pall_composite}: {@code upsample}) at an object narrower than the ray step looks for the nearest ray
      * by distance and computes the remainder over the noise-free field ({@code pallTau}). Without this the lattice in
      * 5 blocks sank into the pall behind it, and along the block outlines ran a fringe of its color (client scenario
      * {@code pall-mine}, {@code INCOMING_PALL=LOW}).
     */
    @Test
    void pallKeepsTheBackgroundOffTheEdges() throws IOException, URISyntaxException {
        Path core = Path.of(ShaderSourceTest.class.getResource("/assets/incoming/shaders/core").toURI());
        String resolve = body(Files.readString(core.resolve("fx_pall_resolve.fsh")), "void main(");
        assertTrue(resolve.contains("pallLattice(") && resolve.contains("pallAlike("), "fx_pall_resolve: the past is not in the lattice of rays, or the limits have no distance");
        String up = body(Files.readString(core.resolve("fx_pall_composite.fsh")), "vec4 upsample(");
        assertTrue(up.contains("pallLattice(") && up.contains("pallAlike(") && up.contains("pallTau("), "fx_pall_composite: upsample without the lattice, similarity or field remainder");
    }

    /**
      * A call to a function from {@code include} — with the number of arguments it is declared with. A shader with a
      * wrong call does not build only in the game (the build and GameTest do not compile shaders), and the pass
      * disappears entirely: after a merge that made {@code pallField} take an argument, a call with the old number in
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
        assertTrue(found.contains("pallField") && found.contains("pallOpen"), "include functions not found: " + found);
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

    @Test
    void tableDimensionsMatchTheirShader() throws IOException, URISyntaxException {
        Path core = Path.of(ShaderSourceTest.class.getResource("/assets/incoming/shaders/core").toURI());
        String source = Files.readString(core.resolveSibling("include").resolve("fx_pall.glsl"));
        for (Object[] pair : new Object[][]{{"FOOT_LIGHT_AZ", PallPass.FOOT_LIGHT_AZ}, {"FOOT_LIGHT_R", PallPass.FOOT_LIGHT_R}, {"FOOT_LIGHT_H", PallPass.FOOT_LIGHT_H}, {"MUSH_TAU_N", PallPass.MUSH_TAU_N}}) {
            Matcher m = Pattern.compile("const int " + pair[0] + " = (\\d+);").matcher(source);
            assertTrue(m.find(), pair[0].toString());
            assertEquals(pair[1], Integer.valueOf(m.group(1)));
        }
    }

    /**
      * A shader takes a file only as {@code #moj_import <incoming:name>} from {@code shaders/include}. An import in
      * quotes (relative to the file) the three loaders of the build read differently: NeoForge — as {@code
      * namespace:path} next to the shader, Forgified Fabric API (Fabric Rendering, {@code
      * ShaderProgramImportProcessorMixin}) adds to it the shader's namespace once more ({@code
      * incoming:incoming:fx_pall.fsh} — the program is not created), and Veil on rebuild glues it to the path of the
      * file itself. The base pre-pass ({@code fx_pall_foot}) took the pall's body in quotes and did not load in the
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
      * {@code fx_pall}: “#” in a comment the parser counts as a node label, and with a label the printer takes the hash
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
      * Mesa reported 20 such globals of {@code fx_pall.glsl} read uninitialized in five nuclear programs (gMushes is a loop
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

    private static final Pattern NOT_A_VARIABLE = Pattern.compile(
            "^(const|uniform|in|out|inout|flat|smooth|noperspective|centroid|layout|precision|struct|varying|attribute)\\b");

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
