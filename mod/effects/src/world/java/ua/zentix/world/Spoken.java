package ua.zentix.world;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.base.api.Air;
import ua.zentix.laws.core.At;
import ua.zentix.laws.core.Line;
import ua.zentix.laws.said.Outside;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Place;

/** One world of the game, as the language needs it ({@link LawsOf}). */
final class Spoken implements Outside {
    private final LevelLaws laws;
    private final ServerLevel level;
    private final Deeds deeds;
    private final String name;

    Spoken(LevelLaws laws, Deeds deeds) {
        this.laws = laws;
        this.level = laws.level;
        this.deeds = deeds;
        name = LawsOf.name(level);
    }

    @Override
    public String world() {
        return name;
    }

    @Override
    public void soon(Runnable r) {
        laws.soon(r);
    }

    @Override
    public void hear(Line l) {
        laws.hear(l);
    }

    @Override
    public boolean keep(long deed, Cause by, byte[] said) {
        return deeds.keep(deed, by, said);
    }

    @Override
    public void change(long deed, byte[] said) {
        deeds.change(deed, said);
    }

    @Override
    public Cause cause(long deed) {
        return deeds.spoken(deed);
    }

    @Override
    public double @Nullable [] where(Place of) {
        Entity e = level.getEntity(of.frame());
        if (e == null || e.isRemoved()) return null;
        Vec3 at = e.getBoundingBox().getCenter();
        return new double[] {at.x + of.x(), at.y + of.y(), at.z + of.z()};
    }

    @Override
    public int at(long at) {
        LevelChunk c = chunk(At.x(at) >> 4, At.z(at) >> 4);
        return c == null ? -1 : laws.names.of(c.getBlockState(new BlockPos(At.x(at), At.y(at), At.z(at))));
    }

    private @Nullable LevelChunk chunk(int x, int z) {
        if (level.getServer().isSameThread()) return level.getChunkSource().getChunkNow(x, z);
        ChunkHolder h = level.getChunkSource().chunkMap.getVisibleChunkIfPresent(SectionPos.asLong(x, 0, z));
        return h == null ? null : h.getFullChunkFuture().getNow(ChunkHolder.UNLOADED_LEVEL_CHUNK).orElse(null);
    }

    @Override
    public double get(Place at, String word) {
        if (word.equals("speed") || word.equals("wind")) {
            double[] v = way(at, word.equals("speed") ? "speed" : "wind");
            return v == null ? Double.NaN : Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        }
        return Double.NaN;
    }

    @Override
    public double @Nullable [] way(Place at, String word) {
        return switch (word) {
            case "wind" -> {
                Air air = Air.of(level);
                yield new double[] {air.windX(at.y()), 0, air.windZ(at.y())};
            }
            case "speed" -> {
                UUID frame = at.frame();
                Entity e = frame == null ? null : level.getEntity(frame);
                if (e == null) yield null;
                Vec3 v = e.getDeltaMovement().scale(20);
                yield new double[] {v.x, v.y, v.z};
            }
            default -> null;
        };
    }

    @Override
    public void burst(long deed, Cause by, long at, String substance, double kg, boolean given) {
        WorldLaws.goesOff(level, Hand.pos(at), substance, kg, deeds.ours(deed, by), by, given);
    }

    @Override
    public void failed(String what, Throwable t) {
        Base.LOG.error("A mod's own code failed: {}", what, t);
    }
}
