package ua.zentix.lab;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Something to look at in the game without Incoming: {@code tools/parts_shots.sh}. A part adds its scenes to {@link #ALL}. */
public interface LabScene {
    /** Server thread; {@code at}: first air over the flat ground. */
    void build(ServerLevel level, BlockPos at);

    void start(ServerLevel level, BlockPos at);

    /** The eye and what it looks at, from {@code at}. */
    default Vec3 eye() {
        return new Vec3(-7, 3, -14);
    }

    default Vec3 target() {
        return new Vec3(2, 3, 0);
    }

    /** How long a film of it is ({@code tools/lab_film.sh}), s; it starts after the first. */
    default double lasts() {
        return 8;
    }

    Map<String, LabScene> ALL = ChargeScene.with(Map.ofEntries(Map.entry("deep", new DeepCharge(2400, 10)), Map.entry("front", new FrontStrike(50, 29.5, 9.5)), Map.entry("flats", KnockedOut.CORNER), Map.entry("smoky", KnockedOut.SMOKY), Map.entry("charred", new CharredScene()), Map.entry("cut", KnockedOut.CUT), Map.entry("great", KnockedOut.GREAT), Map.entry("built", KnockedOut.BUILT), Map.entry("cottage", KnockedOut.COTTAGE), Map.entry("blast", BlastScene.FIELD), Map.entry("blast-house", BlastScene.HOUSE), Map.entry("blast-inside", BlastScene.INSIDE), Map.entry("blast-cottage", BlastScene.COTTAGE),
            Map.entry("blast-bunker", new BunkerScene(500)), Map.entry("blast-pond", BlastScene.POND), Map.entry("blast-pool", BlastScene.POOL), Map.entry("blast-street", new StreetScene()), Map.entry("heap-1", BlastScene.heap(1, false, false)), Map.entry("heap-10", BlastScene.heap(10, false, false)),
            Map.entry("heap-50", BlastScene.heap(50, false, false)), Map.entry("heap-500", BlastScene.heap(500, false, false)), Map.entry("depot", BlastScene.DEPOT), Map.entry("monument", BlastScene.MONUMENT), Map.entry("heap-paved", BlastScene.heap(50, true, false)), Map.entry("heap-tower", BlastScene.heap(50, true, true)), Map.entry("cracks", new CrackScene(false)), Map.entry("cracks-fire", new CrackScene(true)), Map.entry("example", new LabScene() {
        @Override
        public void build(ServerLevel level, BlockPos at) {
            for (int x = -3; x <= 7; x++) for (int y = 0; y < 5; y++)
                level.setBlockAndUpdate(at.offset(x, y, 0), (x < 5 ? Blocks.OAK_PLANKS : Blocks.BRICKS).defaultBlockState());
        }

        @Override
        public void start(ServerLevel level, BlockPos at) {
            Example.pop(level, Vec3.atLowerCornerOf(at).add(2, 1, -.5), 1);
        }
    }), Map.entry("lamps", new LabScene() { // client/LampCheck
        @Override public void build(ServerLevel level, BlockPos at) {}
        @Override public void start(ServerLevel level, BlockPos at) {}
        @Override public Vec3 eye() { return new Vec3(14, 9, -12); }
        @Override public Vec3 target() { return new Vec3(14, 0, 3); }
    }), Map.entry("fire", new FireScene()), Map.entry("fire-foot", new FootScene()), Map.entry("fire-wide", new WideFireScene()), Map.entry("fire-pool", new PoolScene()), Map.entry("fire-room", new RoomScene()), Map.entry("together", TogetherScene.WOOD), Map.entry("together-brick", TogetherScene.BRICK),
        Map.entry("house", Together.HOUSE), Map.entry("fires", Together.FIRES), Map.entry("raid", Together.RAID), Map.entry("build", new Builds(3, 14)), Map.entry("craft-inside", CraftScene.INSIDE), Map.entry("craft-struck", CraftScene.STRUCK), Map.entry("craft-beside", CraftScene.BESIDE), Map.entry("craft-hall", CraftScene.HALL), Map.entry("machine-train", MachineScene.TRAIN), Map.entry("machine-wheels", MachineScene.WHEELS), Map.entry("machine-bare", MachineScene.BARE), Map.entry("machine-lift", MachineScene.LIFT), Map.entry("machine-mill", MachineScene.MILL), Map.entry("cave", new CaveScene(500, true)), Map.entry("cave-today", new CaveScene(500, false))));
}
