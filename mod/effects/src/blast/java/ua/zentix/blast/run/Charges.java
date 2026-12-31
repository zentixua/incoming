package ua.zentix.blast.run;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.blast.law.Charge;

/**
 * Lit TNT in thousands. Each looks at all the others when it goes off, so ten thousand lit by one blast hold the server up for many seconds, in the game as with us.
 * Those that lie side by side are lit as one that counts for them all: it is what so many TNT in one place are to the game and to our laws, with the kilograms of all
 * and the push of all. The way is that of the mod TNT Optimizer, which merges close TNT past a number; here the many keep their strength, and it goes by number
 * alone, never by how late the server is. A few hundred stay as they are.
 */
public final class Charges {
    /** So many lit by one blast, or due in one tick of a world, are each a TNT of its own: no cannon has more (est.). */
    static final int EACH = 512;
    /** Of more than that one blast lights about so many at most. */
    private static final int MOST = 1500;
    /** Gone off in a tick before the others are looked at. */
    private static final int LOOKS = 64;
    /** Kept with the entity, saved too. */
    private static final String KEY = "zentix_charges";

    private Charges() {}

    /** How many TNT an entity is. */
    public static int of(@Nullable Entity e) {
        return e instanceof PrimedTnt && e.getPersistentData().contains(KEY) ? Math.max(1, e.getPersistentData().getInt(KEY)) : 1;
    }

    private static void set(PrimedTnt tnt, int n) {
        if (n > 1) tnt.getPersistentData().putInt(KEY, n);
    }

    /** Whether lit TNT goes off by our laws; else the game would give the many the strength of one. */
    private static boolean ours(ServerLevel level, PrimedTnt tnt) {
        return Rays.takes(level, new Explosion(level, tnt, tnt.getX(), tnt.getY(), tnt.getZ(), (float) Heap.POWER, false, Explosion.BlockInteraction.DESTROY_WITH_DECAY));
    }

    /**
     * Lights the TNT among blocks that a blast sets off, if it is very many, and takes it out of the list. With the game's own fuse for TNT lit by an explosion.
     *
     * @param own places that answer an explosion themselves
     */
    static void light(ServerLevel level, BlockWriter writer, List<BlockPos> own, Explosion by) {
        if (own.size() <= EACH || !by.interactsWithBlocks()) return;
        List<BlockPos> tnt = new ArrayList<>();
        for (BlockPos p : own) if (writer.ready(p) && level.getBlockState(p).is(Blocks.TNT)) tnt.add(p);
        if (tnt.size() <= EACH || !ours(level, new PrimedTnt(level, by.center().x, by.center().y, by.center().z, null))) return;
        BlockWriter.Portion portion = new BlockWriter.Portion();
        BlockState air = Blocks.AIR.defaultBlockState();
        for (BlockPos p : tnt) portion.add(p, level.getBlockState(p), air);
        List<BlockPos> lit = writer.set(portion);
        writer.wake(lit);
        own.removeAll(new HashSet<>(tnt));
        int side = side(lit.size(), MOST);
        Map<BlockPos, List<BlockPos>> together = new LinkedHashMap<>();
        for (BlockPos p : lit) together.computeIfAbsent(cell(p, side), k -> new ArrayList<>()).add(p);
        LivingEntity who = by.getIndirectSourceEntity();
        for (List<BlockPos> some : together.values()) {
            BlockPos at = middle(some);
            PrimedTnt one = new PrimedTnt(level, at.getX() + .5, at.getY(), at.getZ() + .5, who);
            int fuse = one.getFuse();
            one.setFuse(level.random.nextInt(fuse / 4) + fuse / 8);
            set(one, some.size());
            level.addFreshEntity(one);
        }
    }

    /** The one of them nearest to the middle of all: a place that was TNT is free now. */
    private static BlockPos middle(List<BlockPos> some) {
        double x = 0, y = 0, z = 0;
        for (BlockPos p : some) {
            x += p.getX() + .5;
            y += p.getY() + .5;
            z += p.getZ() + .5;
        }
        int n = some.size();
        BlockPos best = some.getFirst();
        for (BlockPos p : some) if (p.distToCenterSqr(x / n, y / n, z / n) < best.distToCenterSqr(x / n, y / n, z / n) - 1e-9) best = p;
        return best;
    }

    /** One goes off. After a few dozen in one tick the others due in it are looked at: if they are very many, those side by side go off as one. */
    public static void goesOff(PrimedTnt tnt) {
        if (!(tnt.level() instanceof ServerLevel level) || tnt.getClass() != PrimedTnt.class) return;
        if (Blasts.ALL.lit(level) == LOOKS && ours(level, tnt)) join(level);
    }

    /** Lit TNT that knows whether it has had its turn in this tick: with a fuse of one it is due now if not, else in the next. */
    public interface Turn {
        boolean zentix$had(long tick);
    }

    /** Before they push each other apart. */
    private static void join(ServerLevel level) {
        List<PrimedTnt> due = new ArrayList<>();
        for (PrimedTnt t : level.getEntities(EntityType.TNT, t -> t.isAlive() && t.getClass() == PrimedTnt.class && t.getFuse() <= 1
                && t instanceof Turn turn && !turn.zentix$had(level.getGameTime()) && level.isPositionEntityTicking(t.blockPosition()))) due.add(t);
        if (LOOKS + due.size() <= EACH) return;
        int side = side(due.size(), EACH);
        Map<Place, PrimedTnt> first = new HashMap<>();
        for (PrimedTnt t : due) {
            PrimedTnt one = first.putIfAbsent(new Place(cell(t.blockPosition(), side), t.getOwner()), t);
            if (one == null) continue;
            set(one, of(one) + of(t));
            t.discard();
        }
    }

    private record Place(BlockPos cell, @Nullable LivingEntity owner) {}

    /** Blocks along a cell whose TNT is one, so that so many fill about {@code most} cells. */
    private static int side(int tnt, int most) {
        return Math.max(2, (int) Math.ceil(Math.cbrt((double) tnt / most)));
    }

    private static BlockPos cell(BlockPos p, int side) {
        return new BlockPos(Math.floorDiv(p.getX(), side), Math.floorDiv(p.getY(), side), Math.floorDiv(p.getZ(), side));
    }

    /** Kilograms of an explosion of the game: of all the TNT its entity is. */
    static double kg(Explosion x) {
        return kg(x.radius(), of(x.getDirectSourceEntity()));
    }

    /** So many charges of this power in one. */
    static double kg(double power, int n) {
        return Charge.held(Charge.ofPower(power) * n);
    }
}
