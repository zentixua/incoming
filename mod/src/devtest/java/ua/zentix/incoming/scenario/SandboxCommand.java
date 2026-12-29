package ua.zentix.incoming.scenario;

import ua.zentix.incoming.strike.WeaponSpec;
import ua.zentix.incoming.strike.WeaponType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import ua.zentix.sandbox.Command;

/**
 * Incoming's words of the sandbox ({@link IncomingPart}), without Minecraft: parsing a line into an action. The sandbox's own words (camera, time,
 * takes): {@code ua.zentix.sandbox.Words}. Words:
 * <ul>
 *   <li>{@code blast <weapon> [seed] [height]} — an explosion on the client only: the explosion packet at the sandbox point, as from
 *       the server (picture and sound; no server craters, fire or debris — the ground stays, the explosion can be repeated); height —
 *       above the ground, m (a strike on a roof — at the height of the {@code house}, otherwise — a point in the air above the grass); the last word
 *       {@code water} — a strike into a pond {@link #POND}×{@link #POND} blocks, depth {@link #POND_DEPTH} (water on the server and
 *       client, the ground in the packet — water; {@code clear} returns the grass);</li>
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
 *   <li>{@code collapse on|off} — the server's collapse setting: the same strike with and without what lost support falling;</li>
 *   <li>{@code rejoin seek|join <s>} — at that effect second of every following effect (until {@code rejoin off}) the client
 *       forgets its live state as a Flashback seek does ({@code seek}: {@code IncomingClient.rewound}, the server's cloud list
 *       built again at its ages) or as a player joining late ({@code join}: {@code IncomingClient.resetSession}, then the
 *       server sends the cloud list anew), to compare with a live take; only
 *       server strikes ({@code real}) are on the server's list;</li>
 *   <li>{@code diag <key>=<value>} — one pall-pass diagnostic, as the client scenario's {@code diag:} step ({@code DiagSteps}:
 *       {@code rung=<n>} a fixed quality rung, {@code history=0} raw rays, {@code composite=4} no pall air, …);</li>
 *   <li>{@code moment life|cinema|soft} — the flash's scene under this preset, traced every frame into {@code fx/out/moment.csv} until {@code moment off}
 *       ({@code NukeMoment.describe}); {@code moment law <kt> <s>} — the clock's own table for a yield and a wave, {@code moment-law.csv}; {@code moment page|settings|all} —
 *       opens its page of the settings, the settings, the full list;</li>
 *   <li>{@code feed on|off} — with {@code --beside vista,moonlight}, a television 3 m before {@code cam 45 …} with the picture of a camera 35 m
 *       east of the point.</li>
 * </ul>
 */
record SandboxCommand(Verb verb, Command line) {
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
    enum Verb { ICBM, ARRIVAL, BLAST, REAL, NUKE, AIRBURST, LAUNCH, FLIGHT, APPROACH, SPENT, RAID, SAM, SURFACE, UI, COLLAPSE, DIAG, INBOUND, FEED, REJOIN, MOMENT }

    /** An effect (repeated by {@code again} and captured by {@code shots}). */
    boolean effect() {
        return switch (verb) {
            case ICBM, ARRIVAL, BLAST, REAL, NUKE, AIRBURST, LAUNCH, FLIGHT, APPROACH, SPENT, RAID, SAM, SURFACE, UI, INBOUND -> true;
            default -> false;
        };
    }

    /** A launch by the player ({@code own} as the last word): the player owns the projectile — the list and marks of projectiles on screen, as in the game. */
    boolean own() {
        return (verb == Verb.LAUNCH || verb == Verb.FLIGHT || verb == Verb.INBOUND) && args().size() > 1 && args().getLast().equals("own");
    }

    static SandboxCommand parse(String line) {
        return of(Command.parse(line));
    }

    static SandboxCommand of(Command line) {
        Verb verb;
        try {
            verb = Verb.valueOf(line.verb().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("no command " + line.verb());
        }
        SandboxCommand c = new SandboxCommand(verb, line);
        c.check();
        return c;
    }

    /** The words of effects, or of the rest. */
    static Set<String> words(boolean effects) {
        return Arrays.stream(Verb.values()).filter(v -> new SandboxCommand(v, null).effect() == effects).map(v -> v.name().toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
    }

    List<String> args() {
        return line.args();
    }

    private void check() {
        switch (verb) {
            case ICBM -> need(0, 0);
            case ARRIVAL -> {
                need(0, 2);
                if (number(0, 1) < 1 || number(0, 1) > 128) throw new IllegalArgumentException("arrival [1–128] [flash]");
                if (args().size() > 1 && !args().get(1).equals("flash")) throw new IllegalArgumentException("arrival [1–128] [flash]");
            }
            case UI -> {
                need(1, 24);
                UiScene.check(args());
            }
            case BLAST, REAL -> {
                need(1, verb == Verb.BLAST && water() || verb == Verb.REAL && args().size() > 1 && args().get(1).equals("pit") ? 4 : 3);
                WeaponType w = weapon();
                if (w == WeaponType.NUKE) throw new IllegalArgumentException("for a nuke use nuke <kt>");
                if (verb == Verb.REAL) {
                    if (town() || field() ? args().size() > 3 || args().size() == 3 && !args().get(2).matches("([1-9]|1[0-2])")
                            : on() != null ? args().size() != 3 || !args().get(2).matches("[a-z0-9_]+")
                            : houses() || roof() || masonry() || block() || sealed() || paved() || street() || substation() ? args().size() != 2
                            : pit() > 0 ? pit() < 2 || pit() > 30 || pitRounds() < 1 || pitRounds() > 12
                            : args().size() > 1 && (args().size() != 3 || !List.of("deck", "concrete").contains(args().get(1)) || number(2) < 1 || number(2) > 6)) {
                        throw new IllegalArgumentException("real <weapon> [deck|concrete <1–6 m> | houses | roof | masonry | town [1–12] | field [1–12] | block | sealed | paved | street | substation | on <block>"
                                + " | pit <2–30 m> [1–12]]");
                    }
                    break;
                }
                int n = args().size() - (water() ? 1 : 0);
                if (n > 1) seedAt(1);
                if (n > 2 && (number(2) < 0 || number(2) > 200)) throw new IllegalArgumentException("height 0–200 m");
            }
            case APPROACH -> {
                need(1, 3);
                weapon();
                if (args().size() > 1 && !(number(1) >= 1 && number(1) <= 40)) throw new IllegalArgumentException("count 1–40");
                if (args().size() > 2 && !(number(2) >= 600 && number(2) <= 5000)) throw new IllegalArgumentException("from the point 600–5000 blocks");
            }
            case LAUNCH, FLIGHT, INBOUND -> {
                need(1, own() ? 3 : 2);
                weapon();
                if (args().size() > (own() ? 2 : 1) && !(number(1) >= 50 && number(1) <= 5000)) throw new IllegalArgumentException("from the point 50–5000 blocks");
            }
            case NUKE -> {
                int n = baseEnd();
                if (n < 1 || n > 5) throw new IllegalArgumentException("nuke: arguments 1–5 before also");
                int kt = (int) number(0);
                if (kt < 1 || kt > 1000) throw new IllegalArgumentException("yield 1–1000 kt");
                if (flashCamera()) {
                    need(3, 3);
                    if (!List.of("open", "sealed", "window", "torch").contains(args().get(2))) throw new IllegalArgumentException("camera open|sealed|window|torch");
                    break;
                }
                int i = 1;
                if (n > i && List.of("air", "ground").contains(args().get(i))) i++;
                if (n > i && args().get(i).equals("near")) {
                    i++;
                    if (n > i && !SITES.contains(args().get(i)) && (number(i) < 100 || number(i) > 10000)) throw new IllegalArgumentException("near distance 100–10000 m");
                    if (n > i && !SITES.contains(args().get(i))) i++;
                    if (n > i && SITES.contains(args().get(i))) i++;
                }
                if (n > i) throw new IllegalArgumentException("nuke <kt> [air|ground] [near [meters] [dry|town|gallery|yard|open|ridge|wall|room|mine]] [also <dx> <dz> <delay s>]...");
                if ((args().size() - n) % 4 != 0 || (args().size() - n) / 4 > ALSO_MAX) throw new IllegalArgumentException("also <dx> <dz> <delay s>, at most " + ALSO_MAX);
                for (int g = n; g < args().size(); g += 4) {
                    if (!args().get(g).equals("also")) throw new IllegalArgumentException("also <dx> <dz> <delay s>");
                    if (Math.abs(number(g + 1)) > 20000 || Math.abs(number(g + 2)) > 20000) throw new IllegalArgumentException("also offset within 20 km");
                    if (number(g + 3) < 0 || number(g + 3) > 3600) throw new IllegalArgumentException("also delay 0–3600 s");
                }
            }
            case RAID -> {
                need(0, water() ? 5 : 4);
                if (args().size() > 3 && !(args().size() == 4 && water())) weaponAt(3);
                if (water() && number(1, 120) > POND / 2.0) throw new IllegalArgumentException("into the pond — radius up to " + POND / 2 + " m");
                // up to 300: the smoke probe's raid gate (300 strikes from inside, 500 m and 1 km)
                if (number(0, 16) < 1 || number(0, 16) > 300) throw new IllegalArgumentException("explosions 1–300");
                if (number(1, 120) < 10 || number(1, 120) > 400) throw new IllegalArgumentException("radius 10–400 m");
                if (number(2, 3) < 0 || number(2, 3) > 30) throw new IllegalArgumentException("between explosions 0–30 s");
            }
            case SAM -> need(0, 0);
            case AIRBURST -> {
                need(0, 1);
                if (!args().isEmpty()) seed();
            }
            case SPENT -> {
                need(1, 2);
                var booster = weapon().spec().airframe().article().booster();
                if (booster == null || booster.jettison() <= 0) throw new IllegalArgumentException("this weapon has no jettisonable booster");
                if (args().size() > 1 && (number(1) < 0 || number(1) > 200)) throw new IllegalArgumentException("height 0–200 m");
            }
            case SURFACE -> {
                need(1, 2);
                if (!(number(0) > 0 && number(0) <= 1)) throw new IllegalArgumentException("surface depth: 0 < depth <= 1");
                if (args().size() > 1 && !List.of("black", "gray").contains(args().get(1))) throw new IllegalArgumentException("surface <depth> [black|gray]");
            }
            case DIAG -> {
                need(1, 1);
                if (!args().getFirst().matches("[a-z0-9]+=\\S+")) throw new IllegalArgumentException("diag <key>=<value>");
            }
            case COLLAPSE -> {
                need(1, 1);
                if (!List.of("on", "off").contains(args().getFirst())) throw new IllegalArgumentException("collapse on|off");
            }
            case FEED -> {
                need(1, 1);
                if (!List.of("on", "off").contains(args().getFirst())) throw new IllegalArgumentException("on or off");
            }
            case MOMENT -> {
                need(1, 3);
                if (!(args().size() == 1 ? args().getFirst().matches("life|cinema|soft|world|off|page|settings|all|music") : args().size() == 3 && args().getFirst().equals("law") || args().size() == 2 && args().getFirst().equals("take")))
                    throw new IllegalArgumentException("moment life|cinema|soft|world|off|page|settings|all|music, moment law <kt> <s to the wave>, moment take <n>");
                if (args().size() == 3) { line.number(1); line.number(2); }
            }
            case REJOIN -> {
                need(1, 2);
                if (!List.of("seek", "join", "off").contains(args().getFirst())) throw new IllegalArgumentException("rejoin seek|join <s> | off");
                if (!args().getFirst().equals("off") && (args().size() < 2 || number(1) <= 0)) throw new IllegalArgumentException("rejoin seek|join <effect second > 0>");
            }
        }
    }

    /** {@code blast … water}, {@code raid … water}: a strike into the pond. */
    boolean water() {
        return (verb == Verb.BLAST && args().size() > 1 || verb == Verb.RAID) && !args().isEmpty() && args().getLast().equals("water");
    }

    /** {@code raid}: the raid's weapon (by default Shahed). */
    WeaponType raidWeapon() {
        return args().size() > 3 && !args().get(3).equals("water") ? weaponAt(3) : WeaponType.DRONE;
    }

    /** Fixed flash-camera regression scene; a client detonation, no server damage. */
    boolean flashCamera() { return verb == Verb.NUKE && args().size() > 1 && args().get(1).equals("camera"); }

    /** {@code nuke}: an air burst. */
    boolean air() {
        return args().contains("air");
    }

    /** {@code nuke … near}: the view from the camera. */
    boolean near() {
        return verb == Verb.NUKE && args().contains("near");
    }

    /** {@code nuke … near [meters]}: detonation distance from the houses. */
    double nearRange() {
        int i = args().indexOf("near");
        return i >= 0 && args().size() > i + 1 && !SITES.contains(args().get(i + 1)) ? number(i + 1) : NEAR_RANGE;
    }

    /** {@code nuke … near … dry}: the site in a savanna (cured grass, {@code Kindling}). */
    boolean dry() {
        return near() && args().get(baseEnd() - 1).equals("dry");
    }

    /** {@code nuke … near … town}: the town of {@code real … town} on its paving in place of the houses. */
    boolean nearTown() {
        return near() && args().get(baseEnd() - 1).equals("town");
    }

    /** The nuke near the camera: a lit gallery twenty blocks under the ground instead of houses. */
    boolean gallery() {
        return near() && args().get(baseEnd() - 1).equals("gallery");
    }

    /** The nuke near the camera: two village houses, bare ground of several kinds and a pond instead of the houses. */
    boolean yard() {
        return near() && args().get(baseEnd() - 1).equals("yard");
    }

    /** What {@code nuke … near} may stand in place of the green field. */
    private static final List<String> SITES = List.of("dry", "town", "gallery", "yard", "open", "ridge", "wall", "room", "mine");

    /** {@code nuke … near … open|ridge|wall|room|mine}: what stands between the eye and a young ball ({@code IncomingPart.cover}); null: the houses, the savanna, the town, the gallery or the yard. */
    @org.jetbrains.annotations.Nullable
    String cover() {
        String site = near() ? args().get(baseEnd() - 1) : "";
        return SITES.indexOf(site) >= SITES.indexOf("open") ? site : null;
    }

    /** At most this many {@code also} detonations: the dust wave draws 16 sources a frame. */
    static final int ALSO_MAX = 15;

    /** {@code nuke}: arguments before the first {@code also}. */
    int baseEnd() {
        int i = args().indexOf("also");
        return i < 0 ? args().size() : i;
    }

    /**
     * {@code nuke … also <dx> <dz> <delay s>}: further detonations of the same yield and burst, (dx, dz) metres from the first
     * and that many seconds after it: several sources in one shot (crossing waves, a nuke into old haze).
     */
    List<double[]> also() {
        List<double[]> out = new java.util.ArrayList<>();
        if (verb != Verb.NUKE) return out;
        for (int g = baseEnd(); g + 3 < args().size(); g += 4) out.add(new double[] {number(g + 1), number(g + 2), number(g + 3)});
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
            int count = args().size() > 1 ? (int) number(1) : 4, from = args().size() > 2 ? (int) number(2) : APPROACH_FROM;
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
        return args().size() > 1 && !args().get(1).equals("own") ? (int) number(1) : FLIGHT_FROM;
    }

    /** {@code real … deck <m>}: thickness of the bridge deck, m; 0 — a strike on the ground. */
    int deck() {
        return verb == Verb.REAL && args().size() == 3 && List.of("deck", "concrete").contains(args().get(1)) ? (int) number(2) : 0;
    }

    /**
     * {@code real <weapon> pit <m>}: the depth of a bowl dug at the point before the strike (radius 1.5 depths), the charge on its
     * floor: a deep crater as many bunker-busters at one spot leave it, its dust seen from inside ({@code cam 0 2 0 0} looks
     * down from the bowl's middle, {@code cam 6 -8 0 -10} stands on its slope 8 m under the ground).
     */
    int pit() {
        return verb == Verb.REAL && (args().size() == 3 || args().size() == 4) && args().get(1).equals("pit") ? (int) number(2) : 0;
    }

    /** {@code real … pit <m> <n>}: n charges at once on the bowl's floor (several bombs on one spot), 1 without n. */
    int pitRounds() {
        return pit() > 0 && args().size() == 4 ? (int) number(3) : 1;
    }

    /** A metre of concrete resting on the existing earth, for supported-surface comparisons. */
    boolean paved() {
        return args().size() == 2 && args().get(1).equals("paved");
    }

    /** {@code real <weapon> on <block>}: the ground of this block, ±48 m and 6 m deep (sand, gravel, dirt…); null — the world's grass. */
    @org.jetbrains.annotations.Nullable
    String on() {
        return verb == Verb.REAL && args().size() > 2 && args().get(1).equals("on") ? args().get(2) : null;
    }

    /** {@code real <weapon> street}: the blocks of {@code town} without its markers, lamp posts along the kerbs of both streets. */
    boolean street() {
        return verb == Verb.REAL && args().size() > 1 && args().get(1).equals("street");
    }

    /** {@code real <weapon> substation}: a working substation 2 m from the strike, whose oil then burns. */
    boolean substation() {
        return verb == Verb.REAL && args().size() > 1 && args().get(1).equals("substation");
    }


    boolean concrete() {
        return args().size() == 3 && args().get(1).equals("concrete");
    }

    /** {@code real <weapon> houses}: a strike at the plank house of the {@code debris} scene. */
    boolean houses() {
        return verb == Verb.REAL && args().size() > 1 && args().get(1).equals("houses");
    }

    /** {@code real <weapon> roof}: a strike at the middle of the plank roof of the house in the {@code debris} scene. */
    boolean roof() {
        return verb == Verb.REAL && args().size() > 1 && args().get(1).equals("roof");
    }

    /** {@code real … masonry}: the same houses on paving, a strike at the middle of the concrete roof of a stone brick house. */
    boolean masonry() {
        return verb == Verb.REAL && args().size() > 1 && args().get(1).equals("masonry");
    }

    /** {@code real … town}: a block on paving (houses 10×10×12 m, streets 6 m wide), a strike at the intersection. */
    boolean town() {
        return verb == Verb.REAL && args().size() > 1 && args().get(1).equals("town");
    }

    /** Most rounds of {@code real … town|field <count>}. */
    static final int SALVO = 12;

    /** {@code real … field}: the town's contrast markers on grass, without houses. */
    boolean field() {
        return verb == Verb.REAL && args().size() > 1 && args().get(1).equals("field");
    }

    /** {@code real … town|field <count>}: that many rounds at once (Sandbox.SALVO_AT), 1 without a count. */
    int rounds() {
        return (town() || field()) && args().size() > 2 ? (int) number(2) : 1;
    }

    /**
     * {@code real … block}: a four-storey brick block of flats on paving (16 × 8 m, concrete slabs, a cross wall in the middle,
     * windows), the strike inside a ground-floor flat as if through its window: what the blast leaves without support falls.
     */
    boolean block() {
        return verb == Verb.REAL && args().size() > 1 && args().get(1).equals("block");
    }

    /**
     * {@code real … sealed}: a closed room (9 × 9 m, 4 m high, 2 m concrete walls, 8 m stone roof, no openings), the
     * charge on its floor in the middle: a bomb inside a room under a thick roof.
     */
    boolean sealed() {
        return verb == Verb.REAL && args().size() > 1 && args().get(1).equals("sealed");
    }

    WeaponType weapon() {
        return weaponAt(0);
    }

    WeaponType weaponAt(int i) {
        String name = args().get(i).toLowerCase(Locale.ROOT);
        for (WeaponType t : WeaponType.values()) {
            if (t.getSerializedName().equals(name)) return t;
        }
        throw new IllegalArgumentException("no weapon " + name + " of " + java.util.Arrays.toString(WeaponType.values()));
    }

    long seed() {
        return seedAt(args().size() - 1);
    }

    /** Seed — word i. */
    long seedAt(int i) {
        try {
            return Long.parseLong(args().get(i));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("seed — an integer: " + args().get(i));
        }
    }

    double number(int i) {
        return line.number(i);
    }

    double number(int i, double otherwise) {
        return line.number(i, otherwise);
    }

    private void need(int min, int max) {
        line.need(min, max);
    }

    @Override
    public String toString() {
        return line.toString();
    }
}
