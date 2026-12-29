package ua.zentix.incoming.scenario;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.LongSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL33C;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.fx.layer.FxLayer;
import ua.zentix.incoming.client.fx.layer.LayerTimes;
import ua.zentix.incoming.registry.ModDataComponents;
import ua.zentix.incoming.registry.ModItems;
import ua.zentix.incoming.strike.Loadout;
import ua.zentix.incoming.strike.TargetMode;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.sandbox.Command;
import ua.zentix.sandbox.Sandbox;
import ua.zentix.sandbox.SandboxPart;

/**
 * The binoculars led over a wood: {@code sight <spread> [lead s] [warm] [wide]}. The sight goes up at second 0 (with {@code warm} two seconds before) over a new wood, is led
 * across it for {@code lead} seconds (4) and rests for two more. {@code wide}: hardly any zoom, so that the edge of a wide zone is in the frame. Without a film the log then has the price, lines {@code SIGHT}: frame, work of the render thread and of
 * the card in a frame; {@code sight 0} is the same way without a zone. It compiles against builds that have no {@code SpreadZone.SPENT}: they say nothing of its parts.
 */
@SandboxPart.Here
final class SightPart implements SandboxPart {
    /** A tree stands every so many blocks; from one wood to the next; the wood goes past the zone by {@link #PAST}. */
    private static final int APART = 7, STEP = 1000, PAST = 25;
    /** Height of the eye, its gaze down, degrees, and the way the sight is led, degrees to each side. */
    private static final int HIGH = 70;
    private static final float DOWN = 27, SIDE = 40;
    private static final int REST = 2;
    private static final double LEAST_ZOOM = 1.5;

    private final Minecraft mc = Minecraft.getInstance();
    private Sandbox box;
    private Vec3 stand;
    private double lead = 4, zoom;
    private int spread, usual, warmFrom = -1;
    private boolean on, priced;

    /** Frames of the run: from start to start, work of the thread, reading and laying of the ground's map; the card's queries. */
    private final List<long[]> frames = new ArrayList<>();
    private final List<int[]> card = new ArrayList<>();
    private long began, last, zero;
    private long[] spent = {0, 0, 0};
    private int second;

    SightPart() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::before);
    }

    @Override public String name() { return "sight"; }
    @Override public Set<String> effects() { return Set.of("sight"); }

    @Override
    public void check(Command c) {
        c.need(1, 4);
        if (c.number(0) < 0 || c.number(0) > 150 || c.number(1, 4) <= 0) throw new IllegalArgumentException("sight <spread 0-150> [lead s] [warm] [wide]");
        for (int i = 2; i < c.args().size(); i++) c.oneOf(i, "warm", "wide");
    }

    @Override
    public void run(Command c, Sandbox box) {
        this.box = box;
        down();
        spread = (int) c.number(0);
        lead = c.number(1, 4);
        boolean warm = c.args().contains("warm");
        if (zoom == 0) zoom = IncomingConfig.CLIENT.zoom.get();
        IncomingConfig.CLIENT.zoom.set(c.args().contains("wide") ? LEAST_ZOOM : zoom);
        if (usual == 0) usual = mc.options.renderDistance().get();
        // from under the eye to where the wood ends, as the zone needs it
        int ahead = (int) (HIGH / Math.tan(Math.toRadians(DOWN))) + spread + PAST;
        mc.options.renderDistance().set(Math.max(usual, ahead / 16 + 2));
        // the server sends no farther than the client has said
        mc.options.broadcastOptions();
        box.sameAir();
        box.freshSite(STEP);
        stand = box.site().add(0, HIGH, 0);
        String me = mc.player.getGameProfile().getName();
        box.server(String.format(Locale.ROOT, "tp %s %.2f %.2f %.2f %.1f %.1f", me, stand.x, stand.y, stand.z, -SIDE, DOWN));
        BlockPos at = BlockPos.containing(box.site());
        box.onSite(() -> box.onServer(s -> wood(s.overworld(), at, ahead)), 60, mc.levelRenderer::hasRenderedAllSections, () -> {
            up();
            if (!warm) { start(); return; }
            warmFrom = box.tick();
            box.await(() -> { if (box.tick() - warmFrom >= 40) start(); });
        });
    }

    private void start() {
        frames.clear();
        card.clear();
        priced = false;
        last = 0;
        second = -1;
        zero = System.nanoTime();
        box.begin();
    }

    private void up() {
        on = true;
        ItemStack remote = new ItemStack(ModItems.DESIGNATOR.get());
        remote.set(ModDataComponents.LOADOUT.get(), new Loadout(WeaponType.parse("missile"), 12, spread, TargetMode.LOOK, "", Loadout.Nuke.DEFAULT));
        mc.player.setItemInHand(InteractionHand.MAIN_HAND, remote);
        var id = mc.player.getUUID();
        box.onServer(s -> {
            var p = s.getPlayerList().getPlayer(id);
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.setItemInHand(InteractionHand.MAIN_HAND, remote.copy());
        });
        LayerTimes.always();
        clock(() -> filming() ? zero + Math.round(box.age(mc.getTimer().getGameTimeDeltaPartialTick(true)) * 1e9) : System.nanoTime());
    }

    private void down() {
        if (!on) return;
        on = false;
        mc.options.keyUse.setDown(false);
        var id = mc.player.getUUID();
        box.onServer(s -> { var p = s.getPlayerList().getPlayer(id); if (p != null) p.setGameMode(GameType.SPECTATOR); });
        clock(System::nanoTime);
    }

    @Override
    public void clear(Sandbox box) {
        down();
        if (usual == 0) return;
        mc.options.renderDistance().set(usual);
        mc.options.broadcastOptions();
        usual = 0;
        IncomingConfig.CLIENT.zoom.set(zoom);
        zoom = 0;
    }

    @Override
    public void tick(Sandbox box) {
        // held on: it is let go by whatever opens a screen
        if (on) mc.options.keyUse.setDown(true);
    }

    /** The eye in this frame, and the frame's beginning. */
    private void before(RenderFrameEvent.Pre e) {
        if (!on || mc.player == null) return;
        double age = box.age(e.getPartialTick().getGameTimeDeltaPartialTick(true));
        var p = mc.player;
        p.setDeltaMovement(Vec3.ZERO);
        p.setPos(stand);
        p.xo = p.xOld = stand.x;
        p.yo = p.yOld = stand.y;
        p.zo = p.zOld = stand.z;
        double way = Double.isNaN(age) ? 0 : Math.clamp(age / lead, 0, 1);
        float yaw = (float) (-SIDE * Math.cos(Math.PI * way));
        p.setYRot(yaw);
        p.yRotO = yaw;
        p.setXRot(DOWN);
        p.xRotO = DOWN;
        if (!measured(age)) return;
        int[] q = {GL15C.glGenQueries(), GL15C.glGenQueries()};
        GL33C.glQueryCounter(q[0], GL33C.GL_TIMESTAMP);
        card.add(q);
        spent = spent();
        began = System.nanoTime();
    }

    private boolean measured(double age) {
        return on && !filming() && age >= 0 && age < lead + REST;
    }

    @Override
    public void drawn(Sandbox box) {
        if (!on) return;
        double age = box.age(mc.getTimer().getGameTimeDeltaPartialTick(true));
        if (began != 0) {
            long now = System.nanoTime();
            GL33C.glQueryCounter(card.getLast()[1], GL33C.GL_TIMESTAMP);
            long[] s = spent();
            frames.add(new long[] {last == 0 ? 0 : began - last, now - began, s[0] - spent[0], s[1] - spent[1], s[2] - spent[2]});
            last = began;
            began = 0;
            if ((int) age != second) {
                second = (int) age;
                Incoming.LOG.info("SIGHT second {}: {}", second, FxLayer.describeTiming());
            }
        }
        if (!priced && !frames.isEmpty() && !filming() && age >= lead + REST + 1) price();
    }

    private void price() {
        priced = true;
        long[] gpu = new long[card.size()];
        for (int i = 0; i < gpu.length; i++) {
            int[] q = card.get(i);
            gpu[i] = GL33C.glGetQueryObjecti64(q[1], GL15C.GL_QUERY_RESULT) - GL33C.glGetQueryObjecti64(q[0], GL15C.GL_QUERY_RESULT);
            for (int one : q) GL15C.glDeleteQueries(one);
        }
        card.clear();
        Incoming.LOG.info("SIGHT spread {} led {} s, {} frames", spread, lead, frames.size());
        line("frame, from start to start", column(0), false);
        line("render thread in a frame", column(1), false);
        line("card in a frame", gpu, false);
        if (spentField() == null) return;
        line("reading the ground", column(2), false);
        line("laying the map, in frames that did", column(3), true);
        Incoming.LOG.info("SIGHT the map was laid {} times", Arrays.stream(column(4)).sum());
    }

    private long[] column(int i) {
        return frames.stream().mapToLong(f -> f[i]).toArray();
    }

    private static void line(String what, long[] ns, boolean without0) {
        long[] v = Arrays.stream(ns).filter(n -> !without0 || n > 0).sorted().toArray();
        if (v.length == 0) return;
        Incoming.LOG.info("SIGHT {}: {}", what, String.format(Locale.ROOT, "median %.3f, 95%% %.3f, longest %.3f ms (%d)", v[v.length / 2] / 1e6, v[Math.min(v.length - 1, v.length * 95 / 100)] / 1e6,
                v[v.length - 1] / 1e6, v.length));
    }

    /** The sandbox takes a film now: its frames are no measure of the price. */
    private boolean filming() {
        try {
            var f = Sandbox.class.getDeclaredField("filming");
            f.setAccessible(true);
            return box != null && f.getBoolean(box);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- what only the newer builds have ----
    private static java.lang.reflect.Field field(String name) {
        try {
            var f = Class.forName("ua.zentix.incoming.client.aim.SpreadZone").getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    private static java.lang.reflect.Field spentField() {
        return field("SPENT");
    }

    private static long[] spent() {
        try {
            var f = spentField();
            return f == null ? new long[3] : ((long[]) f.get(null)).clone();
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** In a film the map goes to the card by the film's time, or it would come sooner than in the game. */
    private static void clock(LongSupplier to) {
        try {
            var f = field("clock");
            if (f != null) f.set(null, to);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Trees of uneven height with crowns that touch; server thread. */
    private static void wood(ServerLevel level, BlockPos site, int ahead) {
        BlockState log = Blocks.OAK_LOG.defaultBlockState(), leaf = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int gz = 5 * APART - ahead / APART * APART; gz <= ahead; gz += APART)
            for (int gx = -ahead / APART * APART; gx <= ahead; gx += APART) {
                if (gx * gx + gz * gz > ahead * ahead) continue;
                int h = Mth.murmurHash3Mixer(gx * 7919 + gz * 104729), x = site.getX() + gx + (h & 3) - 1, z = site.getZ() + gz + (h >> 2 & 3) - 1, trunk = 4 + (h >> 4 & 3);
                if ((h >> 8 & 7) == 0 || !level.isLoaded(p.set(x, site.getY(), z))) continue;
                for (int y = 0; y < trunk + 2; y++) level.setBlock(p.set(x, site.getY() + y, z), log, 18);
                for (int y = trunk - 1; y <= trunk + 2; y++) {
                    int r = y > trunk ? 1 : 2;
                    for (int dz = -r; dz <= r; dz++)
                        for (int dx = -r; dx <= r; dx++) {
                            p.set(x + dx, site.getY() + y, z + dz);
                            if (level.isLoaded(p) && level.getBlockState(p).isAir()) level.setBlock(p, leaf, 18);
                        }
                }
            }
    }
}
