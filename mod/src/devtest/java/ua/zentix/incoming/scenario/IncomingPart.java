package ua.zentix.incoming.scenario;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.LeftWorld;
import ua.zentix.incoming.client.flight.FlightTrack;
import ua.zentix.incoming.client.flight.FlightTracks;
import ua.zentix.incoming.net.ClientHooks;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.warhead.GroundMaterial;
import ua.zentix.sandbox.Command;
import ua.zentix.sandbox.Sandbox;
import ua.zentix.sandbox.SandboxPart;

import static ua.zentix.sandbox.Sandbox.GROUND;
import static ua.zentix.sandbox.Sandbox.console;
import static ua.zentix.sandbox.Sandbox.xyz;

/**
 * Incoming in the sandbox: strikes, launches, flights and the nuke. Words: {@link SandboxCommand}.
 * <p>
 * The nuke near the camera ({@code nuke <kt> [air|ground] near [m]}) is what the {@code debris} scenario
 * (ClientScenario) films, in seconds: houses and oaks of the same layout at a new site, detonation {@code m} north,
 * effect timing from the front's arrival at the houses. The wave is the same as in client scenarios (1.0 speed of
 * sound, {@code TestScale}): at 15 kt the front reaches houses 2 km away in ~4 s of game time. Differences from the
 * scenario: oaks with even crowns of blocks, not of the random shape of {@code place feature}; flat grass, not a
 * generator plain. The site of each run is new, but what is rolled by a block's place (the
 * site's hash) there is the same ({@link #nearSite}), the detonation number is the same ({@link #NEAR_ID}: the
 * scenario's detonation seed), and so is the game time at the moment of detonation ({@link Sandbox#STANDARD_TIME}: the
 * world's wind): the same blocks break in the same wind; other randomness of ruins and trails is per site.
 */
@SandboxPart.Here
final class IncomingPart implements SandboxPart {
    /** A new site of a real blast is beyond draw distance from the previous one: fires and the crater are not in frame. */
    private static final int REAL_STEP = 320, NUKE_STEP = 6000;
    /** Burst of an air-defence missile ({@code airburst}): this many blocks above the ground at the point. */
    private static final double AIRBURST_HEIGHT = 30;
    /** {@code sam}: the Shahed comes from this many blocks north of the SAM and aims this far south (as the {@code sam-side} probe scene). */
    private static final int SAM_FROM = 1400, SAM_PAST = 250;
    /**
     * The nuke near the camera: the site of the k-th run — (X0 + k·DX, Z0 + k·DZ). The site hash {@code
     * Long.hashCode(BlockPos.asLong())} — the high 32 bits (x << 6 and up) XOR the low bits (z << 12 | y): shifting x
     * by k·2¹⁶ and z by k·2¹⁰ puts k into both words at the same spot (bit 22), and XOR cancels it: for a house with x
     * in [X0 − 2¹⁵, X0 + 2¹⁵) and z in [Z0 − 2⁹, Z0 + 2⁹) the hash, and with it the spread of thresholds, is the same
     * at any site. k up to 450: x no farther than the world edge (3·10⁷).
     */
    static final int NEAR_X0 = 1 << 15, NEAR_Z0 = 1 << 9, NEAR_DX = 1 << 16, NEAR_DZ = 1 << 10, NEAR_RUNS = 450;
    /**
     * Detonation number near the camera: the scenario's detonation seed — by number ({@code NuclearWarhead}), the same
     * for every run.
     */
    static final int NEAR_ID = 9000;
    /** World's seed of a strike with {@code air … real}. */
    private static final long REAL_SEED = 0x4d415454L;

    private Sandbox box;
    /** The effect's projectile: by entity nearby and by server packets far away, where the client has no entity; where it was seen, closest to the point. */
    @Nullable
    private FlightTrack projectile;
    private Vec3 firstSeen = Vec3.ZERO;
    private double closest = Double.MAX_VALUE;
    /**
     * Detonations the client knew before the command. The start of {@code nuke} is the packet of a new detonation at the client, not a server task: a
     * detonation whose ground is still loading the server defers ({@code NuclearStrikes.detonateNow}).
     */
    private final Set<Integer> knownNukes = new java.util.HashSet<>();
    /** {@code nuke … also}: (client tick due, server command) of detonations still to fire. */
    private final List<Object[]> also = new ArrayList<>();
    /** Nuke near the camera: how many runs there were (site: {@link #nearSite}). */
    private int nearRuns;
    /** {@code rejoin}: kind (null — off), effect second, and the effect it already ran for. */
    private String rejoin;
    private double rejoinAt;
    private int rejoinDone = -1;
    /** Raid blasts ({@code raid}) still ahead: tick, x, z (double bits), seed. */
    private final List<long[]> raid = new ArrayList<>();
    /** Raid weapon. */
    private WeaponType raidWeapon = WeaponType.DRONE;

    /** {@code feed}: where the camera and the television stand, and the feed once the client has both. */
    private static final BlockPos FEED_CAMERA = new BlockPos(35, 66, 0), FEED_SCREEN = new BlockPos(-1, 66, 42);
    private boolean feedWanted;
    @Nullable
    private Object feed;

    @Override
    public String name() {
        return Incoming.MOD_ID;
    }

    @Override
    public Set<String> effects() {
        return SandboxCommand.words(true);
    }

    @Override
    public Set<String> actions() {
        return SandboxCommand.words(false);
    }

    @Override
    public void check(Command c) {
        SandboxCommand.of(c);
    }

    @Override
    public boolean foreseen(Command c) {
        return SandboxCommand.of(c).near() && SandboxCommand.of(c).cover() == null;
    }

    @Override
    public void run(Command line, Sandbox box) {
        this.box = box;
        SandboxCommand c = SandboxCommand.of(line);
        if (c.effect()) {
            projectile = null;
            closest = Double.MAX_VALUE;
            play(c);
            return;
        }
        switch (c.verb()) {
            case COLLAPSE -> {
                boolean on = c.args().getFirst().equals("on");
                box.onServer(s -> ua.zentix.incoming.IncomingConfig.SERVER.collapse.set(on));
            }
            case DIAG -> DiagSteps.apply(c.args().getFirst());
            case MOMENT -> MomentTrace.run(c.args());
            case REJOIN -> {
                rejoin = c.args().getFirst().equals("off") ? null : c.args().getFirst();
                rejoinAt = rejoin == null ? 0 : c.number(1);
                // armed for the following effects, not for one still on the clock
                rejoinDone = box.plays();
            }
            case FEED -> {
                boolean on = c.args().getFirst().equals("on");
                feed = null;
                feedWanted = on;
                set(FEED_CAMERA.below(), on ? "minecraft:stone" : "minecraft:air");
                set(FEED_CAMERA, on ? "vista:viewfinder{UUID:[I;1,2,3,4],yaw:-90f,pitch:-8f}" : "minecraft:air");
                set(FEED_SCREEN.below(), on ? "minecraft:redstone_block" : "minecraft:air");
                set(FEED_SCREEN, on ? "vista:television[facing=south,powered=direct]" : "minecraft:air");
            }
            default -> throw new IllegalStateException(c.toString());
        }
    }

    private void set(BlockPos at, String block) {
        box.server("setblock %d %d %d %s".formatted(at.getX(), at.getY(), at.getZ(), block));
    }

    @Override
    public void clear(Sandbox box) {
        raid.clear();
        also.clear();
        ArrivalScene.reset();
        LeftWorld.leave();
        box.server("incoming clear");
        // the world's list of past strikes and burning craters: the next strike would send it all back to the client
        box.onServer(server -> {
            server.overworld().removeData(ua.zentix.incoming.registry.ModAttachments.STRIKE_CLOUDS.get());
        });
        // SAM ({@code sam}): loaded, it would shoot down the projectiles of the next effects
        BlockPos s = BlockPos.containing(box.site());
        box.server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air replace incoming:sam", s.getX() - 20, GROUND + 1, s.getZ() - 20,
                s.getX() + 20, GROUND + 1, s.getZ() + 20));
        // pond ({@code blast … water}): ground and grass again; the bridge bed of {@code real … deck}, elsewhere, keeps its water
        if (!pond) return;
        pond = false;
        BlockPos p = BlockPos.containing(Sandbox.HOME);
        int half = SandboxCommand.POND / 2;
        box.server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:dirt replace minecraft:water", p.getX() - half, GROUND - SandboxCommand.POND_DEPTH + 1,
                p.getZ() - half, p.getX() + half, GROUND - 1, p.getZ() + half));
        box.server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:grass_block replace minecraft:water", p.getX() - half, GROUND, p.getZ() - half,
                p.getX() + half, GROUND, p.getZ() + half));
    }

    @Override
    public void tick(Sandbox box) {
        this.box = box;
        ua.zentix.matter.LabGame.tick(ua.zentix.incoming.client.matter.MatterGame.MATTER);
        for (var it = also.iterator(); it.hasNext(); ) {
            Object[] a = it.next();
            if ((int) a[0] > box.tick()) continue;
            it.remove();
            box.server((String) a[1]);
        }
        rejoinDue();
        ArrivalScene.tick();
        raidNext(Minecraft.getInstance());
    }

    @Override
    public void drawn(Sandbox box) {
        MomentTrace.drawn();
        if (feedWanted && feed == null) feed = VistaFeeds.connect(Minecraft.getInstance().level, FEED_CAMERA, FEED_SCREEN);
        if (feed != null) VistaFeeds.draw(feed);
    }

    /** The take's last blast at the ear: what its WAV is measured against. */
    @Override
    public void recorded(Sandbox box) {
        String sound = ua.zentix.incoming.client.sound.BlastSounds.describe();
        if (!sound.isEmpty()) Incoming.LOG.info("SANDBOX sound {}", sound);
    }

    @Override
    public @Nullable Vec3 followed(float partial) {
        double[] at = new double[3];
        return projectile != null && projectile.predict(FlightTracks.now() - 1 + partial, at) ? new Vec3(at[0], at[1], at[2]) : null;
    }

    /** Last blast, distant blasts and their sound, sound at the ear, fires, the nuke's front. */
    @Override
    public void overlay(Sandbox box, float partial, Consumer<String> line) {
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        line.accept("blast: " + ua.zentix.incoming.client.far.FarBlasts.describeLast());
        String far = ua.zentix.incoming.client.far.FarBlasts.describe();
        if (!far.isEmpty()) line.accept("far: " + far);
        String sound = ua.zentix.incoming.client.sound.BlastSounds.describe();
        if (!sound.isEmpty()) line.accept("sound: " + sound);
        String fire = ua.zentix.incoming.client.fx.FireSmoke.describe();
        if (!fire.isEmpty()) line.accept("fire: " + fire);
        line.accept("smoke: " + ua.zentix.incoming.client.far.FarRenderer.describeSmoke());
        var nukes = ua.zentix.incoming.client.nuclear.ClientNuclear.detonations();
        if (!nukes.isEmpty()) {
            var a = nukes.getLast();
            double front = a.d.frontRadius(a.ticks(partial));
            line.accept(String.format(Locale.ROOT, "nuke: front %.0f m past the point, %.0f m past the eye; %.2f psi at the point", front - box.site().distanceTo(a.d.burst()),
                    front - eye.distanceTo(a.d.burst()), a.d.overpressureKpa(box.site()) / 6.895));
            line.accept(a.tremble.describe());
            line.accept("near: " + ua.zentix.incoming.client.nuclear.NukeDust.describe());
        }
    }

    @Override
    public String state() {
        return "layer: " + ua.zentix.incoming.client.fx.layer.FxLayer.describeTiming() + "; smoke: " + ua.zentix.incoming.client.far.FarRenderer.describeSmoke()
                + "; flight: " + ua.zentix.incoming.client.far.FarFlightView.describe() + "; air: " + ua.zentix.incoming.client.fx.ClientAir.now()
                + "; pall: " + ua.zentix.incoming.client.nuclear.NukePall.describe();
    }

    @Override
    public String trace() {
        return "nuclear light: " + ua.zentix.incoming.client.fx.layer.NukePass.describe();
    }

    @Override
    public boolean everyStep() {
        return ua.zentix.incoming.client.matter.MatterGame.exact();
    }

    // ---------------------------------------------------------------- effects

    private void play(SandboxCommand c) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        // the crater and fires of a real blast stay in place, the rest is again on an untouched point
        if (c.verb() != SandboxCommand.Verb.REAL && c.verb() != SandboxCommand.Verb.NUKE && c.verb() != SandboxCommand.Verb.SURFACE) box.home();
        switch (c.verb()) {
            case ICBM -> {
                box.placeCamera();
                Vec3 pad = new Vec3(box.site().x, GROUND + 1, box.site().z);
                box.effect(server -> {
                    var l = server.overworld();
                    var icbm = ua.zentix.incoming.registry.ModEntities.ICBM.get().create(l);
                    icbm.prepare(pad, pad.add(0, 0, -40_000), null);
                    l.addFreshEntity(icbm);
                });
            }
            case ARRIVAL -> {
                box.placeCamera();
                ArrivalScene.start(box.site(), (int) c.number(0, 1), c.args().contains("flash"));
                box.begin();
            }
            case UI -> {
                UiScene.show(mc, box.site(), c.args());
                box.begin();
            }
            case BLAST -> {
                box.sameAir();
                box.placeCamera();
                WeaponType w = c.weapon();
                if (w == WeaponType.BUNKER) throw new IllegalArgumentException("a bomb without a server does not detonate: flight bunker");
                // pond — at the server (water reaches the client with the chunk), blast — when the client sees water
                // under the point
                if (c.water()) pond(() -> blast(level, c));
                else blast(level, c);
            }
            case RAID -> {
                box.sameAir();
                box.placeCamera();
                if (c.water()) pond(() -> raidStart(mc, c));
                else raidStart(mc, c);
            }
            case AIRBURST -> {
                box.placeCamera();
                long seed = c.args().isEmpty() ? 1 : c.seed();
                ClientHooks.get().intercept(new S2C.Intercept(box.site().add(0, AIRBURST_HEIGHT, 0), false, Optional.empty(), seed));
                box.begin();
            }
            case REAL, NUKE, SURFACE -> {
                if (c.near() || c.flashCamera()) {
                    // the previous detonation near the camera is forgotten (sameDetonationNumber): this one's number
                    // and game time are the same ({@link #NEAR_ID})
                    box.clear();
                    nearRuns = nearRuns % NEAR_RUNS + 1;
                    box.site(nearSite(nearRuns));
                } else {
                    box.freshSite(c.verb() == SandboxCommand.Verb.NUKE ? NUKE_STEP : REAL_STEP);
                }
                if (c.flashCamera()) flashCameraSetup(c);
                else box.placeCamera();
                dug = 0;
                if (c.near() && c.gallery()) box.onSite(() -> box.onServer(server -> roofMine(server, BlockPos.containing(box.site()))), 10, this::mineReady, () -> strike(c));
                else if (c.near() && c.yard()) box.onSite(() -> box.onServer(server -> buildYard(server, BlockPos.containing(box.site()))), 40, () -> true, () -> strike(c));
                else box.onSite(() -> prepare(c), c.flashCamera() ? 40 : built(c) ? 20 : 0, () -> !c.flashCamera() || lightCame(c), () -> strike(c));
            }
            case LAUNCH, FLIGHT, APPROACH, INBOUND -> {
                if (box.airReal()) box.sameAir();
                box.placeCamera();
                // own launch — on behalf of the player: the server takes the owner from the command's source
                String as = c.own() ? "execute as " + mc.player.getGameProfile().getName() + " run " : "";
                box.server(as + c.order((int) Math.floor(box.site().x), (int) Math.floor(box.site().z)));
                box.await(switch (c.verb()) {
                    case LAUNCH, INBOUND -> () -> watchFlight(c, true);
                    case APPROACH -> () -> watchApproach(c);
                    default -> () -> watchFlight(c, false);
                });
            }
            case SAM -> {
                box.sameAir();
                box.placeCamera();
                int x = (int) Math.floor(box.site().x), z = (int) Math.floor(box.site().z);
                // SAM loaded (4 missiles), the Shahed comes from the north through the point to the south: the radar
                // takes it, the missile launches at the point
                // anew (again without clear): at the site of the previous SAM, setblock would not have changed the
                // block, and the missiles would not have been refilled
                box.server(String.format(Locale.ROOT, "setblock %d %d %d minecraft:air", x, GROUND + 1, z));
                box.server(String.format(Locale.ROOT, "setblock %d %d %d incoming:sam{ready:4}", x, GROUND + 1, z));
                box.server(String.format(Locale.ROOT, "incoming salvo drone 1 0 at %d %d from %d %d", x, z + SAM_PAST, x, z - SAM_FROM));
                box.await(this::watchSam);
            }
            case SPENT -> {
                box.placeCamera();
                WeaponType w = c.weapon();
                Vec3 at = new Vec3(box.site().x, GROUND + 1 + c.number(1, 20), box.site().z);
                // /summon is closed for the accelerator (the entity is not summoned): by hand, as the projectile
                // separates it
                box.effect(server -> {
                    net.minecraft.server.level.ServerLevel l = server.overworld();
                    var e = new ua.zentix.incoming.entity.SpentBoosterEntity(ua.zentix.incoming.registry.ModEntities.SPENT_BOOSTER.get(), l);
                    net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
                    tag.putByte("weapon", (byte) w.id());
                    e.load(tag);
                    e.moveTo(at.x, at.y, at.z, 0, 0);
                    l.addFreshEntity(e);
                });
            }
            default -> throw new IllegalArgumentException("not an effect: " + c);
        }
    }

    /** Something is built around the point before the strike. */
    private static boolean built(SandboxCommand c) {
        return c.masonry() || c.town() || c.street() || c.substation() || c.block() || c.sealed() || c.on() != null || c.pit() > 0 || c.cover() != null;
    }

    /** What the client must have before the blast packet (dust ground and sound paths are at the client): paving instead of a lawn, a sealed room, a pit. */
    private void prepare(SandboxCommand c) {
        // the server strike in the same air in every run and on every branch (seek and late-join takes compare with a live take of another run)
        if (box.airReal() && c.verb() == SandboxCommand.Verb.REAL) box.sameAir();
        BlockPos s = BlockPos.containing(box.site());
        if (c.flashCamera()) {
            shelter(c);
            return;
        }
        if (!built(c)) return;
        if (c.substation()) {
            box.server("setblock %d %d %d incoming:substation".formatted(s.getX() + 2, GROUND + 1, s.getZ()));
        } else if (c.sealed()) {
            BlockPos o = BlockPos.containing(box.site().x, GROUND + 1, box.site().z);
            box.onServer(server -> buildSealed(server, o));
        } else if (c.cover() != null) {
            box.onServer(server -> cover(server, s, c.cover()));
        } else if (c.pit() > 0) {
            box.onServer(server -> digPit(server, BlockPos.containing(box.site()), c.pit()));
        } else if (c.on() != null) {
            // two fills: 97 × 97 × 3 fits vanilla's fill limit
            for (int y = GROUND; y > GROUND - 6; y -= 3) box.server("fill %d %d %d %d %d %d minecraft:%s".formatted(
                    s.getX() - 48, y - 2, s.getZ() - 48, s.getX() + 48, y, s.getZ() + 48, c.on()));
        } else {
            box.server("fill %d %d %d %d %d %d minecraft:gray_concrete".formatted(s.getX() - 48, GROUND, s.getZ() - 48, s.getX() + 48, GROUND, s.getZ() + 48));
        }
    }

    private void shelter(SandboxCommand c) {
        String shelter = c.args().get(2);
        boolean buried = shelter.equals("sealed") || shelter.equals("torch");
        int x = (int) box.site().x, z = (int) box.site().z, floor = buried ? GROUND - 6 : GROUND;
        box.onServer(server -> {
            // Six-block shell puts the chamber ceiling three full blocks below the grass surface.
            if (!shelter.equals("open")) {
                console(server, "fill %d %d %d %d %d %d minecraft:stone_bricks".formatted(x - 5, floor, z - 5, x + 5, floor + 5, z + 5));
                console(server, "fill %d %d %d %d %d %d minecraft:air".formatted(x - 3, floor + 1, z - 3, x + 3, floor + 3, z + 3));
                if (shelter.equals("window")) console(server, "fill %d %d %d %d %d %d minecraft:air".formatted(x - 1, floor + 2, z - 5, x + 1, floor + 3, z - 4));
                if (shelter.equals("torch")) console(server, "setblock %d %d %d minecraft:torch".formatted(x + 2, floor + 1, z - 2));
            }
        });
    }

    /** Propagated skylight has come, not merely block packets; a shuttered chamber must be genuinely sealed. */
    private boolean lightCame(SandboxCommand c) {
        Minecraft mc = Minecraft.getInstance();
        int sky = mc.level.getBrightness(net.minecraft.world.level.LightLayer.SKY, BlockPos.containing(mc.player.getEyePosition()));
        String shelter = c.args().get(2);
        return shelter.equals("sealed") || shelter.equals("torch") ? sky == 0 : sky != 0;
    }

    /** The detonation the {@code camera} scene looks at: at the client alone. */
    private void flash(SandboxCommand c) {
        Minecraft mc = Minecraft.getInstance();
        BlockPos eye = BlockPos.containing(mc.player.getEyePosition());
        String shelter = c.args().get(2);
        int sky = mc.level.getBrightness(net.minecraft.world.level.LightLayer.SKY, eye);
        int kt = (int) c.number(0);
        double range = kt == 1000 ? 4550 : 1400, hob = 240 * Math.cbrt(kt);
        var d = new ua.zentix.incoming.nuclear.Detonation(NEAR_ID,
                new Vec3(box.site().x, GROUND + 1 + hob, box.site().z - range), GROUND + 1, kt, false,
                mc.level.getGameTime(), 0, 5, 20_000, NEAR_ID, 1, false, 0.35f)
                .withDayTime(mc.level.getDayTime()).withFires(false).withRain(false);
        ClientHooks.get().nukeDetonation(new S2C.NukeDetonation(d, 0));
        Incoming.LOG.info("SANDBOX flash-camera {} sky {} block {} eye {} burst {}", shelter, sky,
                mc.level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, eye), mc.player.getEyePosition(), d.burst());
        mc.gui.getChat().clearMessages(false);
        box.begin();
    }

    private void strike(SandboxCommand c) {
        if (c.flashCamera()) {
            flash(c);
            return;
        }
        knownNukes.clear();
        also.clear();
        ua.zentix.incoming.client.nuclear.ClientNuclear.detonations().forEach(a -> knownNukes.add(a.d.id()));
        Vec3 at = c.near() ? new Vec3(box.site().x, GROUND + 1, box.site().z - c.nearRange()) : new Vec3(box.site().x, GROUND + 1, box.site().z);
        Runnable begin = c.verb() == SandboxCommand.Verb.NUKE ? () -> nukeCame(c) : box::begin;
        box.effect(server -> {
            if (c.verb() == SandboxCommand.Verb.SURFACE) {
                BlockPos floor = new BlockPos((int) Math.floor(box.site().x), GROUND, (int) Math.floor(box.site().z));
                String material = c.args().size() > 1 && c.args().get(1).equals("gray") ? "gray_concrete" : "black_concrete";
                console(server, "fill %d %d %d %d %d %d minecraft:%s".formatted(
                        floor.getX() - 16, GROUND, floor.getZ() - 5, floor.getX() + 16, GROUND, floor.getZ() + 5, material));
                var world = server.overworld();
                ua.zentix.incoming.warhead.SurfaceDamage.mark(world, floor, world.getBlockState(floor), c.number(0));
                return;
            }
            if (c.verb() == SandboxCommand.Verb.REAL) {
                // {@code air … real}: the same strike in every run, crater and fragments included (warheads seed from the world)
                if (box.airReal()) server.overworld().random.setSeed(REAL_SEED);
                if (c.deck() > 0) buildBridge(server, BlockPos.containing(box.site()), c.deck(), c.concrete() ? "gray_concrete" : "stone");
                if (c.paved()) {
                    BlockPos o = BlockPos.containing(box.site());
                    console(server, "fill %d %d %d %d %d %d minecraft:black_concrete".formatted(
                            o.getX() - 16, GROUND, o.getZ() - 5, o.getX() + 16, GROUND, o.getZ() + 5));
                }
                // at the plank house: a strike into the ground at its wall facing the camera (house — from x + 4 to x +
                // 12, z ± 3, roof — planks at
                // 5 above the ground) or into the middle of its roof (top of the planks — 6 above the ground)
                // or into the middle of the roof of the stone brick house (x − 12 … x − 4, z ± 4), the roof there is a
                // concrete slab one metre above
                // the room's void (the stone ceiling of the house is removed: with it the roof is 2 m, and the Shahed
                // does not break through it), top — 8 above the ground
                if (c.houses() || c.roof() || c.masonry()) buildHouses(server, BlockPos.containing(box.site()));
                if (c.town()) buildTown(server, BlockPos.containing(box.site()));
                if (c.street()) {
                    buildTown(server, BlockPos.containing(box.site()));
                    lamps(server, BlockPos.containing(box.site()));
                }
                if (c.town() || c.field()) markers(server, BlockPos.containing(box.site()));
                if (c.rounds() > 1) {
                    // a salvo: the rounds at once at the side streets' crossings, none in the marker street (x −3…2)
                    for (int i = 0; i < c.rounds(); i++) SandboxStrikes.detonate(server.overworld(), c.weapon(), at.add(SALVO_AT[i][0], 0, SALVO_AT[i][1]));
                    return;
                }
                if (c.block()) buildBlock(server, BlockPos.containing(box.site()));
                if (c.masonry()) {
                    BlockPos o = BlockPos.containing(box.site());
                    console(server, "fill %d %d %d %d %d %d minecraft:air".formatted(o.getX() - 11, o.getY() + 6, o.getZ() - 3,
                            o.getX() - 5, o.getY() + 6, o.getZ() + 3));
                    console(server, "fill %d %d %d %d %d %d minecraft:gray_concrete".formatted(o.getX() - 12, o.getY() + 7, o.getZ() - 4,
                            o.getX() - 4, o.getY() + 7, o.getZ() + 4));
                }
                for (int i = 1; i < c.pitRounds(); i++)
                    SandboxStrikes.detonate(server.overworld(), c.weapon(), at.add(SALVO_AT[i % SALVO_AT.length][0] * 0.1, -c.pit(), SALVO_AT[i % SALVO_AT.length][1] * 0.1));
                SandboxStrikes.detonate(server.overworld(), c.weapon(),
                        c.houses() ? at.add(8, 0, 5) : c.roof() ? at.add(8, 6, 0) : c.masonry() ? at.add(-8, 8, 0)
                                : c.block() ? at.add(-4, 1, 3.5) : c.pit() > 0 ? at.add(0, -c.pit(), 0) : at);
                return;
            }
            if (c.near()) {
                if (c.nearTown()) {
                    BlockPos o = BlockPos.containing(box.site());
                    console(server, "fill %d %d %d %d %d %d minecraft:gray_concrete".formatted(o.getX() - 48, GROUND, o.getZ() - 48, o.getX() + 48, GROUND, o.getZ() + 48));
                    buildTown(server, o);
                } else if (c.cover() == null && !c.gallery() && !c.yard()) {
                    buildHouses(server, BlockPos.containing(box.site()));
                    furnish(server, BlockPos.containing(box.site()));
                }
                if (c.dry()) savanna(server, BlockPos.containing(box.site()), 160);
                sameDetonationNumber(server);
                sameGameTime(server, at);
            }
            else if (box.airReal()) box.sameAir();
            console(server, String.format(Locale.ROOT, "incoming nuke now at %.1f %.1f %.1f %d %s", at.x, at.y, at.z, (int) c.number(0),
                    c.air() ? "air" : "ground"));
        }, begin);
        // nuke … also: the further detonations on the client's tick clock (world ticks: a paused client waits with them)
        for (double[] a : c.also()) {
            String order = String.format(Locale.ROOT, "incoming nuke now at %.1f %.1f %.1f %d %s", at.x + a[0], at.y, at.z + a[1],
                    (int) c.number(0), c.air() ? "air" : "ground");
            also.add(new Object[] {box.tick() + (int) Math.round(a[2] * 20), order});
        }
    }

    private void nukeCame(SandboxCommand c) {
        ua.zentix.incoming.client.nuclear.ClientNuclear.detonations().stream().filter(a -> !knownNukes.contains(a.d.id())).findFirst().ifPresent(a -> {
            // behind a cover it is the flash that is looked at
            if (c.near() && c.cover() == null) frontAtHouses(a);
            else box.begin();
        });
    }

    /**
     * The detonation near the camera has come: the effect's start — the front's arrival at the houses by the client's
     * detonation clock, as in the {@code debris} scenario.
     */
    private void frontAtHouses(ua.zentix.incoming.client.nuclear.ClientNuclear.Active a) {
        Vec3 houses = box.site().add(0, 2, 0);
        double wait = a.d.arrivalTicks(houses.distanceTo(a.d.burst())) - a.ticks(0);
        Incoming.LOG.info("SANDBOX near: burst {}, wave {} of sound, front at the houses in {} ticks", xyz(a.d.burst()), a.d.wave(), Math.round(wait));
        box.begin(box.tick() + (int) Math.round(wait));
        box.clock(String.format(Locale.ROOT, "front at the houses (burst %.2f s earlier)", (wait + a.ticks(0)) / 20.0));
    }

    /** Launch of the SAM air-defence missile ({@code sam}): from its first movement; {@code track on} follows it. */
    private void watchSam() {
        double[] at = new double[3];
        if (projectile == null) {
            for (FlightTrack t : FlightTracks.interceptors()) {
                if (t.isDead() || !t.predict(FlightTracks.now() - 1, at)) continue;
                projectile = t;
                firstSeen = new Vec3(at[0], at[1], at[2]);
                Incoming.LOG.info("SANDBOX interceptor seen at {}", xyz(firstSeen));
                break;
            }
            return;
        }
        if (projectile.predict(FlightTracks.now(), at) && firstSeen.distanceTo(new Vec3(at[0], at[1], at[2])) > 0.3) box.begin();
    }

    /** Launch — from the projectile's first movement at the point; flyby — at the moment it is closest to it. */
    private void watchFlight(SandboxCommand c, boolean launch) {
        double[] at = new double[3];
        if (projectile == null || projectile.isDead()) {
            projectile = null;
            double best = Double.MAX_VALUE;
            for (FlightTrack t : FlightTracks.all()) {
                if (t.weapon != c.weapon() || t.isDead() || !t.predict(FlightTracks.now() - 1, at)) continue;
                double d = box.site().distanceToSqr(at[0], at[1], at[2]);
                if (d < best) {
                    best = d;
                    projectile = t;
                }
            }
            if (projectile == null || !projectile.predict(FlightTracks.now() - 1, at)) return;
            firstSeen = new Vec3(at[0], at[1], at[2]);
            Incoming.LOG.info("SANDBOX projectile seen at {} tick {}", xyz(firstSeen), box.tick());
        }
        // of a launch this tick's place, which the frames go to from the last one's: second 0 is the last moment at rest
        if (!projectile.predict(FlightTracks.now() - (launch ? 0 : 1), at)) return;
        Vec3 pos = new Vec3(at[0], at[1], at[2]);
        if (launch) {
            if (pos.distanceTo(firstSeen) > 0.3) box.begin();
            return;
        }
        double d = pos.distanceTo(box.site());
        if (d > closest + 0.5 && closest < 400) {
            Incoming.LOG.info("SANDBOX closest {} blocks", String.format(Locale.ROOT, "%.0f", closest));
            box.begin();
        }
        closest = Math.min(closest, d);
    }

    /** {@code approach}: the clock starts when the nearest round of the weapon is within {@link SandboxCommand#APPROACH_LEG} of the point. */
    private void watchApproach(SandboxCommand c) {
        double[] at = new double[3];
        for (FlightTrack t : FlightTracks.all()) {
            if (t.weapon != c.weapon() || t.isDead() || !t.predict(FlightTracks.now() - 1, at)) continue;
            if (Math.hypot(at[0] - box.site().x, at[2] - box.site().z) <= SandboxCommand.APPROACH_LEG) {
                projectile = t;
                Incoming.LOG.info("SANDBOX approach: first round within {} blocks", SandboxCommand.APPROACH_LEG);
                box.begin();
                return;
            }
        }
    }

    /** The pond is there. */
    private boolean pond;

    /**
     * Pond at the point ({@code blast … water}, {@code raid … water}) — at the server; the effect — when the client
     * sees water under the point.
     */
    private void pond(Runnable then) {
        BlockPos s = BlockPos.containing(box.site());
        int half = SandboxCommand.POND / 2;
        box.onServer(server -> console(server, String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:water", s.getX() - half,
                GROUND - SandboxCommand.POND_DEPTH + 1, s.getZ() - half, s.getX() + half, GROUND, s.getZ() + half)));
        pond = true;
        box.await(() -> {
            if (Minecraft.getInstance().level.getFluidState(BlockPos.containing(box.site()).atY(GROUND)).isSource()) then.run();
        });
    }

    /**
     * {@code rejoin seek|join <s>}: once per effect, at its second {@code s}, the client loses its live smoke state the way a
     * Flashback seek ({@code IncomingClient.rewound}) or a late join ({@code LeftWorld.leave}, then the server's
     * cloud list and its detonations sent as at login: {@code StrikeClouds.fresh(player)}, {@code NuclearStrikes.onLogin}, and what comes with the chunks round the point) loses it. Both are private game entries, reached by
     * reflection: devtest only.
     */
    private void rejoinDue() {
        if (rejoin == null || !(box.age(0) >= rejoinAt) || rejoinDone == box.plays()) return;
        rejoinDone = box.plays();
        try {
            if (rejoin.equals("seek")) {
                var m = ua.zentix.incoming.client.IncomingClient.class.getDeclaredMethod("rewound");
                m.setAccessible(true);
                m.invoke(null);
            } else {
                LeftWorld.leave();
                java.util.UUID id = Minecraft.getInstance().player.getUUID();
                box.onServer(server -> {
                    try {
                        var sync = ua.zentix.incoming.strike.StrikeClouds.class.getDeclaredMethod("fresh", net.minecraft.server.level.ServerPlayer.class);
                        sync.setAccessible(true);
                        var player = server.getPlayerList().getPlayer(id);
                        sync.invoke(null, player);
                        ua.zentix.incoming.nuclear.NuclearStrikes.onLogin(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(player));
                        // what a joiner learns with a chunk: its substation's oil
                        net.minecraft.world.level.ChunkPos.rangeClosed(new net.minecraft.world.level.ChunkPos(BlockPos.containing(box.site())), 2).forEach(c -> {
                            var sent = new net.neoforged.neoforge.event.level.ChunkWatchEvent.Sent(player, server.overworld().getChunk(c.x, c.z), server.overworld());
                            ua.zentix.incoming.grid.Substations.onChunkSent(sent);
                        });
                    } catch (ReflectiveOperationException ex) {
                        Incoming.LOG.warn("SANDBOX rejoin: no server cloud list", ex);
                    }
                });
            }
            Incoming.LOG.info("SANDBOX rejoin {} at effect second {}", rejoin, String.format(Locale.ROOT, "%.2f", box.age(0)));
        } catch (ReflectiveOperationException ex) {
            Incoming.LOG.warn("SANDBOX rejoin failed", ex);
        }
    }

    /** Fixed eye-height view and shelter in the sandbox only; shared unchanged by main/branch captures. */
    private void flashCameraSetup(SandboxCommand c) {
        String shelter = c.args().get(2);
        boolean buried = shelter.equals("sealed") || shelter.equals("torch");
        int x = (int) box.site().x, z = (int) box.site().z, floor = buried ? GROUND - 6 : GROUND;
        box.camera(0, floor - GROUND + 1.62, 0, 8);
        box.onServer(server -> {
            String me = Minecraft.getInstance().player.getGameProfile().getName();
            console(server, "gamemode spectator " + me);
            console(server, "tp %s %.2f %.2f %.2f 180 -12".formatted(me, box.site().x + 0.5, floor + 1.0, box.site().z + 0.5));
        });
        Minecraft.getInstance().options.hideGui = false;
    }

    /** Raid blasts whose tick has come: a blast packet only at the client, as {@code blast}. */
    private void raidNext(Minecraft mc) {
        while (!raid.isEmpty() && raid.getFirst()[0] <= box.tick()) {
            long[] r = raid.removeFirst();
            Vec3 pos = new Vec3(Double.longBitsToDouble(r[1]), GROUND + 1, Double.longBitsToDouble(r[2]));
            // a camera far away has no chunks of the raid (sampling them gives the unloaded default): the flat world is grass there
            BlockPos ground = BlockPos.containing(pos);
            GroundMaterial mat = ua.zentix.incoming.util.Terrain.ready(mc.level, ground) ? GroundMaterial.sample(mc.level, ground)
                    : java.util.Objects.requireNonNull(GroundMaterial.of(net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState()));
            ClientHooks.get().blast(new S2C.Blast(blastKind(raidWeapon), pos, mat.ordinal(), (float) pos.y, r[3], Optional.empty(), raidWeapon.id(),
                    S2C.Blast.DOWN));
        }
    }

    /** Blast packet kind by weapon. */
    private static int blastKind(WeaponType w) {
        return switch (w.spec().blast()) {
            case MISSILE -> S2C.Blast.MISSILE;
            case ROCKET -> S2C.Blast.ROCKET;
            case DRONE, NONE -> S2C.Blast.DRONE;
        };
    }

    /** Raid ({@code raid}): blasts in a circle at an interval, the first one now. */
    private void raidStart(Minecraft mc, SandboxCommand c) {
        int n = (int) c.number(0, 16);
        double radius = c.number(1, 120), every = c.number(2, 3);
        java.util.Random rnd = new java.util.Random(7);
        raid.clear();
        ArrivalScene.reset();
        raidWeapon = c.raidWeapon();
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * rnd.nextDouble(), r = radius * Math.sqrt(rnd.nextDouble());
            raid.add(new long[]{box.tick() + Math.round(i * every * 20), Double.doubleToLongBits(box.site().x + r * Math.cos(a)),
                    Double.doubleToLongBits(box.site().z + r * Math.sin(a)), i + 1});
        }
        raidNext(mc);
        box.begin();
    }

    /**
     * Blast packet {@code blast} only at the client, through the same entry as from the server; ground — whatever is
     * under the point (grass or pond).
     */
    private void blast(ClientLevel level, SandboxCommand c) {
        WeaponType w = c.weapon();
        int kind = blastKind(w);
        int n = c.args().size() - (c.water() ? 1 : 0);
        Vec3 ground = new Vec3(box.site().x, GROUND + 1, box.site().z), pos = ground.add(0, n > 2 ? c.number(2) : 0, 0);
        // material — as at the server: at the strike point (roof, paving), by the server's world (the client has no far
        // chunk — the
        // server has it, and the packet carries its material)
        GroundMaterial mat = sampleOnServer(level, BlockPos.containing(pos));
        long seed = n > 1 ? c.seedAt(1) : 1;
        // the same entry as the server's packet (ClientHooks): the blast picture and sound — as in the game
        ClientHooks.get().blast(new S2C.Blast(kind, pos, mat.ordinal(), (float) ground.y, seed, Optional.empty(), w.id(), S2C.Blast.DOWN, false,
                supportOnServer(pos, w.spec().charge()), ua.zentix.incoming.warhead.StrikeShow.NONE, aroundOnServer(pos)));
        box.begin();
    }

    /**
     * Support along the strike axis, as the server sends it in the blast packet ({@code Warheads.support}: a roof over
     * a void — a slab): at the integrated server — its task; without it — none (picture by material).
     */
    private static Optional<S2C.Blast.Support> supportOnServer(Vec3 pos, double tnt) {
        net.minecraft.client.server.IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null || !(tnt > 0)) return Optional.empty();
        try {
            return server.submit(() -> ua.zentix.incoming.warhead.Warheads.support(server.overworld(), pos, tnt, S2C.Blast.DOWN, null))
                    .get(2, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    /**
     * The surroundings the server sends with a blast ({@code StrikeClouds.around}: the columns around it as the server has them;
     * the client's own chunks first): at the integrated server — its task; without it — none.
     */
    private static Optional<S2C.Blast.Around> aroundOnServer(Vec3 pos) {
        net.minecraft.client.server.IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null) return Optional.empty();
        try {
            return server.submit(() -> ua.zentix.incoming.strike.StrikeClouds.around(server.overworld(), pos)).get(2, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    /**
     * Material under the point, as the server takes it ({@code GroundMaterial.sample} in the server thread): at the
     * integrated server — its task (the client waits a box.tick()); without it — by the client's world.
     */
    private static GroundMaterial sampleOnServer(ClientLevel level, BlockPos at) {
        net.minecraft.client.server.IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null) return GroundMaterial.sample(level, at);
        try {
            return server.submit(() -> GroundMaterial.sample(server.overworld(), at)).get(2, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception e) {
            return GroundMaterial.sample(level, at);
        }
    }

    /**
     * The bowl of {@code real … pit <d>} at floor point {@code o}: a spherical cap d deep and 1.5 d in radius, each column dug
     * down to it, 20 ticks before the charge (the client holds the crater, as after earlier bombs on one spot).
     */
    private static void digPit(MinecraftServer server, BlockPos o, int d) {
        double r = 1.5 * d, sphere = (r * r + d * d) / (2.0 * d);
        for (int x = -(int) r; x <= r; x++)
            for (int z = -(int) r; z <= r; z++) {
                double q = x * x + z * z;
                if (q > r * r) continue;
                int floor = (int) Math.round(GROUND - d + sphere - Math.sqrt(sphere * sphere - q));
                if (floor < GROUND) console(server, "fill %d %d %d %d %d %d minecraft:air".formatted(o.getX() + x, floor + 1, o.getZ() + z,
                        o.getX() + x, GROUND, o.getZ() + z));
            }
    }

    /** Closed room for {@code real … sealed} around floor point {@code o} (the charge): see {@link SandboxCommand#sealed}. */
    private static void buildSealed(MinecraftServer server, BlockPos o) {
        int x = o.getX(), y = o.getY(), z = o.getZ();
        for (String cmd : List.of(
                "fill %d %d %d %d %d %d minecraft:gray_concrete".formatted(x - 6, y - 1, z - 6, x + 6, y + 3, z + 6),
                "fill %d %d %d %d %d %d minecraft:stone".formatted(x - 6, y + 4, z - 6, x + 6, y + 11, z + 6),
                "fill %d %d %d %d %d %d minecraft:air".formatted(x - 4, y, z - 4, x + 4, y + 3, z + 4))) {
            console(server, cmd);
        }
    }

    /**
     * Bridge for {@code real … deck}: a bed along X (13 m wide, water on the bottom) and across it a deck of stone,
     * thickness {@code deck} m, and 9 m wide flush with the ground; the strike — into the middle of the deck (the blast
     * point — on its top face).
     */
    private static void buildBridge(MinecraftServer server, BlockPos o, int deck, String material) {
        int x = o.getX(), y = GROUND, z = o.getZ();
        for (String c : List.of(
                "fill %d %d %d %d %d %d minecraft:air".formatted(x - 30, y - deck - 6, z - 6, x + 30, y, z + 6),
                "fill %d %d %d %d %d %d minecraft:water".formatted(x - 30, y - deck - 6, z - 6, x + 30, y - deck - 5, z + 6),
                "fill %d %d %d %d %d %d minecraft:%s".formatted(x - 4, y - deck + 1, z - 7, x + 4, y, z + 7, material))) {
            console(server, c);
        }
    }

    /**
     * Site of the k-th run of the nuke near the camera (point — midway between the houses, on the ground): the
     * threshold spread there is the same.
     */
    static Vec3 nearSite(int k) {
        return new Vec3(NEAR_X0 + (long) k * NEAR_DX + 0.5, GROUND + 1, NEAR_Z0 + (long) k * NEAR_DZ + 0.5);
    }

    /** Ticks since the gallery of {@code nuke … near … gallery} was dug; 0: not yet. */
    private int dug;

    /** Digs the gallery once its loose ceiling has settled in the rock, and waits until it is dark. */
    private boolean mineReady() {
        if (dug++ == 0) {
            box.onServer(server -> digMine(server, BlockPos.containing(box.site())));
            return false;
        }
        if (dug == 10) box.placeCamera();
        Minecraft mc = Minecraft.getInstance();
        return dug > 160 && mc.level.getBrightness(net.minecraft.world.level.LightLayer.SKY, BlockPos.containing(mc.player.getEyePosition())) == 0;
    }

    /** Two village houses west of the point; before them a gravel path, beds of earth and sand, a pond; a shelf of rock in the east. */
    private static void buildYard(MinecraftServer server, BlockPos o) {
        int x = o.getX(), y = o.getY(), z = o.getZ();
        for (String set : List.of("place template minecraft:village/plains/houses/plains_small_house_1 %d %d %d".formatted(x - 10, y, z - 4),
                "place template minecraft:village/plains/houses/plains_small_house_3 %d %d %d".formatted(x - 12, y, z - 16),
                "fill %d %d %d %d %d %d minecraft:gravel".formatted(x - 1, y - 1, z - 12, x + 1, y - 1, z + 14),
                "fill %d %d %d %d %d %d minecraft:coarse_dirt".formatted(x + 2, y - 1, z - 3, x + 6, y - 1, z + 14),
                "fill %d %d %d %d %d %d minecraft:sand".formatted(x + 7, y - 1, z, x + 12, y - 1, z + 14),
                "fill %d %d %d %d %d %d minecraft:water".formatted(x + 3, y - 1, z - 9, x + 8, y - 1, z - 4),
                "fill %d %d %d %d %d %d minecraft:stone".formatted(x + 11, y, z - 12, x + 15, y + 4, z - 3),
                "fill %d %d %d %d %d %d minecraft:gravel".formatted(x + 9, y + 4, z - 12, x + 10, y + 4, z - 3),
                "fill %d %d %d %d %d %d minecraft:stone".formatted(x + 9, y + 3, z - 12, x + 10, y + 3, z - 3))) console(server, set);
    }

    /** Patches of earth, and of gravel at the far end, in the rock where the gallery's ceiling will be, 16 blocks under the point. Under gravel the game's own pale flakes fall all the time. */
    private static void roofMine(MinecraftServer server, BlockPos o) {
        int x = o.getX(), y = o.getY() - 16, z = o.getZ();
        for (String fill : List.of("fill %d %d %d %d %d %d minecraft:coarse_dirt".formatted(x - 2, y, z - 4, x + 1, y, z - 1),
                "fill %d %d %d %d %d %d minecraft:dirt".formatted(x, y, z + 3, x + 2, y, z + 5),
                "fill %d %d %d %d %d %d minecraft:gravel".formatted(x - 2, y, z - 10, x, y, z - 8))) console(server, fill);
    }

    /** A gallery under the point, its floor twenty blocks down, with torches and a lantern on a chain. It is dug without telling the gravel over it, as a cave lies under gravel. */
    private static void digMine(MinecraftServer server, BlockPos o) {
        int x = o.getX(), y = o.getY() - 20, z = o.getZ();
        var level = server.overworld();
        for (BlockPos p : BlockPos.betweenClosed(x - 2, y, z - 14, x + 2, y + 3, z + 14))
            level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE);
        for (String set : List.of("setblock %d %d %d minecraft:chain".formatted(x + 1, y + 3, z - 6),
                "setblock %d %d %d minecraft:lantern[hanging=true]".formatted(x + 1, y + 2, z - 6),
                "setblock %d %d %d minecraft:wall_torch[facing=east]".formatted(x - 2, y + 2, z + 1),
                "setblock %d %d %d minecraft:wall_torch[facing=west]".formatted(x + 2, y + 2, z - 11), "setblock %d %d %d minecraft:wall_torch[facing=west]".formatted(x + 2, y + 2, z + 4),
                "setblock %d %d %d minecraft:wall_torch[facing=east]".formatted(x - 2, y + 2, z - 6), "setblock %d %d %d minecraft:wall_torch[facing=east]".formatted(x - 2, y + 2, z + 8))) console(server, set);
    }

    /**
     * Houses and oaks of the {@code debris} scene (ClientScenario.debrisEvents): a stone brick house with glass panels
     * facing the viewer and the blast, and a plank roof; a plank house with glass; oaks — even crowns (in the scenario
     * — {@code place feature}: random shape).
     */
    private static void buildHouses(MinecraftServer server, BlockPos o) {
        int x = o.getX(), y = o.getY(), z = o.getZ();
        List<String> build = new ArrayList<>(List.of(
                "fill %d %d %d %d %d %d minecraft:stone_bricks hollow".formatted(x - 12, y, z - 4, x - 4, y + 6, z + 4),
                "fill %d %d %d %d %d %d minecraft:glass_pane".formatted(x - 10, y + 2, z + 4, x - 6, y + 3, z + 4),
                "fill %d %d %d %d %d %d minecraft:glass_pane".formatted(x - 10, y + 2, z - 4, x - 6, y + 3, z - 4),
                "fill %d %d %d %d %d %d minecraft:oak_planks".formatted(x - 12, y + 7, z - 4, x - 4, y + 7, z + 4),
                "fill %d %d %d %d %d %d minecraft:oak_planks hollow".formatted(x + 4, y, z - 3, x + 12, y + 5, z + 3),
                "fill %d %d %d %d %d %d minecraft:glass".formatted(x + 6, y + 2, z + 3, x + 10, y + 3, z + 3),
                "fill %d %d %d %d %d %d minecraft:glass".formatted(x + 6, y + 2, z - 3, x + 10, y + 3, z - 3)));
        for (int[] t : new int[][]{{x - 8, z + 12}, {x + 8, z + 12}, {x, z - 14}}) build.addAll(oak(t[0], y, t[1]));
        for (String c : build) console(server, c);
    }

    /**
     * Dry fuel at the {@code nuke … near} houses ({@link #buildHouses}): bookshelves and wool two blocks behind the stone house's
     * north (blast-facing) panes at pane height, wool behind the plank house's north glass, and hay bales in the open — what the
     * flash can set burning ({@code Kindling}); the rest of the scene is green turf, oaks and wood.
     */
    private static void furnish(MinecraftServer server, BlockPos o) {
        int x = o.getX(), y = o.getY(), z = o.getZ();
        for (String c : List.of(
                "fill %d %d %d %d %d %d minecraft:bookshelf".formatted(x - 10, y + 1, z - 2, x - 8, y + 2, z - 2),
                "fill %d %d %d %d %d %d minecraft:white_wool".formatted(x - 7, y + 1, z - 2, x - 6, y + 2, z - 2),
                "fill %d %d %d %d %d %d minecraft:oak_planks".formatted(x + 6, y + 1, z - 1, x + 10, y + 1, z - 1),
                "fill %d %d %d %d %d %d minecraft:red_wool".formatted(x + 6, y + 2, z - 1, x + 10, y + 2, z - 1),
                "setblock %d %d %d minecraft:hay_block".formatted(x - 2, y + 1, z + 8),
                "setblock %d %d %d minecraft:hay_block".formatted(x + 2, y + 1, z + 9),
                "setblock %d %d %d minecraft:hay_block".formatted(x + 16, y + 1, z + 6),
                "setblock %d %d %d minecraft:hay_block".formatted(x - 16, y + 1, z + 6),
                "setblock %d %d %d minecraft:hay_block".formatted(x - 18, y + 1, z - 8),
                "setblock %d %d %d minecraft:hay_block".formatted(x + 18, y + 1, z - 8))) console(server, c);
    }

    /**
     * What stands between an eye at the point ({@code cam 2 1.62 0 0}) and the ball in the north: a ridge 50 blocks off, wide enough for the ray of light to meet it ({@code Sightline}), that hides a ball on the ground until it has
     * grown, the wall of a house at arm's length, a closed room round the eye, the same room deep under the ground ({@code cam 2 -18.4 0 0}); {@code open}: nothing.
     */
    private static void cover(MinecraftServer server, BlockPos o, String what) {
        int x = o.getX(), y = GROUND + 1, z = o.getZ();
        switch (what) {
            case "ridge" -> {
                for (int i = 0; i < 10; i++) console(server, "fill %d %d %d %d %d %d minecraft:stone".formatted(x - 90 + 2 * i, y + i, z - 110 + i, x + 90 - 2 * i, y + i, z - 50 - i));
            }
            case "wall" -> console(server, "fill %d %d %d %d %d %d minecraft:stone_bricks".formatted(x - 6, y, z - 12, x + 6, y + 9, z - 4));
            case "room", "mine" -> {
                int floor = what.equals("mine") ? y - 20 : y;
                console(server, "fill %d %d %d %d %d %d minecraft:stone_bricks hollow".formatted(x - 4, floor - 1, z - 3, x + 4, floor + 4, z + 7));
            }
            default -> { }
        }
    }

    /** Savanna (cured grass) over a square of half-side {@code r} around {@code o}, like {@code /fillbiome} without its volume limit. */
    private static void savanna(MinecraftServer server, BlockPos o, int r) {
        var level = server.overworld();
        var biome = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME)
                .getHolderOrThrow(net.minecraft.world.level.biome.Biomes.SAVANNA);
        List<net.minecraft.world.level.chunk.ChunkAccess> changed = new ArrayList<>();
        for (int cx = (o.getX() - r) >> 4; cx <= (o.getX() + r) >> 4; cx++) {
            for (int cz = (o.getZ() - r) >> 4; cz <= (o.getZ() + r) >> 4; cz++) {
                var chunk = level.getChunk(cx, cz);
                chunk.fillBiomesFromNoise((x, y, z, sampler) -> biome, level.getChunkSource().randomState().sampler());
                chunk.setUnsaved(true);
                changed.add(chunk);
            }
        }
        level.getChunkSource().chunkMap.resendBiomesForChunks(changed);
        Incoming.LOG.info("SANDBOX savanna: {} chunks", changed.size());
    }

    /**
     * Block {@code real … town}: stone brick houses 10×10 m and 12 m high, streets 6 m wide along X and Z, the point —
     * at the crossroads (streets — at ±3 m from it), ±48 m.
     */
    private static void buildTown(MinecraftServer server, BlockPos o) {
        int y = GROUND + 1;
        for (int i = -3; i <= 2; i++) {
            for (int j = -3; j <= 2; j++) {
                int x0 = o.getX() + 3 + 16 * i, z0 = o.getZ() + 3 + 16 * j;
                console(server, "fill %d %d %d %d %d %d minecraft:stone_bricks".formatted(x0, y, z0, x0 + 9, y + 11, z0 + 9));
            }
        }
    }

    /** Lamp posts on the kerbs of the two streets through {@code o}, 16 m apart, none within 16 m of it. */
    private static void lamps(MinecraftServer server, BlockPos o) {
        int y = GROUND + 1;
        for (int d = -44; d <= 44; d += 16) {
            if (Math.abs(d) < 16) continue;
            for (int[] at : new int[][] {{-3, d}, {2, d}, {d, -3}, {d, 2}}) {
                console(server, "fill %d %d %d %d %d %d minecraft:chain".formatted(o.getX() + at[0], y, o.getZ() + at[1], o.getX() + at[0], y + 3, o.getZ() + at[1]));
                console(server, "setblock %d %d %d minecraft:lantern".formatted(o.getX() + at[0], y + 4, o.getZ() + at[1]));
            }
        }
    }

    /** Contrast markers of {@code real … town|field}. */
    private static void markers(MinecraftServer server, BlockPos o) {
        int y = GROUND + 1;
        // contrast markers along the street x −3…2 for the camera 15 m south ({@code cam 15 1.6 0 1.6}): a white and a black
        // concrete column side by side, 3 m tall, faces 4.5, 9.5, 24.5, 39.5 and 59.5 m from the eye, on the right (x 1, 2)
        // and left (x −3, −2) kerb and the farthest mid-street (x −1, 0), none hiding another; their contrast against
        // clear air gives the transmittance by distance inside the dust
        int[][] markers = {{10, 1}, {5, -3}, {-10, 1}, {-25, -3}, {-45, -1}};
        for (int[] m : markers) {
            int x = o.getX() + m[1], z = o.getZ() + m[0];
            console(server, "fill %d %d %d %d %d %d minecraft:white_concrete".formatted(x, y, z, x, y + 2, z));
            console(server, "fill %d %d %d %d %d %d minecraft:black_concrete".formatted(x + 1, y, z, x + 1, y + 2, z));
        }
    }

    /**
     * Block {@code real … block}: four storeys of 4 m (3 m of brick wall, a concrete slab) over x − 8 … x + 7, z … z + 7, a
     * brick cross wall at x, glass windows every third metre of the long walls; the same block as {@code CollapseGameTests}.
     */
    private static void buildBlock(MinecraftServer server, BlockPos o) {
        int x0 = o.getX() - 8, x1 = o.getX() + 7, z0 = o.getZ(), z1 = o.getZ() + 7;
        for (int s = 0; s < 4; s++) {
            int b = GROUND + 4 * s;
            console(server, "fill %d %d %d %d %d %d minecraft:bricks".formatted(x0, b + 1, z0, x1, b + 3, z0));
            console(server, "fill %d %d %d %d %d %d minecraft:bricks".formatted(x0, b + 1, z1, x1, b + 3, z1));
            console(server, "fill %d %d %d %d %d %d minecraft:bricks".formatted(x0, b + 1, z0, x0, b + 3, z1));
            console(server, "fill %d %d %d %d %d %d minecraft:bricks".formatted(x1, b + 1, z0, x1, b + 3, z1));
            console(server, "fill %d %d %d %d %d %d minecraft:bricks".formatted(o.getX(), b + 1, z0, o.getX(), b + 3, z1));
            for (int x = x0 + 2; x < x1; x += 3) {
                console(server, "setblock %d %d %d minecraft:glass".formatted(x, b + 2, z0));
                console(server, "setblock %d %d %d minecraft:glass".formatted(x, b + 2, z1));
            }
            console(server, "fill %d %d %d %d %d %d minecraft:gray_concrete".formatted(x0, b + 4, z0, x1, b + 4, z1));
        }
    }

    /**
     * Oak of 5 logs: two layers of 5×5 crown without corners on the 3rd and 4th log, on top 3×3 and a cross — as the
     * vanilla oak.
     */
    private static List<String> oak(int x, int y, int z) {
        String leaves = "minecraft:oak_leaves[persistent=true]";
        return List.of(
                "fill %d %d %d %d %d %d %s".formatted(x - 2, y + 3, z - 1, x + 2, y + 4, z + 1, leaves),
                "fill %d %d %d %d %d %d %s".formatted(x - 1, y + 3, z - 2, x + 1, y + 4, z + 2, leaves),
                "fill %d %d %d %d %d %d %s".formatted(x - 1, y + 5, z - 1, x + 1, y + 5, z + 1, leaves),
                "fill %d %d %d %d %d %d %s".formatted(x - 1, y + 6, z, x + 1, y + 6, z, leaves),
                "fill %d %d %d %d %d %d %s".formatted(x, y + 6, z - 1, x, y + 6, z + 1, leaves),
                "fill %d %d %d %d %d %d minecraft:oak_log".formatted(x, y, z, x, y + 4, z));
    }

    /**
     * Number of the next detonation — {@link #NEAR_ID}: wind and the scenario's detonation seed — by number, the same
     * for every run. The counter is closed ({@code NuclearEvents.nextId}, the game does not need a foreign number) —
     * only here, by reflection. An operator's {@code incoming clear} keeps earlier detonations' ruins settling under
     * their numbers ({@code NuclearEvents.Cleared}), so the take first forgets them as a fresh world
     * ({@code NuclearStrikes.resetForTest}): the number then matches nobody's, and the take's fires and settlement pass
     * are its own.
     */
    private static void sameDetonationNumber(MinecraftServer server) {
        ua.zentix.incoming.nuclear.NuclearStrikes.resetForTest(server.overworld());
        try {
            var f = ua.zentix.incoming.nuclear.NuclearEvents.class.getDeclaredField("nextId");
            f.setAccessible(true);
            f.setInt(ua.zentix.incoming.nuclear.NuclearEvents.get(server.overworld()), NEAR_ID);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("detonation number not set", e);
        }
    }

    /**
     * Game time — {@link #Sandbox.STANDARD_TIME} (to all players — a time packet, as in the {@code firestorm} scenario skip),
     * and the ground of the epicentre — ready now (flat world, milliseconds; a sandbox, not the game): the detonation
     * runs in this same tick ({@code NuclearStrikes.detonateNow}), not deferred until the ground loads — and the wind
     * at the moment of detonation is the same.
     */
    private static void sameGameTime(MinecraftServer server, Vec3 burst) {
        var level = server.overworld();
        level.getChunk(BlockPos.containing(burst));
        ((net.minecraft.world.level.storage.ServerLevelData) level.getLevelData()).setGameTime(Sandbox.STANDARD_TIME);
        server.getPlayerList().broadcastAll(new net.minecraft.network.protocol.game.ClientboundSetTimePacket(level.getGameTime(), level.getDayTime(),
                level.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)));
    }

    /**
     * Rounds of {@code real … town|field <count>} from the point: crossings of the side streets (x ±16) with the cross
     * streets and the main street's far ends, 16 m and more from the marker street, around the camera 15 m south: a B-2
     * salvo's dust around the eye with the markers standing.
     */
    private static final double[][] SALVO_AT = {{-16, 0}, {16, 0}, {-16, 16}, {16, 16}, {-16, -16}, {16, -16}, {-32, 0}, {32, 0},
            {-16, 32}, {16, 32}, {-16, -32}, {16, -32}};
}
