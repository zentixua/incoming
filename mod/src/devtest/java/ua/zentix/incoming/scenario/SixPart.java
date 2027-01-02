package ua.zentix.incoming.scenario;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;
import ua.zentix.blast.api.Detonation;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.warhead.Warheads;
import ua.zentix.sandbox.Command;
import ua.zentix.sandbox.Sandbox;
import ua.zentix.sandbox.SandboxPart;

/**
 * Scenes of whole events, by which what players are shown is compared before and after a change ({@code tools/six_scenes.sh}): {@code six drone}, a Shahed-136 into a wall of flats;
 * {@code six grad}, twelve Grad rockets in six seconds on a street of houses; {@code six hall}, 8 kg in the middle of a hall. The other three are the lab's:
 * {@code blast-cottage}, {@code cut}, {@code fire}. Time: from the first burst.
 */
@SandboxPart.Here
final class SixPart implements SandboxPart {
    private static final int STEP = 320, KEEP = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final int ROCKETS = 12, EVERY = 10;

    /** Eye and what it looks at, from the site. */
    private record Scene(Vec3 eye, Vec3 to, Consumer<Site> build, Consumer<Site> start) {}

    private record Site(ServerLevel level, BlockPos at) {
        void set(int x, int y, int z, Block b) {
            level.setBlock(at.offset(x, y, z), b.defaultBlockState(), KEEP);
        }

        Vec3 to(double x, double y, double z) {
            return Vec3.atLowerCornerOf(at).add(x, y, z);
        }

        void strike(WeaponType w, Vec3 to, long seed) {
            Warheads.testDetonate(level, w, to, null, seed);
        }
    }

    private static final Map<String, Scene> SCENES = Map.of(
            "drone", new Scene(new Vec3(-26, 12, -30), new Vec3(10, 9, 4), s -> flats(s, 0, 0, 25, 13, 6), s -> s.strike(WeaponType.DRONE, s.to(10.5, 9.5, -.3), 1)),
            "grad", new Scene(new Vec3(-34, 14, -26), new Vec3(8, 3, 8), s -> {
                for (int x = -12; x <= 32; x += 15) for (int z : new int[]{-2, 15}) flats(s, x, z, 9, 9, 2);
            }, s -> {}),
            "hall", new Scene(new Vec3(-16, 9, -20), new Vec3(12, 4, 8), SixPart::hall,
                    s -> Detonation.of(s.to(12.5, 1, 8.5), 8, Cause.of(Incoming.id("six"), null, null, WorldRules.ALL)).go(s.level)));

    /** Rockets still to come: tick of the server's count, and the order. */
    private final List<Runnable> rockets = new ArrayList<>();
    private int next;

    @Override
    public String name() {
        return "six scenes";
    }

    @Override
    public Set<String> effects() {
        return Set.of("six");
    }

    @Override
    public void check(Command c) {
        c.need(1, 1);
        c.oneOf(0, SCENES.keySet().toArray(String[]::new));
    }

    @Override
    public void run(Command c, Sandbox box) {
        String name = c.args().getFirst();
        Scene scene = SCENES.get(name);
        box.sameAir();
        box.freshSite(STEP);
        BlockPos at = BlockPos.containing(box.site());
        Vec3 o = Vec3.atLowerCornerOf(at), eye = scene.eye.add(o), to = scene.to.add(o);
        box.server(String.format(Locale.ROOT, "tp %s %.2f %.2f %.2f facing %.2f %.2f %.2f", Minecraft.getInstance().player.getGameProfile().getName(), eye.x, eye.y - 1.62, eye.z, to.x, to.y, to.z));
        box.onSite(() -> box.onServer(server -> scene.build.accept(new Site(server.overworld(), at))), 40, Minecraft.getInstance().levelRenderer::hasRenderedAllSections, () -> {
            box.effect(server -> scene.start.accept(new Site(server.overworld(), at)));
            rockets.clear();
            if (!name.equals("grad")) return;
            for (int i = 0; i < ROCKETS; i++) {
                int n = i;
                // over the street and the houses on both sides, by the golden ratio: even, and in no row
                double x = -10 + 42 * (n * .618 % 1), z = -4 + 28 * (n * .414 % 1);
                rockets.add(() -> box.onServer(server -> {
                    ServerLevel level = server.overworld();
                    int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(o.x + x), (int) Math.floor(o.z + z));
                    Warheads.testDetonate(level, WeaponType.ROCKET, new Vec3(o.x + x, y + .1, o.z + z), null, n + 1);
                }));
            }
            next = 0;
        });
    }

    @Override
    public void tick(Sandbox box) {
        double age = box.age(0);
        while (next < rockets.size() && age * 20 >= next * EVERY) rockets.get(next++).run();
    }

    @Override
    public void clear(Sandbox box) {
        rockets.clear();
    }

    /** Brick, floors of stone, windows; storeys four blocks high, a wall across every eight. */
    private static void flats(Site s, int x0, int z0, int w, int d, int storeys) {
        for (int n = 0; n < storeys; n++) for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
            boolean side = x == 0 || z == 0 || x == w - 1 || z == d - 1, wall = side || x % 8 == 0 && z != d / 2;
            for (int k = 0; k < 3; k++) if (wall) s.set(x0 + x, 4 * n + k, z0 + z, side && k == 1 && (x + z) % 4 > 1 && x % 8 != 0 ? Blocks.GLASS : Blocks.BRICKS);
            s.set(x0 + x, 4 * n + 3, z0 + z, n == storeys - 1 ? Blocks.DEEPSLATE_TILES : Blocks.SMOOTH_STONE);
        }
    }

    /** 25 by 17 and eight high, a roof of boards on four posts, a gate and high windows. */
    private static void hall(Site s) {
        for (int x = 0; x < 25; x++) for (int z = 0; z < 17; z++) {
            boolean side = x == 0 || z == 0 || x == 24 || z == 16, post = (x == 8 || x == 16) && (z == 5 || z == 11), gate = z == 0 && x > 9 && x < 15;
            for (int y = 0; y < 8; y++) if (side && !(gate && y < 4) || post) s.set(x, y, z, post ? Blocks.OAK_LOG : y == 5 && (x + z) % 4 > 1 ? Blocks.GLASS : Blocks.STONE_BRICKS);
            s.set(x, 8, z, x % 8 == 0 ? Blocks.OAK_LOG : Blocks.SPRUCE_PLANKS);
        }
    }
}
