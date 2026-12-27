package ua.zentix.together.blast;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import ua.zentix.together.api.*;
import ua.zentix.together.destruction.Wreck;

/** Stand-in until the blast probe is ready: the reach by which vanilla power, charge and walls agree (plan-blast.md), a guess about rooms, nothing about harm. */
public final class Burst {
    /** kg of TNT for a power of vanilla's, plan-blast.md: 0.3·P³. */
    public static double kg(double power) { return .3 * power * power * power; }
    private static final double JOULES = 4.2e6;

    public final Vec3 at; public final double kg; public final Cause cause; public int broken; public double gas;
    private Burst(Vec3 at, double kg, Cause cause) { this.at = at; this.kg = kg; this.cause = cause; }

    /** Radius within which a wall one brick thick breaks, m (Jarrett's B line, as destruction's probe has it). */
    private static double brick(double kg) { return 5.6 * Math.cbrt(kg) / Math.pow(1 + Math.pow(3180 / kg, 2), 1 / 6.); }

    /** What the wave does to a block at {@code to}, through what stands between. */
    private static Load load(Blocks blocks, Vec3 at, double brick, double gas, Vec3 to) {
        Vec3 d = to.subtract(at); double l = d.length(), through = 1; int n = (int) Math.ceil(l * 3); long last = Long.MIN_VALUE, own = BlockPos.containing(to).asLong();
        for (int k = 1; k < n && through > .01; k++) {
            Vec3 p = at.add(d.scale(k / (double) n)); int x = (int) Math.floor(p.x), y = (int) Math.floor(p.y), z = (int) Math.floor(p.z); long c = BlockPos.asLong(x, y, z);
            if (c == own || c == last) continue; last = c; through *= Wreck.lets(blocks.facts(x, y, z));
        }
        double impulse = 1000 * Math.pow(brick / Math.max(l, .7), 1.6) * through + gas * Math.exp(-l / 5);
        return new Load(impulse * 400, impulse, d.scale(1 / Math.max(l, 1e-6)));
    }

    /**
     * Pa·s the gases held in the room add to its walls, 0 in the open: a room is the air round the charge that walls and a roof shut in. By their energy a
     * whole charge in 270 m³ would take the house whole; this much is what the scene needs (est.), the law is the blast part's.
     */
    private static double gas(Blocks blocks, Vec3 at, double kg) {
        Set<BlockPos> room = new HashSet<>(); ArrayDeque<BlockPos> next = new ArrayDeque<>(); BlockPos o = BlockPos.containing(at); next.add(o); room.add(o);
        while (!next.isEmpty() && room.size() < 1200) { BlockPos p = next.poll(); for (var d : net.minecraft.core.Direction.values()) { BlockPos q = p.relative(d); if (!blocks.facts(q.getX(), q.getY(), q.getZ()).built() && blocks.known(q.getX(), q.getY(), q.getZ()) && covered(blocks, q) && room.add(q)) next.add(q); } }
        return room.size() < 2 || room.size() >= 1200 ? 0 : Math.min(2500, 20000 * kg / Math.max(room.size(), 27));
    }
    private static boolean covered(Blocks blocks, BlockPos p) { for (int y = 1; y < 12; y++) if (blocks.facts(p.getX(), p.getY() + y, p.getZ()).built()) return true; return false; }

    public static Burst detonate(Vec3 at, double kg, Cause cause, Blocks blocks, Wreck wreck, BlockWriter writer) {
        Burst b = new Burst(at, kg, cause); double brick = brick(kg), reach = brick * 11, gas = gas(blocks, at, kg); b.gas = gas;
        record Hit(BlockPos p, double far, BlockFacts f, Load l) {}
        List<Hit> hits = new ArrayList<>(); int r = (int) Math.ceil(reach); BlockPos c = BlockPos.containing(at);
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-r, -r, -r), c.offset(r, r, r))) {
            BlockFacts f = blocks.facts(q.getX(), q.getY(), q.getZ()); if (!f.built()) continue; Vec3 mid = Vec3.atCenterOf(q); double far = mid.distanceTo(at); if (far > reach) continue;
            Load l = load(blocks, at, brick, gas, mid); if (Wreck.breaks(f, l) && writer.may(q)) hits.add(new Hit(q.immutable(), far, f, l));
        }
        hits.sort(Comparator.comparingDouble(Hit::far));
        // heat first: what burns takes its fire along
        Consequences.of(cause).heat(new Heat.Pulse(at, kg * JOULES), cause);
        wreck.open(); for (Hit h : hits) if (wreck.remove(h.p, h.l.way().scale(Wreck.speed(h.f, h.l)).add(0, 1.5, 0), h.far < 1.6)) b.broken++;
        wreck.close(); return b;
    }
}
