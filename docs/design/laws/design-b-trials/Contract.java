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
        Act body(UUID carrier);
        Act damage(Id damageType);
        Act lasting();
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
        Release as(String name);
    }
    interface Limit { Limit BREAKS = null, BURNS = null, HARMS = null; }
    interface Quantity<T> {
        Quantity<Double> PRESSURE = null, HEAT = null, LOAD = null;
        Quantity<Vec3> WIND = null;
        static Quantity<Double> of(Id substance) { return null; }
    }
    interface Reading { <T> Optional<T> get(Quantity<T> what); long tick(); }
    interface Forecast { boolean goes(BlockPos at); }
    interface Place { Vec3 world(); BlockPos block(); Optional<UUID> craft(); }
    interface May { Act act(); List<Place> places(); void keep(Place at); }
    interface Changed { Act act(); List<Place> places(); boolean late(); }
    interface Felt { Act act(); Entity who(); <T> Optional<T> get(Quantity<T> what); void spare(); }
    interface Stage { Stage STARTED = null, REFUSED = null, WAITING = null, PASSED = null, SETTLED = null, PAID = null; }
    interface Told { Act act(); Stage stage(); }
    static void may(Consumer<May> to) {}
    static void changed(Consumer<Changed> to) {}
    static void felt(Consumer<Felt> to) {}
    static void told(Consumer<Told> to) {}

    // ---- the strangers ----
    static final Id STEAM = new Id("laws", "steam"), WATER = new Id("laws", "water"), METHANE = new Id("mine", "methane"), SMOKE = new Id("laws", "smoke"), STONE = new Id("laws", "stone");

    static void boilerBursts(Laws l, Vec3 at, double kg) {
        l.release(Act.of(new Id("boilers", "burst")), Release.at(at).within(1).put(STEAM, kg).heat(2.7e6 * kg));
    }
    static void mineLeaksGasAndALampLightsIt(Laws l, Vec3 seam, Vec3 lamp) {
        Act a = Act.of(new Id("mine", "firedamp")).lasting();
        l.release(a, Release.at(seam).over(600).put(METHANE, 40));
        // in a tick of the lamp's own: a reading is of the last finished step
        if (l.read(lamp).get(Quantity.of(METHANE)).orElse(0.) > .03) l.release(a, Release.at(lamp).heat(100));
    }
    static void meteor(Laws l, Vec3 at, double kg, Vec3 v) {
        double e = .5 * kg * (v.x * v.x + v.y * v.y + v.z * v.z);
        l.release(Act.of(new Id("sky", "meteor")), Release.at(at).within(1).put(STONE, kg).heat(e).push(new Vec3(kg * v.x, kg * v.y, kg * v.z)));
    }
    /** Every tick while it breathes: the same act and name, so the flame moves with the mouth. */
    static void dragonBreath(Laws l, Act breath, Vec3 mouth, Vec3 way) {
        l.release(breath, Release.at(mouth).as("mouth").within(.5).over(.1).heat(4e6).push(way));
    }
    static void frostGrenade(Laws l, Vec3 at) {
        l.release(Act.of(new Id("frost", "grenade")).limit(Limit.BREAKS, false), Release.at(at).within(2).heat(-5e6));
    }
    static UUID fanOn(Laws l, Vec3 at, Vec3 aSecond) {
        Act a = Act.of(new Id("fans", "fan")).lasting();
        l.release(a, Release.at(at).as("fan").over(3600).push(new Vec3(3600 * aSecond.x, 3600 * aSecond.y, 3600 * aSecond.z)));
        return a.id();
    }
    static void fanOff(Laws l, UUID fan) { l.end(fan); }
    static void missileLightsItsFuelBehindTheFront(Laws l, Act strike, Vec3 at, Id fuel) {
        told(t -> { if (t.act().id().equals(strike.id()) && t.stage() == Stage.PASSED) l.release(strike, Release.at(at).within(3).put(fuel, 50).heat(1e6)); });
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
        may(m -> m.places().stream().filter(p -> town.contains(new BlockPos((int) p.world().x, (int) p.world().y, (int) p.world().z))).forEach(m::keep));
    }
    static void insuranceBill(Map<UUID, Integer> bill) {
        changed(c -> bill.merge(c.act().id(), c.places().size(), Integer::sum));
        told(t -> { if (t.stage() == Stage.SETTLED) System.out.println(bill.remove(t.act().id())); });
    }
    static void engineerAsksFirst(Laws l, Vec3 at, BlockPos wall) {
        l.foresee(Act.of(new Id("tools", "plan")), Release.at(at).heat(4e6)).thenAccept(f -> System.out.println(f.goes(wall)));
    }
}
