package ua.zentix.lab;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * A train, a lift or a windmill of Create's on the move, and a charge at it half a second after the start. Beside Create ({@code tools/sandbox.sh start --beside create}).
 *
 * @param at the charge, in the machine's frame; {@code high}: of its 0, 0, 0 over the ground
 */
record MachineScene(MachineGameTests.Kind kind, double kg, Vec3 at, int high, Vec3 eye, Vec3 target) implements LabScene {
    static final MachineScene TRAIN = new MachineScene(MachineGameTests.Kind.TRAIN, 8, new Vec3(5.5, 2.6, .5), 3, new Vec3(12, 9, -17), new Vec3(8, 5, 0));
    static final MachineScene WHEELS = new MachineScene(MachineGameTests.Kind.TRAIN, 19, new Vec3(8.5, .5, -1.5), 3, new Vec3(12, 6, -17), new Vec3(8, 5, 0));
    /** No charge: its second bogey, its drill and a hole in its wall are taken, to see that nothing of them is drawn on. */
    static final MachineScene BARE = new MachineScene(MachineGameTests.Kind.TRAIN, 0, Vec3.ZERO, 3, new Vec3(12, 6, -17), new Vec3(8, 5, 0));
    static final MachineScene LIFT = new MachineScene(MachineGameTests.Kind.LIFT, 8, new Vec3(3.5, -2.4, -2.8), 20, new Vec3(5, 20, -24), new Vec3(0, 17, 0));
    static final MachineScene MILL = new MachineScene(MachineGameTests.Kind.MILL, 1, new Vec3(.5, 4.5, 1.6), 13, new Vec3(8, 15, 26), new Vec3(0, 11, 0));

    private static MachineGameTests.Rig rig;

    @Override
    public void build(ServerLevel level, BlockPos at) {
        if (!ModList.get().isLoaded("create")) return;
        MachineGameTests.Rig r = rig = new MachineGameTests.Rig(level, kind, MachineGameTests.How.MOVES, kg, true, at.above(high));
        List<Integer> tick = new ArrayList<>();
        NeoForge.EVENT_BUS.register(new Object() {
            @SubscribeEvent
            public void tick(ServerTickEvent.Post e) {
                if (tick.isEmpty()) r.build();
                tick.add(0);
                r.assemble(tick.size());
                if (tick.size() > 30) NeoForge.EVENT_BUS.unregister(this);
            }
        });
    }

    @Override
    public void start(ServerLevel level, BlockPos at) {
        if (rig == null) return;
        MachineGameTests.Rig r = rig;
        List<Integer> tick = new ArrayList<>();
        NeoForge.EVENT_BUS.register(new Object() {
            @SubscribeEvent
            public void tick(ServerTickEvent.Post e) {
                tick.add(0);
                r.drive();
                // the lift has gone up by now, or waits for its motor
                if (tick.size() == 10 && kg > 0) r.burst(MachineScene.this.at);
                if (tick.size() == 10 && kg == 0) MachineGameTests.take(r, List.of(new BlockPos(8, 0, 0), new BlockPos(7, 3, -3), new BlockPos(2, 3, -2), new BlockPos(3, 3, -2)));
                if (tick.size() > 60) NeoForge.EVENT_BUS.unregister(this);
            }
        });
    }

    @Override
    public double lasts() {
        return 6;
    }
}
