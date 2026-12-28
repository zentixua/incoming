package ua.zentix.incoming;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * What the mod says over the hotbar is one line that the game neither wraps nor shrinks: a longer one loses both its ends. Each fits
 * a screen {@link #WIDTH} units wide (960×540 at interface scale 2, 1920×1080 at 4), in both languages, with the longest words and
 * numbers it is given in play.
 */
class ActionBarTest {
    private static final int WIDTH = 480;
    private static final String NAME = "WallyFillmark", FAR = "10000", MISSILE = "@incoming.weapon.missile";

    /** Key → its arguments; "@key" is a translated one. */
    private static final Map<String, List<String>> LINES = new HashMap<>();

    static {
        for (String plain : new String[]{"camera.none", "launch_failed", "launch.no_site", "launch.no_site.ordered", "map.no_ceiling", "map.launch.ops_only",
                "no_permission", "no_permission.handler", "no_permission.nuclear", "no_permission.link", "nuke.disabled", "nuke.ops_only", "nuke.carrier_off",
                "nuke.no_retarget", "nuke.no_answer", "nuke.review.changed", "order.refused", "sam.full", "sam.covered", "sam.empty", "target_not_found",
                "target_not_found.aim", "fixed_launcher.full", "fixed_launcher.no_nuke", "fixed_launcher.not_yours"}) line(plain);
        for (String one : new String[]{"player_not_found", "player_other_world", "retargeted", "target.unseen", "target.locked.point"}) line(one, NAME);
        line("target.locked.camera", NAME, "N");
        line("player_out_of_range", NAME, FAR);
        line("map.out_of_range", FAR);
        line("map.launch.out_of_range", FAR);
        line("route.out_of_range", FAR);
        line("route.unsupported", "B-2");
        line("route.too_long", MISSILE, "32.5", "30.0");
        line("route.outside_world", "-10000", "-10000");
        line("no_permission.weapon", MISSILE);
        line("nuke.over_cap", "1000", "100");
        line("nuke.key.none", "16");
        line("too_many_active", "16", "16");
        line("munitions.short", "@item.incoming.cruise_missile", "30", "0");
        line("munitions.short.rounds", "@item.incoming.grad_rockets", "30", "0", "40");
        line("sam.status", "4", "4", "32", "12", "16");
        line("fixed_launcher.unsupported", "B-2");
        line("fixed_launcher.no_mission", "144");
        line("fixed_launcher.linked", "16");
        line("fixed_launcher.unlinked", "15");
        line("fixed_launcher.links_full", "16");
        line("fixed_launcher.assigned", "16", "16");
        line("fixed_launcher.status", MISSILE, "30", "-10000", "-10000", "150", "144");
        line("fixed_launcher.status.public", MISSILE, "144");
    }

    /** Why a launcher did not fire or got no target: said after another line's beginning. */
    private static final Map<String, List<String>> REASONS = Map.of("sector", List.of(), "busy", List.of(), "failed", List.of(), "not_yours", List.of(),
            "no_rights", List.of(), "no_rights.weapon", List.of(MISSILE), "out_of_range", List.of(FAR), "elsewhere", List.of(), "not_loaded", List.of(),
            "gone", List.of());

    private static void line(String key, String... args) {
        LINES.put("incoming." + key, List.of(args));
    }

    @Test
    void everyLineFitsASmallScreen() throws IOException {
        Map<Integer, Integer> font = font();
        Map<String, Integer> wide = new TreeMap<>();
        for (String lang : new String[]{"en_us", "ru_ru"}) {
            JsonObject strings = json("/assets/incoming/lang/" + lang + ".json");
            LINES.forEach((key, args) -> check(wide, font, lang + " " + key, say(strings, key, args)));
            REASONS.forEach((key, args) -> {
                String why = say(strings, "incoming.fixed_launcher." + key, args);
                check(wide, font, lang + " refused, " + key, say(strings, "incoming.fixed_launcher.status.refused", List.of(why)));
                check(wide, font, lang + " some, " + key, say(strings, "incoming.fixed_launcher.assigned.some", List.of("15", "16")) + " — " + why);
                check(wide, font, lang + " none, " + key, say(strings, "incoming.fixed_launcher.assigned.none", List.of()) + " — " + why);
            });
            for (String key : new String[]{"incoming.route.too_long", "incoming.route.out_of_range", "incoming.route.unsupported"})
                check(wide, font, lang + " some, " + key, say(strings, "incoming.fixed_launcher.assigned.some", List.of("15", "16")) + " — " + say(strings, key, LINES.get(key)));
            for (String key : new String[]{"incoming.munitions.short", "incoming.munitions.short.rounds", "incoming.too_many_active", "incoming.route.too_long"})
                check(wide, font, lang + " refused, " + key, say(strings, "incoming.fixed_launcher.status.refused", List.of(say(strings, key, LINES.get(key)))));
        }
        assertEquals(Map.of(), wide, "lines wider than " + WIDTH);
    }

    /** A refusal named in the code is measured above. */
    @Test
    void everyRefusalIsMeasured() throws IOException {
        Pattern call = Pattern.compile("\\brefuse\\([^;]*?\"(incoming\\.[a-z0-9_.]+)\"");
        TreeSet<String> missing = new TreeSet<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path f : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                Matcher m = call.matcher(Files.readString(f));
                while (m.find()) if (!LINES.containsKey(m.group(1))) missing.add(m.group(1));
            }
        }
        assertEquals(new TreeSet<>(), missing, "add it to LINES with its longest arguments");
    }

    private static void check(Map<String, Integer> wide, Map<Integer, Integer> font, String what, String text) {
        int w = text.codePoints().map(c -> font.getOrDefault(c, 9)).sum();
        if (w > WIDTH) wide.put(what + ": " + text, w);
    }

    private static String say(JsonObject strings, String key, List<String> args) {
        String s = strings.get(key).getAsString();
        for (String a : args) s = s.replaceFirst("%s", Matcher.quoteReplacement(a.startsWith("@") ? strings.get(a.substring(1)).getAsString() : a));
        return s;
    }

    /** Advance of every character of the game's own font ({@code BitmapProvider}, {@code SpaceProvider}). */
    private static Map<Integer, Integer> font() throws IOException {
        Map<Integer, Integer> advance = new HashMap<>();
        for (String part : new String[]{"space", "default"}) {
            for (JsonElement e : json("/assets/minecraft/font/include/" + part + ".json").getAsJsonArray("providers")) {
                JsonObject p = e.getAsJsonObject();
                if (p.has("advances")) p.getAsJsonObject("advances").entrySet().forEach(a -> advance.putIfAbsent(a.getKey().codePointAt(0), a.getValue().getAsInt()));
                else bitmap(advance, p);
            }
        }
        return advance;
    }

    private static void bitmap(Map<Integer, Integer> advance, JsonObject p) throws IOException {
        BufferedImage image;
        try (InputStream in = open("/assets/minecraft/textures/" + p.get("file").getAsString().substring("minecraft:".length()))) {
            image = ImageIO.read(in);
        }
        JsonArray rows = p.getAsJsonArray("chars");
        int columns = rows.get(0).getAsString().codePointCount(0, rows.get(0).getAsString().length());
        int w = image.getWidth() / columns, h = image.getHeight() / rows.size();
        double scale = (p.has("height") ? p.get("height").getAsInt() : 8) / (double) h;
        for (int row = 0; row < rows.size(); row++) {
            int[] chars = rows.get(row).getAsString().codePoints().toArray();
            for (int column = 0; column < chars.length; column++) {
                if (chars[column] == 0) continue;
                int ink = w;
                while (ink > 0 && blank(image, column * w + ink - 1, row * h, h)) ink--;
                advance.putIfAbsent(chars[column], (int) (0.5 + ink * scale) + 1);
            }
        }
    }

    private static boolean blank(BufferedImage image, int x, int y, int h) {
        for (int i = 0; i < h; i++) if (image.getRGB(x, y + i) >>> 24 != 0) return false;
        return true;
    }

    private static JsonObject json(String path) throws IOException {
        try (InputStream in = open(path)) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static InputStream open(String path) {
        InputStream in = ActionBarTest.class.getResourceAsStream(path);
        assertNotNull(in, path);
        return in;
    }
}
