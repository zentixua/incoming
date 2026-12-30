package ua.zentix.incoming.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.nuclear.model.CraterModel;
import ua.zentix.blast.law.Blast;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.nuclear.model.BlastDamage;
import ua.zentix.incoming.nuclear.model.BlastModel;
import ua.zentix.incoming.nuclear.world.BlockResponse;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.warhead.SurfaceDamage;
import ua.zentix.incoming.warhead.Warheads;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Regression classes: backing rather than block names, fractional cohesive excavation, outward block/body order. */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SurfaceSupportGameTests {
    private static final BlockPos C = new BlockPos(32, 12, 32);

    private SurfaceSupportGameTests() {}

    @GameTest(template = "range", timeoutTicks = 3000, batch = "blast_fractional", skyAccess = true, manualOnly = true)
    public static void lancetDoesNotOpenAStoneSlab(GameTestHelper h) {
        fractional(h, false);
    }

    @GameTest(template = "range", timeoutTicks = 3000, batch = "blast_fractional_ground", skyAccess = true, manualOnly = true)
    public static void shahedDigsRockOverGroundByItsCrater(GameTestHelper h) {
        fractional(h, true);
    }

    private static void fractional(GameTestHelper h, boolean supported) {
        ServerLevel level = h.getLevel();
        // a layer of rock on the ground cannot bend like a free wall: nothing goes but the crater in its material
        double reach = supported ? 1 + Blast.CRATER * CraterModel.chargeRadius(WeaponType.DRONE.spec().charge(), CraterModel.Soil.ROCK) : .5;
        boolean debris = IncomingConfig.SERVER.debrisStay.get();
        IncomingConfig.SERVER.debrisStay.set(false);
        StrikeGameTests.afterTest(h, () -> IncomingConfig.SERVER.debrisStay.set(debris));
        BlockPos top = h.absolutePos(C.above(3));
        BlockState stone = Blocks.STONE.defaultBlockState();
        for (BlockPos p : BlockPos.betweenClosed(top.offset(-6, -3, -6), top.offset(6, 0, 6))) {
            // two metres over the void: one is near the law's limit, and its blocks are unevenly strong by their place in the world
            level.setBlock(p, p.getY() == top.getY() || !supported && p.getY() == top.getY() - 1 ? stone : supported ? Blocks.DIRT.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        Warheads.detonate(level, supported ? WeaponType.DRONE : WeaponType.LOITER, Vec3.atBottomCenterOf(top.above()), null, null);
        h.succeedWhen(() -> {
            h.assertTrue(StrikeWorld.get(level).idle(), "impact unfinished");
            for (BlockPos p : BlockPos.betweenClosed(top.offset(-6, 0, -6), top.offset(6, 0, 6))) {
                h.assertTrue(p.closerThan(top, reach) || level.getBlockState(p).is(Blocks.STONE), "stone gone at " + p);
            }
            // the struck block itself goes where the place is among the weakest; the slab is open only when the one under it is gone too
            h.assertTrue(supported || level.getBlockState(top.below()).is(Blocks.STONE), "the slab is open at " + top);
        });
    }

    private static Pig pig(ServerLevel level, Vec3 at, int id) {
        Pig pig = EntityType.PIG.create(level);
        pig.setUUID(new UUID(0x415333, id));
        pig.setNoAi(true);
        pig.setNoGravity(true);
        pig.setPos(at);
        level.addFreshEntity(pig);
        return pig;
    }

    /** The world's own random draws, taken by everything that ticks, do not shape a crater: the same strike at the same place digs the same one. */
    @GameTest(template = "range", timeoutTicks = 3000, batch = "blast_crater_seed", skyAccess = true, manualOnly = true)
    public static void craterSamplingDoesNotDependOnOtherWorldRandomDraws(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        boolean debris = IncomingConfig.SERVER.debrisStay.get(), fire = IncomingConfig.SERVER.fire.get();
        IncomingConfig.SERVER.debrisStay.set(false);
        IncomingConfig.SERVER.fire.set(false);
        StrikeGameTests.afterTest(h, () -> {
            IncomingConfig.SERVER.debrisStay.set(debris);
            IncomingConfig.SERVER.fire.set(fire);
        });
        BlockPos top = h.absolutePos(new BlockPos(32, 11, 32));
        List<List<BlockPos>> holes = new java.util.ArrayList<>();
        Runnable strike = () -> {
            for (BlockPos p : BlockPos.betweenClosed(top.offset(-6, -5, -6), top.offset(6, 0, 6))) level.setBlock(p, Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
            Warheads.testDetonate(level, WeaponType.MISSILE, Vec3.atBottomCenterOf(top.above()), null, 0x415333L);
        };
        strike.run();
        h.succeedWhen(() -> {
            h.assertTrue(StrikeWorld.get(level).idle(), "impact unfinished");
            List<BlockPos> gone = new java.util.ArrayList<>();
            for (BlockPos p : BlockPos.betweenClosed(top.offset(-5, -4, -5), top.offset(5, 0, 5))) if (level.getBlockState(p).isAir()) gone.add(p.immutable());
            holes.add(gone);
            if (holes.size() == 1) {
                for (int i = 0; i < 1024; i++) level.random.nextLong();
                strike.run();
            }
            h.assertTrue(holes.size() == 2, "second strike under way");
            if (holes.get(0).isEmpty() || !holes.get(0).equals(holes.get(1))) h.fail("craters differ: " + holes);
        });
    }

    @GameTest(template = "range", timeoutTicks = 80, batch = "blast_surface_rubble", skyAccess = true, manualOnly = true)
    public static void surfaceRubbleIsTransientRebuiltAndClearedWithTheBlock(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos top = h.absolutePos(C.above(3));
        level.setBlock(top, Blocks.BLACK_CONCRETE.defaultBlockState(), 2);
        SurfaceDamage.mark(level, top, level.getBlockState(top), 0.4);
        var displays = level.getEntitiesOfClass(net.minecraft.world.entity.Display.BlockDisplay.class,
                new AABB(top).inflate(2), e -> e.getType() == ua.zentix.incoming.registry.ModEntities.SURFACE_DAMAGE.get());
        h.assertTrue(displays.size() == 1, "expected one composite surface display: " + displays.size());
        var display = displays.getFirst();
        h.assertTrue(display.shouldRenderAtSqrDistance(64 * 64), "rubble inherits the 32 m crack limit");
        h.assertTrue(!display.save(new net.minecraft.nbt.CompoundTag()), "surface entity is saved with the world");
        var encoded = SurfaceDamage.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE,
                level.getChunkAt(top).getData(ModAttachments.SURFACE_DAMAGE)).getOrThrow();
        var restored = SurfaceDamage.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, encoded).getOrThrow();
        h.assertTrue(restored.stream().anyMatch(m -> m.pos().equals(top) && m.depth() == 0.4 && m.rubble().isEmpty()),
                "damage did not save independently of entity UUIDs");
        display.discard();
        level.getChunkAt(top).setData(ModAttachments.SURFACE_DAMAGE, restored);
        SurfaceDamage.mark(level, top, level.getBlockState(top), 0.4);
        displays = level.getEntitiesOfClass(net.minecraft.world.entity.Display.BlockDisplay.class, new AABB(top).inflate(2),
                e -> e.getType() == ua.zentix.incoming.registry.ModEntities.SURFACE_DAMAGE.get());
        h.assertTrue(displays.size() == 1 && !displays.getFirst().getUUID().equals(display.getUUID()), "saved damage did not rebuild its display");
        UUID replacement = displays.getFirst().getUUID();
        level.setBlock(top, Blocks.AIR.defaultBlockState(), 2);
        h.runAtTickTime(30, () -> {
            h.assertTrue(level.getEntity(replacement) == null, "rubble survived removal of its substrate");
            h.succeed();
        });
    }

    @GameTest(template = "range", timeoutTicks = 80, batch = "blast_surface_cap", skyAccess = true, manualOnly = true)
    public static void surfaceBudgetDoesNotLimitSavedDamageOrDuplicateColumns(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        // The budget is per world, while batches share that world. Retire preceding test presentation first.
        java.util.stream.StreamSupport.stream(level.getAllEntities().spliterator(), false)
                .filter(e -> e.getType() == ua.zentix.incoming.registry.ModEntities.SURFACE_DAMAGE.get()).toList()
                .forEach(net.minecraft.world.entity.Entity::discard);
        StrikeGameTests.afterTest(h, () -> level.getEntitiesOfClass(net.minecraft.world.entity.Display.BlockDisplay.class,
                h.getBounds().inflate(4), e -> e.getType() == ua.zentix.incoming.registry.ModEntities.SURFACE_DAMAGE.get())
                .forEach(net.minecraft.world.entity.Entity::discard));
        int marked = 0;
        for (int x = 16; x < 48; x++) for (int z = 16; z < 48; z++) {
            BlockPos p = h.absolutePos(new BlockPos(x, C.getY() + 3, z));
            level.setBlock(p, Blocks.BLACK_CONCRETE.defaultBlockState(), 2);
            SurfaceDamage.mark(level, p, level.getBlockState(p), 0.4);
            SurfaceDamage.mark(level, p, level.getBlockState(p), 0.4);
            h.assertTrue(SurfaceDamage.depth(level, p) == 0.4, "display cap lost damage");
            marked++;
        }
        var displays = level.getEntitiesOfClass(net.minecraft.world.entity.Display.BlockDisplay.class,
                h.getBounds().inflate(4), e -> e.getType() == ua.zentix.incoming.registry.ModEntities.SURFACE_DAMAGE.get());
        h.assertTrue(marked > SurfaceDamage.DISPLAY_CAP && !displays.isEmpty() && displays.size() <= SurfaceDamage.DISPLAY_CAP,
                "unbounded surface entities: " + displays.size());
        h.assertTrue(displays.stream().noneMatch(e -> e.save(new net.minecraft.nbt.CompoundTag())), "saved surface entity");
        // Reuse a slot in the same tick, rather than waiting for the periodic cleanup.
        displays.getFirst().discard();
        BlockPos fresh = h.absolutePos(new BlockPos(48, C.getY() + 3, 32));
        level.setBlock(fresh, Blocks.BLACK_CONCRETE.defaultBlockState(), 2);
        SurfaceDamage.mark(level, fresh, level.getBlockState(fresh), 0.4);
        h.assertTrue(!level.getEntitiesOfClass(net.minecraft.world.entity.Display.BlockDisplay.class, new AABB(fresh).inflate(0.1),
                e -> e.getType() == ua.zentix.incoming.registry.ModEntities.SURFACE_DAMAGE.get()).isEmpty(), "removed display still reserves a slot");
        var legacy = EntityType.BLOCK_DISPLAY.create(level);
        legacy.setPos(h.absolutePos(C).getCenter());
        legacy.getPersistentData().putLong("incoming_surface_pos", h.absolutePos(C).asLong());
        h.assertTrue(!level.addFreshEntity(legacy), "legacy saved rubble survived migration");
        h.succeed();
    }

    @GameTest(template = "range", timeoutTicks = 90, batch = "blast_surface_chip", skyAccess = true, manualOnly = true)
    public static void conventionalChipDoesNotPlantAMetreBlockOnIntactPaving(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos top = h.absolutePos(C.above(3));
        level.setBlock(top, Blocks.BLACK_CONCRETE.defaultBlockState(), 2);
        boolean stay = IncomingConfig.SERVER.debrisStay.get();
        IncomingConfig.SERVER.debrisStay.set(true);
        StrikeGameTests.afterTest(h, () -> IncomingConfig.SERVER.debrisStay.set(stay));
        var chip = ua.zentix.incoming.entity.DebrisEntity.chip(level, top.above(2).getCenter(),
                Blocks.BLACK_CONCRETE.defaultBlockState(), false, true, new Vec3(0, -0.2, 0));
        level.addFreshEntity(chip);
        h.runAtTickTime(40, () -> {
            h.assertTrue(!chip.isAlive(), "chip did not land");
            h.assertTrue(level.getBlockState(top).is(Blocks.BLACK_CONCRETE), "chip damaged its intact paving");
            h.assertTrue(level.getBlockState(top.above()).isAir(), "chip planted a full metre block");
            h.succeed();
        });
    }

    @GameTest(template = "range", timeoutTicks = 90, batch = "blast_surface_debris_stay", skyAccess = true, manualOnly = true)
    public static void debrisStayRetainsClodsAirframePartsAndBurningDebris(GameTestHelper h) {
        debrisLanding(h, true);
    }

    @GameTest(template = "range", timeoutTicks = 90, batch = "blast_surface_debris_off", skyAccess = true, manualOnly = true)
    public static void debrisStayOffDispersesAllLandingKinds(GameTestHelper h) {
        debrisLanding(h, false);
    }

    private static void debrisLanding(GameTestHelper h, boolean stay) {
        ServerLevel level = h.getLevel();
        boolean old = IncomingConfig.SERVER.debrisStay.get();
        IncomingConfig.SERVER.debrisStay.set(stay);
        StrikeGameTests.afterTest(h, () -> IncomingConfig.SERVER.debrisStay.set(old));
        List<BlockPos> floors = new java.util.ArrayList<>();
        List<ua.zentix.incoming.entity.DebrisEntity> pieces = new java.util.ArrayList<>();
        // a clod on earth, a clod on concrete, a gravel chip, a cold engine part, a burning airframe part on earth
        List<BlockState> states = List.of(Blocks.COARSE_DIRT.defaultBlockState(), Blocks.COARSE_DIRT.defaultBlockState(),
                Blocks.GRAVEL.defaultBlockState());
        for (int i = 0; i < 5; i++) {
            BlockPos floor = h.absolutePos(new BlockPos(20 + i * 4, C.getY() + 3, 32));
            floors.add(floor);
            level.setBlock(floor, (i == 1 ? Blocks.BLACK_CONCRETE : Blocks.DIRT).defaultBlockState(), 2);
            Vec3 start = floor.above(2).getCenter(), velocity = new Vec3(0, -0.2, 0);
            var piece = i < 3 ? ua.zentix.incoming.entity.DebrisEntity.ground(level, start, states.get(i), false, true, velocity, i == 2)
                    : ua.zentix.incoming.entity.DebrisEntity.wreck(level, start, i == 3 ? ua.zentix.incoming.entity.WreckPart.DRONE_PROP
                    : ua.zentix.incoming.entity.WreckPart.DRONE_BODY, i == 4 ? 22.5 : 0, velocity);
            pieces.add(piece);
            level.addFreshEntity(piece);
        }
        StrikeGameTests.afterTest(h, () -> pieces.forEach(net.minecraft.world.entity.Entity::discard));
        h.runAtTickTime(40, () -> {
            for (int i = 0; i < 5; i++) {
                var piece = pieces.get(i);
                BlockState landed = level.getBlockState(floors.get(i).above());
                if (i < 3) {
                    h.assertFalse(piece.isAlive(), "block debris " + i + " did not land");
                    boolean placed = stay && i == 0;
                    h.assertTrue(placed ? landed.getBlock() == states.get(i).getBlock() : landed.isAir(), "debris_stay=" + stay + " case " + i + " left " + landed);
                } else {
                    // a model part lies where it landed as a wreck under debris_stay, otherwise it is gone; it never places a block, a
                    // burning one lights nothing on bare earth
                    h.assertTrue(stay ? piece.isAlive() && piece.lying() : !piece.isAlive(), "debris_stay=" + stay + " part " + i);
                    h.assertTrue(landed.isAir(), "part " + i + " left " + landed);
                }
            }
            h.succeed();
        });
    }

    @GameTest(template = "range", timeoutTicks = 90, batch = "blast_surface_debris_source", skyAccess = true, manualOnly = true)
    public static void spawnersKeepLargeGroundClodsAndAircraftWreckage(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos earth = h.absolutePos(new BlockPos(20, C.getY() + 3, 32));
        BlockPos paving = earth.east(10), wreck = earth.west(8);
        level.setBlock(earth, Blocks.DIRT.defaultBlockState(), 2);
        level.setBlock(paving, Blocks.BLACK_CONCRETE.defaultBlockState(), 2);
        var rules = ua.zentix.incoming.strike.StrikeRules.live();
        ua.zentix.incoming.warhead.DebrisSpawner.blast(level, ua.zentix.incoming.strike.WeaponType.MISSILE, earth.getCenter(),
                ua.zentix.incoming.warhead.GroundMaterial.DIRT, false, rules, null, null);
        ua.zentix.incoming.warhead.DebrisSpawner.blast(level, ua.zentix.incoming.strike.WeaponType.MISSILE, paving.getCenter(),
                ua.zentix.incoming.warhead.GroundMaterial.STONE, false, rules, null, null);
        ua.zentix.incoming.warhead.DebrisSpawner.wreck(level, ua.zentix.incoming.strike.WeaponType.BUNKER, false, false, wreck.getCenter(),
                Vec3.ZERO, rules, null);
        var clods = level.getEntitiesOfClass(ua.zentix.incoming.entity.DebrisEntity.class, new AABB(earth).inflate(3), e -> e.part() == null);
        var chips = level.getEntitiesOfClass(ua.zentix.incoming.entity.DebrisEntity.class, new AABB(paving).inflate(3), e -> e.part() == null);
        var aircraft = level.getEntitiesOfClass(ua.zentix.incoming.entity.DebrisEntity.class, new AABB(wreck).inflate(3));
        h.assertTrue(!clods.isEmpty() && clods.stream().noneMatch(ua.zentix.incoming.entity.DebrisEntity::isChip), "expected nonempty earth debris containing only large clods");
        h.assertTrue(chips.stream().anyMatch(ua.zentix.incoming.entity.DebrisEntity::isChip), "expected small chips from intact paving");
        h.assertTrue(aircraft.size() == ua.zentix.incoming.entity.WreckPart.of(ua.zentix.incoming.strike.WeaponType.BUNKER, false, false).size()
                && aircraft.stream().allMatch(e -> e.part() != null && e.part().name().startsWith("BOMBER")), "expected the B-2 to fall as its model parts: " + aircraft);
        StrikeGameTests.afterTest(h, () -> level.getEntitiesOfClass(ua.zentix.incoming.entity.DebrisEntity.class,
                h.getBounds().inflate(4)).forEach(net.minecraft.world.entity.Entity::discard));
        h.succeed();
    }

    /**
     * Debris by law and capped: a 3 kg Lancet keeps fewer clods than a 150 kg Tomahawk; no blast throws more than its cap, a 40-rocket Grad
     * salvo on one spot stays within the area cap, and no debris is a campfire, fire or ember block.
     */
    @GameTest(template = "range", timeoutTicks = 40, batch = "blast_surface_debris_caps", skyAccess = true, manualOnly = true)
    public static void debrisFollowsTheChargeAndStaysCapped(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos a = h.absolutePos(new BlockPos(16, C.getY() + 3, 16)), b = a.east(20);
        level.setBlock(a, Blocks.DIRT.defaultBlockState(), 2);
        level.setBlock(b, Blocks.DIRT.defaultBlockState(), 2);
        var rules = ua.zentix.incoming.strike.StrikeRules.live();
        int lancet = ua.zentix.incoming.warhead.DebrisSpawner.blast(level, ua.zentix.incoming.strike.WeaponType.LOITER, a.getCenter(),
                ua.zentix.incoming.warhead.GroundMaterial.DIRT, false, rules, null, null);
        int missile = ua.zentix.incoming.warhead.DebrisSpawner.blast(level, ua.zentix.incoming.strike.WeaponType.MISSILE, b.getCenter(),
                ua.zentix.incoming.warhead.GroundMaterial.DIRT, false, rules, null, null);
        int lancetClods = level.getEntitiesOfClass(ua.zentix.incoming.entity.DebrisEntity.class, new AABB(a).inflate(12), e -> e.part() == null).size();
        int missileClods = level.getEntitiesOfClass(ua.zentix.incoming.entity.DebrisEntity.class, new AABB(b).inflate(12), e -> e.part() == null).size();
        h.assertTrue(lancetClods < missileClods && lancet <= 16 && missile <= 16, "clods: Lancet " + lancetClods + ", Tomahawk " + missileClods);
        int salvo = 0;
        for (int i = 0; i < 40; i++) {
            salvo += ua.zentix.incoming.warhead.DebrisSpawner.blast(level, ua.zentix.incoming.strike.WeaponType.ROCKET, a.getCenter(),
                    ua.zentix.incoming.warhead.GroundMaterial.DIRT, false, rules, null, null);
        }
        var all = level.getEntitiesOfClass(ua.zentix.incoming.entity.DebrisEntity.class, new AABB(a).inflate(48));
        h.assertTrue(all.size() <= 64, "40 Grad hits left " + all.size() + " debris entities (" + salvo + " from the salvo)");
        h.assertTrue(all.stream().noneMatch(e -> e.blockState().is(Blocks.CAMPFIRE) || e.blockState().is(Blocks.FIRE)
                || e.blockState().is(Blocks.MAGMA_BLOCK) || e.blockState().is(Blocks.COAL_BLOCK)), "a campfire, fire or ember among the debris");
        StrikeGameTests.afterTest(h, () -> all.forEach(net.minecraft.world.entity.Entity::discard));
        h.succeed();
    }

    @GameTest(template = "range", timeoutTicks = 90, batch = "blast_surface_depth", skyAccess = true, manualOnly = true)
    public static void savedDepthChangesTheNativeSyncedDisplayTransformation(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos top = h.absolutePos(C.above(3));
        level.setBlock(top, Blocks.BLACK_CONCRETE.defaultBlockState(), 2);
        SurfaceDamage.mark(level, top, level.getBlockState(top), 0.01);
        var small = level.getEntitiesOfClass(net.minecraft.world.entity.Display.BlockDisplay.class, new AABB(top).inflate(2),
                e -> e.getType() == ua.zentix.incoming.registry.ModEntities.SURFACE_DAMAGE.get()).getFirst();
        var smallTransform = displayTransform(small);
        var scale = smallTransform.getScale();
        h.assertTrue(small.getEntityData().getNonDefaultValues().stream().anyMatch(v -> v.value() instanceof org.joml.Vector3f vec
                && vec.distance(scale) < 1e-6), "depth scale is not in vanilla synced entity data");
        SurfaceDamage.mark(level, top, level.getBlockState(top), 0.9);
        var large = level.getEntitiesOfClass(net.minecraft.world.entity.Display.BlockDisplay.class, new AABB(top).inflate(2),
                e -> e.getType() == ua.zentix.incoming.registry.ModEntities.SURFACE_DAMAGE.get()).getFirst();
        var largeTransform = displayTransform(large);
        h.assertTrue(scale.x() < largeTransform.getScale().x() / 5 && scale.z() < largeTransform.getScale().z() / 5,
                "0.01 and 0.9 depth have the same footprint");
        h.assertTrue(scale.y() < largeTransform.getScale().y() / 10, "chip height ignores saved depth");
        h.assertTrue(Math.abs(smallTransform.getTranslation().x() + scale.x() / 2 - 0.5) < 1e-6,
                "shallow fracture moved out of its damaged cell");
        h.assertTrue(small.isRemoved() && !large.save(new net.minecraft.nbt.CompoundTag()), "depth update lost cleanup/noSave");
        StrikeGameTests.afterTest(h, large::discard);
        h.succeed();
    }

    private static com.mojang.math.Transformation displayTransform(net.minecraft.world.entity.Display.BlockDisplay display) {
        var tag = display.saveWithoutId(new net.minecraft.nbt.CompoundTag());
        return com.mojang.math.Transformation.EXTENDED_CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, tag.get("transformation")).getOrThrow();
    }

}
