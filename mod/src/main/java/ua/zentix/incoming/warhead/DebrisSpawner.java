package ua.zentix.incoming.warhead;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Craft;
import ua.zentix.incoming.entity.DebrisEntity;
import ua.zentix.incoming.entity.WreckPart;
import ua.zentix.incoming.nuclear.model.CraterModel;
import ua.zentix.incoming.strike.StrikeRules;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Terrain;

import java.util.List;
import java.util.UUID;

/**
 * Debris entities: only pieces the world keeps or that hurt, capped per blast ({@value #PER_BLAST}) and per area ({@value #AREA_CAP}
 * within {@value #AREA_RADIUS} blocks); the visual mass of a blast (curtain grains, clods, dust, fragment hits, litter) is the
 * client's particles from the same laws ({@code BlastEffects}).
 * <ul>
 * <li><b>Ground</b>: the crater's kept clods — the clod share {@value #BOULDER_SHARE} (est.) of its ejected mass (crater volume
 * {@link CraterModel#chargeVolume} × 1600 kg/m³ bulk soil) in pieces of a block (1600 kg), thrown by the
 * Housen law ({@link EjectaLaw}); an intact cohesive face gives chips. Water gives none.</li>
 * <li><b>A craft hit</b> throws the craft's own blocks as chips (at most {@value #CRAFT_CHIPS}, est.), never ground.</li>
 * <li><b>The weapon's own parts</b> that survive its blast ({@link WreckPart#survivors}: an engine, a light wing set, a motor tube),
 * kinetic energy the share {@value #PART_ENERGY} of the charge's (est.), fuel-soaked (burning) where the tank held fuel.</li>
 * <li><b>A shot-down projectile</b> ({@link #wreck}) falls as all its model parts on its own momentum.</li>
 * </ul>
 * No campfires, fire blocks, embers of magma or coal, or metre blocks of concrete for airframe.
 */
public final class DebrisSpawner {
    /** Debris entities one blast may add, and the most within {@link #AREA_RADIUS} blocks of it (est.: entity and network cost). */
    static final int PER_BLAST = 16, AREA_CAP = 64;
    static final double AREA_RADIUS = 48;
    /**
     * Share of the crater's ejected mass in clods (soil, as the client's nearby clods, {@code BlastTarget.Matter}: est.), each kept
     * block standing for a block's worth of them, and the bulk soil density (dry, kg/m³).
     */
    static final double BOULDER_SHARE = 0.5;
    /** Craft blocks one hit throws as chips (est.). */
    static final int CRAFT_CHIPS = 4;
    /** Share of the charge's energy (TNT 4.184 MJ/kg) a surviving part takes as kinetic energy (est.), and the fastest it flies, m/s. */
    static final double PART_ENERGY = 1e-4, PART_MAX_SPEED = 60;
    static final double TNT_J_KG = 4.184e6;
    /** Fuel a surviving engine part carries out of a fuelled weapon's blast, soaked (est.). */
    static final double SOAKED_KG = 1;
    /** Ticks per second: law speeds (m/s) to blocks per tick. */
    private static final double TPS = 20;

    private DebrisSpawner() {}

    /**
     * Debris of a ground blast of {@code weapon} at {@code at} on {@code mat} ({@code onCraft}: the warhead hit a Sable craft); returns
     * the entity count. {@code cause}: the strike's event; null in tests.
     */
    public static int blast(ServerLevel level, WeaponType weapon, Vec3 at, GroundMaterial mat, boolean onCraft, StrikeRules rules,
                            @Nullable UUID owner, @Nullable Cause cause) {
        int room = room(level, at, PER_BLAST);
        if (room <= 0) return 0;
        RandomSource r = level.random;
        double charge = weapon.spec().charge();
        int n = 0;
        if (onCraft) {
            n += craft(level, at, Math.min(room, CRAFT_CHIPS), rules, owner, cause, r);
        } else if (mat != GroundMaterial.WATER) {
            n += clods(level, at, mat, charge, room - n, rules, owner, cause, r);
        }
        double soaked = weapon.spec().fuelAtImpact() > 0 ? SOAKED_KG : 0;
        for (WreckPart p : WreckPart.survivors(weapon)) {
            if (n >= room) break;
            Vec3 v = thrown(charge, p.kg, r);
            level.addFreshEntity(DebrisEntity.wreck(level, at.add(0, 1, 0), p, soaked, v).under(rules, owner).of(cause));
            n++;
        }
        return n;
    }

    /**
     * A projectile shot down in the air: all its model parts ({@link WreckPart#of}, the booster only while attached) fall on its own
     * momentum {@code velocity} (blocks/tick) with the burst's small spread (est. ±0.15 blocks/tick); fuel-soaked parts burn while
     * the weapon carried fuel. No ground: the burst is airborne. The parts carry the projectile's owner ({@code owner}): its body is what
     * falls; the interceptor only chose where. Capped like a blast. Returns the count.
     */
    public static int wreck(ServerLevel level, WeaponType weapon, boolean boosterAttached, boolean bomb, Vec3 at, Vec3 velocity,
                            StrikeRules rules, @Nullable UUID owner) {
        List<WreckPart> parts = WreckPart.of(weapon, boosterAttached, bomb);
        int room = room(level, at, Math.max(PER_BLAST, parts.size()));
        double fuel = weapon.spec().fuelAtImpact();
        RandomSource r = level.random;
        int n = 0;
        for (WreckPart p : parts) {
            if (n >= room) break;
            Vec3 v = velocity.add((r.nextDouble() - 0.5) * 0.3, (r.nextDouble() - 0.5) * 0.3, (r.nextDouble() - 0.5) * 0.3);
            // the airframe holds the tank: it burns with the fuel left (the impact load, est.); engines, wings and doors fall cold
            boolean tank = p == WreckPart.DRONE_BODY || p == WreckPart.SHAHED_238_BODY || p == WreckPart.MISSILE_BODY
                    || p == WreckPart.KH_101_BODY;
            level.addFreshEntity(DebrisEntity.wreck(level, at, p, tank ? fuel : 0, v).under(rules, owner));
            n++;
        }
        return n;
    }

    /**
     * Debris entities this blast may still add at {@code at}: the per-blast limit within the area's, counting only debris in flight (kept
     * wrecks lying there do not silence later blasts, review #855); kept wrecks have their own limit ({@link #retire}).
     */
    static int room(ServerLevel level, Vec3 at, int perBlast) {
        retire(level, at);
        int near = level.getEntitiesOfClass(DebrisEntity.class, new AABB(at, at).inflate(AREA_RADIUS), d -> !d.lying()).size();
        return Math.max(0, Math.min(perBlast, AREA_CAP - near));
    }

    /** Kept wrecks within {@link #KEPT_RADIUS} blocks of a new blast, at most (est.: entity and render cost); past it the oldest go. */
    static final int KEPT_CAP = 128;
    static final double KEPT_RADIUS = 128;

    /** The oldest kept wrecks around {@code at} beyond {@link #KEPT_CAP} are removed, so a battlefield keeps its newest wrecks. */
    static void retire(ServerLevel level, Vec3 at) {
        List<DebrisEntity> kept = level.getEntitiesOfClass(DebrisEntity.class, new AABB(at, at).inflate(KEPT_RADIUS), DebrisEntity::lying);
        if (kept.size() <= KEPT_CAP) return;
        kept.sort(java.util.Comparator.comparingInt(DebrisEntity::age).reversed());
        for (int i = 0; i < kept.size() - KEPT_CAP; i++) kept.get(i).discard();
    }

    /** Kept clods of a {@code charge} kg TNT crater in {@code mat} ({@link #boulders}), at most {@code room}, by the Housen law. */
    private static int clods(ServerLevel level, Vec3 at, GroundMaterial mat, double charge, int room, StrikeRules rules,
                             @Nullable UUID owner, @Nullable Cause cause, RandomSource r) {
        int n = Math.min(room, boulders(charge, mat.soil()));
        if (n <= 0) return 0;
        List<BlockState> states = mat.debris();
        BlockPos face = BlockPos.containing(at.add(0, -1e-5, 0));
        boolean small = Terrain.ready(level, face) && SurfaceBlocks.solid(level, face, level.getBlockState(face))
                && SurfaceBlocks.cohesive(level.getBlockState(face));
        double radius = CraterModel.chargeRadius(charge, mat.soil());
        double[] piece = new double[4];
        for (int i = 0; i < n; i++) {
            EjectaLaw.piece(radius, r::nextDouble, piece);
            double cos = Math.cos(piece[3]), sin = Math.sin(piece[3]);
            Vec3 p = at.add(cos * piece[0], 0.5, sin * piece[0]);
            Vec3 v = new Vec3(cos * piece[1] / TPS, piece[2] / TPS, sin * piece[1] / TPS);
            level.addFreshEntity(DebrisEntity.ground(level, p, states.get(r.nextInt(states.size())), false, true, v, small).under(rules, owner).of(cause));
        }
        return n;
    }

    /** Kept clods of a {@code charge} kg TNT crater in {@code soil}: its boulder share in block-sized pieces ({@link DebrisSpawner}). */
    static int boulders(double charge, CraterModel.Soil soil) {
        return (int) Math.round(CraterModel.chargeVolume(charge, soil) * BOULDER_SHARE);
    }

    /** Exit velocity of a surviving {@code kg} kg part of a {@code charge} kg blast, blocks/tick: its energy share, upward (est. 20–70°). */
    static Vec3 thrown(double charge, double kg, RandomSource r) {
        double v = Math.min(PART_MAX_SPEED, Math.sqrt(2 * PART_ENERGY * charge * TNT_J_KG / Math.max(kg, 0.1))) / TPS;
        double el = Math.toRadians(20 + 50 * r.nextDouble()), az = r.nextDouble() * 2 * Math.PI;
        return new Vec3(Math.cos(az) * Math.cos(el) * v, Math.sin(el) * v, Math.sin(az) * Math.cos(el) * v);
    }

    /** The hit craft's own blocks at {@code at} as chips, at most {@code n}, thrown up to 0.4/0.7 blocks/tick (est.); nothing if its plot is not ready. */
    private static int craft(ServerLevel level, Vec3 at, int n, StrikeRules rules, @Nullable UUID owner, @Nullable Cause cause, RandomSource r) {
        List<BlockPos> cells = Craft.plotBlocksAt(level, at);
        int out = 0;
        for (BlockPos cell : cells) {
            if (!Terrain.ready(level, cell)) continue;
            BlockState s = level.getBlockState(cell);
            if (s.isAir()) continue;
            for (; out < n; out++) {
                Vec3 v = new Vec3((r.nextDouble() - 0.5) * 0.8, 0.2 + r.nextDouble() * 0.5, (r.nextDouble() - 0.5) * 0.8);
                level.addFreshEntity(DebrisEntity.chip(level, at.add(0, 0.5, 0), s, false, true, v).under(rules, owner).of(cause));
            }
            break;
        }
        return out;
    }
}
