import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Trial for design-b: can mods nobody planned for say what they mean with this contract and nothing else? {@code javac -d /tmp/x Contract.java} is the
 * check: each stranger below compiles and names no weapon, size class or part of the engine. The game's types are stand-ins, so it needs no Minecraft.
 */
public class Contract {
    // stand-ins for the game's types
    record Vec3(double x, double y, double z) {}
    record BlockPos(int x, int y, int z) {}
    record Box(BlockPos from, BlockPos to) {}
    record Id(String mod, String name) {}
    interface World {}
    interface Entity { Vec3 eyes(); double kg(); }

    // ---- the contract: the engine implements all of it, strangers only call it ----
    interface Laws {
        static Laws of(World w) { throw new UnsupportedOperationException(); }
        void release(Act by, Release what);
        void touched(Act by, Box where);
        void end(UUID act);
        Reading read(Vec3 at);
        CompletableFuture<Forecast> foresee(Act by, Release what);
    }
    interface Act {
        static Act of(Id mod) { throw new UnsupportedOperationException(); }
        Act player(UUID who);
        Act kind(Id entityType);
        Act limit(Limit what, boolean allowed);
        UUID id();
    }
    interface Release {
        static Release at(Vec3 middle) { throw new UnsupportedOperationException(); }
        Release within(double metres);
        Release over(double seconds);
        Release put(Id substance, double kg);
        Release heat(double joules);
        Release glow(double joules);
        Release push(Vec3 newtonSeconds);
    }
    interface Limit { Limit BREAKS = null, BURNS = null, HARMS = null; }
    interface Quantity<T> {
        Quantity<Double> PRESSURE = null, HEAT = null, LOAD = null;
        Quantity<Vec3> WIND = null;
        static Quantity<Double> of(Id substance) { return null; }
    }
    interface Reading { <T> Optional<T> get(Quantity<T> what); long tick(); }
    interface Forecast { boolean goes(BlockPos at); }
    interface May { Act act(); List<BlockPos> places(); void keep(BlockPos at); }
    interface Changed { Act act(); List<BlockPos> places(); }
    interface Felt { Act act(); Entity who(); <T> Optional<T> get(Quantity<T> what); void spare(); }
    interface Settled { Act act(); }
    static void may(Consumer<May> to) {}
    static void changed(Consumer<Changed> to) {}
    static void felt(Consumer<Felt> to) {}
    static void settled(Consumer<Settled> to) {}

    // ---- the strangers ----
    static final Id STEAM = new Id("laws", "steam"), WATER = new Id("laws", "water"), METHANE = new Id("mine", "methane"), SMOKE = new Id("laws", "smoke"), STONE = new Id("laws", "stone");

    static void boilerBursts(Laws l, Vec3 at, double kg) {
        l.release(Act.of(new Id("boilers", "burst")), Release.at(at).within(1).put(STEAM, kg).heat(2.7e6 * kg));
    }
    static void mineLeaksGasAndALampLightsIt(Laws l, Vec3 seam, Vec3 lamp) {
        Act a = Act.of(new Id("mine", "firedamp"));
        l.release(a, Release.at(seam).over(600).put(METHANE, 40));
        if (l.read(lamp).get(Quantity.of(METHANE)).orElse(0.) > .03) l.release(a, Release.at(lamp).heat(100));
    }
    static void meteor(Laws l, Vec3 at, double kg, Vec3 v) {
        double e = .5 * kg * (v.x * v.x + v.y * v.y + v.z * v.z);
        l.release(Act.of(new Id("sky", "meteor")), Release.at(at).within(1).put(STONE, kg).heat(e).push(new Vec3(kg * v.x, kg * v.y, kg * v.z)));
    }
    static void dragonBreath(Laws l, Vec3 mouth, Vec3 way, Id dragon) {
        l.release(Act.of(new Id("dragons", "breath")).kind(dragon), Release.at(mouth).within(.5).over(.05).heat(2e6).push(way));
    }
    static void frostGrenade(Laws l, Vec3 at) {
        l.release(Act.of(new Id("frost", "grenade")).limit(Limit.BREAKS, false), Release.at(at).within(2).heat(-5e6));
    }
    static void fan(Laws l, Vec3 at, Vec3 way) {
        l.release(Act.of(new Id("fans", "fan")), Release.at(at).over(.05).push(way));
    }
    static void bucketOnFire(Laws l, Vec3 at, UUID who) {
        l.release(Act.of(new Id("buckets", "splash")).player(who), Release.at(at).within(1).put(WATER, 10));
    }
    static void minerTakesAPillar(Laws l, BlockPos at, UUID who) {
        l.touched(Act.of(new Id("realmining", "dig")).player(who), new Box(at, at));
    }
    static double windmill(Laws l, Vec3 hub) {
        return l.read(hub).get(Quantity.WIND).map(w -> Math.abs(w.x)).orElse(0.);
    }
    static void gasMask() {
        felt(f -> { if (f.get(Quantity.of(SMOKE)).orElse(0.) > 0) f.spare(); });
    }
    static void townIsProtected(Set<BlockPos> town) {
        may(m -> m.places().stream().filter(town::contains).forEach(m::keep));
    }
    static void insuranceBill(Map<UUID, Integer> bill) {
        changed(c -> bill.merge(c.act().id(), c.places().size(), Integer::sum));
        settled(s -> System.out.println(bill.remove(s.act().id())));
    }
    static void engineerAsksFirst(Laws l, Vec3 at, BlockPos wall) {
        l.foresee(Act.of(new Id("tools", "plan")), Release.at(at).heat(4e6)).thenAccept(f -> System.out.println(f.goes(wall)));
    }
}
