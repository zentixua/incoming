package ua.zentix.incoming.client.fx.layer;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.matter.MatterPass;
import ua.zentix.scene.view.OwnShader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every sampler of every program has its unit, given by the game (its JSON) or by {@link LayerUnits}, and no unit is asked for as two kinds of texture: the card refuses such a draw. */
class LayerUnitsTest {
    private static final Pattern SAMPLER = Pattern.compile("uniform\\s+(sampler\\w+)\\s+(\\w+)\\s*;"), IMPORT = Pattern.compile("(?m)^\\s*#moj_import\\s*<incoming:([\\w./]+)>");

    @Test
    void everySamplerHasAUnitOfItsKind() throws Exception {
        Path core = Path.of(LayerUnitsTest.class.getResource("/assets/incoming/shaders/core").toURI());
        List<String> bad = new ArrayList<>();
        int own = 0;
        try (Stream<Path> list = Files.list(core)) {
            for (Path json : list.filter(f -> f.toString().endsWith(".json")).sorted().toList()) {
                var program = JsonParser.parseString(Files.readString(json)).getAsJsonObject();
                List<String> game = new ArrayList<>();
                if (program.has("samplers")) program.getAsJsonArray("samplers").forEach(s -> game.add(s.getAsJsonObject().get("name").getAsString()));
                Map<Integer, String> kinds = new HashMap<>();
                for (String stage : List.of("vertex", "fragment")) {
                    String file = program.get(stage).getAsString().replaceFirst("^incoming:", "") + (stage.equals("vertex") ? ".vsh" : ".fsh");
                    Matcher m = SAMPLER.matcher(whole(core, Files.readString(core.resolve(file)), 0));
                    while (m.find()) {
                        Integer unit = game.contains(m.group(2)) ? Integer.valueOf(game.indexOf(m.group(2))) : LayerUnits.ALL.get(m.group(2));
                        if (unit == null) { bad.add(json.getFileName() + ": " + m.group(2) + " has no unit"); continue; }
                        if (!game.contains(m.group(2))) own++;
                        String before = kinds.put(unit, m.group(1));
                        if (before != null && !before.equals(m.group(1))) bad.add(json.getFileName() + ": unit " + unit + " is " + before + " and " + m.group(1));
                    }
                }
            }
        }
        assertTrue(own > 10, "samplers of our own found: " + own);
        assertEquals(List.of(), bad);
    }

    private static String whole(Path core, String text, int depth) throws IOException {
        StringBuilder all = new StringBuilder(text.replaceAll("//[^\n]*", ""));
        Matcher m = IMPORT.matcher(text);
        while (depth < 8 && m.find()) all.append('\n').append(whole(core, Files.readString(core.resolveSibling("include").resolve(m.group(1))), depth + 1));
        return all.toString();
    }

    @Test
    void theMattersUnitsAreThoseItBinds() throws ReflectiveOperationException {
        for (String[] of : new String[][]{{"MatterFront", "FRONT_UNIT"}, {"MatterSeen", "SEEN_UNIT"}, {"MatterOthers", "OTHERS_UNIT"}}) {
            var unit = MatterPass.class.getDeclaredField(of[1]);
            unit.setAccessible(true);
            assertEquals(unit.getInt(null), LayerUnits.ALL.get(of[0]), of[0]);
        }
    }

    /** Another mod changes the program inside {@code apply}: what is written into it before is lost, so nobody but {@link OwnShader} tells a program its units, and it does so after. */
    @Test
    void unitsAreWrittenAfterTheProgramMayHaveChanged() throws IOException {
        String own = Files.readString(Path.of("effects/src/scene/java/ua/zentix/scene/view/OwnShader.java"));
        String apply = own.substring(own.indexOf("public void apply()"));
        assertTrue(apply.indexOf("super.apply()") < apply.indexOf("uploadInteger"));
        List<String> bad = new ArrayList<>();
        for (String root : List.of("src/main/java", "effects/src")) try (Stream<Path> all = Files.walk(Path.of(root))) {
            for (Path f : all.filter(p -> p.toString().endsWith(".java")).toList()) {
                String name = f.getFileName().toString(), text = Files.readString(f);
                // MatterPass still writes its units early too: harmless, they are written again after
                if (text.contains("Uniform.uploadInteger(") && !name.equals("OwnShader.java") && !name.equals("MatterPass.java") && !f.toString().contains("/test/")) bad.add(name + " writes a unit itself");
                // the falling pieces' program has only the game's own textures
                if (text.contains("new ShaderInstance(") && !name.equals("Sweep.java")) bad.add(name + " makes a program that forgets its units");
            }
        }
        assertEquals(List.of(), bad);
    }
}
