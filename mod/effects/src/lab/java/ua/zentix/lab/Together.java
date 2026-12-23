package ua.zentix.lab;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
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
 * All parts at once, for their cost ({@code tools/parts_cost.sh}): charges of 50 kg with 8 kg of fuel, wired so that heat burns, what burns weakens, and what falls carries its fire.
 *
 * @param flats   nine-storey blocks, their corners
 * @param houses  wooden houses, their corners
 * @param charges places of the charges, one every {@code gap} ticks; none: the houses are alight and have burnt for {@value #BURNT} s
 */
record Together(List<BlockPos> flats, List<BlockPos> houses, List<Vec3> charges, int gap, Vec3 eye, Vec3 target, double lasts) implements LabScene {
    private static final ResourceLocation ORIGIN = Base.id("lab_together");
    private static final double KG = 50, FUEL = 8, BURNT = 55;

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

    static final Together HOUSE = new Together(List.of(), List.of(BlockPos.ZERO), List.of(new Vec3(5.5, 1.5, -.5)), 1, new Vec3(-12, 5, -20), new Vec3(5, 4, 3), 25);
    static final Together FIRES = new Together(List.of(), VILLAGE, List.of(), 1, new Vec3(-30, 9, -22), new Vec3(4, 3, 10), 20);
    /** Forty charges in ten seconds over a street: the front of two blocks of flats, then the village before them. */
    static final Together RAID = new Together(List.of(new BlockPos(-38, 0, 36), new BlockPos(5, 0, 36)), VILLAGE, street(), 5, new Vec3(-52, 16, -30), new Vec3(4, 10, 24), 40);

    private static List<Vec3> street() {
        var all = new ArrayList<Vec3>();
        for (int i = 0; i < 40; i++) {
            if (i % 2 == 0) all.add(new Vec3(-34 + i * 1.9, 2 + i * 7 % 28, 35.5));
            else {
                BlockPos h = VILLAGE.get(i / 2 % VILLAGE.size());
                all.add(new Vec3(h.getX() + 1 + i * 3 % 10, 1.5, h.getZ() + (i % 4 == 1 ? -.5 : 7.5)));
            }
        }
        return List.copyOf(all);
    }

    @Override
    public void build(ServerLevel level, BlockPos at) {
        for (BlockPos f : flats) House.flats(level, at.offset(f), 33, 13, 9);
        for (BlockPos h : houses) new FireScene().build(level, at.offset(h));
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
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre e) -> {
            int now = tick[0]++, one = now / gap;
            if (now % gap == 0 && one < charges.size()) Detonation.of(o.add(charges.get(one)), KG, cause()).fuel(FUEL).go(level, a -> System.out.println("LAB charge " + one + " " + a));
        });
    }

    private static Cause cause() {
        return Cause.of(ORIGIN, null, null, WorldRules.ALL);
    }
}
