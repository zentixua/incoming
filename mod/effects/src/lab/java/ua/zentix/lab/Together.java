package ua.zentix.lab;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Consequences;
import ua.zentix.base.api.Heat;
import ua.zentix.base.api.WorldRules;
import ua.zentix.blast.api.Detonation;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.fire.Fires;
import ua.zentix.fire.inside.Field;

/**
 * All parts at once, for their cost and their look: charges of 50 kg with 8 kg of fuel, wired so that heat burns, what burns weakens, and what falls carries its fire.
 *
 * @param flats   nine-storey blocks, their corners
 * @param houses  wooden houses, their corners
 * @param charges where the charges come from, one every {@code gap} ticks: each flies on south and goes off on the first block in its way, so one that
 *                finds a hole goes in, and one with nothing in its way comes down {@value #FALLS} blocks on; none: the houses are alight and have burnt for {@value #BURNT} s
 * @param stood   blocks of the buildings, each building apart
 */
record Together(List<BlockPos> flats, List<BlockPos> houses, List<Vec3> charges, int gap, Vec3 eye, Vec3 target, double lasts, List<Map<BlockPos, BlockState>> stood) implements LabScene {
    private static final ResourceLocation ORIGIN = Base.id("lab_together");
    private static final double KG = 50, FUEL = 8, BURNT = 55, FAR = 64, FALLS = 20;

    static {
        Consequences.register(ORIGIN, new Consequences() {
            @Override
            public void heat(ServerLevel level, Heat heat, Cause cause) {
                Fires.heat(level, heat, cause);
            }

            @Override
            public void weakened(ServerLevel level, BlockPos at, float left, Cause cause) {
                Destruction.weakened(level, at, left, cause);
            }

            @Override
            public void moved(ServerLevel level, BlockPos from, @Nullable BlockPos to, int piece, Cause cause) {
                Fires.moved(level, from, to, piece, cause);
            }
        });
    }

    private static final List<BlockPos> VILLAGE = List.of(new BlockPos(-24, 0, 0), new BlockPos(-8, 0, 0), new BlockPos(8, 0, 0), new BlockPos(24, 0, 0), new BlockPos(-24, 0, 16), new BlockPos(-8, 0, 16), new BlockPos(8, 0, 16), new BlockPos(24, 0, 16));

    static final Together HOUSE = new Together(List.of(), List.of(BlockPos.ZERO), List.of(new Vec3(5.5, 1.5, -6)), 1, new Vec3(-12, 5, -20), new Vec3(5, 4, 3), 25, new ArrayList<>());
    static final Together FIRES = new Together(List.of(), VILLAGE, List.of(), 1, new Vec3(-30, 9, -22), new Vec3(4, 3, 10), 20, new ArrayList<>());
    /** Forty charges in ten seconds over a street: the front of two blocks of flats, then the village before them. */
    static final Together RAID = new Together(List.of(new BlockPos(-38, 0, 36), new BlockPos(5, 0, 36)), VILLAGE, street(), 5, new Vec3(-52, 16, -30), new Vec3(4, 10, 24), 40, new ArrayList<>());

    private static List<Vec3> street() {
        var all = new ArrayList<Vec3>();
        for (int i = 0; i < 40; i++) {
            if (i % 2 == 0) all.add(new Vec3((i < 20 ? -36.5 : -25.5) + i * 1.6, 1.5 + i / 2 * 4 % 9 * 4, 30));
            else {
                BlockPos h = VILLAGE.get(i / 2 % VILLAGE.size());
                all.add(new Vec3(h.getX() + 1 + i * 3 % 10, 1.5, h.getZ() - 5));
            }
        }
        return List.copyOf(all);
    }

    @Override
    public void build(ServerLevel level, BlockPos at) {
        stood.clear();
        for (BlockPos f : flats) {
            House.flats(level, at.offset(f), 33, 13, 9);
            stood.add(blocks(level, at.offset(f), 33, 36, 13));
        }
        for (BlockPos h : houses) {
            new FireScene().build(level, at.offset(h));
            stood.add(blocks(level, at.offset(h), 13, 12, 11));
        }
    }

    private static Map<BlockPos, BlockState> blocks(ServerLevel level, BlockPos at, int w, int h, int d) {
        var all = new HashMap<BlockPos, BlockState>();
        for (BlockPos p : BlockPos.betweenClosed(at, at.offset(w - 1, h - 1, d - 1))) if (!level.getBlockState(p).isAir()) all.put(p.immutable(), level.getBlockState(p));
        return all;
    }

    @Override
    public void start(ServerLevel level, BlockPos at) {
        if (charges.isEmpty()) {
            for (BlockPos h : houses) for (int x = 1; x < 3; x++) Fires.light(level, at.offset(h).offset(x, 0, FireScene.WIDE - 2), cause());
            Field.of(level).hurry(BURNT);
            return;
        }
        Vec3 o = Vec3.atLowerCornerOf(at);
        int[] tick = {0};
        var buildings = List.copyOf(stood);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre e) -> {
            int now = tick[0]++, one = now / gap;
            if (now % gap == 0 && one < charges.size()) {
                Vec3 from = o.add(charges.get(one));
                BlockHitResult hit = level.clip(new ClipContext(from, from.add(0, 0, FAR), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
                if (hit.getType() == HitResult.Type.MISS) {
                    // what it flew at is gone: it comes down, so that every raid has the same number of blasts
                    Vec3 on = from.add(0, 0, FALLS);
                    hit = level.clip(new ClipContext(on, on.add(0, -FAR, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
                }
                if (hit.getType() == HitResult.Type.MISS) System.out.println("LAB charge " + one + " flew through");
                else Detonation.of(hit.getLocation(), KG, cause()).on(hit.getDirection().getOpposite(), 0).flying(new Vec3(0, 0, 1), List.of()).fuel(FUEL)
                        .go(level, a -> System.out.println("LAB charge " + one + " " + a));
            }
            // how much of each building is left, for the log
            if (now == (int) (lasts * 20) - 60) for (int i = 0; i < buildings.size(); i++) {
                var was = buildings.get(i);
                long left = was.entrySet().stream().filter(b -> level.getBlockState(b.getKey()) == b.getValue()).count();
                System.out.println("LAB left " + (flats.isEmpty() ? "house: " : "raid: ") + (i < flats.size() ? "flats " + i : "house " + (i - flats.size())) + " " + left + " of " + was.size());
            }
        });
    }

    private static Cause cause() {
        return Cause.of(ORIGIN, null, null, WorldRules.ALL);
    }
}
