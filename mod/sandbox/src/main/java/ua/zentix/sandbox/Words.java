package ua.zentix.sandbox;

import java.util.List;
import java.util.Set;

/**
 * The sandbox's own words: the world, the camera, the time, the takes, and what the game itself can play. Any mod's words come from its
 * {@link SandboxPart}. Without Minecraft.
 * <ul>
 *   <li>{@code do <server command>} — an effect of any mod by a command of the server, run at the point ({@code do summon tnt ~ ~ ~}): new ground each time, the home point while a {@code scenery} or a {@code house} stands there; time — from it;</li>
 *   <li>{@code scenery grass|sand|dirt|paved|forest|roof|house|hill|street} — the surface and the same forest for comparing dust (first remove the house);
 *   house — a stone brick house beside the point (12 × 9 m, 6 m high, plank roof, a doorway and two window holes toward the
 *   point, its near wall 10 m east of it; {@code house open|door|glass|broken}: the wall variants, {@link #HOUSE_VARIANTS}): strike smoke stays outside its walls and rooms (camera in its room:
 *   {@code cam 16 1.6 270 1.6 180}); hill — a stone ridge 20 m high across the view 28–44 m south of the point (camera
 *   {@code cam 80 4 0 8}): smoke behind it is hidden by it; roof —
 *   a plank roof a meter above an empty room 21×21 and 3 m high (walls and floor of stone brick): a strike {@code blast <weapon> 1 5} — on the roof,
 *   a slab over the void;</li>
 *   <li>{@code house <height> [half-width] [top]} — a stone brick house under the point (height 0 — remove), by
 *       default 21×21 blocks; top — the roof block ({@code coarse_dirt} — a garden roof with loose earth);</li>
 *   <li>{@code fire [side]} — a fire: a square of netherrack with fire at the point;</li>
 *   <li>{@code pane <block>|off [distance]} — a wall of this block (a {@code minecraft:} id, with block state in brackets if
 *       needed) across the view, that many blocks in front of the camera (by default {@link #PANE_DISTANCE}), from the grass to
 *       above the frame; it follows the camera ({@code cam}, effects at a new place); {@code off} removes it: effects seen
 *       through glass, ice, leaves, bars and every other block;</li>
 *   <li>{@code mob <entity>|off [distance]} — a still, silent mob of this {@code minecraft:} type on the ground that many blocks in
 *       front of the camera toward the point (by default 15); it follows the camera like {@code pane}: effects behind a
 *       mob must stay hidden by it (with a shader pack entities reach the depth late);</li>
 *   <li>{@code graphics fast|fancy|fabulous} — the client's graphics mode (Fabulous: translucent terrain, particles, clouds and
 *       weather in their own targets);</li>
 *   <li>{@code target again|stencil} — the frame's own picture and depth made anew at the same size, with stencil as a mod with masks asks for it: the next
 *       ones get the old names, as they do in a player's game;</li>
 *   <li>{@code cam <distance> [height] [azimuth°] [look] [turn°]} — where the camera is: distance from the point, height above the
 *       ground, azimuth from the point (0 — south, 90 — west, as the player's turn), height of the look point above the ground, and a
 *       yaw turn after facing the point (180 — looking away from it);</li>
 *   <li>{@code stance stand|fly} — a standing player (body sway) or a flying observer (by default);</li>
 *   <li>{@code weather clear|rain} — weather for checking condensation in humid air;</li>
 *   <li>{@code air standard|light|<game tick> [real]} — the game time every following effect begins at: the mods' winds are functions of it;
 *       {@code real}: also for effects that run in the world as it is;</li>
 *   <li>{@code time day|night|<tick>}, {@code hud on|off}, {@code overlay on|off} — light, interface, model numbers;</li>
 *   <li>{@code track on|off} — the view keeps the effect's projectile ({@code launch}/{@code flight}) in the middle of the frame (as a player
 *       who follows it with zoom);</li>
 *   <li>{@code turn <deg/s> [from s] [until s]} — the view turns at this rate from that effect second, by the effect clock, and
 *       holds from {@code until} on (camera-turn clips, a quick turn that stops; {@code turn 0} stops);</li>
 *   <li>{@code walk <m/s> [from s] [until s]} — the camera goes straight ahead the way it looks, by the effect clock ({@code walk 0} stops);
 *       {@code aside} as the last word: to its right;</li>
 *   <li>{@code bob walk|<phase>|off} — the view sways as a walking player's, by the way of {@code walk} or held at a phase of the step (0–2);</li>
 *   <li>{@code film <name> <fps> <from s> <to s>} — the next effect as {@code clip.mp4} (ffmpeg), every frame at its exact second however long it
 *       takes to draw: client and server go frame by frame, sky clouds start the same;</li>
 *   <li>{@code later <s>|now <x0> <y0> <z0> <x1> <y1> <z1> <block>} — at that effect second of every following effect (or at
 *       once) the server fills this box with the block ({@code minecraft:} id, {@code air} to break or dig), so a wall falls, a pit
 *       opens or a door closes while the smoke is there; blocks from the point, y 0 the first above the ground; several may
 *       be armed; {@code later off} disarms them and puts the replaced blocks back;</li>
 *   <li>{@code later <s> server <command>} — the same for a server command: what {@code clear} would put out (a substation's oil);</li>
 *   <li>{@code trace <s>} — every frame for that many seconds of the clock, a {@code SANDBOX trace} log line: the view's
 *       yaw, the pall's rung and histories, its last GPU time and each cloud's volume slot ({@code trace 0} stops);</li>
 *   <li>{@code zoom <k>} — zoom ×k (1–256; 1 — no zoom): the field of view k times narrower (tangent of the half-angle), as in Ok Zoomer, —
 *       last, after all who change it;</li>
 *   <li>{@code shots <name> <seconds, comma-separated | none[@s]> [wav]} — frames and sound of the next effect: frames at those
 *       seconds from its start ({@code none}: sound only, from second {@code s} ≤ 0), sound — that many seconds ({@code wav}, 0 — no
 *       sound) in {@code fx/out/<name>/}.
 *       On a CPU renderer the world slows while frames are due (a frame takes ~0.3 s there), so each frame is taken within a
 *       fraction of a tick of its second; such a take's sound is not real-time, so {@code tools/sandbox.sh shot} records sound
 *       in a second, unslowed take of the same effect ({@code none});</li>
 *   <li>{@code server <command>} — a server command as the console gives it ({@code tick freeze}, {@code execute in … run tp …});
 *       {@code size <W>x<H>} — the window's size; {@code pause on|off} — the single-player pause; {@code snap <name>} — the frame
 *       now, whatever runs or stands, into {@code fx/out/snap/<name>.png};</li>
 *   <li>{@code again} — the last effect once more (after a hot code swap), {@code clear} — remove all effects,
 *       {@code reload} — reload resources (like F3+T: shaders, textures, sounds, language), {@code wait <ticks>}.</li>
 * </ul>
 */
final class Words {
    /** What the game itself plays. */
    static final Set<String> EFFECTS = Set.of("do", "fire", "vanilla");
    static final Set<String> ALL = Set.of("do", "cam", "stance", "weather", "air", "time", "hud", "overlay", "zoom", "track", "shots", "film", "walk", "bob", "again", "clear", "reload", "wait", "house", "scenery", "turn", "trace", "pane", "mob", "graphics", "target", "vanilla", "server", "size", "pause", "hide", "snap", "later", "fire");

    /**
     * {@code scenery house <variant>}: the wall scenes (tools/matter_scenes): {@code open} an open oak double door
     * (2 × 2, level with the room floor) and glass in both windows; {@code door} the door closed, glass in both windows (a sealed room); {@code glass} the
     * doorway walled up, glass in both windows; {@code broken} as {@code door} plus a 3 × 3 hole in the wall toward the point (it takes one glass block of the north window).
     * Without a variant the doorway and windows are plain holes.
     */
    public static final List<String> HOUSE_VARIANTS = List.of("open", "door", "glass", "broken");
    /** {@code pane}: the wall's distance in front of the camera by default, blocks. */
    public static final double PANE_DISTANCE = 4;
    /** {@code later}: the largest box, blocks. */
    public static final int LATER_VOLUME = 4096;

    private Words() {}

    /** Refuses a wrong command of these words. */
    static void check(Command c) {
        switch (c.verb()) {
            case "do" -> c.need(1, 64);
            case "vanilla" -> {
                c.need(1, 1);
                if (!List.of("tnt", "creeper").contains(c.args().getFirst())) throw new IllegalArgumentException("vanilla tnt|creeper");
            }
            case "fire" -> {
                c.need(0, 1);
                if (!c.args().isEmpty() && (c.number(0) < 1 || c.number(0) > 32)) throw new IllegalArgumentException("fire side 1–32");
            }
            case "cam" -> {
                c.need(1, 5);
                for (int i = 0; i < c.args().size(); i++) c.number(i);
            }
            case "time" -> {
                c.need(1, 1);
                // a tick, as in vanilla time set: an integer from 0
                if (!List.of("day", "night").contains(c.args().getFirst()) && (c.number(0) < 0 || c.number(0) > Integer.MAX_VALUE
                        || c.number(0) != Math.rint(c.number(0)))) throw new IllegalArgumentException("time — day, night or a tick (integer from 0)");
            }
            case "stance" -> {
                c.need(1, 1);
                if (!List.of("stand", "fly").contains(c.args().getFirst())) throw new IllegalArgumentException("stand or fly");
            }
            case "air" -> {
                c.need(1, 2);
                if (c.args().size() > 1 && !c.args().get(1).equals("real")) throw new IllegalArgumentException("air standard|light|<game tick> [real]");
                // the world's wind is a function of game time: standard (6.6 m/s at 10 m), light (2.9 m/s) or a tick
                if (!List.of("standard", "light").contains(c.args().getFirst()) && (c.number(0) < 0 || c.number(0) != Math.rint(c.number(0))))
                    throw new IllegalArgumentException("air standard|light|<game tick>");
            }
            case "weather" -> {
                c.need(1, 1);
                if (!List.of("clear", "rain").contains(c.args().getFirst())) throw new IllegalArgumentException("clear or rain");
            }
            case "graphics" -> {
                c.need(1, 1);
                if (!List.of("fast", "fancy", "fabulous").contains(c.args().getFirst())) throw new IllegalArgumentException("graphics fast|fancy|fabulous");
            }
            case "target" -> {
                c.need(1, 1);
                if (!List.of("again", "stencil").contains(c.args().getFirst())) throw new IllegalArgumentException("target again|stencil");
            }
            case "server" -> c.need(1, 64);
            case "size" -> {
                c.need(1, 1);
                if (!c.args().getFirst().matches("[1-9]\\d{2,3}x[1-9]\\d{2,3}")) throw new IllegalArgumentException("size <width>x<height>");
            }
            case "snap" -> {
                c.need(1, 5);
                for (int i = 1; i < c.args().size(); i++) c.number(i);
                if (!c.args().getFirst().matches("[A-Za-z0-9_][A-Za-z0-9_.-]*")) throw new IllegalArgumentException("name — letters, digits, _ . - (not starting with a dot)");
            }
            case "track" -> {
                c.need(1, 4);
                if (c.args().getFirst().equals("beside")) {
                    c.need(4, 4);
                    for (int i = 1; i <= 3; i++) c.number(i);
                } else if (c.args().size() != 1 || !List.of("on", "off").contains(c.args().getFirst())) throw new IllegalArgumentException("track on|off|beside <x> <y> <z>");
            }
            case "hud", "overlay", "pause", "hide" -> {
                c.need(1, 1);
                if (!List.of("on", "off").contains(c.args().getFirst())) throw new IllegalArgumentException("on or off");
            }
            case "zoom" -> {
                c.need(1, 1);
                if (c.number(0) < 1 || c.number(0) > 256) throw new IllegalArgumentException("zoom 1–256");
            }
            case "turn" -> {
                c.need(1, 3);
                if (Math.abs(c.number(0)) > 720) throw new IllegalArgumentException("turn rate -720..720 degrees per second");
                if (c.args().size() > 1 && c.number(1) < 0) throw new IllegalArgumentException("turn start >= 0 s");
                if (c.args().size() > 2 && c.number(2) < c.number(1)) throw new IllegalArgumentException("turn end >= its start");
            }
            case "bob" -> {
                c.need(1, 1);
                if (!List.of("walk", "off").contains(c.args().getFirst())) c.number(0);
            }
            case "walk" -> {
                if (c.args().size() > 1 && c.args().getLast().equals("aside")) c = new Command(c.verb(), c.args().subList(0, c.args().size() - 1));
                c.need(1, 3);
                if (Math.abs(c.number(0)) > 50) throw new IllegalArgumentException("walk -50–50 m/s");
                if (c.args().size() > 1 && c.number(1) < 0) throw new IllegalArgumentException("walk start >= 0 s");
                if (c.args().size() > 2 && c.number(2) < c.number(1)) throw new IllegalArgumentException("walk end >= its start");
            }
            case "film" -> {
                c.need(4, 5);
                if (c.args().size() == 5 && !c.args().getLast().equals("asis")) throw new IllegalArgumentException("film … asis: at the size the window has");
                if (!c.args().getFirst().matches("[A-Za-z0-9_][A-Za-z0-9_.-]*")) throw new IllegalArgumentException("name — letters, digits, _ . - (not starting with a dot)");
                if (c.number(1) < 1 || c.number(1) > 240) throw new IllegalArgumentException("film: 1–240 frames/s");
                if (c.number(3) <= c.number(2) || c.number(3) - c.number(2) > 600) throw new IllegalArgumentException("film <name> <fps> <from s> <to s>, at most 600 s");
            }
            case "later" -> {
                if (c.args().size() > 2 && c.args().get(1).equals("server")) {
                    if (c.number(0) < 0) throw new IllegalArgumentException("later <effect second ≥ 0> server <command>");
                    break;
                }
                c.need(1, 8);
                if (c.args().getFirst().equals("off")) {
                    c.need(1, 1);
                    break;
                }
                c.need(8, 8);
                if (!c.args().getFirst().equals("now") && c.number(0) < 0) throw new IllegalArgumentException("later <effect second ≥ 0>|now <x0> <y0> <z0> <x1> <y1> <z1> <block> | off");
                long volume = 1;
                for (int i = 1; i <= 3; i++) {
                    if (c.number(i) != Math.rint(c.number(i)) || c.number(i + 3) != Math.rint(c.number(i + 3)) || c.number(i + 3) < c.number(i)
                            || Math.abs(c.number(i)) > 64 || Math.abs(c.number(i + 3)) > 64) throw new IllegalArgumentException("later box: whole blocks within 64 of the point, corners in order");
                    volume *= (long) (c.number(i + 3) - c.number(i)) + 1;
                }
                if (volume > LATER_VOLUME) throw new IllegalArgumentException("later box at most " + LATER_VOLUME + " blocks");
                if (!c.args().getLast().matches("[a-z0-9_]+(\\[[a-z0-9_=,]+])?")) throw new IllegalArgumentException("later … <block>: a minecraft block");
            }
            case "trace" -> {
                c.need(1, 1);
                if (c.number(0) < 0 || c.number(0) > 600) throw new IllegalArgumentException("trace 0–600 s");
            }
            case "shots" -> {
                c.need(2, 3);
                // one directory under fx/out, as sandbox.sh checks: "." or ".." would point the take's replacement at fx/out or fx
                if (!c.args().getFirst().matches("[A-Za-z0-9_][A-Za-z0-9_.-]*")) throw new IllegalArgumentException("name — letters, digits, _ . - (not starting with a dot)");
                times(c);
                if (c.args().size() > 2 && (c.number(2) < 0 || c.number(2) > 120)) throw new IllegalArgumentException("sound 0–120 s");
            }
            case "wait" -> {
                c.need(1, 1);
                c.number(0);
            }
            case "house" -> {
                c.need(1, 3);
                if (c.args().size() > 2 && !c.args().get(2).matches("[a-z0-9_]+")) throw new IllegalArgumentException("top — a minecraft block: " + c.args().get(2));
                if (c.number(0) < 0 || c.number(0) > 50) throw new IllegalArgumentException("house height 0–50");
                if (c.number(1, 10) < 1 || c.number(1, 10) > 12) throw new IllegalArgumentException("half-width 1–12");
            }
            case "scenery" -> {
                c.need(1, 2);
                if (!List.of("grass", "sand", "dirt", "paved", "forest", "roof", "house", "hill", "street").contains(c.args().getFirst()))
                    throw new IllegalArgumentException("scenery grass|sand|dirt|paved|forest|roof|house|hill|street");
                if (c.args().size() > 1 && !(c.args().getFirst().equals("house") && HOUSE_VARIANTS.contains(c.args().get(1))))
                    throw new IllegalArgumentException("scenery house [" + String.join("|", HOUSE_VARIANTS) + "]");
            }
            case "pane" -> {
                c.need(1, 2);
                if (!c.args().getFirst().matches("off|[a-z0-9_]+(\\[[a-z0-9_=,]+])?")) throw new IllegalArgumentException("pane <block>|off [distance]");
                // the wall spans the frame at that distance: beyond 16 blocks it exceeds vanilla's fill limit (32768 blocks)
                if (c.args().size() > 1 && (c.number(1) < 1 || c.number(1) > 16)) throw new IllegalArgumentException("pane distance 1–16 blocks");
            }
            case "mob" -> {
                c.need(1, 2);
                if (!c.args().getFirst().matches("off|[a-z0-9_]+")) throw new IllegalArgumentException("mob <entity>|off [distance]");
                if (c.args().size() > 1 && (c.number(1) < 2 || c.number(1) > 100)) throw new IllegalArgumentException("mob distance 2–100 blocks");
            }
            case "again", "clear", "reload" -> c.need(0, 0);
            default -> throw new IllegalArgumentException("no command " + c.verb());
        }
    }

    /**
     * {@code shots}: second the sound starts from, relative to the effect: the first frame's second if before the effect
     * (−10…0), otherwise 0; a sound-only take ({@code none@<s>}) states it.
     */
    static double audioFrom(Command c) {
        String a = c.args().get(1);
        if (a.equals("none")) return 0;
        if (a.startsWith("none@")) {
            double from;
            try {
                from = Double.parseDouble(a.substring(5));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("sound-only take — none or none@<seconds before the effect>: " + a);
            }
            if (from < -10 || from > 0) throw new IllegalArgumentException("sound start −10…0 s");
            return from;
        }
        if (!a.startsWith("none")) return Math.min(0, times(c)[0]);
        throw new IllegalArgumentException("sound-only take — none or none@<seconds before the effect>: " + a);
    }

    /** {@code shots}: frame seconds in ascending order. */
    static double[] times(Command c) {
        if (c.args().get(1).startsWith("none")) {
            audioFrom(c);
            return new double[0];
        }
        String[] parts = c.args().get(1).split(",");
        double[] t = new double[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                t[i] = Double.parseDouble(parts[i].split("@", 2)[0]);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("frame time — seconds separated by commas: " + c.args().get(1));
            }
            // before the effect starts (−10…0 s) — only for an effect whose start is known in advance (nuke … near: the front's arrival)
            if (t[i] < -10 || t[i] > 3700) throw new IllegalArgumentException("frame time −10…3700 s");
            if (i > 0 && t[i] < t[i - 1]) throw new IllegalArgumentException("frame times must ascend");
        }
        return t;
    }

    /**
     * {@code shots}: time of day of each frame ({@code <seconds>@<day time>}, e.g. {@code 130@12500,130.5@12550}), −1 where
     * none is given: a dusk strip in one take, the cloud nearly unchanged between frames.
     */
    static long[] dayTimes(Command c) {
        if (c.args().get(1).startsWith("none")) return new long[0];
        String[] parts = c.args().get(1).split(",");
        long[] d = new long[parts.length];
        for (int i = 0; i < parts.length; i++) {
            String[] at = parts[i].split("@", 2);
            try {
                d[i] = at.length > 1 ? Long.parseLong(at[1]) : -1;
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("frame day time — an integer tick after @: " + parts[i]);
            }
            if (at.length > 1 && d[i] < 0) throw new IllegalArgumentException("frame day time — a tick from 0: " + parts[i]);
        }
        return d;
    }

    /** {@code film}: the seconds of its frames. */
    static double[] filmed(Command c) {
        double fps = c.number(1), from = c.number(2);
        double[] t = new double[(int) Math.floor((c.number(3) - from) * fps + 1e-6) + 1];
        for (int i = 0; i < t.length; i++) t[i] = from + i / fps;
        return t;
    }
}
