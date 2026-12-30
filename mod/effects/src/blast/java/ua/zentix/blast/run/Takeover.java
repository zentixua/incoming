package ua.zentix.blast.run;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Consequences;
import ua.zentix.base.api.OwnExplosions;
import ua.zentix.base.api.WorldRules;

/**
 * Makes ordinary explosions, the game's and other mods', go by our laws. The explosion itself is not cancelled: a cancelled one is told
 * to clients all the same, and whoever made it waits for what it reports. In {@link ExplosionEvent.Detonate} its blocks and living
 * bodies are taken from it; everything else it pushes (primed TNT, items, arrows, carts) stays its own, or cannons would shoot
 * elsewhere. The blast itself is then {@link Blasts}'.
 */
public final class Takeover {
    private final ResourceLocation origin;
    private final Predicate<Explosion> ours;
    private final BiPredicate<Explosion, Entity> spared;
    /** The explosion whose event is under way, and its blocks before any listener. */
    private Explosion asked;
    private List<BlockPos> first = List.of();

    /**
     * @param origin whose they are: {@link Consequences} of that mod get their heat
     * @param ours false for an explosion that stays as its author made it
     */
    public Takeover(ResourceLocation origin, Predicate<Explosion> ours) {
        this(origin, ours, (x, body) -> false);
    }

    /** @param spared whom an explosion of ours leaves alone because its author does, by code the game does not know of */
    public Takeover(ResourceLocation origin, Predicate<Explosion> ours, BiPredicate<Explosion, Entity> spared) {
        this.origin = origin;
        this.ours = ours;
        this.spared = spared;
    }

    public void register(IEventBus bus) {
        bus.addListener(EventPriority.HIGHEST, this::before);
        // claims have had their say of blocks and bodies
        bus.addListener(EventPriority.LOWEST, this::detonate);
        Rays.taker(this);
    }

    /** How those it hurts die: the game keeps it to itself, and an exception may go by it. */
    public static DamageSource source(Explosion x) {
        return Author.source(x);
    }

    /** Its blast is ours and so is how it looks and sounds: whoever shows it in a way of its own keeps still. */
    public static boolean took(Explosion x) {
        return Quiet.is(x);
    }

    private boolean takes(ExplosionEvent.Detonate e) {
        return takes(e.getLevel(), e.getExplosion());
    }

    boolean takes(Level level, Explosion x) {
        return level instanceof ServerLevel && x.radius() > 0 && x.getBlockInteraction() != Explosion.BlockInteraction.TRIGGER_BLOCK && !OwnExplosions.is(x) && ours.test(x);
    }

    private void before(ExplosionEvent.Detonate e) {
        if (!takes(e)) return;
        asked = e.getExplosion();
        first = List.copyOf(e.getAffectedBlocks());
    }

    private void detonate(ExplosionEvent.Detonate e) {
        Explosion x = e.getExplosion();
        if (!(e.getLevel() instanceof ServerLevel level) || !takes(e)) return;
        List<LivingEntity> bodies = new ArrayList<>();
        e.getAffectedEntities().removeIf(b -> b instanceof LivingEntity body && bodies.add(body));
        List<BlockPos> blocks = e.getAffectedBlocks(), was = asked == x ? first : List.of();
        LongOpenHashSet shut = new LongOpenHashSet();
        for (BlockPos p : was) shut.add(ChunkPos.asLong(p));
        for (BlockPos p : blocks) shut.remove(ChunkPos.asLong(p));
        Author author = new Author(x, spared);
        Blasts.ALL.add(level, new Blasts.Waiting(author, cause(level, x), x.center(), Charges.kg(x), Charges.of(x.getDirectSourceEntity()) > 1 ? null : bodies, author.weak(level, blocks),
                x.interactsWithBlocks() && (was.isEmpty() || !blocks.isEmpty()), Author.lights(x) && x.interactsWithBlocks() ? List.copyOf(blocks) : List.of(), shut, null));
        // one that spares blocks has no use for the list but to lay fire: that stays the game's
        if (x.interactsWithBlocks()) blocks.clear();
        asked = null;
        first = List.of();
        Quiet.make(x);
    }

    private Cause cause(ServerLevel level, Explosion x) {
        Entity by = x.getDirectSourceEntity();
        return Cause.of(origin, x.getIndirectSourceEntity() instanceof Player p ? p : null, by == null ? null : by.getType(), new WorldRules(x.interactsWithBlocks(), x.interactsWithBlocks(), Author.lights(x) || x.interactsWithBlocks() && level.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK), true, true));
    }
}
