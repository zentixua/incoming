package ua.zentix.incoming.scenario;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.map.TerrainTiles;
import ua.zentix.matter.blocks.GasBricks;
import ua.zentix.matter.blocks.ClientGas;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.OptionalInt;
import ua.zentix.sandbox.Sandbox;

/**
 * Gas cells of a real client ({@code matter-blocks}): a town of houses in the sandbox's flat world, the cost of a brick at
 * each level, 2000 bricks asked at once as for a 300-strike raid, ticks from a changed block (broken wall, opened door,
 * crater) to its new brick, what openness the changes give, and which columns past the client's chunks have a known height.
 * Lines {@code SCENARIO matter-blocks …}; ends the client itself.
 */
final class MatterBlocksScenario {
    /** Town: houses in a grid over blocks [0, TOWN)², on the sandbox's grass. */
    private static final int TOWN = 288, HOUSE = 16, Y = Sandbox.GROUND;
    private static final long BUDGET = 1_000_000;
    private static final int[] RAID = {300, 700, 500, 300, 150, 36, 10, 4};
    private static final double[] ACROSS = {0.5, 1, 2, 4, 8, 16, 32, 64}, UP = {0.5, 1, 2, 4, 8, 8, 8, 16};

    private final List<Runnable> steps = new ArrayList<>();
    private int wait = 60, step, frames, ticks, failures;
    private long since, worst;
    private GasBricks bricks;
    private BooleanWait until;

    @FunctionalInterface
    private interface BooleanWait {
        boolean done();
    }

    MatterBlocksScenario() {
        Sandbox.open();
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener(this::frame);
        steps.add(() -> command("tp @a 144.5 " + (Y + 30) + " 144.5 0 30"));
        steps.add(() -> pause(200));
        for (int row = 0; row < TOWN / HOUSE; row++) {
            int z = row * HOUSE;
            steps.add(() -> {
                for (int x = 0; x < TOWN; x += HOUSE) house(level(), x, z);
            });
        }
        // the town stands in the client's copy only; the house whose wall and door change stands on the server too
        steps.add(() -> {
            var server = Minecraft.getInstance().getSingleplayerServer();
            server.execute(() -> house(server.overworld(), 144, 144));
        });
        steps.add(() -> pause(40));
        steps.add(() -> {
            bricks = ClientGas.open(level());
            log("chunks held to the view edge; far heights: " + TerrainTiles.stats());
        });
        // twice: the first pass warms the JIT, the second is the number
        for (int pass = 0; pass < 2; pass++)
            for (int l = 0; l < GasBricks.LEVELS; l++) {
                int level = l, count = l < 4 ? 256 : l == 4 ? 64 : l == 5 ? 16 : l == 6 ? 4 : 1;
                String name = (pass == 0 ? "cold" : "warm") + " level " + l;
                steps.add(() -> ask(new int[]{level}, new int[]{count}));
                steps.add(() -> ready(name));
                steps.add(this::releaseAll);
            }
        steps.add(() -> ask(new int[]{0, 1, 2, 3, 4, 5, 6, 7}, RAID));
        steps.add(() -> ready("raid of 2000 bricks"));
        steps.add(this::memory);
        steps.add(() -> change("broken wall", "fill 145 " + (Y + 2) + " 144 145 " + (Y + 3) + " 144 air", new BlockPos(145, Y + 2, 144)));
        steps.add(() -> change("opened door", "setblock 152 " + Y + " 144 redstone_block", new BlockPos(152, Y + 1, 144)));
        steps.add(() -> change("crater", "fill 160 " + (Y - 6) + " 160 175 " + (Y + 8) + " 175 air", new BlockPos(168, Y - 2, 168)));
        steps.add(this::releaseAll);
        steps.add(this::far);
        steps.add(() -> {
            ClientGas.close();
            log(failures == 0 ? "RESULT PASS" : "RESULT FAIL " + failures);
            Minecraft.getInstance().stop();
        });
    }

    private static ClientLevel level() {
        return Minecraft.getInstance().level;
    }

    private static void log(String line) {
        Incoming.LOG.info("SCENARIO matter-blocks {}", line);
    }

    private static void command(String command) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command));
    }

    private void pause(int ticks) {
        wait = ticks;
    }

    /** Runs one step after another; a step may set {@link #wait} or {@link #until}. */
    private void tick(ClientTickEvent.Post e) {
        if (level() == null || Minecraft.getInstance().player == null || step >= steps.size()) return;
        ticks++;
        if (wait > 0) {
            wait--;
            return;
        }
        if (until != null) {
            if (!until.done()) return;
            until = null;
        }
        steps.get(step++).run();
    }

    private void frame(RenderLevelStageEvent e) {
        if (bricks == null || e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        var eye = e.getCamera().getPosition();
        bricks.take(b -> {});
        ClientGas.read(eye.x, eye.y, eye.z, BUDGET);
        frames++;
    }

    /** Asks {@code counts[i]} bricks of each level, nearest the town's middle first, down to 32 blocks into the ground. */
    private void ask(int[] levels, int[] counts) {
        bricks.stats().reset();
        frames = ticks = 0;
        since = System.nanoTime();
        for (int i = 0; i < levels.length; i++) {
            int level = levels[i], side = (int) (16 * ACROSS[level]), high = (int) (16 * UP[level]);
            List<int[]> all = new ArrayList<>();
            for (int x = -4; x < 22; x++)
                for (int z = -4; z < 22; z++)
                    for (int y = Math.floorDiv(Y - 32, high); y <= Math.floorDiv(Y + 40, high); y++) {
                        int bx = x - 9 + Math.floorDiv(144, side), bz = z - 9 + Math.floorDiv(144, side);
                        all.add(new int[]{bx, y, bz});
                    }
            all.sort(java.util.Comparator.comparingDouble(b -> Math.hypot((b[0] + 0.5) * side - 144, (b[2] + 0.5) * side - 144)));
            for (int k = 0; k < Math.min(counts[i], all.size()); k++) bricks.ask(level, all.get(k)[0], all.get(k)[1], all.get(k)[2]);
        }
    }

    private void ready(String name) {
        until = () -> {
            if (bricks.pending() > 0) return false;
            log(String.format(Locale.ROOT, "%s: %d bricks in %.0f ms, %d frames, %d ticks; %s", name, bricks.asked(), (System.nanoTime() - since) / 1e6,
                    frames, ticks, bricks.stats().describe()));
            return true;
        };
    }

    private void releaseAll() {
        for (int l = 0; l < GasBricks.LEVELS; l++) for (var b : bricks.all(l)) bricks.release(l, b.x(), b.y(), b.z());
        pause(100);
    }

    private void memory() {
        long own = 0;
        int shared = 0;
        java.util.Set<byte[]> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (int l = 0; l < GasBricks.LEVELS; l++)
            for (var b : bricks.all(l)) {
                if (seen.add(b.cells())) own += b.cells().length;
                else shared++;
            }
        log(String.format(Locale.ROOT, "memory: brick bytes %.1f MB (%d bricks share one array); %s", own / 1048576.0, shared, bricks.stats().describe()));
    }

    /** Runs a server command and counts client ticks from the block's change on the client to new bytes of each level's brick over it. */
    private void change(String name, String command, BlockPos at) {
        BlockState before = level().getBlockState(at);
        int[] versions = new int[GasBricks.LEVELS], after = new int[GasBricks.LEVELS];
        java.util.Arrays.fill(after, -1);
        for (int l = 0; l < GasBricks.LEVELS; l++) versions[l] = over(l, at).version();
        int[] seen = {-1, 0};
        long[] from = {0};
        bricks.stats().reset();
        String was = openness(at);
        command(command);
        ticks = 0;
        until = () -> {
            if (seen[0] < 0) {
                if (level().getBlockState(at) == before) return ticks > 200 && fail(name + ": the block never changed");
                seen[0] = ticks;
                seen[1] = frames;
                from[0] = System.nanoTime();
            }
            boolean all = true;
            for (int l = 0; l < GasBricks.LEVELS; l++) {
                if (after[l] < 0 && over(l, at).version() > versions[l]) after[l] = ticks - seen[0];
                // coarse cells may come out the same: only the fine levels must change
                all &= after[l] >= 0 || l > 2;
            }
            if (!all && ticks - seen[0] < 100) return false;
            if (!all) return fail(name + ": no new bytes");
            if (bricks.pending() > 0) return false;
            log(String.format(Locale.ROOT, "%s: new bytes after ticks by level %s (−1: same bytes) in %d frames; all settled in %.0f ms; level 1 cell openness x y z air %s -> %s; %s",
                    name, java.util.Arrays.toString(after), frames - seen[1], (System.nanoTime() - from[0]) / 1e6, was, openness(at), bricks.stats().describe()));
            if (was.equals(openness(at))) return fail(name + ": openness did not change");
            return true;
        };
    }

    private boolean fail(String what) {
        failures++;
        log("FAIL " + what);
        return true;
    }

    private GasBricks.Brick over(int level, BlockPos at) {
        double side = 16 * ACROSS[level], high = 16 * UP[level];
        return bricks.ask(level, (int) Math.floor(at.getX() / side), (int) Math.floor(at.getY() / high), (int) Math.floor(at.getZ() / side));
    }

    private String openness(BlockPos at) {
        byte[] c = over(1, at).cells();
        int i = 4 * ((((at.getZ() & 15) + 1) * 18 + (at.getY() & 15) + 1) * 18 + (at.getX() & 15) + 1);
        return (c[i] & 255) + " " + (c[i + 1] & 255) + " " + (c[i + 2] & 255) + " " + (c[i + 3] & 255);
    }

    /** Which columns past the client's chunks have a height, by distance, and how far it is from the flat ground. */
    private void far() {
        for (int d : new int[]{100, 200, 300, 500, 1000, 2000, 4000}) {
            int loaded = 0, known = 0, right = 0, n = 0;
            for (int a = 0; a < 360; a += 5) {
                int x = 144 + (int) (d * Math.cos(Math.toRadians(a))), z = 144 + (int) (d * Math.sin(Math.toRadians(a)));
                n++;
                if (level().getChunkSource().getChunk(x >> 4, z >> 4, false) != null) loaded++;
                OptionalInt h = TerrainTiles.height(x, z);
                if (h.isPresent()) known++;
                double g = TerrainTiles.dustGround(x, z);
                if (!Double.isNaN(g) && Math.abs(g - Y) <= 1) right++;
            }
            log(String.format(Locale.ROOT, "far heights at %d blocks: of %d columns %d in client chunks, %d with a height, %d with the ground within 1 block", d, n, loaded, known, right));
        }
        log("far source: " + TerrainTiles.stats());
    }

    /** A two-storey stone house 12 × 10 with a plank floor and roof, glass panes, an oak door and stairs. */
    private static void house(net.minecraft.world.level.Level level, int x0, int z0) {
        BlockState wall = Blocks.STONE_BRICKS.defaultBlockState(), plank = Blocks.OAK_PLANKS.defaultBlockState(),
                pane = Blocks.GLASS_PANE.defaultBlockState();
        for (int y = 0; y <= 10; y++)
            for (int z = 0; z < 10; z++)
                for (int x = 0; x < 12; x++) {
                    boolean side = x == 0 || x == 11 || z == 0 || z == 9;
                    BlockState s = y % 5 == 0 && (y > 0 || !side) ? plank : !side ? null : wall;
                    if (s == wall && y % 5 > 1 && y % 5 < 4 && (x + z) % 4 == 2)
                        s = z == 0 || z == 9 ? pane.setValue(IronBarsBlock.EAST, true).setValue(IronBarsBlock.WEST, true)
                                : pane.setValue(IronBarsBlock.NORTH, true).setValue(IronBarsBlock.SOUTH, true);
                    if (!side && z == 4 && y > 0 && y < 5 && x == y + 2) s = Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST);
                    if (x == 8 && z == 0 && (y == 1 || y == 2))
                        s = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH)
                                .setValue(DoorBlock.HALF, y == 1 ? net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER
                                        : net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER);
                    if (s != null) level.setBlock(new BlockPos(x0 + x, Y + y, z0 + z), s, 18);
                }
    }
}
