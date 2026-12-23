package ua.zentix.incoming.scenario;

import ua.zentix.incoming.strike.WeaponSpec;
import ua.zentix.incoming.strike.WeaponType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Command of the effects sandbox ({@link Sandbox}, {@code /fx …} in chat or a line of the file {@code fx/inbox/*.cmd}), without
 * Minecraft: parsing a line into an action. Words:
 * <ul>
 *   <li>{@code blast <weapon> [seed] [height]} — an explosion on the client only: the explosion packet at the sandbox point, as from
 *       the server (picture and sound; no server craters, fire or debris — the ground stays, the explosion can be repeated); height —
 *       above the ground, m (a strike on a roof — at the height of the {@code house}, otherwise — a point in the air above the grass); the last word
 *       {@code water} — a strike into a pond {@link #POND}×{@link #POND} blocks, depth {@link #POND_DEPTH} (water on the server and
 *       client, the ground in the packet — water; {@code clear} returns the grass);</li>
 *   <li>{@code scenery grass|sand|dirt|paved|forest|roof|house|hill|street} — the surface and the same forest for comparing dust (first remove the house);
 *   house — a stone brick house beside the point (12 × 9 m, 6 m high, plank roof, a doorway and two window holes toward the
 *   point, its near wall 10 m east of it; {@code house open|door|glass|broken}: the wall variants, {@link #HOUSE_VARIANTS}): strike smoke stays outside its walls and rooms (camera in its room:
 *   {@code cam 16 1.6 270 1.6 180}); hill — a stone ridge 20 m high across the view 28–44 m south of the point (camera
 *   {@code cam 80 4 0 8}): smoke behind it is hidden by it; roof —
 *   a plank roof a meter above an empty room 21×21 and 3 m high (walls and floor of stone brick): a strike {@code blast <weapon> 1 5} — on the roof,
 *   a slab over the void;</li>
 *   <li>{@code house <height> [half-width] [top]} — a stone brick house under the point (height 0 — remove), by
 *       default 21×21 blocks; top — the roof block ({@code coarse_dirt} — a garden roof with loose earth);</li>
 *   <li>{@code real <weapon> [deck <m> | houses | roof | pit <m> [n]]} — a real warhead explosion on the server (crater, fires, debris)
 *   at a new place; {@code deck} — a strike at the middle of a bridge: a stone deck that many meters above a riverbed with water (slab
 *   breach); {@code houses} — at the plank house of the {@code debris} scene (houses and oaks nearby): what catches fire and how it smokes;
 *   {@code roof} — the same houses, a strike at the middle of the plank roof: where it falls and where the fuel burns; {@code masonry} — the same houses,
 *   a strike at the middle of the concrete roof of a stone brick house, with a paved road around (city, ±48 m): dust of the breached slab;
 *   {@code town} — a stone brick block on paving (houses 10×10×12 m, streets 6 m wide along X and Z, ±48 m), a strike at
 *   the intersection: wind at ground level in the street ({@code LocalWind}); {@code block} — a four-storey brick block of flats
 *   on paving (16 × 8 m), the strike inside a ground-floor flat: the collapse of what lost support;</li>
 *   <li>{@code nuke <kt> [air|ground] [near [meters]] [also <dx> <dz> <delay s>]...} — a nuclear detonation without flight
 *       ({@code /incoming nuke now}) at a new
 *       place; with {@code near} — the view from the camera: the houses and oaks of the {@code debris} scene at the point, the detonation that many meters to the north; {@code town} — a town there
 *       (by default {@link #NEAR_RANGE}), effect time — from the arrival of the front at the houses (frames also before it, from −10 s));</li>
 *   <li>{@code lab <scene> [cam]} — a scene of the libraries' lab ({@code LabScene.ALL}) at a new place, seen from the scene's own eye, with
 *       {@code cam} from the sandbox's camera; time — from its start;</li>
 *   <li>{@code icbm} — an ICBM launch from a pad at the point, target 40 km north: the whole first-stage burn; time — from ignition;</li>
 *   <li>{@code airburst [seed]} — the burst of an anti-aircraft missile in the air above the point;</li>
 *   <li>{@code sam} — a SAM at the point (loaded) and a Shahed flying through it from the north; time — from the launch of the anti-aircraft missile
 *       (trail, launch cloud, engine sound — like the {@code sam-side} scene of the probe);</li>
 *   <li>{@code raid [count] [radius] [seconds between] [weapon] [water]} — a raid: explosions (by default Shaheds) only at the
 *       client (like {@code blast}) in a circle of the radius around the point, one after another (by default 16 in 45 s at 120 m) — the cost of
 *       the smoke of many strikes in the frame; {@code water} — into the pond, as with {@code blast} (a Grad salvo on the water by the shore: the radius —
 *       no more than half the pond);</li>
 *   <li>{@code launch <weapon>} — a launch from a launcher at the point; time — from the first movement of the projectile;</li>
 *   <li>{@code flight <weapon> [from, blocks]} — a projectile passes over the point in a straight line: a launch that many blocks to the south
 *       (by default {@link #FLIGHT_FROM}), the target — as many to the north; for a weapon with an operator route (Shahed, missile,
 *       Lancet) the route point is the point itself ({@link #order}); time — from the nearest place to it; for {@code launch} and
 *       {@code flight} the last word {@code own} — a launch by the player (own projectiles: the list and marks on screen);</li>
 *   <li>{@code approach <weapon> [count] [from, blocks]} — a salvo of {@code count} (1–8, by default 4) at the point itself,
 *       launched that many blocks to the south (by default {@link #APPROACH_FROM}), through a route point halfway (without
 *       one a Shahed or missile loops behind the shooter); time — from the moment the first round is within
 *       {@link #APPROACH_LEG} blocks of the point (the missile's approach strip): the camera at the target sees each round
 *       come in;</li>
 *   <li>{@code spent <weapon> [height]} — a spent booster ({@code SpentBoosterEntity}) at the height above the point (by
 *       default 20 m): it falls tumbling and lies; time — from the end of its engine's work (hot nozzle, {@code NozzleGlow});</li>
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
 *   <li>{@code cam <distance> [height] [azimuth°] [look] [turn°]} — where the camera is: distance from the point, height above the
 *       ground, azimuth from the point (0 — south, 90 — west, as the player's turn), height of the look point above the ground, and a
 *       yaw turn after facing the point (180 — looking away from it);</li>
 *   <li>{@code stance stand|fly} — a standing player (body sway) or a flying observer (by default);</li>
 *   <li>{@code weather clear|rain} — weather for checking condensation in humid air;</li>
 *   <li>{@code collapse on|off} — the server's collapse setting: the same strike with and without what lost support falling;</li>
 *   <li>{@code time day|night|<tick>}, {@code hud on|off}, {@code overlay on|off} — light, interface, model numbers;</li>
 *   <li>{@code track on|off} — the view keeps the effect's projectile ({@code launch}/{@code flight}) in the middle of the frame (as a player
 *       who follows it with zoom);</li>
 *   <li>{@code turn <deg/s> [from s] [until s]} — the view turns at this rate from that effect second, by the effect clock, and
 *       holds from {@code until} on (camera-turn clips, a quick turn that stops; {@code turn 0} stops);</li>
 *   <li>{@code walk <m/s> [from s] [until s]} — the camera goes straight ahead the way it looks, by the effect clock ({@code walk 0} stops);</li>
 *   <li>{@code film <name> <fps> <from s> <to s>} — the next effect as {@code clip.mp4} (ffmpeg), every frame at its exact second however long it
 *       takes to draw: client and server go frame by frame, sky clouds start the same;</li>
 *   <li>{@code rejoin seek|join <s>} — at that effect second of every following effect (until {@code rejoin off}) the client
 *       forgets its live state as a Flashback seek does ({@code seek}: {@code IncomingClient.rewound}, the server's cloud list
 *       built again at its ages) or as a player joining late ({@code join}: {@code IncomingClient.resetSession}, then the
 *       server sends the cloud list anew), to compare with a live take; only
 *       server strikes ({@code real}) are on the server's list;</li>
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
 *       now, whatever runs or stands, into {@code fx/out/snap/<name>.png};
 *       {@code feed on|off} — with {@code INCOMING_VISTA=1}, a television 3 m before {@code cam 45 …} with the picture of a camera 35 m
 *       east of the point;</li>
 *   <li>{@code diag <key>=<value>} — one pall-pass diagnostic, as the client scenario's {@code diag:} step ({@code PallSteps}:
 *       {@code rung=<n>} a fixed quality rung, {@code history=0} raw rays, {@code composite=4} no pall air, …);</li>
 *   <li>{@code again} — the last effect once more (after a hot code swap), {@code clear} — remove all effects,
 *       {@code reload} — reload resources (like F3+T: shaders, textures, sounds, language), {@code wait <ticks>}.</li>
 * </ul>
 */
record SandboxCommand(Verb verb, List<String> args) {
    /** {@code nuke … near}: detonation distance from the houses by default — as in the {@code debris} scene (2 km). */
    static final double NEAR_RANGE = 2000;
    /** {@code launch}: the target — that many blocks north of the point (−Z). */
    static final int LAUNCH_RANGE = 3000;
    /** {@code flight}: the launch — that many blocks south of the point (+Z), the target — as many to the north (−Z). */
    static final int FLIGHT_FROM = 600;
    /** {@code approach}: the launch — that many blocks south of the point by default. */
    static final int APPROACH_FROM = 3000;
    /** {@code approach}: the effect clock starts when the first round is this close to the point, blocks. */
    static final int APPROACH_LEG = 512;
    /** {@code blast … water}: side and depth of the pond, blocks (the pond is wider than the Shahed's column and spray ring). */
    static final int POND = 64, POND_DEPTH = 4;
    /**
     * {@code scenery house <variant>}: the wall scenes (tools/matter_scenes): {@code open} an open oak double door
     * (2 × 2, level with the room floor) and glass in both windows; {@code door} the door closed, glass in both windows (a sealed room); {@code glass} the
     * doorway walled up, glass in both windows; {@code broken} as {@code door} plus a 3 × 3 hole in the wall toward the point (it takes one glass block of the north window).
     * Without a variant the doorway and windows are plain holes.
     */
    static final List<String> HOUSE_VARIANTS = List.of("open", "door", "glass", "broken");
    /** {@code pane}: the wall's distance in front of the camera by default, blocks. */
    static final double PANE_DISTANCE = 4;
    /** {@code later}: the largest box, blocks. */
    static final int LATER_VOLUME = 4096;

    enum Verb { LAB, ICBM, ARRIVAL, BLAST, REAL, NUKE, AIRBURST, LAUNCH, FLIGHT, APPROACH, FIRE, SPENT, CAM, STANCE, WEATHER, AIR, TIME, HUD, OVERLAY, ZOOM, TRACK, SHOTS, FILM, WALK, AGAIN, CLEAR, RELOAD, WAIT, RAID, SAM, HOUSE, SCENERY, SURFACE, TURN, TRACE, UI, COLLAPSE, PANE, MOB, GRAPHICS, DIAG, VANILLA, INBOUND, SERVER, SIZE, PAUSE, SNAP, FEED, REJOIN, LATER }

    /** An effect (repeated by {@code again} and captured by {@code shots}). */
    boolean effect() {
        return switch (verb) {
            case LAB, ICBM, ARRIVAL, BLAST, REAL, NUKE, AIRBURST, LAUNCH, FLIGHT, APPROACH, FIRE, SPENT, RAID, SAM, SURFACE, UI, VANILLA, INBOUND -> true;
            default -> false;
        };
    }

    /** A launch by the player ({@code own} as the last word): the player owns the projectile — the list and marks of projectiles on screen, as in the game. */
    boolean own() {
        return (verb == Verb.LAUNCH || verb == Verb.FLIGHT || verb == Verb.INBOUND) && args.size() > 1 && args.getLast().equals("own");
    }

    static SandboxCommand parse(String line) {
        String s = line.strip();
        if (s.startsWith("/")) s = s.substring(1);
        if (s.startsWith("fx ")) s = s.substring(3).strip();
        String[] w = s.split("\\s+");
        if (w.length == 0 || w[0].isEmpty()) throw new IllegalArgumentException("empty command");
        Verb verb;
        try {
            verb = Verb.valueOf(w[0].toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("no command " + w[0]);
        }
        List<String> args = new ArrayList<>(List.of(w).subList(1, w.length));
        SandboxCommand c = new SandboxCommand(verb, List.copyOf(args));
        c.check();
        return c;
    }

    private void check() {
        switch (verb) {
            case ICBM -> need(0, 0);
            case ARRIVAL -> {
                need(0, 2);
                if (number(0, 1) < 1 || number(0, 1) > 128) throw new IllegalArgumentException("arrival [1–128] [flash]");
                if (args.size() > 1 && !args.get(1).equals("flash")) throw new IllegalArgumentException("arrival [1–128] [flash]");
            }
            case UI -> {
                need(1, 1);
                if (!List.of("remote", "map", "review", "keyboard", "air", "mapair").contains(args.getFirst())) throw new IllegalArgumentException("ui remote|map|review|keyboard|air|mapair");
            }
            case BLAST, REAL -> {
                need(1, verb == Verb.BLAST && water() || verb == Verb.REAL && args.size() > 1 && args.get(1).equals("pit") ? 4 : 3);
                WeaponType w = weapon();
                if (w == WeaponType.NUKE) throw new IllegalArgumentException("for a nuke use nuke <kt>");
                if (verb == Verb.REAL) {
                    if (town() || field() ? args.size() > 3 || args.size() == 3 && !args.get(2).matches("([1-9]|1[0-2])")
                            : on() != null ? args.size() != 3 || !args.get(2).matches("[a-z0-9_]+")
                            : houses() || roof() || masonry() || block() || sealed() || paved() || street() || substation() ? args.size() != 2
                            : pit() > 0 ? pit() < 2 || pit() > 30 || pitRounds() < 1 || pitRounds() > 12
                            : args.size() > 1 && (args.size() != 3 || !List.of("deck", "concrete").contains(args.get(1)) || number(2) < 1 || number(2) > 6)) {
                        throw new IllegalArgumentException("real <weapon> [deck|concrete <1–6 m> | houses | roof | masonry | town [1–12] | field [1–12] | block | sealed | paved | street | substation | on <block>"
                                + " | pit <2–30 m> [1–12]]");
                    }
                    break;
                }
                int n = args.size() - (water() ? 1 : 0);
                if (n > 1) seedAt(1);
                if (n > 2 && (number(2) < 0 || number(2) > 200)) throw new IllegalArgumentException("height 0–200 m");
            }
            case APPROACH -> {
                need(1, 3);
                weapon();
                if (args.size() > 1 && !(number(1) >= 1 && number(1) <= 8)) throw new IllegalArgumentException("count 1–8");
                if (args.size() > 2 && !(number(2) >= 600 && number(2) <= 5000)) throw new IllegalArgumentException("from the point 600–5000 blocks");
            }
            case LAUNCH, FLIGHT, INBOUND -> {
                need(1, own() ? 3 : 2);
                weapon();
                if (args.size() > (own() ? 2 : 1) && !(number(1) >= 50 && number(1) <= 5000)) throw new IllegalArgumentException("from the point 50–5000 blocks");
            }
            case NUKE -> {
                int n = baseEnd();
                if (n < 1 || n > 5) throw new IllegalArgumentException("nuke: arguments 1–5 before also");
                int kt = (int) number(0);
                if (kt < 1 || kt > 1000) throw new IllegalArgumentException("yield 1–1000 kt");
                if (flashCamera()) {
                    need(3, 3);
                    if (!List.of("open", "sealed", "window", "torch").contains(args.get(2))) throw new IllegalArgumentException("camera open|sealed|window|torch");
                    break;
                }
                int i = 1;
                if (n > i && List.of("air", "ground").contains(args.get(i))) i++;
                if (n > i && args.get(i).equals("near")) {
                    i++;
                    if (n > i && !SITES.contains(args.get(i)) && (number(i) < 100 || number(i) > 10000)) throw new IllegalArgumentException("near distance 100–10000 m");
                    if (n > i && !SITES.contains(args.get(i))) i++;
                    if (n > i && SITES.contains(args.get(i))) i++;
                }
                if (n > i) throw new IllegalArgumentException("nuke <kt> [air|ground] [near [meters] [dry|town]] [also <dx> <dz> <delay s>]...");
                if ((args.size() - n) % 4 != 0 || (args.size() - n) / 4 > ALSO_MAX) throw new IllegalArgumentException("also <dx> <dz> <delay s>, at most " + ALSO_MAX);
                for (int g = n; g < args.size(); g += 4) {
                    if (!args.get(g).equals("also")) throw new IllegalArgumentException("also <dx> <dz> <delay s>");
                    if (Math.abs(number(g + 1)) > 20000 || Math.abs(number(g + 2)) > 20000) throw new IllegalArgumentException("also offset within 20 km");
                    if (number(g + 3) < 0 || number(g + 3) > 3600) throw new IllegalArgumentException("also delay 0–3600 s");
                }
            }
            case RAID -> {
                need(0, water() ? 5 : 4);
                if (args.size() > 3 && !(args.size() == 4 && water())) weaponAt(3);
                if (water() && number(1, 120) > POND / 2.0) throw new IllegalArgumentException("into the pond — radius up to " + POND / 2 + " m");
                // up to 300: the smoke probe's raid gate (300 strikes from inside, 500 m and 1 km)
                if (number(0, 16) < 1 || number(0, 16) > 300) throw new IllegalArgumentException("explosions 1–300");
                if (number(1, 120) < 10 || number(1, 120) > 400) throw new IllegalArgumentException("radius 10–400 m");
                if (number(2, 3) < 0 || number(2, 3) > 30) throw new IllegalArgumentException("between explosions 0–30 s");
            }
            case SAM -> need(0, 0);
            case LAB -> {
                need(1, 2);
                if (args.size() == 2 && !args.get(1).equals("cam")) throw new IllegalArgumentException("lab <scene> [cam]");
            }
            case VANILLA -> {
                need(1, 1);
                if (!List.of("tnt", "creeper").contains(args.getFirst())) throw new IllegalArgumentException("vanilla tnt|creeper");
            }
            case AIRBURST -> {
                need(0, 1);
                if (!args.isEmpty()) seed();
            }
            case SPENT -> {
                need(1, 2);
                var booster = weapon().spec().airframe().article().booster();
                if (booster == null || booster.jettison() <= 0) throw new IllegalArgumentException("this weapon has no jettisonable booster");
                if (args.size() > 1 && (number(1) < 0 || number(1) > 200)) throw new IllegalArgumentException("height 0–200 m");
            }
            case SURFACE -> {
                need(1, 2);
                if (!(number(0) > 0 && number(0) <= 1)) throw new IllegalArgumentException("surface depth: 0 < depth <= 1");
                if (args.size() > 1 && !List.of("black", "gray").contains(args.get(1))) throw new IllegalArgumentException("surface <depth> [black|gray]");
            }
            case FIRE -> {
                need(0, 1);
                if (!args.isEmpty() && (number(0) < 1 || number(0) > 32)) throw new IllegalArgumentException("fire side 1–32");
            }
            case CAM -> {
                need(1, 5);
                for (int i = 0; i < args.size(); i++) number(i);
            }
            case TIME -> {
                need(1, 1);
                // a tick, as in vanilla time set: an integer from 0
                if (!List.of("day", "night").contains(args.getFirst()) && (number(0) < 0 || number(0) > Integer.MAX_VALUE
                        || number(0) != Math.rint(number(0)))) throw new IllegalArgumentException("time — day, night or a tick (integer from 0)");
            }
            case STANCE -> {
                need(1, 1);
                if (!List.of("stand", "fly").contains(args.getFirst())) throw new IllegalArgumentException("stand or fly");
            }
            case AIR -> {
                need(1, 2);
                if (args.size() > 1 && !args.get(1).equals("real")) throw new IllegalArgumentException("air standard|light|<game tick> [real]");
                // the world's wind is a function of game time: standard (6.6 m/s at 10 m), light (2.9 m/s) or a tick
                if (!List.of("standard", "light").contains(args.getFirst()) && (number(0) < 0 || number(0) != Math.rint(number(0))))
                    throw new IllegalArgumentException("air standard|light|<game tick>");
            }
            case WEATHER -> {
                need(1, 1);
                if (!List.of("clear", "rain").contains(args.getFirst())) throw new IllegalArgumentException("clear or rain");
            }
            case GRAPHICS -> {
                need(1, 1);
                if (!List.of("fast", "fancy", "fabulous").contains(args.getFirst())) throw new IllegalArgumentException("graphics fast|fancy|fabulous");
            }
            case DIAG -> {
                need(1, 1);
                if (!args.getFirst().matches("[a-z]+=\\S+")) throw new IllegalArgumentException("diag <key>=<value>");
            }
            case COLLAPSE -> {
                need(1, 1);
                if (!List.of("on", "off").contains(args.getFirst())) throw new IllegalArgumentException("collapse on|off");
            }
            case SERVER -> need(1, 64);
            case SIZE -> {
                need(1, 1);
                if (!args.getFirst().matches("[1-9]\\d{2,3}x[1-9]\\d{2,3}")) throw new IllegalArgumentException("size <width>x<height>");
            }
            case SNAP -> {
                need(1, 1);
                if (!args.getFirst().matches("[A-Za-z0-9_][A-Za-z0-9_.-]*")) throw new IllegalArgumentException("name — letters, digits, _ . - (not starting with a dot)");
            }
            case HUD, OVERLAY, TRACK, PAUSE, FEED -> {
                need(1, 1);
                if (!List.of("on", "off").contains(args.getFirst())) throw new IllegalArgumentException("on or off");
            }
            case ZOOM -> {
                need(1, 1);
                if (number(0) < 1 || number(0) > 256) throw new IllegalArgumentException("zoom 1–256");
            }
            case TURN -> {
                need(1, 3);
                if (Math.abs(number(0)) > 720) throw new IllegalArgumentException("turn rate -720..720 degrees per second");
                if (args.size() > 1 && number(1) < 0) throw new IllegalArgumentException("turn start >= 0 s");
                if (args.size() > 2 && number(2) < number(1)) throw new IllegalArgumentException("turn end >= its start");
            }
            case WALK -> {
                need(1, 3);
                if (Math.abs(number(0)) > 50) throw new IllegalArgumentException("walk -50–50 m/s");
                if (args.size() > 1 && number(1) < 0) throw new IllegalArgumentException("walk start >= 0 s");
                if (args.size() > 2 && number(2) < number(1)) throw new IllegalArgumentException("walk end >= its start");
            }
            case FILM -> {
                need(4, 4);
                if (!args.getFirst().matches("[A-Za-z0-9_][A-Za-z0-9_.-]*")) throw new IllegalArgumentException("name — letters, digits, _ . - (not starting with a dot)");
                if (number(1) < 1 || number(1) > 60) throw new IllegalArgumentException("film: 1–60 frames/s");
                if (number(3) <= number(2) || number(3) - number(2) > 600) throw new IllegalArgumentException("film <name> <fps> <from s> <to s>, at most 600 s");
            }
            case LATER -> {
                if (args.size() > 2 && args.get(1).equals("server")) {
                    if (number(0) < 0) throw new IllegalArgumentException("later <effect second ≥ 0> server <command>");
                    break;
                }
                need(1, 8);
                if (args.getFirst().equals("off")) {
                    need(1, 1);
                    break;
                }
                need(8, 8);
                if (!args.getFirst().equals("now") && number(0) < 0) throw new IllegalArgumentException("later <effect second ≥ 0>|now <x0> <y0> <z0> <x1> <y1> <z1> <block> | off");
                long volume = 1;
                for (int i = 1; i <= 3; i++) {
                    if (number(i) != Math.rint(number(i)) || number(i + 3) != Math.rint(number(i + 3)) || number(i + 3) < number(i)
                            || Math.abs(number(i)) > 64 || Math.abs(number(i + 3)) > 64) throw new IllegalArgumentException("later box: whole blocks within 64 of the point, corners in order");
                    volume *= (long) (number(i + 3) - number(i)) + 1;
                }
                if (volume > LATER_VOLUME) throw new IllegalArgumentException("later box at most " + LATER_VOLUME + " blocks");
                if (!args.getLast().matches("[a-z0-9_]+(\\[[a-z0-9_=,]+])?")) throw new IllegalArgumentException("later … <block>: a minecraft block");
            }
            case REJOIN -> {
                need(1, 2);
                if (!List.of("seek", "join", "off").contains(args.getFirst())) throw new IllegalArgumentException("rejoin seek|join <s> | off");
                if (!args.getFirst().equals("off") && (args.size() < 2 || number(1) <= 0)) throw new IllegalArgumentException("rejoin seek|join <effect second > 0>");
            }
            case TRACE -> {
                need(1, 1);
                if (number(0) < 0 || number(0) > 600) throw new IllegalArgumentException("trace 0–600 s");
            }
            case SHOTS -> {
                need(2, 3);
                // one directory under fx/out, as sandbox.sh checks: "." or ".." would point the take's replacement at fx/out or fx
                if (!args.getFirst().matches("[A-Za-z0-9_][A-Za-z0-9_.-]*")) throw new IllegalArgumentException("name — letters, digits, _ . - (not starting with a dot)");
                times();
                if (args.size() > 2 && (number(2) < 0 || number(2) > 120)) throw new IllegalArgumentException("sound 0–120 s");
            }
            case WAIT -> {
                need(1, 1);
                number(0);
            }
            case HOUSE -> {
                need(1, 3);
                if (args.size() > 2 && !args.get(2).matches("[a-z0-9_]+")) throw new IllegalArgumentException("top — a minecraft block: " + args.get(2));
                if (number(0) < 0 || number(0) > 50) throw new IllegalArgumentException("house height 0–50");
                if (number(1, 10) < 1 || number(1, 10) > 12) throw new IllegalArgumentException("half-width 1–12");
            }
            case SCENERY -> {
                need(1, 2);
                if (!List.of("grass", "sand", "dirt", "paved", "forest", "roof", "house", "hill", "street").contains(args.getFirst()))
                    throw new IllegalArgumentException("scenery grass|sand|dirt|paved|forest|roof|house|hill|street");
                if (args.size() > 1 && !(args.getFirst().equals("house") && HOUSE_VARIANTS.contains(args.get(1))))
                    throw new IllegalArgumentException("scenery house [" + String.join("|", HOUSE_VARIANTS) + "]");
            }
            case PANE -> {
                need(1, 2);
                if (!args.getFirst().matches("off|[a-z0-9_]+(\\[[a-z0-9_=,]+])?")) throw new IllegalArgumentException("pane <block>|off [distance]");
                // the wall spans the frame at that distance: beyond 16 blocks it exceeds vanilla's fill limit (32768 blocks)
                if (args.size() > 1 && (number(1) < 1 || number(1) > 16)) throw new IllegalArgumentException("pane distance 1–16 blocks");
            }
            case MOB -> {
                need(1, 2);
                if (!args.getFirst().matches("off|[a-z0-9_]+")) throw new IllegalArgumentException("mob <entity>|off [distance]");
                if (args.size() > 1 && (number(1) < 2 || number(1) > 100)) throw new IllegalArgumentException("mob distance 2–100 blocks");
            }
            case AGAIN, CLEAR, RELOAD -> need(0, 0);
        }
    }

    /** {@code blast … water}, {@code raid … water}: a strike into the pond. */
    boolean water() {
        return (verb == Verb.BLAST && args.size() > 1 || verb == Verb.RAID) && !args.isEmpty() && args.getLast().equals("water");
    }

    /** {@code raid}: the raid's weapon (by default Shahed). */
    WeaponType raidWeapon() {
        return args.size() > 3 && !args.get(3).equals("water") ? weaponAt(3) : WeaponType.DRONE;
    }

    /** Fixed flash-camera regression scene; a client detonation, no server damage. */
    boolean flashCamera() { return verb == Verb.NUKE && args.size() > 1 && args.get(1).equals("camera"); }

    /** {@code nuke}: an air burst. */
    boolean air() {
        return args.contains("air");
    }

    /** {@code nuke … near}: the view from the camera. */
    boolean near() {
        return verb == Verb.NUKE && args.contains("near");
    }

    /** {@code nuke … near [meters]}: detonation distance from the houses. */
    double nearRange() {
        int i = args.indexOf("near");
        return i >= 0 && args.size() > i + 1 && !SITES.contains(args.get(i + 1)) ? number(i + 1) : NEAR_RANGE;
    }

    /** {@code nuke … near … dry}: the site in a savanna (cured grass, {@code Kindling}). */
    boolean dry() {
        return near() && args.get(baseEnd() - 1).equals("dry");
    }

    /** {@code nuke … near … town}: the town of {@code real … town} on its paving in place of the houses. */
    boolean nearTown() {
        return near() && args.get(baseEnd() - 1).equals("town");
    }

    /** What {@code nuke … near} may stand in place of the green field. */
    private static final List<String> SITES = List.of("dry", "town");

    /** At most this many {@code also} detonations: the dust wave draws 16 sources a frame. */
    static final int ALSO_MAX = 15;

    /** {@code nuke}: arguments before the first {@code also}. */
    int baseEnd() {
        int i = args.indexOf("also");
        return i < 0 ? args.size() : i;
    }

    /**
     * {@code nuke … also <dx> <dz> <delay s>}: further detonations of the same yield and burst, (dx, dz) metres from the first
     * and that many seconds after it: several sources in one shot (crossing waves, a nuke into old haze).
     */
    List<double[]> also() {
        List<double[]> out = new java.util.ArrayList<>();
        if (verb != Verb.NUKE) return out;
        for (int g = baseEnd(); g + 3 < args.size(); g += 4) out.add(new double[] {number(g + 1), number(g + 2), number(g + 3)});
        return out;
    }

    /**
     * Order to the server for {@code launch}/{@code flight} at the point (x, z), without "execute as" ({@code own} adds it itself).
     * A flyover — in a straight line past the camera: without the operator's points a Shahed and a missile fly a loop around and
     * approach from behind the shooter ({@code StrikeService.Loop}), and pass the point at 200–350 blocks, farther than the sandbox
     * expects. Therefore for a weapon that flies through points ({@link WeaponSpec.Route#waypoints}), the route point is the point
     * itself, on one straight line between the launch place and the target: the projectile passes over it at its own height.
     * Grad and B-2 take no points (the server rejects an order with {@code via}) and go straight on their own: ballistics and
     * the release course from the launch place to the target.
     */
    String order(int x, int z) {
        WeaponType w = weapon();
        if (verb == Verb.LAUNCH) return String.format(Locale.ROOT, "incoming salvo %s 1 0 at %d %d from %d %d", w.getSerializedName(), x, z - LAUNCH_RANGE, x, z);
        // inbound: launched that many blocks south of the point (default as flight), aimed at the point itself
        if (verb == Verb.INBOUND) return String.format(Locale.ROOT, "incoming salvo %s 1 0 at %d %d from %d %d", w.getSerializedName(), x, z, x, z + flightFrom());
        if (verb == Verb.APPROACH) {
            int count = args.size() > 1 ? (int) number(1) : 4, from = args.size() > 2 ? (int) number(2) : APPROACH_FROM;
            String s = String.format(Locale.ROOT, "incoming salvo %s %d 0 at %d %d from %d %d", w.getSerializedName(), count, x, z, x, z + from);
            return w.spec().route().waypoints() ? s + String.format(Locale.ROOT, " via %d %d", x, z + from / 2) : s;
        }
        if (verb != Verb.FLIGHT) throw new IllegalStateException("not a launch: " + this);
        int from = flightFrom();
        String s = String.format(Locale.ROOT, "incoming salvo %s 1 0 at %d %d from %d %d", w.getSerializedName(), x, z - from, x, z + from);
        return w.spec().route().waypoints() ? s + String.format(Locale.ROOT, " via %d %d", x, z) : s;
    }

    /** {@code flight}: the launch and the target — that many blocks from the point. */
    int flightFrom() {
        return args.size() > 1 && !args.get(1).equals("own") ? (int) number(1) : FLIGHT_FROM;
    }

    /** {@code real … deck <m>}: thickness of the bridge deck, m; 0 — a strike on the ground. */
    int deck() {
        return verb == Verb.REAL && args.size() == 3 && List.of("deck", "concrete").contains(args.get(1)) ? (int) number(2) : 0;
    }

    /**
     * {@code real <weapon> pit <m>}: the depth of a bowl dug at the point before the strike (radius 1.5 depths), the charge on its
     * floor: a deep crater as many bunker-busters at one spot leave it, its dust seen from inside ({@code cam 0 2 0 0} looks
     * down from the bowl's middle, {@code cam 6 -8 0 -10} stands on its slope 8 m under the ground).
     */
    int pit() {
        return verb == Verb.REAL && (args.size() == 3 || args.size() == 4) && args.get(1).equals("pit") ? (int) number(2) : 0;
    }

    /** {@code real … pit <m> <n>}: n charges at once on the bowl's floor (several bombs on one spot), 1 without n. */
    int pitRounds() {
        return pit() > 0 && args.size() == 4 ? (int) number(3) : 1;
    }

    /** A metre of concrete resting on the existing earth, for supported-surface comparisons. */
    boolean paved() {
        return args.size() == 2 && args.get(1).equals("paved");
    }

    /** {@code real <weapon> on <block>}: the ground of this block, ±48 m and 6 m deep (sand, gravel, dirt…); null — the world's grass. */
    @org.jetbrains.annotations.Nullable
    String on() {
        return verb == Verb.REAL && args.size() > 2 && args.get(1).equals("on") ? args.get(2) : null;
    }

    /** {@code real <weapon> street}: the blocks of {@code town} without its markers, lamp posts along the kerbs of both streets. */
    boolean street() {
        return verb == Verb.REAL && args.size() > 1 && args.get(1).equals("street");
    }

    /** {@code real <weapon> substation}: a working substation 2 m from the strike, whose oil then burns. */
    boolean substation() {
        return verb == Verb.REAL && args.size() > 1 && args.get(1).equals("substation");
    }

    /** {@code film}: the seconds of its frames. */
    double[] filmed() {
        double fps = number(1), from = number(2);
        double[] t = new double[(int) Math.floor((number(3) - from) * fps + 1e-6) + 1];
        for (int i = 0; i < t.length; i++) t[i] = from + i / fps;
        return t;
    }

    boolean concrete() {
        return args.size() == 3 && args.get(1).equals("concrete");
    }

    /** {@code real <weapon> houses}: a strike at the plank house of the {@code debris} scene. */
    boolean houses() {
        return verb == Verb.REAL && args.size() > 1 && args.get(1).equals("houses");
    }

    /** {@code real <weapon> roof}: a strike at the middle of the plank roof of the house in the {@code debris} scene. */
    boolean roof() {
        return verb == Verb.REAL && args.size() > 1 && args.get(1).equals("roof");
    }

    /** {@code real … masonry}: the same houses on paving, a strike at the middle of the concrete roof of a stone brick house. */
    boolean masonry() {
        return verb == Verb.REAL && args.size() > 1 && args.get(1).equals("masonry");
    }

    /** {@code real … town}: a block on paving (houses 10×10×12 m, streets 6 m wide), a strike at the intersection. */
    boolean town() {
        return verb == Verb.REAL && args.size() > 1 && args.get(1).equals("town");
    }

    /** Most rounds of {@code real … town|field <count>}. */
    static final int SALVO = 12;

    /** {@code real … field}: the town's contrast markers on grass, without houses. */
    boolean field() {
        return verb == Verb.REAL && args.size() > 1 && args.get(1).equals("field");
    }

    /** {@code real … town|field <count>}: that many rounds at once (Sandbox.SALVO_AT), 1 without a count. */
    int rounds() {
        return (town() || field()) && args.size() > 2 ? (int) number(2) : 1;
    }

    /**
     * {@code real … block}: a four-storey brick block of flats on paving (16 × 8 m, concrete slabs, a cross wall in the middle,
     * windows), the strike inside a ground-floor flat as if through its window: what the blast leaves without support falls.
     */
    boolean block() {
        return verb == Verb.REAL && args.size() > 1 && args.get(1).equals("block");
    }

    /**
     * {@code real … sealed}: a closed room (9 × 9 m, 4 m high, 2 m concrete walls, 8 m stone roof, no openings), the
     * charge on its floor in the middle: a bomb inside a room under a thick roof.
     */
    boolean sealed() {
        return verb == Verb.REAL && args.size() > 1 && args.get(1).equals("sealed");
    }

    WeaponType weapon() {
        return weaponAt(0);
    }

    WeaponType weaponAt(int i) {
        String name = args.get(i).toLowerCase(Locale.ROOT);
        for (WeaponType t : WeaponType.values()) {
            if (t.getSerializedName().equals(name)) return t;
        }
        throw new IllegalArgumentException("no weapon " + name + " (drone, missile, bunker, rocket, loiter)");
    }

    long seed() {
        return seedAt(args.size() - 1);
    }

    /** Seed — word i. */
    long seedAt(int i) {
        try {
            return Long.parseLong(args.get(i));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("seed — an integer: " + args.get(i));
        }
    }

    double number(int i) {
        try {
            return Double.parseDouble(args.get(i));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("not a number: " + args.get(i));
        }
    }

    double number(int i, double otherwise) {
        return args.size() > i ? number(i) : otherwise;
    }

    /**
     * {@code shots}: second the sound starts from, relative to the effect: the first frame's second if before the effect
     * (−10…0), otherwise 0; a sound-only take ({@code none@<s>}) states it.
     */
    double audioFrom() {
        String a = args.get(1);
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
        if (!a.startsWith("none")) return Math.min(0, times()[0]);
        throw new IllegalArgumentException("sound-only take — none or none@<seconds before the effect>: " + a);
    }

    /** {@code shots}: frame seconds in ascending order. */
    double[] times() {
        if (args.get(1).startsWith("none")) {
            audioFrom();
            return new double[0];
        }
        String[] parts = args.get(1).split(",");
        double[] t = new double[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                t[i] = Double.parseDouble(parts[i].split("@", 2)[0]);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("frame time — seconds separated by commas: " + args.get(1));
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
    long[] dayTimes() {
        if (args.get(1).startsWith("none")) return new long[0];
        String[] parts = args.get(1).split(",");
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

    private void need(int min, int max) {
        if (args.size() < min || args.size() > max) {
            throw new IllegalArgumentException(verb.name().toLowerCase(Locale.ROOT) + ": arguments " + min + (max > min ? "–" + max : ""));
        }
    }

    @Override
    public String toString() {
        return (verb.name().toLowerCase(Locale.ROOT) + " " + String.join(" ", args)).strip();
    }
}
