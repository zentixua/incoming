package ua.zentix.scene;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Quaterniond;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.BlockFacts;
import ua.zentix.base.api.CleanAir;
import ua.zentix.base.api.Material;
import ua.zentix.base.api.Shock;
import ua.zentix.base.api.Sightline;
import ua.zentix.matter.Matter;
import ua.zentix.matter.Solid;
import ua.zentix.matter.Surroundings.Lamps;
import ua.zentix.matter.source.Cause;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.scene.view.FxViews;
import ua.zentix.scene.view.OwnLight;

/**
 * What the client halves of the parts draw and sound through: the one volume of smoke and dust, one light on it, one shake, one ear. A part says what
 * happened and where; how much of it all together reaches the player is decided here. Render thread; every call is safe with no world.
 */
public final class Scene {
    private static @Nullable Host host;
    private static final List<Consumer<Lamps>> LAMPS = new ArrayList<>(), GLOWS = new ArrayList<>();

    private Scene() {}

    /**
     * Whoever draws the volume. Without another it is a plain one of our own: after the level, vanilla light, no shader packs. A mod that draws the
     * engine itself hands it over here at client setup, so there is never a second.
     */
    public interface Host {
        Matter matter();

        /** The engine's clock, s ({@link ua.zentix.matter.Surroundings#now}). */
        double now();

        /** The kinds of ground it tells the engine of ({@link ua.zentix.matter.blocks.Land#kind}), by how their dust lies; what gives none is left out. */
        default Map<Dust, Lies> grounds() {
            return GROUNDS;
        }

        /** How high the land stands, as far as the client knows it: hills and houses between ear and blast, slopes that echo. Here only the loaded chunks. */
        default Sightline.Heights heights(ClientLevel level) {
            return (x, z) -> {
                LevelChunk chunk = level.getChunkSource().getChunk(x >> 4, z >> 4, false);
                return chunk == null ? Double.NaN : chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15) + 1;
            };
        }
    }

    public static void host(Host with) {
        if (host != null) throw new IllegalStateException("the scene has its engine already: hand yours over at client setup");
        host = with;
    }

    /** Another mod's engine and frame serve the scene. */
    static boolean lent() {
        return host != null && !(host instanceof PlainScene);
    }

    /** Its engine makes itself ready tick by tick, before the first event could wait for it. Every mod has had its setup by the first client tick. */
    static void ready() {
        host();
    }

    private static Host host() {
        if (host == null) host = new PlainScene();
        return host;
    }

    // ---- matter ----

    /** Smoke, dust and gas of an event at a place, over ground of height {@code ground}. The same seed gives everyone the same cloud. */
    public static Matter.Event add(Cause cause, MatterSource source, Vec3 at, double ground, long seed) {
        return add(cause, source, at, ground, 0, seed);
    }

    /** The same for an event {@code age} s old already: its past is caught up. */
    public static Matter.Event add(Cause cause, MatterSource source, Vec3 at, double ground, double age, long seed) {
        Host h = host();
        return h.matter().add(source, at, ground, h.now() - age, seed).by(cause);
    }

    /** The matter before any depth of the frame just drawn, for a part that draws a light of its own among it; null: there is none. */
    public static @Nullable Matter.Seen seen() {
        Matter m = host().matter();
        return m.seen(m.view());
    }

    /** The engine takes every step now, however long a frame is: how films and pictures are made ({@code matter.exact}), never a player's game. */
    public static boolean exact() {
        return host().matter().exact();
    }

    /** All smoke, dust, moving solids, sounds, shake and flashes are gone, as in a world just entered: a lab begins anew. */
    public static void clear() {
        host().matter().reset();
        BODIES.clear();
        Senses.forget();
        EMPTIED.forEach(Runnable::run);
    }

    private static final List<Runnable> EMPTIED = new ArrayList<>();

    /** {@link #clear}: for who remembers what earlier smoke and dust did, at setup. */
    public static void emptied(Runnable forget) {
        EMPTIED.add(forget);
    }

    private static final List<Runnable> CLEARED = new ArrayList<>();

    /** The server took all smoke and dust out of the world ({@link CleanAir}): for who shows some of its own beside the volume, at setup. */
    public static void cleared(Runnable own) {
        CLEARED.add(own);
    }

    /** What burns, flies and falls stays and gives new smoke. */
    static void clean() {
        host().matter().again();
        CLEARED.forEach(Runnable::run);
    }

    /** The kind of dust a block gives, ground or wall: what soil turns into in the air is decided here once. */
    public static Dust dust(BlockState block) {
        if (block.is(BlockTags.SAND)) return Dust.SAND;
        if (block.is(BlockTags.SNOW)) return Dust.SNOW;
        Material m = BlockFacts.of(block).material();
        return m == Material.SOIL ? Dust.EARTH : m == Material.BOARDS || m == Material.LOG || m == Material.DOOR || m == Material.GOODS ? WOOD : m == Material.BRICK ? BRICK : Dust.GREY;
    }

    private static final Dust WOOD = Dust.of("wood", .66, .57, .45), BRICK = Dust.of("brick", .74, .62, .55), TURF = Dust.of("turf", .60, .53, .45);

    /** How the dust of open ground lies: loose, under a turf, or a little of it settled on what is hard, such as paving and roofs. */
    public enum Lies { LOOSE, SAND, SNOW, TURF, SETTLED }

    private static final Map<Dust, Lies> GROUNDS = Map.of(Dust.EARTH, Lies.LOOSE, Dust.SAND, Lies.SAND, Dust.SNOW, Lies.SNOW, TURF, Lies.TURF, Dust.GREY, Lies.SETTLED, WOOD, Lies.SETTLED, BRICK, Lies.SETTLED);

    /** Whether rain falls on the land there: a wave lifts nothing off wet ground. In a biome of snow or without rain it never does. */
    public static boolean soaked(ClientLevel level, Vec3 at) {
        BlockPos p = BlockPos.containing(at);
        return level.isRaining() && level.getBiome(p).value().getPrecipitationAt(p) == Biome.Precipitation.RAIN;
    }

    public static Map<Dust, Lies> grounds() {
        return host().grounds();
    }

    public static Sightline.Heights heights(ClientLevel level) {
        return host().heights(level);
    }

    /** The kind of ground a block is where no mod has kinds of its own. */
    static Dust ground(BlockState block) {
        if (!block.getFluidState().isEmpty()) return Dust.WATER;
        return block.is(Blocks.GRASS_BLOCK) || block.is(Blocks.PODZOL) || block.is(Blocks.MYCELIUM) || block.is(BlockTags.LEAVES) ? TURF : dust(block);
    }

    /**
     * A solid that moves through the air, such as a falling piece of a wall: smoke goes round it. Plain boxes; the biggest and nearest count.
     */
    public interface Body {
        /** Fills in where it is now; asked before each step of the flow. */
        void pose(Pose out);

        /** Its boxes in its own frame, up to eight; never changes. */
        List<Box> boxes();
    }

    /** A box in the body's frame: its middle and half its sizes, m. */
    public record Box(double x, double y, double z, double halfX, double halfY, double halfZ) {}

    public static final class Pose {
        /** The body's middle in the world, m. */
        public double x, y, z;
        /** From the body's frame to the world. */
        public final Quaterniond turn = new Quaterniond();
        /** Speed, m/s, and spin round the world's axes, rad/s. */
        public double vx, vy, vz, wx, wy, wz;
    }

    private static final Map<Body, Matter.Body> BODIES = new IdentityHashMap<>();

    /** Add it in the frame its blocks vanish. */
    public static void add(Body body) {
        if (body.boxes().isEmpty()) return;
        // the engine has let go of those of another world itself
        BODIES.values().removeIf(b -> !b.live());
        Host h = host();
        var solid = new Solid(body.boxes().stream().map(b -> new Solid.Box(b.x(), b.y(), b.z(), b.halfX(), b.halfY(), b.halfZ())).toList());
        Pose at = new Pose();
        BODIES.put(body, h.matter().add(solid, (t, to) -> {
            body.pose(at);
            // where it is drawn in this frame; the engine moves it on from there
            to.when = h.now() + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false) / 20.;
            to.x = at.x;
            to.y = at.y;
            to.z = at.z;
            to.turn.set(at.turn);
            to.vx = at.vx;
            to.vy = at.vy;
            to.vz = at.vz;
            to.wx = at.wx;
            to.wy = at.wy;
            to.wz = at.wz;
        }));
    }

    /** Remove it in the frame blocks stand in its place, or when it is gone. */
    public static void remove(Body body) {
        Matter.Body b = BODIES.remove(body);
        if (b != null) b.stop();
    }

    /** The same for one that nothing takes the place of, as a piece that broke up in the air. */
    public static void vanish(Body body) {
        Matter.Body b = BODIES.remove(body);
        if (b != null) b.vanish();
    }

    // ---- light ----

    /** Lights that stay with their owner, asked before each step: flames, embers. They light the smoke round them, and blocks. */
    public static void lamps(Consumer<Lamps> from) {
        lamps(from, from);
    }

    /** The same for an owner whose light meets smoke and blocks at different places: a flame's light passes its own smoke, but not the wall it stands on. */
    public static void lamps(Consumer<Lamps> smoke, Consumer<Lamps> blocks) {
        LAMPS.add(smoke);
        GLOWS.add(blocks);
    }

    /** All registered lamps: for the host's own surroundings. */
    public static void lights(Lamps to) {
        for (Consumer<Lamps> l : LAMPS) l.accept(to);
        Senses.lights(to);
    }

    /** What lights blocks, without flashes: they are over before a section is built anew. */
    static void lasting(Lamps to) {
        for (Consumer<Lamps> l : GLOWS) l.accept(to);
    }

    // ---- what draws itself ----

    private static final List<Consumer<RenderLevelStageEvent>> PAINTERS = new ArrayList<>();

    /**
     * For flames and the like, which are not smoke: draws after blocks and creatures, before glass, water and smoke. Test the depth and write it, so that
     * smoke behind a flame stays behind it. Depth is tested and written, the event's view is set; what to draw into is {@link FxViews#surface}, for the
     * event may be of a camera feed's own; leave the state as it was.
     * Under a shader pack this comes after the finished frame, water and glass included, still before smoke.
     */
    public static void paint(Consumer<RenderLevelStageEvent> painter) {
        PAINTERS.add(painter);
    }

    /** The host calls it once a frame, at the place in the frame said above. */
    public static void painted(RenderLevelStageEvent e) {
        if (PAINTERS.isEmpty() || FxViews.surface(e.getCamera()) == null) return;
        OwnLight.take();
        // a feed's own framebuffer goes on being drawn into
        FxViews.saveTarget();
        // the game has put its view away by the end of the level, and a shader pack leaves depth writes off
        var view = RenderSystem.getModelViewStack();
        view.pushMatrix().set(e.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        for (var p : PAINTERS) p.accept(e);
        view.popMatrix();
        RenderSystem.applyModelViewMatrix();
        FxViews.restoreTarget();
    }

    /**
     * A flash that dies away: lights the smoke and what stands near.
     *
     * @param radius of the shining ball, m
     * @param bright its light, linear, a white wall at noon is 1
     */
    public static void flash(Vec3 at, double radius, double bright, double seconds) {
        Senses.flash(at, radius, bright, seconds);
    }

    // ---- body and ear ----

    /** The push that reaches the player, 0..1: 1 throws the view about. Many at once make one shake. */
    public static void shake(double dose) {
        Senses.shake(dose);
    }

    /** Harm to hearing, 0..1: 1 is deaf for a while. */
    public static void ear(double dose) {
        Senses.ear(dose);
    }

    /**
     * A sound at a place that is heard when it gets here: {@value ua.zentix.base.api.Shock#SOUND} m a second.
     *
     * @param reach heard up to here, m
     * @param after s from now it is made
     */
    public static void sound(SoundEvent sound, Vec3 at, double reach, float volume, float pitch, double after) {
        double away = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(at);
        if (away <= reach) Senses.sound(List.of(new Take(sound, volume, pitch, false)), at, reach, after + away / Shock.SOUND);
    }

    /**
     * One recording of an event.
     *
     * @param volume at the player's ear before the mix; above 1 where the event is louder than its file
     * @param view   one of several recordings of the same moment (near, far): they add as one sound. The variants of all of them must match by number
     */
    public record Take(SoundEvent sound, double volume, float pitch, boolean view) {}

    /** One event heard in several recordings at once, in {@code after} s: the caller knows how loud it comes. Many events share one mix. */
    public static void sound(List<Take> takes, Vec3 at, double after) {
        if (!takes.isEmpty()) Senses.sound(List.copyOf(takes), at, 0, after);
    }
}
