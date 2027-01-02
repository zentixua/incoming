package ua.zentix.base.api;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;
import com.simibubi.create.Create;
import com.simibubi.create.api.behaviour.interaction.ConductorBlockInteractionBehavior;
import com.simibubi.create.api.behaviour.interaction.MovingInteractionBehaviour;
import com.simibubi.create.api.behaviour.movement.MovementBehaviour;
import com.simibubi.create.api.contraption.storage.fluid.MountedFluidStorage;
import com.simibubi.create.api.contraption.storage.item.MountedItemStorage;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.contraptions.Contraption;
import com.simibubi.create.content.contraptions.ContraptionHandler;
import com.simibubi.create.content.contraptions.MountedStorageManager;
import com.simibubi.create.content.contraptions.OrientedContraptionEntity;
import com.simibubi.create.content.contraptions.TranslatingContraption;
import com.simibubi.create.content.contraptions.bearing.BearingBlock;
import com.simibubi.create.content.contraptions.bearing.BearingContraption;
import com.simibubi.create.content.contraptions.bearing.ClockworkContraption;
import com.simibubi.create.content.contraptions.mounted.MountedContraption;
import com.simibubi.create.content.contraptions.piston.MechanicalPistonHeadBlock;
import com.simibubi.create.content.contraptions.piston.PistonContraption;
import com.simibubi.create.content.contraptions.piston.PistonExtensionPoleBlock;
import com.simibubi.create.content.fluids.tank.storage.FluidTankMountedStorage;
import com.simibubi.create.content.trains.bogey.AbstractBogeyBlock;
import com.simibubi.create.content.trains.entity.AddTrainPacket;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageContraption;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.createmod.catnip.data.Couple;
import net.createmod.catnip.nbt.NBTHelper;
import net.createmod.catnip.platform.CatnipServices;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.base.inside.CreateParts;

/**
 * Create's trains and contraptions as bodies of blocks that move: the one place that talks with Create about them. Their blocks lie in no world, only in the entity, so they are asked and taken here and not by {@link BlockWriter}; whom the land belongs to
 * is asked of it all the same. Without Create, or with one that has changed where this reads it, there are none, and they move on as before.
 */
public final class Contraptions {
    private static volatile boolean broken;

    private Contraptions() {}

    /** As it is now. {@code window} and {@code box}: its blocks, in its own frame, which {@link #pose} lays into the world. */
    public record Moving(Entity entity, BlockWindow window, BoundingBox box) {
        public UUID id() {
            return entity.getUUID();
        }

        /** Whether its blocks are still there: on the move, or laid down into the world as it stopped ({@link #laid}). */
        public boolean there() {
            return !now().isRemoved() || laid(this, BlockPos.ZERO) != null;
        }

        /** Where it is now: a train may have gone through a portal. */
        public ServerLevel level() {
            return (ServerLevel) now().level();
        }

        /** A carriage is another entity beyond a portal, and after nobody was near it for a while. */
        private Entity now() {
            if (broken || !entity.isRemoved()) return entity;
            try {
                return Parts.now(entity);
            } catch (RuntimeException | LinkageError e) {
                fail(e);
                return entity;
            }
        }
    }

    /**
     * A block that has left it. {@code own}: where it was, in its frame; {@code at}: its middle, in the world. {@code holds} what its inside is made of, {@code goods} puts into that what was carried in it: the
     * machine keeps the goods of its chests apart from them. {@code in}: the world it was in, for a carriage may be half through a portal. {@code loose}: nothing took it, what it hung on is gone. {@code as}: how the body lay and moved that it left, one for all of that body: a machine may carry another.
     */
    public record Gone(BlockPos own, Vec3 at, BlockState is, @Nullable CompoundTag holds, @Nullable Consumer<BlockEntity> goods, ServerLevel in, boolean loose, Craft.Pose as) {}

    /** Whose bounds come within {@code radius}. Server thread. */
    public static List<Moving> near(ServerLevel level, Vec3 at, double radius) {
        if (broken || !ModList.get().isLoaded("create")) return List.of();
        try {
            return Parts.near(level, at, radius);
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return List.of();
        }
    }

    /** {@code point}: in its frame. */
    public static Craft.Pose pose(Moving m, Vec3 point) {
        try {
            return Parts.pose(m, point);
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return new Craft.Pose(point, point, new double[]{1, 0, 0, 0, 1, 0, 0, 0, 1}, Vec3.ZERO, Vec3.ZERO);
        }
    }

    /** Whether that block is still in its place on it. Server thread. */
    public static boolean has(Moving m, BlockPos at, Block of) {
        try {
            return !broken && !m.now().isRemoved() && Parts.has(m, at, of);
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return false;
        }
    }

    /** Where in the world that block lies if the machine has stopped and laid its blocks down, as Create does when what moves it is gone; null: it has not. */
    public static @Nullable BlockPos laid(Moving m, BlockPos own) {
        if (broken || !m.now().isRemoved()) return null;
        try {
            return Parts.laid(m, own);
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return null;
        }
    }

    /**
     * These leave it, and with them what then hangs on nothing: both are handed out here, once, and are the caller's. Create's own state follows: what the blocks did, who sat on them, what was in them, how many
     * sails are left; a train that has lost one of its bogeys leaves the rails, and a machine without a block is no more.
     *
     * @param level where it is now ({@link Moving#level})
     * @param at in its frame; one that is no more what {@code m} shows, or stands where claims protect, is left
     */
    public static List<Gone> loses(ServerLevel level, BlockWriter writer, Moving m, List<BlockPos> at) {
        if (broken || m.now().isRemoved()) return List.of();
        try {
            return Parts.loses(level, writer, m, at);
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return List.of();
        }
    }

    /** The same blocks leave it on a player's side. Create's own word for it changes one block, and its drill would go on turning there without one. */
    private record Lost(int entity, List<BlockPos> at) implements CustomPacketPayload {
        static final Type<Lost> TYPE = new Type<>(Base.id("contraption_lost"));
        static final StreamCodec<RegistryFriendlyByteBuf, Lost> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Lost::entity, BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list()), Lost::at, Lost::new);

        @Override
        public Type<Lost> type() {
            return TYPE;
        }
    }

    /** A carriage belongs to another train now: its own has lost one between them. Create tells a player that only as the carriage comes into sight. */
    private record Parted(int entity, UUID train, int index) implements CustomPacketPayload {
        static final Type<Parted> TYPE = new Type<>(Base.id("train_parted"));
        static final StreamCodec<RegistryFriendlyByteBuf, Parted> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Parted::entity, UUIDUtil.STREAM_CODEC, Parted::train, ByteBufCodecs.VAR_INT, Parted::index, Parted::new);

        @Override
        public Type<Parted> type() {
            return TYPE;
        }
    }

    public static void register(IEventBus bus) {
        bus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar(Base.version())
                .playToClient(Lost.TYPE, Lost.CODEC, (p, c) -> shown(c.player().level(), p.entity, on -> Parts.shows(on, p.at)))
                .playToClient(Parted.TYPE, Parted.CODEC, (p, c) -> shown(c.player().level(), p.entity, on -> Parts.joins(on, p.train, p.index))));
    }

    private static void shown(Level level, int entity, Consumer<Entity> how) {
        Entity on = broken || !ModList.get().isLoaded("create") ? null : level.getEntity(entity);
        if (on != null) try {
            how.accept(on);
        } catch (RuntimeException | LinkageError x) {
            fail(x);
        }
    }

    private static void fail(Throwable e) {
        // one that could not answer once is asked again; one whose parts are gone is not
        if (e instanceof LinkageError) broken = true;
        Base.LOG.error("Create's contraptions did not answer{}", broken ? ": they are left out until restart" : "", e);
    }

    /** Create itself: loaded only when it is there. */
    private static final class Parts {
        static List<Moving> near(ServerLevel level, Vec3 at, double radius) {
            List<Moving> l = new ArrayList<>();
            AABB in = AABB.ofSize(at, 2 * radius, 2 * radius, 2 * radius);
            // its own list: the game looks for an entity by where its middle is, and a long carriage has that far from its end
            for (var ref : ContraptionHandler.loadedContraptions.get(level).values()) {
                AbstractContraptionEntity e = ref.get();
                Contraption c = e == null ? null : e.getContraption();
                if (c != null && !(c instanceof CreateParts.Blocks)) {
                    // another Create than these hooks were made for: the log has it
                    broken = true;
                    return List.of();
                }
                if (c == null || e.isRemoved() || e.level() != level || !e.getBoundingBox().intersects(in)) continue;
                Map<BlockPos, BlockState> is = new HashMap<>();
                BoundingBox box = null;
                for (var b : c.getBlocks().entrySet()) {
                    // half a train may be through a portal
                    if (!is(b.getValue()) || c.isHiddenInPortal(b.getKey())) continue;
                    BlockPos p = b.getKey().immutable();
                    is.put(p, b.getValue().state());
                    box = box == null ? new BoundingBox(p) : new BoundingBox(Math.min(box.minX(), p.getX()), Math.min(box.minY(), p.getY()), Math.min(box.minZ(), p.getZ()), Math.max(box.maxX(), p.getX()), Math.max(box.maxY(), p.getY()), Math.max(box.maxZ(), p.getZ()));
                }
                if (box != null) l.add(new Moving(e, new BlockWindow() {
                    @Override
                    public BlockState at(int x, int y, int z) {
                        return is.getOrDefault(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
                    }

                    @Override
                    public boolean known(int x, int y, int z) {
                        return true;
                    }
                }, box));
            }
            return l;
        }

        /** Whether it is a block of it at all. Where a cart carries a machine Create keeps a mark among the blocks: it is the cart's, and laid down it is nothing. */
        private static boolean is(StructureBlockInfo b) {
            return !b.state().isAir() && !b.state().is(CART);
        }
        private static final Block CART = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:minecart_anchor"));

        static Entity now(Entity was) {
            Carriage c = was instanceof CarriageContraptionEntity t ? t.getCarriage() : null;
            Entity is = c == null ? null : c.anyAvailableEntity();
            return is == null || is.isRemoved() ? was : is;
        }

        static boolean has(Moving m, BlockPos at, Block of) {
            Contraption c = ((AbstractContraptionEntity) m.now()).getContraption();
            var b = c == null ? null : c.getBlocks().get(at);
            return b != null && b.state().is(of);
        }

        static @Nullable BlockPos laid(Moving m, BlockPos own) {
            Contraption c = ((AbstractContraptionEntity) m.entity).getContraption();
            if (c == null || !c.disassembled) return null;
            return m.entity instanceof CreateParts.Moved to ? to.zentix$laid().apply(own) : null;
        }

        static Craft.Pose pose(Moving m, Vec3 point) {
            BlockPos zero = Contraptions.laid(m, BlockPos.ZERO);
            double[] r = new double[9];
            if (zero != null) {
                Vec3 at = Vec3.atCenterOf(zero), from = point.subtract(.5, .5, .5);
                for (int k = 0; k < 3; k++) {
                    BlockPos to = laid(m, new BlockPos(k == 0 ? 1 : 0, k == 1 ? 1 : 0, k == 2 ? 1 : 0)).subtract(zero);
                    r[k] = to.getX();
                    r[3 + k] = to.getY();
                    r[6 + k] = to.getZ();
                }
                return new Craft.Pose(point, at.add(r[0] * from.x + r[1] * from.y + r[2] * from.z, r[3] * from.x + r[4] * from.y + r[5] * from.z, r[6] * from.x + r[7] * from.y + r[8] * from.z), r, Vec3.ZERO, Vec3.ZERO);
            }
            var e = (AbstractContraptionEntity) m.now();
            Vec3 at = e.toGlobalVector(point, 1), v = e.getContactPointMotion(at).scale(20), spin = Vec3.ZERO;
            for (int k = 0; k < 3; k++) {
                Vec3 to = e.toGlobalVector(point.add(k == 0 ? 1 : 0, k == 1 ? 1 : 0, k == 2 ? 1 : 0), 1), axis = to.subtract(at);
                r[k] = axis.x;
                r[3 + k] = axis.y;
                r[6 + k] = axis.z;
                spin = spin.add(axis.cross(e.getContactPointMotion(to).scale(20).subtract(v)).scale(.5));
            }
            return new Craft.Pose(point, at, r, v, spin);
        }

        static List<Gone> loses(ServerLevel level, BlockWriter writer, Moving m, List<BlockPos> at) {
            var e = (AbstractContraptionEntity) m.now();
            Contraption c = e.getContraption();
            if (c == null) return List.of();
            Map<BlockPos, BlockPos> where = new LinkedHashMap<>();
            for (BlockPos p : at) {
                var b = c.getBlocks().get(p);
                if (b != null && !b.state().isAir() && b.state().is(m.window.at(p.getX(), p.getY(), p.getZ()).getBlock())) where.put(p.immutable(), BlockPos.containing(e.toGlobalVector(Vec3.atCenterOf(p), 1)));
            }
            // the land it is over may be somebody's
            List<BlockPos> asked = new ArrayList<>(new LinkedHashSet<>(where.values()));
            writer.filter(asked);
            where.values().retainAll(new HashSet<>(asked));
            if (where.isEmpty()) return List.of();
            Set<BlockPos> go = new LinkedHashSet<>(where.keySet());
            // half a door or a bed is none
            for (BlockPos p : where.keySet()) {
                BlockPos other = other(p, c.getBlocks().get(p).state());
                var b = other == null ? null : c.getBlocks().get(other);
                if (b != null && b.state().is(c.getBlocks().get(p).state().getBlock())) go.add(other);
            }
            Carriage car = e instanceof CarriageContraptionEntity t ? t.getCarriage() : null;
            Set<BlockPos> loose = loose(e, c, go);
            List<Gone> out = new ArrayList<>();
            out.addAll(hung(level, e, c, go, loose));
            Set<BlockPos> all = new LinkedHashSet<>(go);
            all.addAll(loose);
            boolean rolls = true;
            int sails = 0;
            MountedStorageManager storage = c.getStorage();
            List<AbstractContraptionEntity> bodies = new ArrayList<>();
            // in two dimensions at once while it goes through a portal
            if (car != null) car.forEachPresentEntity(bodies::add);
            if (!bodies.contains(e)) bodies.add(e);
            Map<AbstractContraptionEntity, Craft.Pose> as = new HashMap<>();
            for (AbstractContraptionEntity b : bodies) as.put(b, pose(new Moving(b, null, null), Vec3.atCenterOf(BlockPos.ZERO)));
            for (BlockPos p : all) {
                StructureBlockInfo b = c.getBlocks().get(p);
                // what hung on it beyond the portal falls there
                AbstractContraptionEntity of = !c.isHiddenInPortal(p) ? e : bodies.stream().filter(o -> o.getContraption().getBlocks().containsKey(p) && !o.getContraption().isHiddenInPortal(p)).findFirst().orElse(e);
                rolls &= !(b.state().getBlock() instanceof AbstractBogeyBlock<?>);
                if (sail(b)) sails++;
                out.add(gone(of, of.getContraption(), storage, b, loose.contains(p), as.get(of)));
            }
            Map<BlockPos, MountedFluidStorage> tanks = tanks(level, c, storage, all);
            boolean goods = !tanks.isEmpty() || all.stream().anyMatch(p -> storage.getAllItemStorages().containsKey(p) || storage.getFluids().storages.containsKey(p));
            for (AbstractContraptionEntity b : bodies) {
                for (Entity rider : List.copyOf(b.getPassengers())) {
                    BlockPos seat = b.getContraption().getSeatOf(rider.getUUID());
                    if (seat != null && all.contains(seat)) rider.stopRiding();
                }
                leave(b, all);
                if (b.getContraption() instanceof CarriageContraption t) drives(t);
                PacketDistributor.sendToPlayersTrackingEntity(b, new Lost(b.getId(), List.copyOf(all)));
            }
            if (storage instanceof CreateParts.Goods g) g.zentix$without(all, tanks);
            if (goods) for (var a : c.getActors()) if (a.right != null && a.right.data.contains("WorkingPos") && level.getBlockEntity(NBTHelper.readBlockPos(a.right.data, "WorkingPos")) instanceof CreateParts.Joined j) j.zentix$lets();
            if (car instanceof CreateParts.Written w) w.zentix$writes(e);
            // it keeps what it can run against by the way it goes; asked for another way it looks anew
            if (c instanceof TranslatingContraption t) for (Direction d : new Direction[]{Direction.UP, Direction.DOWN}) t.getOrCreateColliders(level, d);
            BlockEntity by = e instanceof CreateParts.Led l ? l.zentix$by() : null;
            boolean still = empty(c);
            if (sails > 0 && c instanceof BearingContraption b) {
                int left = Math.max(0, b.getSailBlocks() - sails);
                if (b instanceof CreateParts.Sails has) has.zentix$sails(left);
                // no sail, no wind: Create lays down what stops
                if (by != null && by.getClass().getSimpleName().startsWith("Windmill")) {
                    if (left == 0) still = true;
                    else asks(by, "updateGeneratedRotation");
                }
            }
            if (car != null) {
                if (!rolls && !car.train.derailed) car.train.crash();
                if (still) parts(level, car.train);
            } else if (still) {
                // a bearing with two hands lays down both
                if (by != null && hand(e, by) == null) asks(by, "disassemble");
                var carts = e instanceof OrientedContraptionEntity o ? o.getCoupledCartsIfPresent() : null;
                if (!e.isRemoved() && empty(c)) e.discard();
                // two carts under one machine are held together by it
                if (carts != null) {
                    carts.getFirst().removeConnection(true);
                    carts.getSecond().removeConnection(false);
                }
            }
            return out;
        }

        private static Multimap<BlockPos, StructureBlockInfo> parts(Contraption c) {
            return c instanceof CreateParts.Blocks b ? b.zentix$parts() : ArrayListMultimap.create();
        }

        private static boolean empty(Carriage c) {
            var e = c.anyAvailableEntity();
            return e != null && e.getContraption() != null && empty(e.getContraption());
        }

        private static boolean empty(Contraption c) {
            return c.getBlocks().values().stream().noneMatch(Parts::is);
        }

        /** A carriage without a block is none, and couples nothing: its train is as many trains as are left on its two sides. The longest goes on under its name, number and schedule. */
        private static void parts(ServerLevel level, Train t) {
            List<int[]> left = new ArrayList<>();
            for (int i = 0; i < t.carriages.size(); i++) {
                if (empty(t.carriages.get(i))) continue;
                if (!left.isEmpty() && left.getLast()[1] == i) left.getLast()[1]++;
                else left.add(new int[]{i, i + 1});
            }
            if (left.isEmpty()) {
                // the railway takes it out of its lists by this, and tells the players
                t.invalid = true;
                return;
            }
            for (Carriage c : t.carriages) if (empty(c)) c.forEachPresentEntity(Entity::discard);
            int[] first = left.stream().max(Comparator.comparingInt(l -> l[1] - l[0])).orElseThrow();
            Create.RAILWAYS.removeTrain(t.id);
            for (int[] l : left) {
                Train n = new Train(l == first ? t.id : UUID.randomUUID(), t.owner, t.graph, new ArrayList<>(t.carriages.subList(l[0], l[1])), new ArrayList<>(t.carriageSpacing.subList(l[0], l[1] - 1)), t.doubleEnded, t.name.copy(), t.icon, t.mapColorIndex);
                n.derailed = t.derailed;
                if (l == first) {
                    n.fuelTicks = t.fuelTicks;
                    n.throttle = t.throttle;
                    if (t.runtime.getSchedule() != null) n.runtime.read(level.registryAccess(), t.runtime.write(level.registryAccess()));
                }
                Create.RAILWAYS.addTrain(n);
                CatnipServices.NETWORK.sendToAllClients(new AddTrainPacket(n));
                for (int i = 0; i < n.carriages.size(); i++) {
                    int index = i;
                    n.carriages.get(i).forEachPresentEntity(e -> {
                        e.trainId = n.id;
                        e.carriageIndex = index;
                        e.getCarriageData().setDirty(true);
                        PacketDistributor.sendToPlayersTrackingEntity(e, new Parted(e.getId(), n.id, index));
                    });
                }
            }
            Create.RAILWAYS.markTracksDirty();
        }

        static void joins(Entity on, UUID train, int index) {
            if (!(on instanceof CarriageContraptionEntity e) || !(e instanceof CreateParts.Coupled c)) return;
            e.trainId = train;
            e.carriageIndex = index;
            c.zentix$leaves();
        }

        /** The other hand of a clock. */
        private static @Nullable AbstractContraptionEntity hand(AbstractContraptionEntity e, BlockEntity by) {
            if (!(e.getContraption() instanceof ClockworkContraption one)) return null;
            for (var ref : ContraptionHandler.loadedContraptions.get(e.level()).values()) {
                AbstractContraptionEntity o = ref.get();
                if (o != null && o != e && !o.isRemoved() && o.getContraption() instanceof ClockworkContraption c && c.handType != one.handType && o instanceof CreateParts.Led l && l.zentix$by() == by) return o;
            }
            return null;
        }

        /** By name: the classes of these hang on more of Create than is on the class path here. */
        private static void asks(BlockEntity of, String method) {
            try {
                of.getClass().getMethod(method).invoke(of);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(method, e);
            }
        }

        private static boolean sail(StructureBlockInfo b) {
            BlockState s = b.state();
            if (b.nbt() != null && b.nbt().contains("Material") && s.getBlockHolder().is(ResourceLocation.parse("create:copycat_panel"))) s = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), b.nbt().getCompound("Material"));
            return s.is(SAILS);
        }
        private static final TagKey<Block> SAILS = TagKey.create(Registries.BLOCK, ResourceLocation.parse("create:windmill_sails"));

        private static @Nullable BlockPos other(BlockPos p, BlockState s) {
            if (s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) return s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER ? p.above() : p.below();
            if (s.getBlock() instanceof BedBlock) return p.relative(BedBlock.getConnectedDirection(s));
            return null;
        }

        private static Gone gone(AbstractContraptionEntity e, Contraption c, MountedStorageManager storage, StructureBlockInfo b, boolean loose, Craft.Pose as) {
            BlockPos p = b.pos();
            var actor = c.getActorAt(p);
            MovementBehaviour does = actor == null ? null : MovementBehaviour.REGISTRY.get(b.state());
            // what its hand holds goes back into it
            if (does != null && actor.right != null) does.stopMoving(actor.right);
            MountedItemStorage items = storage.getAllItemStorages().get(p);
            CompoundTag holds = b.nbt() == null ? null : b.nbt().copy();
            // the place of the one that led it is the machine's own, and would be looked for in the world
            if (holds != null && holds.contains("Controller")) alone(holds);
            return new Gone(p, e.toGlobalVector(Vec3.atCenterOf(p), 1), b.state(), holds, items == null ? null : inside -> {
                items.unmount(inside.getLevel(), b.state(), inside.getBlockPos(), inside);
                // somebody may still look into it
                for (int i = 0; i < items.getSlots(); i++) items.setStackInSlot(i, ItemStack.EMPTY);
            }, (ServerLevel) e.level(), loose, as);
        }

        /** As Create marks a part of a tank or a vault that stands alone: it finds itself together with others anew where it is laid down. */
        private static void alone(CompoundTag of) {
            for (String k : new String[]{"Controller", "Size", "Height", "Length", "TankContent"}) of.remove(k);
            of.put("LastKnownPos", NbtUtils.writeBlockPos(new BlockPos(0, Integer.MIN_VALUE + 2, 0)));
        }

        /** Of a tank that is hit what stood in the part that went runs out; each block that is left holds its share by itself. */
        private static Map<BlockPos, MountedFluidStorage> tanks(Level level, Contraption c, MountedStorageManager storage, Set<BlockPos> all) {
            Map<BlockPos, MountedFluidStorage> now = new HashMap<>();
            storage.getFluids().storages.forEach((p, f) -> {
                List<BlockPos> of = parts(c).get(p).stream().filter(Objects::nonNull).map(StructureBlockInfo::pos).toList(), left = of.stream().filter(b -> !all.contains(b)).toList();
                if (left.isEmpty() || left.size() == of.size()) return;
                if (!(f instanceof FluidTankMountedStorage tank)) {
                    // one that never runs dry
                    if (all.contains(p)) now.put(left.getFirst(), f);
                    return;
                }
                CompoundTag share = (CompoundTag) tank.getFluid().copyWithAmount(tank.getFluid().getAmount() / of.size()).saveOptional(level.registryAccess());
                share.putInt("Capacity", tank.getCapacity() / of.size());
                for (BlockPos b : left) {
                    MountedFluidStorage one = FluidTankMountedStorage.fromLegacy(level.registryAccess(), share);
                    // players are told of what has changed since it was made
                    one.drain(1, IFluidHandler.FluidAction.EXECUTE);
                    now.put(b, one);
                }
            });
            return now;
        }

        /** Either side: the blocks and what they did. */
        private static void leave(AbstractContraptionEntity e, Collection<BlockPos> all) {
            Contraption c = e.getContraption();
            Set<BlockPos> at = new HashSet<>(all);
            c.getActors().removeIf(a -> at.contains(a.left.pos()));
            c.getInteractors().keySet().removeAll(at);
            Multimap<BlockPos, StructureBlockInfo> parts = parts(c);
            for (BlockPos k : List.copyOf(parts.keySet())) if (parts.get(k).stream().anyMatch(i -> i == null || at.contains(i.pos())))
                for (StructureBlockInfo i : parts.removeAll(k)) if (i != null) {
                    if (i.nbt() != null) alone(i.nbt());
                    CompoundTag told = c instanceof CreateParts.Blocks b ? b.zentix$tags().get(i.pos()) : null;
                    if (told != null) alone(told);
                }
            for (BlockPos p : at) {
                c.getBlocks().remove(p);
                c.getIsLegacy().removeBoolean(p);
            }
            // half a chest is a chest
            for (BlockPos p : at) for (Direction d : Direction.Plane.HORIZONTAL) {
                var b = c.getBlocks().get(p.relative(d));
                if (b != null && b.state().getBlock() instanceof ChestBlock && b.state().getValue(ChestBlock.TYPE) != ChestType.SINGLE && ChestBlock.getConnectedDirection(b.state()) == d.getOpposite())
                    c.getBlocks().put(b.pos(), new StructureBlockInfo(b.pos(), b.state().setValue(ChestBlock.TYPE, ChestType.SINGLE), b.nbt()));
            }
            c.invalidateColliders();
        }

        static void shows(Entity on, List<BlockPos> at) {
            if (!(on instanceof AbstractContraptionEntity e) || e.getContraption() == null) return;
            leave(e, at);
            e.getContraption().resetClientContraption();
        }

        /** Nobody drives from a seat that is gone, or without the controls before it. */
        private static void drives(CarriageContraption c) {
            c.conductorSeats.entrySet().removeIf(s -> {
                s.getValue().replaceWithParams((was, d) -> was && c.inControl(s.getKey(), d), sides(c));
                return !c.getBlocks().containsKey(s.getKey()) || !s.getValue().either(Boolean::booleanValue);
            });
            c.blockConductors.replaceWithParams((was, d) -> was && c.getBlocks().values().stream().anyMatch(b -> MovingInteractionBehaviour.REGISTRY.get(b.state()) instanceof ConductorBlockInteractionBehavior i && i.isValidConductor(b.state()) && c.inControl(b.pos(), d)), sides(c));
        }

        private static Couple<Direction> sides(CarriageContraption c) {
            return Couple.create(c.getAssemblyDirection(), c.getAssemblyDirection().getOpposite());
        }

        /** What this one carries and has nothing to hold it by any more: a machine on a bearing of its own, and a clock's minute hand, whose shaft goes through the hub of the hour hand. All of it hangs on nothing. */
        private static List<Gone> hung(ServerLevel level, AbstractContraptionEntity e, Contraption c, Set<BlockPos> go, Set<BlockPos> loose) {
            List<AbstractContraptionEntity> fall = new ArrayList<>();
            for (Entity on : e.getPassengers()) {
                BlockPos holds = on instanceof AbstractContraptionEntity ? c.getBearingPosOf(on.getUUID()) : null;
                if (holds == null) continue;
                boolean held = false;
                for (Direction d : Direction.values()) {
                    BlockPos p = holds.relative(d.getOpposite());
                    var b = c.getBlocks().get(p);
                    held |= b != null && !go.contains(p) && !loose.contains(p) && b.state().getBlock() instanceof BearingBlock && b.state().getValue(BearingBlock.FACING) == d;
                }
                if (!held) fall.add((AbstractContraptionEntity) on);
            }
            BlockEntity by = e instanceof CreateParts.Led l ? l.zentix$by() : null;
            AbstractContraptionEntity hand = by == null || !(c instanceof ClockworkContraption k) || k.handType != ClockworkContraption.HandType.HOUR ? null : hand(e, by);
            if (hand != null) {
                Direction out = by.getBlockState().getValue(BlockStateProperties.FACING);
                for (int i = ((ClockworkContraption) hand.getContraption()).offset - 1; i >= 0; i--) {
                    BlockPos p = BlockPos.ZERO.relative(out, i);
                    if (!go.contains(p) && !loose.contains(p) && c.getBlocks().containsKey(p)) continue;
                    fall.add(hand);
                    break;
                }
            }
            List<Gone> out = new ArrayList<>();
            for (AbstractContraptionEntity sub : fall) {
                Craft.Pose as = pose(new Moving(sub, null, null), Vec3.atCenterOf(BlockPos.ZERO));
                for (StructureBlockInfo b : List.copyOf(sub.getContraption().getBlocks().values())) if (is(b)) out.add(gone(sub, sub.getContraption(), sub.getContraption().getStorage(), b, true, as));
                sub.ejectPassengers();
                // never made to get off: Create lays down what does
                sub.discard();
            }
            return out;
        }

        /**
         * What these leave without a hold: no way of faces and edges joins it any more to what carries the machine, and it did before. A carriage is carried by its bogeys, what a piston pushes by the rod where it goes
         * through the piston, a machine on carts by them, the rest by the block at 0, 0, 0, which its bearing, rope or shaft holds. A carriage without a bogey lies where it is, the largest part of it.
         */
        private static Set<BlockPos> loose(AbstractContraptionEntity e, Contraption c, Set<BlockPos> go) {
            boolean train = c instanceof CarriageContraption;
            BlockEntity piston = c instanceof PistonContraption && e instanceof CreateParts.Led l ? l.zentix$by() : null;
            Vec3 through = piston == null ? null : e.toLocalVector(Vec3.atCenterOf(piston.getBlockPos()), 1);
            Set<BlockPos> left = new HashSet<>();
            boolean held = false;
            Set<BlockPos> holds = new HashSet<>();
            for (StructureBlockInfo b : c.getBlocks().values()) {
                if (b.state().isAir()) continue;
                boolean holder = train ? b.state().getBlock() instanceof AbstractBogeyBlock<?> : c instanceof PistonContraption ? rod(b.state().getBlock()) && (through == null || through.distanceTo(Vec3.atCenterOf(b.pos())) < 1) : c instanceof MountedContraption ? b.state().is(CART) : b.pos().equals(BlockPos.ZERO);
                held |= holder;
                if (go.contains(b.pos())) continue;
                left.add(b.pos());
                if (holder) holds.add(b.pos());
            }
            List<List<BlockPos>> parts = new ArrayList<>();
            List<BlockPos> largest = List.of();
            while (!left.isEmpty()) {
                List<BlockPos> one = new ArrayList<>(List.of(left.iterator().next()));
                left.remove(one.getFirst());
                boolean stays = holds.contains(one.getFirst()), cut = false;
                for (int i = 0; i < one.size(); i++) for (BlockPos n : BlockPos.betweenClosed(one.get(i).offset(-1, -1, -1), one.get(i).offset(1, 1, 1))) if (n.distManhattan(one.get(i)) < 3) {
                    cut |= go.contains(n);
                    if (!left.remove(n)) continue;
                    BlockPos p = n.immutable();
                    one.add(p);
                    stays |= holds.contains(p);
                }
                if (one.size() > largest.size()) largest = one;
                // what hung so before hangs on by something of Create's own, a chassis
                if (!stays && cut) parts.add(one);
            }
            Set<BlockPos> loose = new LinkedHashSet<>();
            // a cart's mark is no block, and stays with the cart
            parts.forEach(l -> l.removeIf(p -> !is(c.getBlocks().get(p))));
            for (List<BlockPos> l : parts) if (!(l == largest && holds.isEmpty() && (train || !held))) loose.addAll(l);
            return loose;
        }

        private static boolean rod(Block b) {
            return b instanceof MechanicalPistonHeadBlock || b instanceof PistonExtensionPoleBlock;
        }
    }
}
