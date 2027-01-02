package ua.zentix.lab;

import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Contraptions;
import ua.zentix.base.api.WorldRules;
import ua.zentix.lab.MachineGameTests.How;
import ua.zentix.lab.MachineGameTests.Kind;
import ua.zentix.lab.MachineGameTests.Made;
import ua.zentix.lab.MachineGameTests.Rig;

/** What {@link MachineGameTests} asks of Create's own classes: loaded only when they are there. */
final class MachineTrials {
    private MachineTrials() {}

    private static List<Contraptions.Gone> take(Rig r, List<BlockPos> go) {
        return take(r, r.made.body, go);
    }

    static List<Contraptions.Gone> take(Rig r, AbstractContraptionEntity of, List<BlockPos> go) {
        for (var m : Contraptions.near(r.level, of.position(), 5)) if (m.entity() == of) return Contraptions.loses(r.level, ua.zentix.base.api.BlockWriter.of(r.level, Cause.of(Base.id("lab_machine"), null, null, WorldRules.ALL)), m, go);
        throw new IllegalStateException("not there");
    }

    static void clockLosesOneHandAtATime(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        Rig a = new Rig(level, Kind.CLOCK, How.MOVES, 0, true, new BlockPos(29000, 150, 3000)), b = new Rig(level, Kind.CLOCK, How.MOVES, 0, true, new BlockPos(29000, 150, 3200));
        int[] tick = {0};
        test.startSequence().thenWaitUntil(() -> test.assertTrue(a.ready() && b.ready(), "the place is loading")).thenIdle(5).thenExecute(() -> {
            a.build();
            b.build();
        }).thenExecuteFor(25, () -> {
            a.assemble(++tick[0]);
            b.assemble(tick[0]);
        }).thenExecute(() -> {
            int hour = Made.count(a.made.other), minute = Made.count(a.made.body);
            test.assertTrue(take(a, a.made.all()).size() == minute && a.made.body.isRemoved() && !a.made.other.isRemoved() && a.made.count() == hour, "left " + a.made.count() + " of an hour hand of " + hour);
            a.made.hands(level.getBlockEntity(a.o.north()), 200, 0);
            var gone = take(b, b.made.other, List.of(BlockPos.ZERO));
            test.assertTrue(gone.size() == hour + minute && b.made.body.isRemoved() && b.made.other.isRemoved(), "gone " + gone.size() + " of " + (hour + minute));
            test.assertTrue(gone.stream().map(Contraptions.Gone::at).distinct().count() == gone.size(), "a block went twice");
        }).thenIdle(3).thenExecute(() -> {
            test.assertTrue(!a.made.other.isRemoved() && ((com.simibubi.create.content.contraptions.ControlledContraptionEntity) a.made.other).getAngle(1) != 0, "the hour hand stands still");
            test.assertTrue(a.planks() == Made.count(a.made.other) && b.planks() == 0, "laid down: " + a.planks() + ", " + b.planks());
            // what turned it goes: now it is laid down
            level.removeBlock(a.o.north(), false);
        }).thenIdle(3).thenExecute(() -> test.assertTrue(a.made.other.isRemoved() && a.planks() > 0, "it hangs on a bearing that is gone")).thenSucceed();
    }

    static void cartsOutliveWhatTheyCarry(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        Rig one = new Rig(level, Kind.CART, How.STANDS, 0, true, new BlockPos(30000, 150, 3000)), two = new Rig(level, Kind.CART, How.STANDS, 0, true, new BlockPos(30000, 150, 3200));
        int[] tick = {0};
        test.startSequence().thenWaitUntil(() -> test.assertTrue(one.ready() && two.ready(), "the place is loading")).thenIdle(5).thenExecute(() -> {
            one.build();
            two.build();
            level.setBlock(two.o.offset(4, -1, 0), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
            two.set(two.o.offset(4, 0, 0), "create:cart_assembler[shape=east_west,rail_type=regular,powered=true]", "{ScrollValue:2}");
            // the glue has to hold the second one
            level.addFreshEntity(new SuperGlueEntity(level, AABB.encapsulatingFullBlocks(two.o.offset(4, 0, 0), two.o.offset(4, 1, 0))));
            var cart = net.minecraft.world.entity.EntityType.MINECART.create(level);
            cart.moveTo(two.o.getX() + 4.5, two.o.getY() + .1, two.o.getZ() + .5);
            level.addFreshEntity(cart);
        }).thenExecuteFor(25, () -> {
            one.assemble(++tick[0]);
            two.assemble(tick[0]);
        }).thenExecute(() -> {
            for (Rig r : List.of(one, two)) {
                test.assertTrue(r.made.body != null, "no machine");
                var carts = ((com.simibubi.create.content.contraptions.OrientedContraptionEntity) r.made.body).getCoupledCartsIfPresent();
                test.assertTrue((carts != null) == (r == two), "two carts: " + carts);
                var cart = r.made.body.getVehicle();
                // an edge holds as well
                List<BlockPos> hold = List.of(new BlockPos(0, 1, 0), new BlockPos(1, 1, 0), new BlockPos(-1, 1, 0), new BlockPos(0, 1, 1), new BlockPos(0, 1, -1));
                test.assertTrue(take(r, List.of(BlockPos.ZERO)).isEmpty(), "the cart's mark went");
                int had = r.made.moving(level).window().at(0, 1, 0).isAir() ? 0 : r.blocks.size();
                var gone = take(r, hold);
                // the floor still hangs on the walls, and they on nothing but the cart under the block that went; the other cart holds it
                test.assertTrue(r == one ? gone.size() == had && r.made.body.isRemoved() : gone.size() == hold.size() && !r.made.body.isRemoved(), r.kind + ": gone " + gone.size() + " of " + had);
                test.assertTrue(gone.stream().noneMatch(g -> g.is().is(net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse("create:minecart_anchor")))), "a cart's mark flies");
                if (r == two) take(r, r.made.all());
                test.assertTrue(r.made.body.isRemoved() && cart.isAlive() && cart.getPassengers().isEmpty(), "the cart carries nothing on");
                if (carts != null) test.assertTrue(!carts.getFirst().isCoupledThroughContraption() && !carts.getSecond().isCoupledThroughContraption(), "the carts are coupled by what is gone");
                test.assertTrue(r.planks() == 0, "laid down as well: " + r.planks());
            }
        }).thenSucceed();
    }

    static void pistonDropsWhatItsRodNoLongerHolds(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        Rig r = new Rig(level, Kind.PISTON, How.MOVES, 0, true, new BlockPos(31000, 150, 3000));
        int[] tick = {0}, had = {0};
        test.startSequence().thenWaitUntil(() -> test.assertTrue(r.ready(), "the place is loading")).thenIdle(5).thenExecute(r::build).thenExecuteFor(40, () -> r.assemble(++tick[0])).thenExecute(() -> {
            had[0] = r.made.count();
            var gone = take(r, List.of(new BlockPos(-3, 0, 0)));
            test.assertTrue(gone.size() == r.blocks.size() + 3 && r.made.count() == had[0] - gone.size(), "gone " + gone.size() + " with the rod, left " + r.made.count() + " of " + had[0]);
            level.removeBlock(r.o.offset(-1, 0, 1), false);
        }).thenIdle(5).thenExecute(() -> {
            test.assertTrue(!r.made.body.isRemoved(), "the rest went too");
            level.removeBlock(r.o.west(), false);
        }).thenIdle(5).thenExecute(() -> test.assertTrue(r.made.body.isRemoved() && r.planks() == 0, "left: " + r.planks())).thenSucceed();
    }

    /** Small carriages on one bogey each, coupled: bogeys at 1, 6, 11 … */
    private static void wagons(Rig r, int n) {
        ServerLevel level = r.level;
        CraftGameTests.fill(level, r.o.offset(-62, -3, -12), r.o.offset(62, -1, 12), Blocks.STONE);
        for (int x = -60; x <= 60; x++) r.set(r.o.offset(x, 0, 0), "create:track[shape=xo]", "");
        r.zero = r.o.offset(1, 1, 0);
        for (int i = 0; i < n; i++) {
            BlockPos at = r.zero.offset(5 * i, 0, 0);
            r.set(at, "create:large_bogey[axis=x]", "");
            for (int x = -1; x <= 1; x++) level.setBlock(at.offset(x, 1, 0), Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_ALL);
            r.set(at.offset(0, 2, 0), "create:controls[facing=east]", "");
            level.addFreshEntity(new SuperGlueEntity(level, AABB.encapsulatingFullBlocks(at.offset(-1, 0, 0), at.offset(1, 2, 0))));
        }
        r.made = new Made();
        r.set(r.o.offset(0, 1, 4), "create:track_station", "");
    }

    static void trainPartsWhereACarriageIsGone(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        Rig r = new Rig(level, Kind.TRAIN, How.STANDS, 0, true, new BlockPos(33000, 150, 3000));
        int[] tick = {0};
        List<CarriageContraptionEntity> cars = new ArrayList<>();
        UUID[] was = {null};
        test.startSequence().thenWaitUntil(() -> test.assertTrue(r.ready(), "the place is loading")).thenIdle(5).thenExecute(() -> wagons(r, 4)).thenExecuteFor(25, () -> r.assemble(++tick[0])).thenExecute(() -> {
            cars.addAll(level.getEntitiesOfClass(CarriageContraptionEntity.class, AABB.ofSize(Vec3.atCenterOf(r.o), 60, 20, 20)));
            cars.sort(java.util.Comparator.comparingInt(c -> c.carriageIndex));
            if (cars.isEmpty()) System.out.println("LAB machine parted: " + level.getBlockEntity(r.o.offset(0, 1, 4)).saveWithFullMetadata(level.registryAccess()));
            test.assertTrue(cars.size() == 4 && cars.stream().map(c -> c.trainId).distinct().count() == 1, "no train of four: " + cars.size());
            was[0] = cars.getFirst().trainId;
            take(r, cars.get(1), List.copyOf(cars.get(1).getContraption().getBlocks().keySet()));
        }).thenIdle(30).thenExecute(() -> {
            var trains = com.simibubi.create.Create.RAILWAYS.trains;
            test.assertTrue(cars.get(1).isRemoved() && List.of(0, 2, 3).stream().noneMatch(i -> cars.get(i).isRemoved()), "another carriage went");
            var first = trains.get(cars.get(0).trainId);
            var rest = trains.get(was[0]);
            test.assertTrue(first != null && rest != null && first != rest && first.carriages.size() == 1 && rest.carriages.size() == 2 && rest.carriageSpacing.size() == 1, "trains of " + (first == null ? 0 : first.carriages.size()) + " and " + (rest == null ? 0 : rest.carriages.size()));
            test.assertTrue(cars.get(3).trainId.equals(was[0]) && cars.get(3).carriageIndex == 1 && cars.get(3).getCarriage().train == rest, "the last one is " + cars.get(3).carriageIndex);
            test.assertTrue(level.getEntitiesOfClass(CarriageContraptionEntity.class, AABB.ofSize(Vec3.atCenterOf(r.o), 60, 20, 20)).size() == 3, "one has come back");
            // the end of it goes, then all
            take(r, cars.get(3), List.copyOf(cars.get(3).getContraption().getBlocks().keySet()));
        }).thenIdle(10).thenExecute(() -> {
            var rest = com.simibubi.create.Create.RAILWAYS.trains.get(was[0]);
            test.assertTrue(rest != null && rest.carriages.size() == 1 && rest.carriages.getFirst() == cars.get(2).getCarriage(), "the train has not lost its end");
            take(r, cars.get(2), List.copyOf(cars.get(2).getContraption().getBlocks().keySet()));
        }).thenIdle(10).thenExecute(() -> test.assertTrue(com.simibubi.create.Create.RAILWAYS.trains.get(was[0]) == null && cars.get(2).isRemoved() && !cars.get(0).isRemoved(), "a train of nothing is still there")).thenSucceed();
    }

    static void trainGoesBackOnItsRails(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        Rig r = new Rig(level, Kind.TRAIN, How.STANDS, 0, true, new BlockPos(34000, 150, 3000));
        int[] tick = {0}, left = {0};
        float[] speed = {0};
        test.startSequence().thenWaitUntil(() -> test.assertTrue(r.ready(), "the place is loading")).thenIdle(5).thenExecute(r::build).thenExecuteFor(25, () -> r.assemble(++tick[0])).thenExecute(() -> {
            speed[0] = r.made.train().maxSpeed();
            take(r, List.of(new BlockPos(8, 0, 0)));
            left[0] = r.made.count();
            test.assertTrue(r.made.derailed() == 1, "it runs on");
        }).thenIdle(10).thenExecute(() -> {
            test.assertTrue(r.made.back(level, r.o.offset(20, 0, 0)), "it cannot be put back");
            float now = r.made.train().maxSpeed();
            System.out.println("LAB machine back: " + speed[0] + " blocks a tick before, " + now + " without a bogey");
            test.assertTrue(r.made.derailed() == 0 && now == .1F && now < speed[0], "it runs at " + now);
        }).thenIdle(5).thenExecute(() -> {
            test.assertTrue(r.made.count() == left[0] && !r.made.body.isRemoved(), "left " + r.made.count() + " of " + left[0]);
            test.assertTrue(r.made.train().disassemble(Direction.EAST, r.o.offset(20, 1, 0)), "no station takes it");
        }).thenIdle(5).thenExecute(() -> {
            test.assertTrue(r.made.derailed() == 2 && r.made.left(level) == left[0] && r.gems() == 7, "laid down " + r.made.left(level) + " of " + left[0] + ", diamonds " + r.gems());
        }).thenSucceed();
    }

    static void trainGoesThroughAPortal(GameTestHelper test) {
        trip(test, 0, 35200);
    }

    static void trainIsStruckInAPortal(GameTestHelper test) {
        trip(test, 8, 40000);
    }

    private static void trip(GameTestHelper test, double kg, int place) {
        ServerLevel level = test.getLevel(), nether = level.getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        Rig r = new Rig(level, Kind.TRAIN, How.MOVES, kg, true, new BlockPos(place, 100, 3200));
        // the train goes west
        BlockPos gate = r.o.offset(-40, 0, 0), other = new BlockPos(Math.floorDiv(gate.getX(), 8), 100, gate.getZ() / 8);
        for (int x = -5; x <= 5; x++) for (int z = -2; z <= 2; z++) nether.setChunkForced((other.getX() >> 4) + x, (other.getZ() >> 4) + z, true);
        int[] tick = {0}, had = {0};
        boolean[] struck = {false};
        Runnable on = () -> {
            var t = r.made.train();
            if (t != null && !t.derailed) t.speed = .5;
        };
        test.startSequence().thenWaitUntil(() -> test.assertTrue(r.ready() && nether.isPositionEntityTicking(other.offset(-60, 0, 0)) && nether.isPositionEntityTicking(other.offset(20, 0, 0)), "the place is loading")).thenIdle(5).thenExecute(() -> {
            r.build();
            CraftGameTests.fill(nether, other.offset(-64, -1, -12), other.offset(16, 14, 12), Blocks.AIR);
            CraftGameTests.fill(nether, other.offset(-64, -3, -12), other.offset(16, -2, 12), Blocks.STONE);
            portal(level, gate);
            portal(nether, other);
            for (int x = 1; x <= 60; x++) nether.getServer().getCommands().performPrefixedCommand(nether.getServer().createCommandSourceStack().withLevel(nether), "setblock %d %d %d create:track[shape=xo]".formatted(other.getX() - x, other.getY(), other.getZ()));
            for (int x = -60; x < -40; x++) level.setBlock(r.o.offset(x, 0, 0), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            level.scheduleTick(gate.east(), level.getBlockState(gate.east()).getBlock(), 1);
        }).thenExecuteFor(25, () -> r.assemble(++tick[0])).thenExecute(() -> {
            test.assertTrue(r.made.body != null, "no train");
            take(r, List.of(new BlockPos(5, 3, 2), new BlockPos(4, 5, 0), new BlockPos(7, 2, -3)));
            had[0] = r.made.count();
        }).thenExecuteFor(200, () -> {
            on.run();
            var t = r.made.train();
            if (kg == 0 || struck[0] || t == null) return;
            var d = t.carriages.getFirst().getDimensionalIfPresent(level.dimension());
            if (d == null || d.pivot == null || Math.abs(d.cutoff) < .4 || Math.abs(d.cutoff) > .6) return;
            struck[0] = true;
            // in the half that is still on this side, its hind wheels too
            t.carriages.getFirst().forEachPresentEntity(e -> { if (e.level() == level) r.made.body = e; });
            System.out.println("LAB machine trip: struck with " + d.cutoff + " of it through, on this side " + blocks(r.made.moving(level)));
            r.burst(new Vec3(7.5, 2.6, .5));
        }).thenWaitUntil(() -> test.assertTrue(ua.zentix.blast.run.Blasts.ALL.aboard(level) == 0, "the law is at it")).thenIdle(80).thenExecute(() -> {
            List<CarriageContraptionEntity> there = new ArrayList<>(), here = new ArrayList<>();
            for (var e : nether.getEntitiesOfClass(CarriageContraptionEntity.class, AABB.ofSize(Vec3.atCenterOf(other), 160, 60, 60))) there.add(e);
            for (var e : level.getEntitiesOfClass(CarriageContraptionEntity.class, AABB.ofSize(Vec3.atCenterOf(r.o), 160, 60, 60))) here.add(e);
            System.out.println("LAB machine trip: here " + here.stream().map(Made::count).toList() + ", beyond " + there.stream().map(Made::count).toList() + ", had " + had[0]);
            long gems = 0, planks = 0;
            for (ServerLevel l : List.of(level, nether)) {
                BlockPos m = l == level ? r.o : other;
                for (ItemEntity i : l.getEntitiesOfClass(ItemEntity.class, AABB.ofSize(Vec3.atCenterOf(m), 300, 400, 160))) {
                    if (i.getItem().is(Items.DIAMOND)) gems += i.getItem().getCount();
                    if (i.getItem().is(Items.OAK_PLANKS)) planks += i.getItem().getCount();
                }
                for (BlockPos p : BlockPos.betweenClosed(m.offset(-62, -3, -20), m.offset(62, 14, 20))) if (l.getBlockState(p).is(Blocks.OAK_PLANKS)) planks++;
            }
            var any = there.isEmpty() ? here : there;
            if (!any.isEmpty()) {
                r.made.body = any.getFirst();
                gems += r.made.gems();
                planks += r.made.planks();
            }
            int planksHad = (int) r.blocks.values().stream().filter(b -> b.is(Blocks.OAK_PLANKS)).count() - 2;
            System.out.println("LAB machine trip: diamonds " + gems + ", planks " + planks + " of " + planksHad);
            test.assertTrue(gems == 7, "diamonds " + gems);
            test.assertTrue(planks <= planksHad, "planks " + planks + " of " + planksHad);
            if (kg == 0) test.assertTrue(here.isEmpty() && there.size() == 1 && Made.count(there.getFirst()) == had[0] && planks == planksHad, "it came out otherwise");
            else {
                test.assertTrue(struck[0], "it was never half through");
                for (var e : there) for (var f : here) test.assertTrue(e.getContraption().getBlocks().keySet().equals(f.getContraption().getBlocks().keySet()), "its two halves do not agree");
            }
        }).thenSucceed();
    }

    private static int blocks(Contraptions.Moving m) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(m.box().minX(), m.box().minY(), m.box().minZ(), m.box().maxX(), m.box().maxY(), m.box().maxZ())) if (!m.window().at(p.getX(), p.getY(), p.getZ()).isAir()) n++;
        return n;
    }

    /** Across rails along x, its lowest row at their height. */
    private static void portal(ServerLevel level, BlockPos at) {
        for (int z = -6; z <= 6; z++) for (int y = -1; y <= 9; y++) {
            boolean frame = Math.abs(z) == 6 || y == -1 || y == 9;
            level.setBlock(at.offset(0, y, z), frame ? Blocks.OBSIDIAN.defaultBlockState() : Blocks.NETHER_PORTAL.defaultBlockState().setValue(net.minecraft.world.level.block.NetherPortalBlock.AXIS, Direction.Axis.Z), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }
}
