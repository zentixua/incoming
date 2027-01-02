package ua.zentix.base.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.inside.Claims;
import ua.zentix.base.inside.Grains;
import ua.zentix.base.inside.Hush;
import ua.zentix.base.inside.Shots;
import ua.zentix.base.inside.Spills;

/**
 * The only way a part changes the world. It asks claim protection as an explosion of the event's cause, never touches a chunk that is not ready, and
 * leaves alone a block that is no longer the one the law decided about. One writer for one event: a place it was refused once stays refused to the end.
 * What {@link WorldRules} forbid is for the part to know. Server thread.
 */
public final class BlockWriter {
    /** Clients see it, neighbours keep their shape and do not react: a law decided all of it. */
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private static final List<BiConsumer<ServerLevel, List<BlockPos>>> WATCHERS = new CopyOnWriteArrayList<>();

    /**
     * For a mod that keeps something about blocks beside the game (pictures of far terrain, light at the edge of what is loaded): is told the places after
     * each change (after {@link #wake}, those that may have reacted), in the same call, while their chunks are certainly in memory. At setup; the server's thread.
     */
    public static void watch(BiConsumer<ServerLevel, List<BlockPos>> told) {
        WATCHERS.add(told);
    }

    /** Keeps what stood where, so that it can be put back. */
    @FunctionalInterface
    public interface Log {
        /** @param held what the block that stood there kept, a chest its things; null: it kept nothing */
        void changed(ServerLevel level, BlockPos at, BlockState was, BlockState now, @Nullable CompoundTag held, Cause cause);
    }

    private static final List<Log> LOGS = new CopyOnWriteArrayList<>();

    /**
     * For a mod that keeps a block log: is told each block of the world that {@link #set} and {@link #logged} change, for no event of the game tells of these. What goes the
     * game's own way ({@link #exploded}, {@link #wake}) it hears from the game. In the tick, block by block: only take it down. At setup; the server's thread.
     */
    public static void log(Log log) {
        LOGS.add(log);
    }

    /**
     * A change of one block that a mod makes past this writer and the game's own ways, told to the {@link #log}s. The cause is asked for only if there is one.
     *
     * @return what {@code change} did: whether it changed the block
     */
    public static boolean logged(ServerLevel level, BlockPos at, Supplier<Cause> cause, BooleanSupplier change) {
        // before it goes: a chest that is gone has spilled
        return logged(level, at, held(level, at), cause, change);
    }

    private static boolean logged(ServerLevel level, BlockPos at, @Nullable CompoundTag held, Supplier<Cause> cause, BooleanSupplier change) {
        BlockState was = LOGS.isEmpty() ? null : level.getBlockState(at);
        if (!change.getAsBoolean()) return false;
        Hung.changed(level, at);
        if (was == null) return true;
        BlockState now = level.getBlockState(at);
        if (now != was) {
            Cause by = cause.get();
            BlockPos place = at.immutable();
            for (Log l : LOGS) l.changed(level, place, was, now, held, by);
        }
        return true;
    }

    /** What a block keeps, for {@link Portion#add(BlockPos, BlockState, BlockState, CompoundTag)}; null: nothing, or nobody keeps a log. */
    public static @Nullable CompoundTag held(ServerLevel level, BlockPos at) {
        if (LOGS.isEmpty() || !level.getBlockState(at).hasBlockEntity()) return null;
        BlockEntity inside = level.getBlockEntity(at);
        try {
            return inside == null ? null : inside.saveWithoutMetadata(level.registryAccess());
        } catch (RuntimeException e) {
            // another mod's block that cannot save itself: the game leaves it out of the chunk too, and a log must not stop a fall
            return null;
        }
    }

    private static List<BlockPos> tell(ServerLevel level, List<BlockPos> changed) {
        for (BlockPos p : changed) Hung.changed(level, p);
        if (!changed.isEmpty()) for (var w : WATCHERS) w.accept(level, Collections.unmodifiableList(changed));
        return changed;
    }

    private final ServerLevel level;
    private final Cause cause;
    private final Claims claims;

    private BlockWriter(ServerLevel level, Cause cause) {
        this.level = level;
        this.cause = cause;
        claims = new Claims(level, cause);
    }

    public static BlockWriter of(ServerLevel level, Cause cause) {
        return new BlockWriter(level, cause);
    }

    /** Whether the place may be changed. One question to every claim mod: ask for many at once with {@link #filter}. */
    public boolean may(BlockPos at) {
        List<BlockPos> one = new ArrayList<>(List.of(at));
        filter(one);
        return !one.isEmpty();
    }

    /**
     * Whether everything a change here may touch is in memory: the chunk and those round it, which the neighbours' reactions read. A place that is not ready
     * is refused by every call of the writer; this tells "come back later" from "protected".
     */
    public boolean ready(BlockPos at) {
        return claims.ready(at);
    }

    /** Takes out of the list what may not be changed. */
    public void filter(List<BlockPos> at) {
        claims.filter(at);
    }

    /**
     * The place was refused not to a question but in the event's own explosion: no other writer of the event would learn of it, so its chunk is closed to them all.
     * Only for an event that has its id for itself; one that shares it with later ones would find the chunk closed until the server stops.
     */
    public void close(BlockPos at) {
        claims.close(at);
    }

    /** Whether the place's chunk was {@link #close}d to the event. Asks nobody. */
    public boolean closed(BlockPos at) {
        return claims.closed(at);
    }

    /** Takes out of the list the bodies claims protect from such an event. */
    public void spare(List<? extends Entity> bodies) {
        claims.spare(bodies);
    }

    /** Changes that go into the world together, in the order added. */
    public static final class Portion {
        private final List<BlockPos> at = new ArrayList<>();
        private final List<BlockState> was = new ArrayList<>(), to = new ArrayList<>();
        private final List<CompoundTag> held = new ArrayList<>();

        public Portion add(BlockPos place, BlockState was, BlockState to) {
            return add(place, was, to, null);
        }

        /** @param held for the {@link #log}s, what the block kept before the caller took something out of it ({@link BlockWriter#held}); null: what it keeps when it is written */
        public Portion add(BlockPos place, BlockState was, BlockState to, @Nullable CompoundTag held) {
            this.held.add(held);
            at.add(place.immutable());
            this.was.add(was);
            this.to.add(to);
            return this;
        }

        public int size() {
            return at.size();
        }
    }

    /**
     * Writes what may be written; a chest that goes spills where it stood. Neighbours do not react: {@link #wake} them when the event is over.
     *
     * @return the places changed, in order
     */
    public List<BlockPos> set(Portion portion) {
        List<BlockPos> asked = new ArrayList<>(portion.at);
        filter(asked);
        List<BlockPos> done = new ArrayList<>(asked.size());
        Grains.during(level, () -> write(portion, asked, done));
        return tell(level, done);
    }

    private void write(Portion portion, List<BlockPos> asked, List<BlockPos> done) {
        for (int i = 0, k = 0; i < portion.at.size() && k < asked.size(); i++) {
            BlockPos p = portion.at.get(i);
            if (!p.equals(asked.get(k))) continue;
            k++;
            BlockState was = level.getBlockState(p);
            if (!was.is(portion.to.get(i).getBlock())) Pois.known(level, p, was);
            if (!was.is(portion.was.get(i).getBlock())) continue;
            BlockState to = portion.to.get(i);
            CompoundTag held = portion.held.get(i);
            if (logged(level, p, held == null ? held(level, p) : held, () -> cause, () -> level.setBlock(p, to, FLAGS))) {
                Shots.changed(level, p);
                done.add(p);
            }
        }
    }

    /**
     * What stands there with all it keeps, so that it can be put elsewhere; null: nothing beside the block itself. A machine that cannot save itself has nothing, as in the game's own save.
     */
    public static @Nullable CompoundTag whole(ServerLevel level, BlockPos at) {
        if (!level.getBlockState(at).hasBlockEntity()) return null;
        BlockEntity inside = level.getBlockEntity(at);
        try {
            return inside == null ? null : inside.saveWithId(level.registryAccess());
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * Puts one block in the place of another, neither of which breaks: a chest that is lifted out keeps its things and spills none, and one that is laid down has those of {@code holds}. Neighbours do
     * not react until they are told ({@link #wake}), and whoever watches hears of it then.
     *
     * @param holds as {@link #whole} gave it
     * @return false: claims keep the place, its chunk is not ready, or the game would not have the block there
     */
    public boolean put(BlockPos at, BlockState to, @Nullable CompoundTag holds) {
        if (!may(at)) return false;
        BlockState was = level.getBlockState(at);
        if (!was.is(to.getBlock())) Pois.known(level, at, was);
        CompoundTag held = held(level, at);
        boolean[] done = {false};
        Grains.during(level, () -> done[0] = logged(level, at, held, () -> cause, () -> {
            // the loader's own way to say that blocks are only being put: one that has lost its hold and goes by itself as its inside is taken drops nothing, for it is in the hand
            boolean before = level.restoringBlockSnapshots;
            level.restoringBlockSnapshots = true;
            try {
                // gone before its block is: a container spills what its block entity still has
                if (was.hasBlockEntity()) level.getChunkAt(at).removeBlockEntity(at);
                return level.setBlock(at, to, FLAGS) || to != was && level.getBlockState(at) == to;
            } finally {
                level.restoringBlockSnapshots = before;
            }
        }));
        Shots.changed(level, at);
        if (!done[0]) return false;
        BlockEntity inside = holds == null ? null : level.getBlockEntity(at);
        if (inside != null) {
            inside.loadWithComponents(holds, level.registryAccess());
            inside.setChanged();
            // what it shows, a sign's text or a banner's pattern, goes to the players with the block
            level.sendBlockUpdated(at, to, to, Block.UPDATE_CLIENTS);
        }
        return true;
    }

    /**
     * Lifts one block out with all it keeps ({@link #put} of air). What is one thing with it, the rest of a machine or the other half of a door, goes at once by the game's and its author's own rule, and what was in
     * that rest falls out there: lifted one after another without this, each part would take the whole along, or the rest would stand as a ghost.
     *
     * @return false: claims keep the place, or its chunk is not ready
     */
    public boolean lift(BlockPos at) {
        // nothing is read of a place that is not in memory
        if (!may(at)) return false;
        BlockState was = level.getBlockState(at);
        boolean parts = was.hasBlockEntity() && beside(at, was);
        CompoundTag kept = parts ? whole(level, at) : null;
        if (!put(at, Blocks.AIR.defaultBlockState(), null)) return false;
        Grains.during(level, () -> {
            if (parts) gone(at, was, kept);
            rest(at, was);
        });
        return true;
    }

    /**
     * As {@link #set} for one block that keeps something, whose things have been given out: what is one with it goes at once by the game's and its author's rule, before the next of its parts is looked at.
     *
     * @param held as {@link Portion#add(BlockPos, BlockState, BlockState, CompoundTag)} has it
     * @return the place, or nothing if it did not change
     */
    public List<BlockPos> leaves(BlockPos at, BlockState was, BlockState to, @Nullable CompoundTag held) {
        List<BlockPos> done = set(new Portion().add(at, was, to, held));
        if (!done.isEmpty()) Grains.during(level, () -> rest(at, was));
        return done;
    }

    /** What stands beside a block that has just gone and may be one thing with it hears of it, as in the game. */
    private void rest(BlockPos at, BlockState was) {
        BlockState now = level.getBlockState(at);
        for (Direction d : Direction.values()) {
            BlockPos beside = at.relative(d);
            if (!loaded(beside)) continue;
            BlockState is = level.getBlockState(beside);
            if (is.isAir() || !is.is(was.getBlock()) && !is.hasBlockEntity() && !was.hasBlockEntity()) continue;
            // only what cannot be without it goes now; a pane or a chest that merely takes another shape does so when all are told (wake), for a law has decided about it as it stands
            if (is.updateShape(d.getOpposite(), now, level, beside, at).isAir()) {
                Pois.known(level, beside, is);
                level.destroyBlock(beside, true);
            } else if (is.hasBlockEntity() || was.hasBlockEntity()) level.neighborChanged(beside, was.getBlock(), at);
        }
    }

    private boolean loaded(BlockPos at) {
        return level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4) != null;
    }

    /** Whether something stands beside it that may be one machine with it: more of the same block, or another of the same mod that keeps something too. */
    private boolean beside(BlockPos at, BlockState was) {
        String mod = was.getBlockHolder().getRegisteredName().split(":")[0];
        for (Direction d : Direction.values()) {
            BlockPos beside = at.relative(d);
            if (!loaded(beside)) continue;
            BlockState is = level.getBlockState(beside);
            if (is.hasBlockEntity() && (is.is(was.getBlock()) || is.getBlockHolder().getRegisteredName().startsWith(mod + ":"))) return true;
        }
        return false;
    }

    /**
     * Mods clear the rest of a machine as one of its blocks goes, by what that block knows of the others. So it goes once more, by its author's rule, with all it knew but without what it kept: that is in the hand.
     */
    private void gone(BlockPos at, BlockState was, @Nullable CompoundTag kept) {
        if (kept == null) return;
        LevelChunk chunk = level.getChunkAt(at);
        BlockState now = level.getBlockState(at);
        Hush.empty(level, at, () -> {
            swap(level, chunk, at, was, (CompoundTag) emptied(kept));
            chunk.setBlockState(at, now, false);
        });
    }

    /** The same without any thing in it, and without the numbers under which some mods keep things beside the world. */
    private static Tag emptied(Tag tag) {
        if (tag instanceof CompoundTag c) {
            CompoundTag out = new CompoundTag();
            for (String k : c.getAllKeys()) {
                Tag t = c.get(k);
                // what a furnace owes in experience is in the hand as well
                if (k.equals("RecipesUsed") || t instanceof IntArrayTag i && i.size() == 4 || t instanceof CompoundTag x && thing(x)) continue;
                out.put(k, emptied(t));
            }
            return out;
        }
        if (tag instanceof ListTag l) {
            ListTag out = new ListTag();
            for (Tag t : l) if (!(t instanceof CompoundTag x && thing(x))) out.add(emptied(t));
            return out;
        }
        return tag.copy();
    }

    private static boolean thing(CompoundTag c) {
        return c.contains("id", Tag.TAG_STRING) && (c.contains("count") || c.contains("Count"));
    }

    /** Whether the game would leave a block just laid there: half a door or a bed does not stand alone. */
    public static boolean stands(ServerLevel level, BlockPos at) {
        BlockState is = level.getBlockState(at);
        return is.isAir() || !Block.updateFromNeighbourShapes(is, level, at).isAir();
    }

    /**
     * Lets a block that is nowhere in the world break at a place by its own rule and the game's: what it drops and what it kept fall out there. What stands at the place stays as it is, and no client sees
     * the block there. It has to be in the world for that moment: a lectern, a furnace or a mod's machine gives up what it holds only as it leaves its place.
     */
    public static void breaks(ServerLevel level, BlockPos at, BlockState block, @Nullable CompoundTag holds) {
        if (block.isAir() || level.isOutsideBuildHeight(at) || !Claims.ready(level, at)) return;
        LevelChunk chunk = level.getChunkAt(at);
        BlockState stands = level.getBlockState(at);
        CompoundTag keeps = whole(level, at);
        Grains.during(level, () -> {
            swap(level, chunk, at, block, holds);
            // it has stood there for no tick, and some machines look at what they were loaded with only when it is asked for (Create's deployer)
            if (holds != null) level.getCapability(Capabilities.ItemHandler.BLOCK, at, null);
            if (level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)) Block.dropResources(block, level, at, level.getBlockEntity(at));
            chunk.setBlockState(at, Blocks.AIR.defaultBlockState(), false);
            if (!stands.isAir()) swap(level, chunk, at, stands, keeps);
        });
        Shots.changed(level, at);
    }

    /** A block that is nowhere in the world and breaks at a place of it. {@code holds}: what its inside is made of; {@code goods}: puts into that what was kept elsewhere. */
    public record Guest(BlockPos at, BlockState is, @Nullable CompoundTag holds, @Nullable Consumer<BlockEntity> goods) {}

    /**
     * As {@link #exploded}, for blocks that are nowhere in the world: each stands for that moment in free air at its place or beside it, so its own reaction, drops and things are those of a block that was hit there. Claims
     * are not asked: they were as it left where it was.
     */
    public static void exploded(ServerLevel level, List<Guest> all, Explosion explosion) {
        List<Drop> drops = new ArrayList<>();
        Grains.during(level, () -> {
            for (Guest g : all) {
                BlockPos at = free(level, g.at);
                // only where nothing is in memory
                if (at == null) continue;
                BlockState stood = level.getBlockState(at);
                LevelChunk chunk = level.getChunkAt(at);
                swap(level, chunk, at, g.is, g.holds);
                BlockEntity inside = level.getBlockEntity(at);
                if (inside != null) {
                    if (g.goods != null) g.goods.accept(inside);
                    level.getCapability(Capabilities.ItemHandler.BLOCK, at, null);
                }
                g.is.onExplosionHit(level, at, explosion, (stack, place) -> drop(drops, stack, place));
                // a block that will not go by an explosion, or that leaves something in its place
                if (level.getBlockState(at) != stood) level.setBlock(at, stood, FLAGS);
                Shots.changed(level, at);
            }
        });
        for (Drop d : drops) Block.popResource(level, d.at, d.stack);
    }

    /** The nearest place with nothing in it, else with water or grass, else over all that stands there; null: its chunk is not ready. */
    private static @Nullable BlockPos free(ServerLevel level, BlockPos at) {
        BlockPos wet = null;
        for (BlockPos p : BlockPos.withinManhattan(at, 3, 5, 3)) {
            if (level.isOutsideBuildHeight(p) || !Claims.ready(level, p)) continue;
            BlockState s = level.getBlockState(p);
            if (s.isAir()) return p.immutable();
            if (wet == null && s.canBeReplaced() && !s.hasBlockEntity()) wet = p.immutable();
        }
        if (wet != null || !Claims.ready(level, at)) return wet;
        for (BlockPos.MutableBlockPos p = at.mutable(); !level.isOutsideBuildHeight(p); p.move(Direction.UP)) if (level.getBlockState(p).isAir()) return p.immutable();
        return null;
    }

    /** One for another without either of them noticing. */
    private static void swap(ServerLevel level, LevelChunk chunk, BlockPos at, BlockState to, @Nullable CompoundTag holds) {
        chunk.removeBlockEntity(at);
        // the loader's own way to hold back what a block does when it is placed
        boolean before = level.captureBlockSnapshots;
        level.captureBlockSnapshots = true;
        try {
            chunk.setBlockState(at, to, false);
        } finally {
            level.captureBlockSnapshots = before;
        }
        BlockEntity inside = holds == null ? null : level.getBlockEntity(at);
        if (inside != null) inside.loadWithComponents(holds, level.registryAccess());
    }

    /**
     * Removes blocks as an explosion does: the block's own reaction (TNT lights), drops by the explosion's rule, contents fall out. Protected places
     * are left, and so is a place where another block stands than in the window the law decided by. The drops of one call are put together; with
     * {@code KEEP} and {@code TRIGGER_BLOCK} explosions nothing goes.
     *
     * @return the places that changed
     */
    public List<BlockPos> exploded(BlockWindow decided, List<BlockPos> at, Explosion explosion) {
        List<BlockPos> asked = new ArrayList<>(at);
        filter(asked);
        List<BlockPos> done = new ArrayList<>(asked.size());
        Grains.during(level, () -> done.addAll(explode(decided, asked, explosion, p -> p)));
        return tell(level, done);
    }

    /**
     * As {@link #exploded}, for blocks of a craft, given where they lie in its frame. Protection is asked about the places they have in the world now; the
     * drops fall there. Those who {@link #watch} the world's blocks are not told: these are not among them. A craft above or below the world's bounds stays whole. Sable sees each block go and makes of the rest what it will.
     *
     * @param craft {@link Craft#uniqueId}: a place that belongs to another craft by now, or to none, is left
     */
    public List<BlockPos> explodedOn(UUID craft, BlockWindow decided, List<BlockPos> at, Explosion explosion) {
        List<BlockPos> asked = on(craft, at), done = new ArrayList<>(asked.size());
        Grains.during(level, () -> done.addAll(explode(decided, asked, explosion, this::there)));
        for (BlockPos p : done) Hung.changed(level, p);
        return done;
    }

    /** Which blocks of a craft may be broken, given where they lie in its frame: as {@link #explodedOn} asks. */
    public List<BlockPos> on(UUID craft, List<BlockPos> at) {
        Map<BlockPos, List<BlockPos>> by = new LinkedHashMap<>();
        // no ready(): round a craft's plot there are no chunks, and Sable answers for them
        for (BlockPos p : at) if (level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) != null && craft.equals(Craft.containingId(level, new ChunkPos(p)))) by.computeIfAbsent(there(p), k -> new ArrayList<>()).add(p);
        List<BlockPos> asked = new ArrayList<>(by.keySet()), open = new ArrayList<>();
        filter(asked);
        for (BlockPos p : asked) open.addAll(by.get(p));
        return open;
    }

    private static final int HEARD = 8;

    /**
     * Breaks these blocks of a craft without an explosion: contents and drops fall out as when a block loses its hold. Asks as {@link #on} does; a place where
     * another block stands than in the window the law decided by is left. The drops of one call are put together.
     */
    public List<BlockPos> brokenOn(UUID craft, BlockWindow decided, List<BlockPos> at) {
        return brokenOn(craft, decided, at, true);
    }

    /** As {@link #brokenOn}, but they come whole into the hands of who asks: nothing drops of them, and nothing is heard. Not for what has something in it. */
    public List<BlockPos> takenFrom(UUID craft, BlockWindow decided, List<BlockPos> at) {
        return brokenOn(craft, decided, at, false);
    }

    private List<BlockPos> brokenOn(UUID craft, BlockWindow decided, List<BlockPos> at, boolean spills) {
        List<BlockPos> done = new ArrayList<>();
        List<Drop> drops = new ArrayList<>();
        boolean falls = spills && level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS);
        for (BlockPos p : on(craft, at)) {
            BlockState was = level.getBlockState(p);
            if (was.isAir() || !was.is(decided.at(p.getX(), p.getY(), p.getZ()).getBlock())) continue;
            Pois.knownAround(level, p, was);
            List<ItemStack> out = falls ? Block.getDrops(was, level, p, level.getBlockEntity(p)) : List.of();
            if (!level.setBlock(p, was.getFluidState().createLegacyBlock(), Block.UPDATE_ALL)) continue;
            for (ItemStack s : out) drop(drops, s, there(p));
            // the sound and bits of a few are enough for all of them
            if (spills && done.size() < HEARD) level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, p, Block.getId(was));
            Shots.changedAround(level, p);
            Hung.changed(level, p);
            done.add(p);
        }
        for (Drop d : drops) Block.popResource(level, d.at, d.stack);
        return done;
    }

    private BlockPos there(BlockPos plot) {
        return BlockPos.containing(Craft.toWorld(level, Vec3.atCenterOf(plot)));
    }

    private List<BlockPos> explode(BlockWindow decided, List<BlockPos> asked, Explosion explosion, UnaryOperator<BlockPos> falls) {
        List<BlockPos> done = new ArrayList<>(asked.size());
        if (!explosion.interactsWithBlocks()) return done;
        List<Drop> drops = new ArrayList<>();
        for (BlockPos p : asked) {
            BlockState was = level.getBlockState(p);
            // the block, not its state: a fence lets go of a neighbour that went before it
            if (was.isAir() || !was.is(decided.at(p.getX(), p.getY(), p.getZ()).getBlock())) continue;
            Pois.knownAround(level, p, was);
            was.onExplosionHit(level, p, explosion, (stack, place) -> drop(drops, stack, falls.apply(place)));
            if (level.getBlockState(p) != was) {
                Shots.changedAround(level, p);
                done.add(p);
            }
        }
        for (Drop d : drops) Block.popResource(level, d.at, d.stack);
        return done;
    }

    /** Lets the neighbours of changed places react as the game does: sand over them falls, water flows, a torch drops, wire goes dark. Sand that hung in the air before hangs on. What drops is put together as of an explosion. */
    public void wake(List<BlockPos> changed) {
        List<BlockPos> touched = new ArrayList<>();
        Spills.together(level, () -> Grains.during(level, () -> react(changed, touched)));
        tell(level, touched);
    }

    /**
     * For a change that a part makes the game's own way, a fire laid: what stands beside it reacts as to {@link #wake}.
     */
    public static void changing(ServerLevel level, Runnable change) {
        Grains.during(level, change);
    }

    private void react(List<BlockPos> changed, List<BlockPos> touched) {
        for (BlockPos p : changed) {
            if (!ready(p)) continue;
            touched.add(p);
            for (Direction d : Direction.values()) touched.add(p.relative(d));
            BlockState now = level.getBlockState(p);
            Pois.knownAround(level, p, now);
            now.updateNeighbourShapes(level, p, Block.UPDATE_ALL);
            level.updateNeighborsAt(p, now.getBlock());
            Shots.changedAround(level, p);
        }
    }

    private record Drop(ItemStack stack, BlockPos at) {}

    /** As vanilla: stacks of up to 16. */
    private static void drop(List<Drop> drops, ItemStack stack, BlockPos at) {
        for (int i = 0; i < drops.size(); i++) {
            Drop d = drops.get(i);
            if (!ItemEntity.areMergable(d.stack, stack)) continue;
            drops.set(i, new Drop(ItemEntity.merge(d.stack, stack, 16), d.at));
            if (stack.isEmpty()) return;
        }
        drops.add(new Drop(stack, at.immutable()));
    }
}
