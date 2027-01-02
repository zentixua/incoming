package ua.zentix.lab;

import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Contraptions;
import ua.zentix.base.api.WorldRules;
import ua.zentix.blast.api.Detonation;

/** Create's trains, lifts, windmills, pistons, gantries, clocks and minecart machines under bursts, standing and on the move. {@code -PwithCreate -Plaw=new}. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class MachineGameTests {
    private static final boolean LAW = "new".equals(System.getProperty("zentix.law"));

    private MachineGameTests() {}

    private static boolean none(GameTestHelper test) {
        if (LAW && ModList.get().isLoaded("create")) return false;
        Base.LOG.warn("PASSED OVER, not run: {} needs Create (-PwithCreate) and the new law", test.testInfo.getTestName());
        test.succeed();
        return true;
    }

    private static long began;
    private static boolean paced;
    /** When the longest of them was over: for a profiler's recording beside it. */
    private static long longest;
    /** Of that one, what its thread had a core for. */
    private static long worked, cpu;
    private static final java.lang.management.ThreadMXBean CPU = java.lang.management.ManagementFactory.getThreadMXBean();
    private static final List<Long> TICKS = new ArrayList<>();

    static {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre e) -> {
            // as far from tick to tick as a server has them, or the law's time falls on all of them
            if (paced) java.util.concurrent.locks.LockSupport.parkNanos(30_000_000);
            began = System.nanoTime();
            cpu = CPU.getCurrentThreadCpuTime();
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            TICKS.add(System.nanoTime() - began);
            if (paced && TICKS.getLast() == TICKS.stream().mapToLong(t -> t).max().orElse(0)) {
                longest = System.currentTimeMillis();
                worked = CPU.getCurrentThreadCpuTime() - cpu;
            }
        });
    }

    enum Kind { TRAIN, LIFT, MILL,
        /** Pushes a cabin before it. */
        PISTON,
        /** A cabin on the carriage. One without a turning shaft is no machine: standing, it creeps, 4 cm/s. */
        GANTRY,
        /** Two hands on one bearing, each a machine of its own; the chest is on the minute hand. */
        CLOCK,
        /** A cabin on a minecart. */
        CART }

    /** {@code BUILT}: the same blocks in the world, no machine. */
    enum How { BUILT, STANDS, MOVES }

    /** One machine with a place of its own. Create's classes are named in {@link Made} alone. */
    static final class Rig {
        final ServerLevel level;
        final Kind kind;
        final How how;
        final double kg;
        final boolean inside;
        final BlockPos o;
        /** What it is made of, where it is built. */
        final Map<BlockPos, BlockState> blocks = new HashMap<>();
        /** Its 0, 0, 0 when it is assembled, in the world. */
        BlockPos zero;
        Made made;
        /** Blocks of it, planks among them. */
        int had, made0;
        long gems;
        double speed, askew;

        Rig(ServerLevel level, Kind kind, How how, double kg, boolean inside, BlockPos o) {
            this.level = level;
            this.kind = kind;
            this.how = how;
            this.kg = kg;
            this.inside = inside;
            this.o = o;
            for (int x = -4; x <= 4; x++) for (int z = -3; z <= 3; z++) level.setChunkForced((o.getX() >> 4) + x, (o.getZ() >> 4) + z, true);
        }

        boolean ready() {
            return level.isPositionEntityTicking(o.offset(60, 0, 0)) && level.isPositionEntityTicking(o.offset(-60, 0, 0));
        }

        private void put(BlockPos p, String state) {
            try {
                put(p, net.minecraft.commands.arguments.blocks.BlockStateParser.parseForBlock(level.holderLookup(Registries.BLOCK), state, false).blockState());
            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                throw new IllegalArgumentException(state, e);
            }
        }

        private void put(BlockPos p, BlockState s) {
            if (s.isAir()) blocks.remove(p.immutable());
            else blocks.put(p.immutable(), s);
        }

        private void box(BlockPos a, BlockPos b, BlockState s) {
            for (BlockPos p : BlockPos.betweenClosed(a, b)) put(p, s);
        }

        void set(BlockPos p, String state, String nbt) {
            var source = level.getServer().createCommandSourceStack().withLevel(level);
            level.getServer().getCommands().performPrefixedCommand(source, "setblock %d %d %d %s%s".formatted(p.getX(), p.getY(), p.getZ(), state, nbt));
        }

        /** A cabin of planks 11 x 5 x 5, hollow, with a chest. */
        private void cabin(BlockPos c) {
            box(c, c.offset(10, 4, 4), Blocks.OAK_PLANKS.defaultBlockState());
            box(c.offset(1, 1, 1), c.offset(9, 3, 3), Blocks.AIR.defaultBlockState());
            box(c.offset(5, 1, 0), c.offset(5, 2, 0), Blocks.AIR.defaultBlockState());
            put(c.offset(3, 1, 3), Blocks.CHEST.defaultBlockState());
        }

        void build() {
            BlockPos chest = null;
            switch (kind) {
                case TRAIN -> {
                    CraftGameTests.fill(level, o.offset(-62, -3, -12), o.offset(62, -1, 12), Blocks.STONE);
                    for (int x = -60; x <= 60; x++) set(o.offset(x, 0, 0), "create:track[shape=xo]", "");
                    zero = o.offset(1, 1, 0);
                    BlockPos c = o.offset(0, 2, -2);
                    cabin(c);
                    put(zero, "create:small_bogey[axis=x]");
                    put(zero.offset(8, 0, 0), "create:small_bogey[axis=x]");
                    put(c.offset(1, 1, 2), "create:controls[facing=west]");
                    put(c.offset(9, 1, 2), "create:controls[facing=east]");
                    put(c.offset(2, 1, 2), "create:red_seat");
                    put(c.offset(8, 2, -1), "create:mechanical_drill[facing=north]");
                    chest = c.offset(3, 1, 3);
                }
                case LIFT -> {
                    CraftGameTests.fill(level, o.offset(-20, -20, -20), o.offset(20, -18, 20), Blocks.STONE);
                    cabin(o.offset(-5, -4, -2));
                    zero = o;
                    chest = o.offset(-5, -4, -2).offset(3, 1, 3);
                    if (how != How.BUILT) {
                        for (int i = 2; i <= 14; i++) set(o.above(i), "create:rope", "");
                        set(o.above(1), "create:pulley_magnet", "");
                        set(o.above(15), "create:rope_pulley[axis=x]", "{ScrollValue:2}");
                        set(o.offset(1, 15, 0), "create:creative_motor[facing=west]", "{ScrollValue:128}");
                    }
                }
                case MILL -> {
                    zero = o;
                    box(o.offset(-1, -1, 0), o.offset(1, 1, 0), Blocks.OAK_PLANKS.defaultBlockState());
                    for (Direction d : new Direction[]{Direction.UP, Direction.EAST, Direction.DOWN, Direction.WEST}) for (int i = 2; i <= 10; i++) {
                        Direction side = d.getClockWise(Direction.Axis.Z);
                        put(o.relative(d, i), Blocks.OAK_PLANKS.defaultBlockState());
                        put(o.relative(d, i).relative(side), Blocks.WHITE_WOOL.defaultBlockState());
                        put(o.relative(d, i).relative(side, 2), Blocks.WHITE_WOOL.defaultBlockState());
                    }
                    put(o.south(), Blocks.CHEST.defaultBlockState());
                    chest = o.south();
                }
                case PISTON -> {
                    zero = o;
                    cabin(o.offset(0, -2, -2));
                    chest = o.offset(3, -1, 1);
                    if (how != How.BUILT) for (int i = 2; i <= 26; i++) set(o.west(i), "create:piston_extension_pole[facing=east]", "");
                }
                case GANTRY -> {
                    zero = o;
                    cabin(o.offset(-5, 1, -2));
                    chest = o.offset(-2, 2, 1);
                    if (how != How.BUILT) {
                        for (int x = -12; x <= 40; x++) set(o.offset(x, -1, 0), "create:gantry_shaft[facing=east,part=%s]".formatted(x == -12 ? "start" : x == 40 ? "end" : "middle"), "");
                        put(zero, "create:gantry_carriage[facing=up,axis_along_first=false]");
                    }
                }
                case CLOCK -> {
                    zero = o.south();
                    box(o.offset(-1, -2, 0), o.offset(1, 6, 0), Blocks.OAK_PLANKS.defaultBlockState());
                    box(o.offset(-1, -3, 1), o.offset(1, 10, 1), Blocks.OAK_PLANKS.defaultBlockState());
                    put(o.offset(0, 3, 2), Blocks.CHEST.defaultBlockState());
                    chest = o.offset(0, 3, 2);
                }
                case CART -> {
                    CraftGameTests.fill(level, o.offset(-62, -3, -12), o.offset(62, -1, 12), Blocks.STONE);
                    for (int x = -60; x <= 60; x++) set(o.offset(x, 0, 0), "minecraft:rail[shape=east_west]", "");
                    zero = o;
                    cabin(o.offset(-5, 1, -2));
                    chest = o.offset(-2, 2, 1);
                    if (how != How.BUILT) level.setBlock(o.below(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
                    if (how != How.BUILT) set(o, "create:cart_assembler[shape=east_west,rail_type=regular,powered=true]", "{ScrollValue:2}");
                }
            }
            // what stands on others comes last
            blocks.forEach((p, s) -> level.setBlock(p, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
            ((ChestBlockEntity) level.getBlockEntity(chest)).setItem(0, new ItemStack(Items.DIAMOND, 7));
            if (how == How.BUILT) return;
            made = new Made();
            made.glue(this);
            if (kind == Kind.TRAIN) set(o.offset(0, 1, 4), "create:track_station", "");
            if (kind == Kind.PISTON) {
                set(o.west(), "create:sticky_mechanical_piston[facing=east,axis_along_first=false,state=retracted]", "{ScrollValue:2}");
                set(o.offset(-1, 0, 1), "create:creative_motor[facing=north]", "{ScrollValue:128}");
            }
            if (kind == Kind.GANTRY) set(o.offset(-13, -1, 0), "create:creative_motor[facing=east]", how == How.MOVES ? "{ScrollValue:-128}" : "{ScrollValue:-1}");
            if (kind == Kind.CLOCK) {
                // it goes to where the time of day is, and stands there
                set(o.north(), "create:clockwork_bearing[facing=south]", "");
                set(o.north(2), "create:creative_motor[facing=south]", "{ScrollValue:10}");
            }
            // turned by hand it would be laid down when it stops: it never places
            if (kind == Kind.MILL) {
                set(o.north(), how == How.MOVES ? "create:windmill_bearing[facing=south]" : "create:mechanical_bearing[facing=south]", how == How.MOVES ? "" : "{ScrollValue:2}");
                if (how == How.STANDS) set(o.north(2), "create:creative_motor[facing=south]", "{ScrollValue:16}");
            }
        }

        void assemble(int tick) {
            if (how == How.BUILT) return;
            if (kind == Kind.TRAIN) {
                if (tick == 5) {
                    BlockEntity s = level.getBlockEntity(o.offset(0, 1, 4));
                    CompoundTag t = s.saveWithFullMetadata(level.registryAccess());
                    t.put("TargetTrack", NbtUtils.writeBlockPos(new BlockPos(0, -1, -4)));
                    t.putBoolean("TargetDirection", true);
                    t.putBoolean("Ortho", false);
                    s.loadWithComponents(t, level.registryAccess());
                }
                if (tick == 15) made.station(level.getBlockEntity(o.offset(0, 1, 4)));
            }
            if (kind == Kind.MILL && how == How.MOVES && tick == 5) made.assembles(level.getBlockEntity(o.north()));
            if (kind == Kind.CART && tick == 3) {
                var cart = net.minecraft.world.entity.EntityType.MINECART.create(level);
                cart.moveTo(o.getX() + .5, o.getY() + .1, o.getZ() + .5);
                level.addFreshEntity(cart);
            }
            if (made.body == null || made.body.isRemoved()) made.find(this);
            if (tick == 12 && how == How.STANDS) {
                if (kind == Kind.LIFT) level.removeBlock(o.offset(1, 15, 0), false);
                if (kind == Kind.MILL) level.removeBlock(o.north(2), false);

            }
        }

        /** The blades of both as they stand at the burst: what a law takes of a grid askew hangs on how askew. */
        static final int TURNS = 6;

        void turn() {
            // it stops as far out as the other is, or its piston would be nearer to the charge
            if (made != null && kind == Kind.PISTON && how == How.STANDS) level.removeBlock(o.offset(-1, 0, 1), false);
            if (made != null && kind == Kind.MILL) made.angle(level.getBlockEntity(o.north()), how == How.MOVES ? 30 - TURNS * 2.7F : 30);
            // the time of day points the hands at 30 and 60 degrees
            if (made != null && kind == Kind.CLOCK) made.hands(level.getBlockEntity(o.north()), how == How.MOVES ? 30 - TURNS * 1.5F : 30, how == How.MOVES ? 60 - TURNS * 3 : 60);
        }

        void drive() {
            if (made != null && kind == Kind.TRAIN && how == How.MOVES) made.drive(.5);
            if (made != null && kind == Kind.CART && made.body != null && made.body.getVehicle() != null) made.body.getVehicle().setDeltaMovement(how == How.MOVES ? .4 : 0, 0, 0);
        }

        /** The charge in the frame of the machine, whose 0, 0, 0 is its block's corner. */
        private Vec3 at() {
            return switch (kind) {
                // low in the cabin, a metre off the chest
                case TRAIN -> inside ? new Vec3(5.5, 2.6, .5) : new Vec3(4.5, 3.5, 5.5);
                case LIFT -> inside ? new Vec3(.5, -2.4, .5) : new Vec3(.5, -1.5, 5.5);
                case MILL -> inside ? new Vec3(.5, 2.5, 1.6) : new Vec3(.5, 2.5, 4.5);
                case PISTON -> inside ? new Vec3(5.5, -.4, .5) : new Vec3(5.5, .5, 5.5);
                case GANTRY, CART -> inside ? new Vec3(.5, 2.6, .5) : new Vec3(.5, 3.5, 5.5);
                case CLOCK -> inside ? new Vec3(.5, 2.5, 1.6) : new Vec3(.5, 2.5, 4.5);
            };
        }

        void burst() {
            burst(at());
        }

        /** {@code own}: in its frame. */
        void burst(Vec3 own) {
            Vec3 at = Vec3.atLowerCornerOf(zero).add(own);
            had = blocks.size();
            made0 = (int) blocks.values().stream().filter(s -> s.is(Blocks.OAK_PLANKS)).count();
            if (made != null) {
                Contraptions.Moving m = made.moving(level);
                had = made.count();
                at = Contraptions.pose(m, own).at();
                speed = Contraptions.pose(m, new Vec3(.5, 8.5, .5)).speed().length();
                askew = Math.toDegrees(Math.atan2(Contraptions.pose(m, Vec3.ZERO).axes()[3], Contraptions.pose(m, Vec3.ZERO).axes()[0]));
            }
            charge(level, at, kg);
        }

        int left() {
            if (made != null) return made.left(level);
            int n = 0;
            for (var b : blocks.entrySet()) if (level.getBlockState(b.getKey()).is(b.getValue().getBlock())) n++;
            return n;
        }

        /** Of its planks those that are anywhere: aboard, lying, as items. */
        long planks() {
            long n = made == null ? 0 : made.planks();
            for (ItemEntity i : level.getEntitiesOfClass(ItemEntity.class, AABB.ofSize(Vec3.atCenterOf(o), 300, 600, 160))) if (i.getItem().is(Items.OAK_PLANKS)) n += i.getItem().getCount();
            for (BlockPos p : BlockPos.betweenClosed(o.offset(-64, -24, -40), o.offset(64, 24, 40))) if (level.getBlockState(p).is(Blocks.OAK_PLANKS)) n++;
            return n;
        }

        long gems() {
            long n = made == null ? 0 : made.gems();
            for (ItemEntity i : level.getEntitiesOfClass(ItemEntity.class, AABB.ofSize(Vec3.atCenterOf(o), 300, 600, 160))) if (i.getItem().is(Items.DIAMOND)) n += i.getItem().getCount();
            for (int x = -4; x <= 4; x++) for (int z = -3; z <= 3; z++) for (BlockEntity b : level.getChunk((o.getX() >> 4) + x, (o.getZ() >> 4) + z).getBlockEntities().values()) if (b instanceof ChestBlockEntity c) n += c.countItem(Items.DIAMOND);
            return n;
        }

        @Override
        public String toString() {
            return "%s %s %.0f kg %s".formatted(kind, how, kg, inside ? "in" : "beside");
        }
    }

    private static void charge(ServerLevel level, Vec3 at, double kg) {
        Detonation.of(at, kg, Cause.of(Base.id("lab_machine"), null, null, WorldRules.ALL)).go(level);
    }

    /** Create itself: loaded only when it is there. */
    static final class Made {
        AbstractContraptionEntity body;
        /** The hour hand of a clock. */
        AbstractContraptionEntity other;

        private List<AbstractContraptionEntity> all(boolean gone) {
            List<AbstractContraptionEntity> l = new ArrayList<>();
            if (body != null && body.isRemoved() == gone) l.add(body);
            if (other != null && other.isRemoved() == gone) l.add(other);
            return l;
        }

        /** To the tests outside: they are loaded without Create too, and may not be seen to hand one of its classes on. */
        net.minecraft.world.entity.Entity entity() {
            return body;
        }

        static net.minecraft.world.entity.Entity glue(ServerLevel level, AABB in) {
            return new SuperGlueEntity(level, in);
        }

        void glue(Rig r) {
            if (r.kind != Kind.CLOCK) glue(r, r.blocks.keySet());
            else {
                glue(r, r.blocks.keySet().stream().filter(p -> p.getZ() == r.o.getZ()).toList());
                glue(r, r.blocks.keySet().stream().filter(p -> p.getZ() > r.o.getZ()).toList());
            }
        }

        private static void glue(Rig r, java.util.Collection<BlockPos> of) {
            BlockPos a = null, b = null;
            for (BlockPos p : of) {
                a = a == null ? p : BlockPos.min(a, p);
                b = b == null ? p : BlockPos.max(b, p);
            }
            r.level.addFreshEntity(new SuperGlueEntity(r.level, AABB.encapsulatingFullBlocks(a, b)));
        }

        void assembles(BlockEntity by) {
            call(by, "assemble", new Class<?>[0]);
        }

        void angle(BlockEntity by, float degrees) {
            call(by, "setAngle", new Class<?>[]{float.class}, degrees);
        }

        void hands(BlockEntity by, float hour, float minute) {
            for (var e : Map.of("hourAngle", hour, "minuteAngle", minute).entrySet()) try {
                var f = by.getClass().getDeclaredField(e.getKey());
                f.setAccessible(true);
                f.setFloat(by, e.getValue());
            } catch (ReflectiveOperationException x) {
                throw new IllegalStateException(x);
            }
        }

        void station(BlockEntity s) {
            call(s, "assemble", new Class<?>[]{UUID.class}, UUID.randomUUID());
        }

        private static void call(Object of, String name, Class<?>[] by, Object... with) {
            try {
                of.getClass().getMethod(name, by).invoke(of, with);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(name, e);
            }
        }

        void find(Rig r) {
            for (var e : r.level.getEntitiesOfClass(AbstractContraptionEntity.class, AABB.ofSize(Vec3.atCenterOf(r.o), 40, 60, 40))) {
                if (r.kind == Kind.CLOCK && e.blockPosition().equals(r.o)) other = e;
                else body = e;
            }
        }

        /** The one that holds all others. */
        void find(Rig r, boolean largest) {
            for (var e : r.level.getEntitiesOfClass(AbstractContraptionEntity.class, AABB.ofSize(Vec3.atCenterOf(r.o), 40, 60, 40))) if (e.getContraption().getBlocks().size() > count()) body = e;
        }

        net.minecraft.world.entity.Entity carried() {
            return body.getPassengers().stream().filter(e -> e instanceof AbstractContraptionEntity).findFirst().orElse(null);
        }

        int fluid() {
            return body.getContraption().getStorage().getFluids().storages.values().stream().mapToInt(f -> f.getFluidInTank(0).getAmount()).sum();
        }

        BlockPos leads() {
            return body.getContraption().getStorage().getFluids().storages.keySet().iterator().next();
        }

        int written() {
            try {
                var f = com.simibubi.create.content.trains.entity.Carriage.class.getDeclaredField("serialisedEntity");
                f.setAccessible(true);
                return ((CompoundTag) f.get(((CarriageContraptionEntity) body).getCarriage())).getCompound("Contraption").getCompound("Blocks").getList("BlockList", 10).size();
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        com.simibubi.create.content.trains.entity.Train train() {
            return com.simibubi.create.Create.RAILWAYS.trains.get(((CarriageContraptionEntity) body).trainId);
        }

        boolean back(ServerLevel level, BlockPos track) {
            return com.simibubi.create.content.trains.entity.TrainRelocator.relocate(train(), level, track, null, false, new Vec3(1, 0, 0), false);
        }

        void drive(double speed) {
            var car = ((CarriageContraptionEntity) body).getCarriage();
            if (car != null && !car.train.derailed) car.train.speed = speed;
        }

        Contraptions.Moving moving(ServerLevel level) {
            for (var m : Contraptions.near(level, body.position(), 5)) if (m.entity() == body) return m;
            throw new IllegalStateException("not there");
        }

        int count() {
            return all(false).stream().mapToInt(Made::count).sum();
        }

        static int count(AbstractContraptionEntity body) {
            return (int) body.getContraption().getBlocks().values().stream().filter(b -> !b.state().isAir()).count();
        }

        int left(ServerLevel level) {
            int n = count();
            for (var e : all(true)) {
                var m = new Contraptions.Moving(e, null, null);
                for (var b : e.getContraption().getBlocks().values()) {
                    BlockPos at = Contraptions.laid(m, b.pos());
                    if (at != null && level.getBlockState(at).is(b.state().getBlock())) n++;
                }
            }
            return n;
        }

        /** 0: on the rails; 1: off them; 2: the railway knows it no more. */
        int derailed() {
            var train = com.simibubi.create.Create.RAILWAYS.trains.get(((CarriageContraptionEntity) body).trainId);
            return train == null ? 2 : train.derailed ? 1 : 0;
        }

        List<BlockPos> all() {
            return List.copyOf(body.getContraption().getBlocks().keySet());
        }

        float speed(BlockEntity of) {
            try {
                return (float) of.getClass().getMethod("getGeneratedSpeed").invoke(of);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        /** The same blocks leave it and its twin, which is told of it as a player's game is. */
        void goesOnWithout(GameTestHelper test, ServerLevel level, List<BlockPos> go) {
            CompoundTag t = new CompoundTag();
            body.save(t);
            t.remove("UUID");
            var twin = (AbstractContraptionEntity) net.minecraft.world.entity.EntityType.create(t, level).orElseThrow();
            var ways = List.of(Direction.DOWN, Direction.UP);
            for (Direction d : ways) {
                for (var e : List.of(body, twin)) ((com.simibubi.create.content.contraptions.TranslatingContraption) e.getContraption()).getOrCreateColliders(level, d);
                BlockPos one = go.get(ways.indexOf(d)), two = go.get(2 + ways.indexOf(d));
                test.assertTrue(Contraptions.loses(level, ua.zentix.base.api.BlockWriter.of(level, Cause.of(Base.id("lab_machine"), null, null, WorldRules.ALL)), moving(level), List.of(one, two)).size() == 2, "they have not gone");
                try {
                    var shows = Class.forName(Contraptions.class.getName() + "$Parts").getDeclaredMethod("leave", AbstractContraptionEntity.class, java.util.Collection.class);
                    shows.setAccessible(true);
                    shows.invoke(null, twin, List.of(one, two));
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
                for (var e : List.of(body, twin)) {
                    var c = (com.simibubi.create.content.contraptions.TranslatingContraption) e.getContraption();
                    test.assertTrue(c.getBlocks().keySet().containsAll(c.getOrCreateColliders(level, d)), (e == body ? "the server" : "a player") + " looks for blocks that are gone, going " + d);
                }
            }
        }

        void sits(ServerLevel level, BlockPos seat) {
            var v = net.minecraft.world.entity.EntityType.VILLAGER.create(level);
            v.moveTo(body.position());
            level.addFreshEntity(v);
            body.addSittingPassenger(v, body.getContraption().getSeats().indexOf(seat));
        }

        ua.zentix.base.api.BlockWindow whole(Rig r) {
            return r.made.moving(r.level).window();
        }

        String tells(ServerLevel level) {
            return tells(body.getContraption());
        }

        private static String tells(com.simibubi.create.content.contraptions.Contraption c) {
            var s = c.getStorage();
            return c.getBlocks().size() + " blocks, acts at " + sorted(c.getActors().stream().map(a -> a.left.pos())) + ", answers at " + sorted(c.getInteractors().keySet().stream()) + ", keeps at " + sorted(s.getAllItemStorages().keySet().stream()) + ", fluids "
                    + s.getFluids().storages.entrySet().stream().map(e -> e.getKey().toShortString() + " " + e.getValue().getFluidInTank(0).getAmount()).toList();
        }

        private static List<String> sorted(java.util.stream.Stream<BlockPos> all) {
            return all.map(BlockPos::toShortString).sorted().toList();
        }

        /** What a save would have of it. */
        String saved(ServerLevel level) {
            CompoundTag t = body.getContraption().writeNBT(level.registryAccess(), false);
            return tells(com.simibubi.create.content.contraptions.Contraption.fromNBT(level, t, false));
        }

        long planks() {
            return all(false).stream().flatMap(e -> e.getContraption().getBlocks().values().stream()).filter(b -> b.state().is(Blocks.OAK_PLANKS)).count();
        }

        long gems() {
            long n = 0;
            for (var e : all(false)) {
                var all = e.getContraption().getStorage().getAllItems();
                for (int i = 0; i < all.getSlots(); i++) if (all.getStackInSlot(i).is(Items.DIAMOND)) n += all.getStackInSlot(i).getCount();
            }
            return n;
        }
    }

    /** A train, a lift and a windmill under 1, 8 and 19 kg, in and beside: on the move they lose what they lose standing, to a tenth; no thing is lost or had twice. */
    private static void table(GameTestHelper test, Kind kind, int place) {
        if (none(test)) return;
        ServerLevel level = test.getLevel();
        List<Rig> all = new ArrayList<>();
        int k = 0;
        for (double kg : new double[]{1, 8, 19}) for (boolean in : new boolean[]{true, false}) for (How how : How.values()) all.add(new Rig(level, kind, how, kg, in, new BlockPos(20000 + 400 * place, 150, 3000 + 200 * k++)));
        int[] tick = {0};
        test.startSequence().thenWaitUntil(() -> test.assertTrue(all.stream().allMatch(Rig::ready), "the places are loading")).thenIdle(5).thenExecute(() -> all.forEach(Rig::build)).thenExecuteFor(25, () -> {
            tick[0]++;
            all.forEach(r -> r.assemble(tick[0]));
        }).thenExecute(() -> {
            for (Rig r : all) test.assertTrue(r.how == How.BUILT || r.made.entity() != null && !r.made.entity().isRemoved(), r + ": no machine");
        }).thenExecuteFor(12, () -> all.forEach(Rig::drive)).thenExecute(() -> all.forEach(Rig::turn)).thenIdle(Rig.TURNS - 1).thenExecute(() -> {
            TICKS.clear();
            all.forEach(Rig::burst);
        }).thenExecuteFor(20, () -> all.forEach(Rig::drive)).thenWaitUntil(() -> {
            all.forEach(Rig::drive);
            test.assertTrue(ua.zentix.blast.run.Blasts.ALL.aboard(level) == 0, "the law is at it");
        }).thenIdle(100).thenExecute(() -> {
            long most = TICKS.stream().mapToLong(t -> t).max().orElse(0);
            StringBuilder wrong = new StringBuilder();
            for (int i = 0; i < all.size(); i += 3) {
                int[] lost = new int[3];
                for (int j = 0; j < 3; j++) {
                    Rig r = all.get(i + j);
                    lost[j] = r.had - r.left();
                    long gems = r.gems();
                    long planks = r.planks();
                    if (planks > r.made0) wrong.append(r).append(": planks ").append(planks).append(" of ").append(r.made0).append("; ");
                    if (gems != 7) wrong.append(r).append(": diamonds ").append(gems).append("; ");
                    System.out.printf("LAB machine %s: %d of %d, %.1f m/s, %.0f degrees, diamonds %d%s%n", r, lost[j], r.had, r.speed, r.askew, gems, r.made != null && r.made.entity().isRemoved() ? ", laid down" : "");
                }
                if (Math.abs(lost[2] - lost[1]) > Math.max(2, .1 * all.get(i).had)) wrong.append(all.get(i)).append(": ").append(lost[1]).append(" standing, ").append(lost[2]).append(" moving; ");
            }
            System.out.printf("LAB machine %s: longest tick %.1f ms%n", kind, most / 1e6);
            test.assertTrue(wrong.isEmpty(), wrong.toString());
        }).thenSucceed();
    }

    @GameTest(template = "pad", batch = "machine_train", timeoutTicks = 12000)
    public static void machineTrainMovesAsItStands(GameTestHelper test) {
        table(test, Kind.TRAIN, 0);
    }

    @GameTest(template = "pad", batch = "machine_lift", timeoutTicks = 12000)
    public static void machineLiftMovesAsItStands(GameTestHelper test) {
        table(test, Kind.LIFT, 1);
    }

    @GameTest(template = "pad", batch = "machine_mill", timeoutTicks = 12000)
    public static void machineMillMovesAsItStands(GameTestHelper test) {
        table(test, Kind.MILL, 2);
    }

    @GameTest(template = "pad", batch = "machine_piston", timeoutTicks = 12000)
    public static void machinePistonMovesAsItStands(GameTestHelper test) {
        table(test, Kind.PISTON, 20);
    }

    @GameTest(template = "pad", batch = "machine_gantry", timeoutTicks = 12000)
    public static void machineGantryMovesAsItStands(GameTestHelper test) {
        table(test, Kind.GANTRY, 21);
    }

    @GameTest(template = "pad", batch = "machine_clock", timeoutTicks = 12000)
    public static void machineClockMovesAsItStands(GameTestHelper test) {
        // ten minutes to twelve: the hands stand at 30 and 60 degrees
        test.getLevel().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false, test.getLevel().getServer());
        test.getLevel().setDayTime(5834);
        table(test, Kind.CLOCK, 22);
    }

    @GameTest(template = "pad", batch = "machine_cart", timeoutTicks = 12000)
    public static void machineCartMovesAsItStands(GameTestHelper test) {
        table(test, Kind.CART, 23);
    }

    /**
     * Create's own state after blocks have left a lift by our hand: nothing acts, sits or keeps where no block is, each thing is there once, a save has the same, and laid down it is the same again with air where blocks went.
     */
    @GameTest(template = "pad", batch = "machine_sound", timeoutTicks = 2400)
    public static void machineIsSoundAfterALoss(GameTestHelper test) {
        if (none(test)) return;
        ServerLevel level = test.getLevel();
        Rig r = new Rig(level, Kind.LIFT, How.STANDS, 0, true, new BlockPos(22000, 150, 3000));
        BlockPos c = r.o.offset(-5, -4, -2);
        // in the frame of the lift
        BlockPos vault = new BlockPos(-4, -3, -1), tank = new BlockPos(4, -3, -1), chests = new BlockPos(-1, -3, 1), seat = new BlockPos(1, -3, 1), drill = new BlockPos(-6, -2, 0), deployer = new BlockPos(6, -2, 0), furnace = new BlockPos(3, -3, 1), door = new BlockPos(0, -3, -2);
        int[] tick = {0};
        test.startSequence().thenWaitUntil(() -> test.assertTrue(r.ready(), "the place is loading")).thenIdle(5).thenExecute(() -> {
            r.build();
            r.set(c.offset(5, 1, 0), "oak_door[half=lower,facing=south]", "");
            r.set(c.offset(5, 2, 0), "oak_door[half=upper,facing=south]", "");
            for (int i = 0; i < 3; i++) r.set(r.o.offset(vault).east(i), "create:item_vault[axis=x]", "");
            r.set(r.o.offset(tank), "create:fluid_tank", "");
            r.set(r.o.offset(tank).above(), "create:fluid_tank", "");
            r.set(r.o.offset(chests), "chest[type=left,facing=south]", "{Items:[{Slot:0b,id:\"minecraft:emerald\",count:5}]}");
            r.set(r.o.offset(chests).west(), "chest[type=right,facing=south]", "{Items:[{Slot:0b,id:\"minecraft:gold_ingot\",count:3}]}");
            r.set(r.o.offset(seat), "create:red_seat", "");
            r.set(r.o.offset(drill), "create:mechanical_drill[facing=west]", "");
            r.set(r.o.offset(deployer), "create:deployer[facing=east]", "");
            r.set(r.o.offset(furnace), "furnace", "{Items:[{Slot:1b,id:\"minecraft:coal\",count:9}]}");
            level.addFreshEntity(Made.glue(level, AABB.encapsulatingFullBlocks(r.o.offset(drill), r.o.offset(deployer))));
            // it waits until the tanks and vaults have found themselves together
            level.removeBlock(r.o.offset(1, 15, 0), false);
        }).thenIdle(30).thenExecute(() -> {
            for (int i = 0; i < 3; i++) fill(level, r.o.offset(vault).east(i), new ItemStack(Items.IRON_INGOT, 10 + i));
            level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, r.o.offset(deployer), null).insertItem(0, new ItemStack(Items.NETHERITE_INGOT, 2), false);
            level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, r.o.offset(tank), null).fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 16000), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            r.set(r.o.offset(1, 15, 0), "create:creative_motor[facing=west]", "{ScrollValue:128}");
        }).thenExecuteFor(20, () -> {
            tick[0]++;
            r.assemble(tick[0]);
        }).thenExecute(() -> {
            Made m = r.made;
            test.assertTrue(m.entity() != null, "no machine");
            m.sits(level, seat);
            test.assertTrue(m.entity().getPassengers().size() == 1, "nobody sits");
            String before = m.tells(level);
            System.out.println("LAB machine sound, whole: " + before);
            List<BlockPos> go = List.of(vault.east(), tank.above(), chests, seat, drill, deployer, furnace, door);
            var gone = Contraptions.loses(level, ua.zentix.base.api.BlockWriter.of(level, Cause.of(Base.id("lab_machine"), null, null, WorldRules.ALL)), m.moving(level), go);
            test.assertTrue(gone.size() == go.size() + 1, "gone: " + gone);
            test.assertTrue(Contraptions.loses(level, ua.zentix.base.api.BlockWriter.of(level, Cause.of(Base.id("lab_machine"), null, null, WorldRules.ALL)), new Contraptions.Moving(m.entity(), m.whole(r), null), go).isEmpty(), "gone twice");
            List<ua.zentix.base.api.BlockWriter.Guest> here = new ArrayList<>();
            for (var g : gone) here.add(new ua.zentix.base.api.BlockWriter.Guest(BlockPos.containing(g.at()), g.is(), g.holds(), g.goods()));
            ua.zentix.base.api.BlockWriter.exploded(level, here, new net.minecraft.world.level.Explosion(level, null, r.o.getX(), r.o.getY(), r.o.getZ(), 1, false, net.minecraft.world.level.Explosion.BlockInteraction.DESTROY));
            String after = m.tells(level), saved = m.saved(level);
            System.out.println("LAB machine sound, after: " + after);
            test.assertTrue(after.equals(saved), "saved as " + saved);
            test.assertTrue(m.entity().getPassengers().isEmpty(), "somebody sits on nothing");
        }).thenIdle(20).thenExecute(() -> {
            System.out.println("LAB machine sound, fallen out: " + items(level, r.o));
            // what moves it goes, and Create lays it down
            level.removeBlock(r.o.above(15), false);
        }).thenIdle(20).thenExecute(() -> {
            Made m = r.made;
            test.assertTrue(m.entity().isRemoved(), "it has not been laid down");
            StringBuilder s = new StringBuilder();
            for (BlockPos p : new BlockPos[]{vault, vault.east(), vault.east(2), tank, tank.above(), chests, chests.west(), seat, drill, deployer, furnace, door, door.above()}) {
                BlockPos at = Contraptions.laid(new Contraptions.Moving(m.entity(), null, null), p);
                s.append(level.getBlockState(at)).append(' ');
            }
            Map<String, Integer> all = items(level, r.o);
            for (BlockEntity b : level.getChunkAt(r.o).getBlockEntities().values()) add(all, level, b);
            for (BlockEntity b : level.getChunkAt(r.o.west(6)).getBlockEntities().values()) if (!level.getChunkAt(r.o).getPos().equals(level.getChunkAt(r.o.west(6)).getPos())) add(all, level, b);
            System.out.println("LAB machine sound, laid down: " + s + "; things: " + all);
            for (var e : Map.of("iron_ingot", 33, "emerald", 5, "gold_ingot", 3, "netherite_ingot", 2, "coal", 9).entrySet()) test.assertTrue(all.getOrDefault(e.getKey(), 0).equals(e.getValue()), e + " but " + all);
        }).thenSucceed();
    }

    private static void fill(ServerLevel level, BlockPos at, ItemStack with) {
        BlockEntity b = level.getBlockEntity(at);
        try {
            var f = b.getClass().getDeclaredField("inventory");
            f.setAccessible(true);
            ((net.neoforged.neoforge.items.ItemStackHandler) f.get(b)).setStackInSlot(0, with);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Map<String, Integer> items(ServerLevel level, BlockPos o) {
        Map<String, Integer> all = new java.util.TreeMap<>();
        for (ItemEntity i : level.getEntitiesOfClass(ItemEntity.class, AABB.ofSize(Vec3.atCenterOf(o), 60, 600, 60))) all.merge(i.getItem().getItemHolder().unwrapKey().orElseThrow().location().getPath(), i.getItem().getCount(), Integer::sum);
        return all;
    }

    private static void add(Map<String, Integer> all, ServerLevel level, BlockEntity b) {
        net.minecraft.nbt.Tag t = b.saveWithoutMetadata(level.registryAccess());
        things(all, t);
    }

    private static void things(Map<String, Integer> all, net.minecraft.nbt.Tag t) {
        if (t instanceof CompoundTag c) {
            if (c.contains("id", 8) && c.contains("count")) all.merge(c.getString("id").substring(c.getString("id").indexOf(':') + 1), c.getInt("count"), Integer::sum);
            else for (String k : c.getAllKeys()) things(all, c.get(k));
        } else if (t instanceof net.minecraft.nbt.ListTag l) l.forEach(x -> things(all, x));
    }

    static List<Contraptions.Gone> take(Rig r, List<BlockPos> go) {
        return MachineTrials.take(r, r.made.body, go);
    }

    /** A train that loses a bogey leaves the rails, without any it lies where it is, and without a block it is no train any more. */
    @GameTest(template = "pad", batch = "machine_wheels", timeoutTicks = 2400)
    public static void machineTrainWithoutWheelsDerails(GameTestHelper test) {
        if (none(test)) return;
        Rig r = new Rig(test.getLevel(), Kind.TRAIN, How.MOVES, 0, true, new BlockPos(23000, 150, 3000));
        int[] tick = {0};
        Vec3[] at = {null};
        test.startSequence().thenWaitUntil(() -> test.assertTrue(r.ready(), "the place is loading")).thenIdle(5).thenExecute(r::build).thenExecuteFor(25, () -> r.assemble(++tick[0])).thenExecuteFor(10, r::drive).thenExecute(() -> {
            test.assertTrue(r.made.derailed() == 0, "it has left the rails by itself");
            int had = r.made.count();
            var gone = take(r, List.of(new BlockPos(8, 0, 0)));
            test.assertTrue(gone.size() == 1 && r.made.count() == had - 1, "gone " + gone.size() + ", left " + r.made.count() + " of " + had);
            test.assertTrue(r.made.derailed() == 1, "it runs on one bogey");
        }).thenIdle(5).thenExecute(() -> {
            at[0] = r.made.entity().position();
            var gone = take(r, List.of(BlockPos.ZERO));
            test.assertTrue(gone.size() == 1 && !r.made.entity().isRemoved(), "the body went with its wheels: " + gone.size());
        }).thenIdle(20).thenExecute(() -> {
            test.assertTrue(r.made.entity().position().equals(at[0]), "it rolls without wheels");
            take(r, r.made.moving(r.level) == null ? List.of() : r.made.all());
            test.assertTrue(r.made.count() == 0, "left " + r.made.count());
        }).thenIdle(20).thenExecute(() -> test.assertTrue(r.made.derailed() == 2 && r.made.entity().isRemoved(), "a train of nothing is still there")).thenSucceed();
    }

    /** A windmill turns by the sails it has left, and one without any stands. */
    @GameTest(template = "pad", batch = "machine_sails", timeoutTicks = 2400)
    public static void machineMillTurnsByTheSailsItHasLeft(GameTestHelper test) {
        if (none(test)) return;
        ServerLevel level = test.getLevel();
        Rig r = new Rig(level, Kind.MILL, How.MOVES, 0, true, new BlockPos(24000, 150, 3000));
        int[] tick = {0};
        float[] speed = {0};
        test.startSequence().thenWaitUntil(() -> test.assertTrue(r.ready(), "the place is loading")).thenIdle(5).thenExecute(r::build).thenExecuteFor(25, () -> r.assemble(++tick[0])).thenExecute(() -> {
            speed[0] = r.made.speed(level.getBlockEntity(r.o.north()));
            // a blade cut at its root goes whole
            var gone = take(r, List.of(new BlockPos(0, 2, 0), new BlockPos(1, 2, 0), new BlockPos(2, 2, 0), new BlockPos(-1, 2, 0), new BlockPos(-2, 2, 0)));
            System.out.println("LAB machine sails: " + gone.size() + " gone with the blade, of them loose " + gone.stream().filter(Contraptions.Gone::loose).count());
            test.assertTrue(gone.size() >= 27, "gone " + gone.size());
        }).thenIdle(3).thenExecute(() -> {
            float now = r.made.speed(level.getBlockEntity(r.o.north()));
            System.out.println("LAB machine sails: " + speed[0] + " rpm, then " + now);
            test.assertTrue(Math.abs(now) < Math.abs(speed[0]) && now != 0, "it turns as before");
            take(r, r.made.all().stream().filter(p -> p.distManhattan(BlockPos.ZERO) > 2).toList());
        }).thenIdle(3).thenExecute(() -> {
            test.assertTrue(r.made.speed(level.getBlockEntity(r.o.north())) == 0, "it turns without a sail");
            test.assertTrue(level.getBlockState(r.o).is(Blocks.OAK_PLANKS), "the hub is not laid down");
        }).thenSucceed();
    }

    /** What a burst at a machine costs the tick, one after another: with {@code -Plaw=old} beside it. */
    @GameTest(template = "pad", batch = "machine_ticks", timeoutTicks = 12000)
    public static void machineTicksUnderABurst(GameTestHelper test) {
        if (!ModList.get().isLoaded("create")) {
            test.succeed();
            return;
        }
        ServerLevel level = test.getLevel();
        List<Rig> all = new ArrayList<>();
        for (int i = 0; i < 9; i++) all.add(new Rig(level, Kind.values()[i % 3], How.MOVES, 19, i % 2 == 0, new BlockPos(25000, 150, 3000 + 200 * i)));
        int[] tick = {0};
        var run = test.startSequence().thenWaitUntil(() -> test.assertTrue(all.stream().allMatch(Rig::ready), "the places are loading")).thenIdle(5).thenExecute(() -> all.forEach(Rig::build)).thenExecuteFor(25, () -> {
            tick[0]++;
            all.forEach(r -> r.assemble(tick[0]));
            // -Dlab.wait: how long after the start of the server the first one goes off
        }).thenIdle(20).thenExecute(() -> paced = true).thenIdle(Integer.getInteger("lab.wait", 1));
        for (Rig r : all) run = run.thenExecute(() -> {
            paced = true;
            TICKS.clear();
            r.burst();
        }).thenIdle(60).thenExecute(() -> {
            List<Long> t = TICKS.stream().map(v -> v / 1000).sorted().toList();
            System.out.printf("LAB machine ticks %s: longest %.1f, %.1f, %.1f ms, middle %.1f; the longest worked %.1f, over at %d%n", r, t.getLast() / 1e3, t.get(t.size() - 2) / 1e3, t.get(t.size() - 3) / 1e3, t.get(t.size() / 2) / 1e3, worked / 1e6, longest);
        });
        run.thenExecute(() -> paced = false).thenSucceed();
    }

    /** A charge under the floor by the wheels takes them, and the train leaves the rails. */
    @GameTest(template = "pad", batch = "machine_under", timeoutTicks = 4000)
    public static void machineTrainStruckAtItsWheelsDerails(GameTestHelper test) {
        if (none(test)) return;
        List<Rig> all = new ArrayList<>();
        double[] kg = {8, 8, 19, 40};
        for (int i = 0; i < 4; i++) all.add(new Rig(test.getLevel(), Kind.TRAIN, i == 0 ? How.STANDS : How.MOVES, kg[i], true, new BlockPos(26000, 150, 3000 + 200 * i)));
        int[] tick = {0};
        test.startSequence().thenWaitUntil(() -> test.assertTrue(all.stream().allMatch(Rig::ready), "the places are loading")).thenIdle(5).thenExecute(() -> all.forEach(Rig::build)).thenExecuteFor(25, () -> {
            tick[0]++;
            all.forEach(r -> r.assemble(tick[0]));
        }).thenExecuteFor(10, () -> all.forEach(Rig::drive)).thenExecute(() -> all.forEach(r -> r.burst(new Vec3(8.5, .5, -1.5)))).thenIdle(5).thenWaitUntil(() -> test.assertTrue(ua.zentix.blast.run.Blasts.ALL.aboard(test.getLevel()) == 0, "the law is at it")).thenExecute(() -> {
            for (Rig r : all) System.out.printf("LAB machine at the wheels, %s: %d of %d lost, state %d, wheels %s%n", r, r.had - r.left(), r.had, r.made.derailed(), r.made.all().contains(new BlockPos(8, 0, 0)));
            for (Rig r : all) test.assertTrue(r.made.derailed() == 1 && (r.kg < 19 || !r.made.all().contains(new BlockPos(8, 0, 0))), r + " runs on");
        }).thenSucceed();
    }

    /** A tank that loses the block that led it keeps the rest, and what turned on a bearing that is gone falls from where it was. */
    @GameTest(template = "pad", batch = "machine_carries", timeoutTicks = 2400)
    public static void machineKeepsItsTankAndDropsWhatItCarried(GameTestHelper test) {
        if (none(test)) return;
        ServerLevel level = test.getLevel();
        Rig r = new Rig(level, Kind.LIFT, How.STANDS, 0, true, new BlockPos(27000, 150, 3000));
        Rig mill = new Rig(level, Kind.MILL, How.MOVES, 0, true, new BlockPos(27000, 150, 3200));
        BlockPos tank = new BlockPos(2, -3, -1), bearing = new BlockPos(0, 5, 1);
        int[] tick = {0};
        test.startSequence().thenWaitUntil(() -> test.assertTrue(r.ready() && mill.ready(), "the place is loading")).thenIdle(5).thenExecute(() -> {
            r.build();
            mill.build();
            level.removeBlock(r.o.offset(1, 15, 0), false);
            for (BlockPos p : BlockPos.betweenClosed(tank, tank.offset(1, 1, 1))) r.set(r.o.offset(p), "create:fluid_tank", "");
            mill.set(mill.o.offset(bearing), "create:mechanical_bearing[facing=south]", "");
            for (int i = 1; i <= 3; i++) mill.set(mill.o.offset(bearing).south(i), "minecraft:birch_planks", "");
            level.addFreshEntity(Made.glue(level, AABB.encapsulatingFullBlocks(mill.o.offset(bearing).north(), mill.o.offset(bearing))));
            level.addFreshEntity(Made.glue(level, AABB.encapsulatingFullBlocks(mill.o.offset(bearing).south(), mill.o.offset(bearing).south(3))));
        }).thenIdle(30).thenExecute(() -> {
            level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, r.o.offset(tank), null).fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 64000), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            r.set(r.o.offset(1, 15, 0), "create:creative_motor[facing=west]", "{ScrollValue:128}");
        }).thenExecuteFor(20, () -> {
            r.assemble(++tick[0]);
            mill.assemble(tick[0]);
        }).thenExecute(() -> {
            Made m = r.made;
            mill.made.find(mill, true);
            var carried = mill.made.carried();
            test.assertTrue(m.fluid() == 64000 && carried != null, "it holds " + m.fluid() + ", carries " + carried);
            Vec3 was = carried.position();
            BlockPos lead = m.leads();
            take(r, List.of(lead));
            var gone = take(mill, List.of(bearing));
            var arm = gone.stream().filter(g -> g.is().is(Blocks.BIRCH_PLANKS)).toList();
            System.out.println("LAB machine carries: tank led by " + lead + ", left " + m.fluid() + "; arm of " + arm.size() + " at " + was + ", goes from " + arm.stream().map(g -> g.as().world(Vec3.atCenterOf(g.own()), 0).distanceTo(g.at())).toList());
            test.assertTrue(arm.size() == 3 && carried.isRemoved() && arm.stream().allMatch(g -> g.as().world(Vec3.atCenterOf(g.own()), 0).distanceTo(g.at()) < .01 && g.at().distanceTo(was) < 5), "the arm is elsewhere: " + arm);
            int laid = 0;
            for (BlockPos p : BlockPos.betweenClosed(mill.o.offset(-12, -12, -4), mill.o.offset(12, 12, 8))) if (level.getBlockState(p).is(Blocks.BIRCH_PLANKS)) laid++;
            test.assertTrue(laid == 0, laid + " of the arm lie in the world as well");
            test.assertTrue(m.fluid() == 7 * 7999, "the tank holds " + m.fluid());
            test.assertTrue(m.tells(level).equals(m.saved(level)), "a save has it otherwise");
            level.removeBlock(r.o.above(15), false);
        }).thenIdle(40).thenExecute(() -> {
            java.util.Set<Object> seen = new java.util.HashSet<>();
            int n = 0;
            for (BlockPos p : BlockPos.betweenClosed(tank, tank.offset(1, 1, 1))) {
                var h = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, Contraptions.laid(new Contraptions.Moving(r.made.entity(), null, null), p), null);
                if (h != null && seen.add(h)) n += h.getFluidInTank(0).getAmount();
            }
            System.out.println("LAB machine carries: laid down with " + n + " in " + seen.size() + " tanks");
            test.assertTrue(n >= 7 * 7999, "laid down with " + n);
        }).thenSucceed();
    }

    /** What a carriage is made of anew on the other side of a portal has lost the same. */
    @GameTest(template = "pad", batch = "machine_portal", timeoutTicks = 2400)
    public static void machineTrainIsWrittenAsItIsLeft(GameTestHelper test) {
        if (none(test)) return;
        Rig r = new Rig(test.getLevel(), Kind.TRAIN, How.STANDS, 0, true, new BlockPos(28000, 150, 3000));
        int[] tick = {0};
        test.startSequence().thenWaitUntil(() -> test.assertTrue(r.ready(), "the place is loading")).thenIdle(5).thenExecute(r::build).thenExecuteFor(25, () -> r.assemble(++tick[0])).thenExecute(() -> {
            int had = r.made.count();
            take(r, List.of(new BlockPos(2, 2, 1), new BlockPos(4, 5, 0)));
            test.assertTrue(r.made.count() == had - 2 && r.made.written() == had - 2, "written " + r.made.written() + ", left " + r.made.count() + " of " + had);
        }).thenSucceed();
    }

    /** Hands of a clock: the hour hand turns on when the minute hand is gone; the minute hand hangs on the hub of the hour hand and falls with it, each block once. */
    @GameTest(template = "pad", batch = "machine_hands", timeoutTicks = 2400)
    public static void machineClockLosesOneHandAtATime(GameTestHelper test) {
        if (!none(test)) MachineTrials.clockLosesOneHandAtATime(test);
    }

    /** A machine on a cart, and one on two: the cart's own mark is no block of it, and all that is left when it is gone are the carts, free of each other. */
    @GameTest(template = "pad", batch = "machine_carts", timeoutTicks = 2400)
    public static void machineCartsOutliveWhatTheyCarry(GameTestHelper test) {
        if (!none(test)) MachineTrials.cartsOutliveWhatTheyCarry(test);
    }

    /** A rod cut before its piston falls with what it pushed; what is left of it goes back in. */
    @GameTest(template = "pad", batch = "machine_rod", timeoutTicks = 2400)
    public static void machinePistonDropsWhatItsRodNoLongerHolds(GameTestHelper test) {
        if (!none(test)) MachineTrials.pistonDropsWhatItsRodNoLongerHolds(test);
    }

    /** A carriage without a block is no link of its train: what stood on either side of it goes on as two. */
    @GameTest(template = "pad", batch = "machine_parted", timeoutTicks = 2400)
    public static void machineTrainPartsWhereACarriageIsGone(GameTestHelper test) {
        if (!none(test)) MachineTrials.trainPartsWhereACarriageIsGone(test);
    }

    /** Put back on its rails without the bogey it lost a train creeps, and a station lays down what is left of it, its chest as it was. */
    @GameTest(template = "pad", batch = "machine_back", timeoutTicks = 2400)
    public static void machineTrainGoesBackOnItsRails(GameTestHelper test) {
        if (!none(test)) MachineTrials.trainGoesBackOnItsRails(test);
    }

    /** A damaged train goes through a portal: on the other side it is as it was, and a burst as it is half through takes each block of it once, wherever it is. */
    @GameTest(template = "pad", batch = "machine_trip", timeoutTicks = 6000)
    public static void machineTrainGoesThroughAPortal(GameTestHelper test) {
        if (!none(test)) MachineTrials.trainGoesThroughAPortal(test);
    }

    @GameTest(template = "pad", batch = "machine_trip_burst", timeoutTicks = 6000)
    public static void machineTrainIsStruckInAPortal(GameTestHelper test) {
        if (!none(test)) MachineTrials.trainIsStruckInAPortal(test);
    }

    /** A damaged lift goes on, on the server and as a player's game has it: what it may run against are blocks it still has. */
    @GameTest(template = "pad", batch = "machine_runs", timeoutTicks = 2400)
    public static void machineLiftGoesOnAfterALoss(GameTestHelper test) {
        if (none(test)) return;
        Rig r = new Rig(test.getLevel(), Kind.LIFT, How.MOVES, 0, true, new BlockPos(28500, 150, 3000));
        int[] tick = {0};
        double[] at = {0};
        test.startSequence().thenWaitUntil(() -> test.assertTrue(r.ready(), "the place is loading")).thenIdle(5).thenExecute(r::build).thenExecuteFor(25, () -> r.assemble(++tick[0])).thenExecute(() -> {
            at[0] = r.made.entity().getY();
            // of its roof and its floor, whichever way it goes
            r.made.goesOnWithout(test, r.level, List.of(new BlockPos(3, 0, 0), new BlockPos(-3, 0, 1), new BlockPos(3, -4, 0), new BlockPos(-3, -4, 1)));
        }).thenIdle(10).thenExecute(() -> test.assertTrue(r.made.entity().isRemoved() || Math.abs(r.made.entity().getY() - at[0]) > 1, "it has stopped")).thenSucceed();
    }

}
