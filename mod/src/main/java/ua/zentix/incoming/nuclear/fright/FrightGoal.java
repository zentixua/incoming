package ua.zentix.incoming.nuclear.fright;

import com.google.common.collect.ImmutableList;
import com.mojang.datafixers.util.Pair;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.behavior.UpdateActivityFromSchedule;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.sensing.GolemSensor;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.MobPanic;
import ua.zentix.incoming.registry.ModActivities;
import ua.zentix.incoming.util.Terrain;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

/**
 * What a mob with arms does after a nuclear flash it saw: stands and covers its eyes ({@link Fright}), then, a villager or a
 * wandering trader with {@code villagers_take_cover} on, runs to hide in the nearest room ({@link Shelters}) and stays there
 * until the wave has passed and {@link #AFTER} more. Everyone else, and who finds no room, flees as {@link MobPanic} says:
 * its goal waits behind this one. One villager first runs to the village bell and rings it until the wave comes ({@link Tocsin}). Whom the wave throws on the way runs on when up again, if the house still stands ({@link #blown}).
 * Who gets no further ({@link Headway}) looks for another way, and who has none, in a pen, a pit or behind a gate, cowers where it is ({@link #cower}).
 * <p>
 * While it lasts a villager's brain is in an activity of the mod's own that does nothing ({@link ModActivities#TAKE_COVER}), so
 * work, sleep and gossip wait and nothing else sends it anywhere; the activity returns to the schedule by itself once this
 * goal no longer renews it, so a villager cannot be left in it. Nothing is saved: after a restart it simply lives on.
 */
public final class FrightGoal extends Goal {
    /** Ahead of the flight ({@code MobPanic.PRIORITY}). */
    public static final int PRIORITY = -2;
    /** Hidden this long after the wave passed, ticks: least, and what each adds by its own lot, so they come out one by one. */
    public static final int AFTER = 400, AFTER_SPREAD = 400;
    /** A search not finished when it is time to run is waited for this long; ticks to reach the room; ways tried. */
    private static final int WAIT = 40, RUN = 600, TRIES = 5;
    /** So many times it comes to a stop on its way before it gives up all ways. */
    private static final int BALKS = 3;
    /** One that could not begin until so long after it should have run does not begin, ticks. */
    private static final int LATE = 60;
    /** Come out, it looks at the cloud so long, ticks, and up to as much again. */
    private static final int LOOK = 50;
    /** How long one waits for another at a door, ticks. */
    private static final int GIVE_WAY = 12, PROGRESS = 10;
    /** The least time one the wave threw needs to get up, ticks; as much again by its number. By then the ruins of its house stand as they will. */
    private static final int DOWN = 20;
    /** Longest wait for a wave. */
    private static final int WAVE_MOST = 6000;
    /** Checked this often: the roof, and whether it was pushed off its cell. */
    private static final int CHECK = 20;

    /** A bell this near is in reach of the hand; a runner this near to one who stares pulls it along; blocks. */
    private static final double ARM = 2.6, PULL = 2.5;
    /** How far a villager hears a bell, as vanilla has it, blocks. */
    private static final double HEARD = 32;

    private enum Beat { COVER, TOLL, RUN, HIDE, LEAVE }

    private final PathfinderMob mob;
    @Nullable
    private Detonation d;
    private Fright fright = new Fright(0, 0, 0, 1, 0, 0, 0);
    private Beat beat = Beat.COVER;
    @Nullable
    private Vec3 stood, tried;
    /** The way to its shelter. */
    @Nullable
    private Path way;
    private Shelters.@Nullable Search search;
    private Shelters.@Nullable Place place;
    /** Where it stood when it began to run. */
    @Nullable
    private BlockPos from;
    @Nullable
    private BlockPos bell, aim;
    private long out, since, waits, up, next, looks;
    private int tries, balks, strokes;
    /** Detonations it has reacted to, the last few. */
    private final IntArrayList met = new IntArrayList();
    /** Covers its eyes in the middle of being led out: where it is led to stays. */
    private boolean led;
    private float aside;
    private boolean blown, bidden, pulled, heard;
    private final Headway headway = new Headway();
    /** Cells of its ways it did not get into. */
    private final Set<BlockPos> shut = new HashSet<>();
    /** It got no further and looks for another way, or another place. */
    private boolean balked, detour;
    /** It cowers in the open. */
    private boolean exposed;
    /** The last strike it felt. */
    @Nullable
    private Detonation last;

    public FrightGoal(PathfinderMob mob) {
        this.mob = mob;
        // JUMP stays with the vanilla goal that keeps a mob afloat
        setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    /** It saw the ball of {@code d}. A later flash begins the story anew unless it already hides. */
    void saw(Detonation d, Fright fright) {
        note(d);
        boolean inside = this.d != null && beat == Beat.LEAVE;
        if (busy()) {
            out = Math.max(out, comeOut(d));
            return;
        }
        long before = this.d == null ? 0 : out;
        this.d = last = d;
        this.fright = fright;
        beat = Beat.COVER;
        shut.clear();
        headway.forget();
        balks = 0;
        balked = detour = exposed = false;
        blown = bidden = pulled = heard = false;
        bell = null;
        led = inside;
        out = Math.max(before, comeOut(d));
        aside = aside(d);
        if (search != null) search.drop();
        search = null;
        place = null;
    }

    private void note(Detonation d) {
        if (!met(d)) met.add(d.id());
        if (met.size() > 8) met.removeInt(0);
    }

    /** Whether it has already reacted to {@code d}: the pulse may come to it when the story is long over. */
    boolean met(Detonation d) {
        return met.contains(d.id());
    }

    /** Game time at which it leaves its place. */
    long runs() {
        return d == null ? now(mob) : Math.max(now(mob), d.gameTime() + (long) Math.ceil(fright.run() * 20));
    }

    /** Whether it already runs to a shelter or hides: a further flash only makes it stay longer. */
    boolean busy() {
        return d != null && (beat == Beat.TOLL || beat == Beat.RUN || beat == Beat.HIDE);
    }

    /**
     * It did not see the ball itself, a house stands before it, but it is outdoors and all around it blazes: it looks about, then runs to hide
     * as the others do, its eyes uncovered. @return game time at which it runs; {@code now}: it does not
     */
    long noticed(Detonation d, Fright f, long now) {
        if (busy() || this.d != null || !shelters() || !mob.isAlive() || mob.isSleeping()) return now;
        saw(d, f);
        // the bell is for one who saw it
        bidden = true;
        return runs();
    }

    private long comeOut(Detonation d) {
        double wave = Math.min(WAVE_MOST, d.arrivalTicks(mob.position().distanceTo(d.burst())));
        return d.gameTime() + (long) wave + AFTER + (long) (AFTER_SPREAD * fright.voice());
    }

    /** The wave caught it in the open or through a window. Who hides under a roof that still stands stays; the others run on after a moment. */
    void blown(Detonation by) {
        last = by;
        if (busy()) out = Math.max(out, comeOut(by));
        blown = true;
        up = now(mob) + DOWN + Math.floorMod(mob.getId() * 7, DOWN);
        if (d != null && (beat == Beat.RUN || beat == Beat.TOLL)) halt();
    }

    /** Whether it runs to the bell or rings it. */
    public boolean tolling() {
        return d != null && beat == Beat.TOLL && mob.isAlive() && !mob.isRemoved();
    }

    /** Strokes it has given the bell after this flash (for tests). */
    public int strokes() {
        return strokes;
    }

    /**
     * The wave shook the house around it: whoever was indoors, saw no ball and was not thrown sits low where it is, as those who ran there
     * do, and does not stroll about under the cloud.
     */
    void shaken(ServerLevel level, Detonation d) {
        if (busy()) out = Math.max(out, comeOut(d));
        if (this.d != null || !mob.isAlive() || mob.isNoAi() || mob.isSleeping() || !shelters() || Shelters.open(level, mob.blockPosition())) return;
        this.d = last = d;
        note(d);
        fright = Fright.of(mob.getUUID(), d.id());
        out = comeOut(d);
        settle();
    }

    /** It hides where it is. How low it sits comes with its first tick there: one whose goals do not run must not be left sitting. */
    private void settle() {
        exposed = false;
        beat = Beat.HIDE;
        tries = TRIES;
        blown = false;
        from = null;
        place = Shelters.here(mob.blockPosition());
    }

    /**
     * There is no way on from here: it crouches with its arms over its head and stays so for the wave, until it comes out as the others do or the wave
     * throws it.
     */
    private void cower() {
        halt();
        if (search != null) search.drop();
        settle();
        exposed = true;
        balked = detour = false;
    }

    /**
     * It fled and there is no way out of where it is. @return {@code false}: one that does not hide, it only stands
     *
     * @param until game time its panic ends
     */
    public boolean cornered(long until) {
        if (d != null || last == null || !mob.isAlive() || mob instanceof AbstractVillager && !shelters()) return false;
        long now = now(mob);
        d = last;
        fright = Fright.of(mob.getUUID(), d.id());
        out = now < d.gameTime() + d.arrivalTicks(mob.position().distanceTo(d.burst())) ? comeOut(d) : until;
        cower();
        return true;
    }

    /** The light through its window woke it: it hides in its room, or runs to one if it slept outside. */
    void woken(Detonation d) {
        if (this.d != null || met(d) || !shelters()) return;
        mob.stopSleeping();
        hear(d);
    }

    private boolean shelters() {
        return mob instanceof AbstractVillager && IncomingConfig.SERVER.villagersTakeCover.get() && !MobPanic.mine(mob) && !mob.isPassenger();
    }

    /**
     * It hears the village bell of {@code d} and has not seen the ball: it runs to the nearest room too, or stays in the one it is in. Vanilla's own
     * answer to a bell sends each to a bed drawn at random within 32 blocks, past its own door.
     */
    void called(Detonation d) {
        if (this.d != null || met(d) || mob.isSleeping() || mob.isNoAi() || !shelters()) return;
        hear(d);
    }

    private void hear(Detonation d) {
        Fright f = Fright.of(mob.getUUID(), d.id());
        // no light to cover its eyes from: it stands and listens for up to a second, then stays in its room or runs
        saw(d, new Fright((now(mob) - d.gameTime()) / 20.0, f.voice(), 0, f.side(), 0, 0, f.voice()));
        heard = true;
        // the bell has its ringer
        bidden = true;
    }

    /** Whether its story goes on (for tests). */
    public boolean active() {
        return d != null;
    }

    /** Whether it hides in a room now (for tests). */
    public boolean hiding() {
        return d != null && beat == Beat.HIDE;
    }

    /** Whether it cowers where it is, with no way out (for tests). */
    public boolean cowering() {
        return hiding() && exposed;
    }

    /** Whether it walks to its shelter or out of it now. */
    boolean onTheWay() {
        return d != null && (beat == Beat.RUN || beat == Beat.LEAVE);
    }

    @Override
    public String toString() {
        return d == null ? "calm" : beat + (place == null ? "" : " " + place.cell()) + (exposed ? " cowers" : "") + (blown ? " blown" : "");
    }

    /** Whether it covers its eyes now or is about to (for tests). */
    public boolean covering() {
        return d != null && beat == Beat.COVER && mob.isAlive() && !mob.isRemoved();
    }

    /** Whether its mob is dead or unloaded. */
    boolean gone() {
        return Shelters.gone(mob);
    }

    private static long now(PathfinderMob mob) {
        return mob.level().getGameTime();
    }

    @Override
    public boolean canUse() {
        if (d == null || !mob.isAlive()) return false;
        long now = now(mob);
        // it stood where nothing ticks until somebody came near: its moment is over
        if (now > (beat == Beat.COVER ? d.gameTime() + (long) (fright.run() * 20) + LATE : out)) {
            end();
            return false;
        }
        return !mob.isSleeping() && now >= d.gameTime() + (long) (fright.start() * 20);
    }

    @Override
    public boolean canContinueToUse() {
        return d != null && mob.isAlive();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        // one cannot trade with someone who covers his eyes: the window closes as when the trader walks away
        if (mob instanceof AbstractVillager v && v.getTradingPlayer() instanceof ServerPlayer p) p.closeContainer();
        mob.getNavigation().stop();
    }

    @Override
    public void tick() {
        Detonation d = this.d;
        if (d == null) return;
        ServerLevel level = (ServerLevel) mob.level();
        long now = level.getGameTime();
        holdBrain();
        switch (beat) {
            case COVER -> cover(level, d, now);
            case TOLL -> toll(level, d, now);
            case RUN -> run(level, now);
            case HIDE -> hide(level, d, now);
            case LEAVE -> leave(level, d, now);
        }
    }

    private void cover(ServerLevel level, Detonation d, long now) {
        double t = (now - d.gameTime()) / 20.0;
        halt();
        // nobody fights with his arms before his eyes
        if (mob.getTarget() != null) mob.setTarget(null);
        if (mob.getBrain().checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED)) mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
        if (t < fright.start() + fright.hold()) lookAlong(aside);
        else lookAt(d.burst());
        boolean cover = shelters();
        if (heard && cover) {
            if (!Shelters.of(level).admit(now)) return;
            heard = false;
            if (Shelters.of(level).in(level, mob.blockPosition())) {
                settle();
                return;
            }
        }
        if (cover) {
            if (search == null) {
                doors(true);
                search = Shelters.of(level).new Search(mob, shut);
            }
            search.work(level, now);
            if (!bidden && search.bell() != null && mob instanceof Villager v && !v.isBaby()) {
                bidden = true;
                Shelters.of(level).tocsin.bid(d, search.bell(), this, fright.soon() + Math.sqrt(search.bell().distSqr(mob.blockPosition())) / (20 * MobPanic.SPEED));
            }
        }
        // the wave ends a stare at the ball
        double run = blown ? Math.min(fright.run(), (up - d.gameTime()) / 20.0) : pulled ? fright.yields() : fright.run();
        // who thinks of the bell does not stand and stare
        if (cover && !blown && t >= fright.soon() && search.done() && toBell(level, d, now)) return;
        if (t < run || cover && !search.done() && t < run + WAIT / 20.0) return;
        place = cover ? search.take() : null;
        if (place == null) {
            end();
            return;
        }
        beat = Beat.RUN;
        if (!led || from == null) from = mob.blockPosition();
        since = now;
        tries = 0;
        waits = 0;
        go(place.path());
        stood = null;
    }

    private void run(ServerLevel level, long now) {
        assert place != null;
        if (now - since > RUN) {
            giveUp(now);
            return;
        }
        if (blown) {
            // thrown down by the wave: on its feet again it runs on to the house, if that still stands
            if (now < up || !footing() || !Shelters.of(level).admit(now)) return;
            blown = false;
            if (Shelters.ruined(level, place.cell())) {
                giveUp(now);
                return;
            }
            tries = 0;
            go(Shelters.of(level).again(mob, place.cell(), shut));
            return;
        }
        if (balked) {
            elsewhere(level, now);
            return;
        }
        if (stuck(now)) {
            // a step from its place is near enough: it hides there
            balked = mob.blockPosition().distManhattan(place.cell()) > 1;
            return;
        }
        if (astray(level, now, 0)) return;
        if (mob.blockPosition().distManhattan(place.cell()) <= 1 && mob.getNavigation().isDone()) {
            beat = Beat.HIDE;
            tries = 0;
            since = now;
            halt();
            Shelters.shut(level, mob, place.doors());
            return;
        }
        if (!mob.getNavigation().isDone()) {
            way = mob.getNavigation().getPath();
            Shelters.open(level, mob);
            giveWay(level, now);
            pull(level, now);
            sidestep(level, now);
            // by this memory a villager holds a door for one behind it and shuts it (InteractWithDoor); vanilla's panic of the hurt forgets it
            Brain<?> b = mob.getBrain();
            if (b.checkMemory(MemoryModuleType.PATH, MemoryStatus.REGISTERED)) b.setMemory(MemoryModuleType.PATH, way);
            return;
        }
        if (!footing() || !Shelters.of(level).admit(now)) return;
        // tries on one spot: one stopped again and again on its way still gets on
        if (tried == null || mob.position().distanceToSqr(tried) > 4) tries = 0;
        tried = mob.position();
        if (++tries > TRIES) {
            balked = true;
            balks++;
        }
        else go(Shelters.of(level).again(mob, place.cell(), shut));
    }

    /** It gets no further though its way is not done: it stops, and remembers where. */
    private boolean stuck(long now) {
        if (mob.getNavigation().isDone() || now < waits) {
            headway.begin(mob, now);
            return false;
        }
        if (!headway.none(mob, now)) return false;
        headway.stopped(mob, shut);
        halt();
        balks++;
        return true;
    }

    /** Another way to its shelter round the cell it did not get into, else another shelter, else it stays where it is. */
    private void elsewhere(ServerLevel level, long now) {
        assert place != null;
        Shelters all = Shelters.of(level);
        if (!footing() || !all.admit(now)) return;
        if (balks > BALKS) {
            cower();
            return;
        }
        if (!detour) {
            Path p = all.again(mob, place.cell(), shut);
            if (p != null && p.canReach()) {
                balked = false;
                tries = 0;
                go(p);
                return;
            }
            if (search != null) search.drop();
            search = all.new Search(mob, shut);
            detour = true;
            return;
        }
        assert search != null;
        search.work(level, now);
        if (!search.done()) return;
        Shelters.Place other = search.take();
        if (other == null) {
            cower();
            return;
        }
        place = other;
        balked = detour = false;
        tries = 0;
        go(other.path());
    }

    /** No headway for half a second though the way is not done: two who push against each other in the open. It steps aside, each to its own right. */
    private void sidestep(ServerLevel level, long now) {
        if (now < waits || now % PROGRESS != 0) return;
        Vec3 here = mob.position();
        if (stood != null && here.distanceToSqr(stood) < 0.09 && mob.onGround()) {
            Vec3 on = Vec3.directionFromRotation(0, mob.getYRot());
            // not off a bridge or a stair
            if (Shelters.stands(level, BlockPos.containing(here.add(-on.z, 0.1, on.x)))) mob.setDeltaMovement(mob.getDeltaMovement().add(-on.z * 0.4 - on.x * 0.1, 0, on.x * 0.4 - on.z * 0.1));
        }
        stood = here;
    }

    /**
     * Two who reach a doorway side by side wedge each other between its posts and stand there: the one with the higher number
     * steps back and waits a moment.
     */
    private void giveWay(ServerLevel level, long now) {
        if (now < waits) return;
        if (waits != 0) {
            waits = 0;
            mob.getNavigation().setSpeedModifier(MobPanic.speed(mob));
        }
        if (!mob.horizontalCollision || (now + mob.getId()) % 5 != 0) return;
        for (PathfinderMob other : level.getEntitiesOfClass(PathfinderMob.class, mob.getBoundingBox().inflate(0.3, 0, 0.3), m -> m != mob && m.getId() < mob.getId())) {
            FrightGoal g = Frights.goal(other);
            if (g == null || !g.onTheWay()) continue;
            waits = now + GIVE_WAY;
            mob.getNavigation().setSpeedModifier(0);
            Vec3 look = Vec3.directionFromRotation(0, mob.getYRot());
            mob.setDeltaMovement(mob.getDeltaMovement().add(look.scale(-0.25)));
            return;
        }
    }

    /** One who still stares at the ball is pulled along by whoever runs past. */
    private void pull(ServerLevel level, long now) {
        if ((now + mob.getId()) % 5 != 0) return;
        for (Villager other : level.getEntitiesOfClass(Villager.class, mob.getBoundingBox().inflate(PULL, 1, PULL), m -> m != mob)) {
            FrightGoal g = Frights.goal(other);
            // only one who has a house to run to: the others wait for their turn to flee
            if (g != null && g.covering() && g.d == d && g.fright.stare() > 0 && g.search != null && g.search.done() && g.search.take() != null) g.pulled = true;
        }
    }

    /** Its turn to run: to the bell, if it is the one who would be there first and there is time for a few strokes before the wave. */
    private boolean toBell(ServerLevel level, Detonation d, long now) {
        Shelters all = Shelters.of(level);
        BlockPos at = search == null ? null : search.bell();
        if (!all.tocsin.first(d, at, this)) return false;
        boolean time = Tocsin.enough(wave(d, at) - now, (int) Math.sqrt(at.distSqr(mob.blockPosition())), MobPanic.SPEED);
        // a way is dear: next tick, if this one has had its share
        if (time && !all.admit(now)) return false;
        Path way = time ? all.again(mob, at, Shelters.REACH, 2, shut) : null;
        if (way == null || !way.canReach() || !Tocsin.enough(wave(d, at) - now, way.getNodeCount(), MobPanic.SPEED)) {
            all.tocsin.pass(this);
            return false;
        }
        all.tocsin.taken(at, this);
        place = search.take();
        bell = at;
        beat = Beat.TOLL;
        from = mob.blockPosition();
        since = now;
        tries = strokes = 0;
        waits = next = 0;
        go(way);
        return true;
    }

    private static double wave(Detonation d, BlockPos at) {
        return d.gameTime() + d.arrivalTicks(Vec3.atCenterOf(at).distanceTo(d.burst()));
    }

    /**
     * Rings the bell with slow single strokes until the wave comes. It is vanilla's own ringing, sound, swing and all; it calls no golem and
     * starts no raid. Villagers who hear it and have not seen the flash go to hide too ({@link #called}).
     */
    private void toll(ServerLevel level, Detonation d, long now) {
        assert bell != null;
        double wave = wave(d, bell);
        if (blown || now >= wave || strokes >= Tocsin.MOST || now - since > RUN && strokes == 0
                || !Terrain.ready(level, bell) || !(level.getBlockState(bell).getBlock() instanceof BellBlock block)) {
            home(level, d, now, now >= wave);
            return;
        }
        if (astray(level, now, 2)) return;
        if (!bell.closerToCenterThan(mob.getEyePosition(), ARM) || !mob.getNavigation().isDone()) {
            Shelters.open(level, mob);
            if (stuck(now)) {
                home(level, d, now, false);
                return;
            }
            if (!mob.getNavigation().isDone() || !footing() || !Shelters.of(level).admit(now)) return;
            if (++tries > TRIES) home(level, d, now, false);
            else go(Shelters.of(level).again(mob, bell, Shelters.REACH, 2, shut));
            return;
        }
        halt();
        if (next == 0) next = Math.max(now + 5, d.gameTime() + Tocsin.first(wave - d.gameTime()));
        // the cries have the word first: it catches its breath with its eyes on the ball
        lookAt(now < next - 8 ? d.burst() : Vec3.atCenterOf(bell));
        // a stroke in the wave's first moment would only be cut off
        if (now < next || now > wave - 4) return;
        block.attemptToRing(mob, level, bell, null);
        // the arms of a villager have no swing of their own: the client draws one (client.nuclear.FrightPose), and nothing ends it here
        mob.swinging = false;
        mob.swing(InteractionHand.MAIN_HAND);
        for (Villager v : level.getEntitiesOfClass(Villager.class, new AABB(bell).inflate(HEARD))) {
            FrightGoal g = Frights.goal(v);
            if (g != null) g.called(d);
        }
        next = now + Tocsin.STROKE + Math.floorMod(mob.getId() * 31 + ++strokes * 17, Tocsin.STROKE_SPREAD);
    }

    /** From the bell to the house it has chosen before, on its feet again after the wave if that came. */
    private void home(ServerLevel level, Detonation d, long now, boolean wave) {
        Shelters.of(level).tocsin.pass(this);
        if (place == null) {
            end();
            return;
        }
        if (wave && !blown) blown(d);
        beat = Beat.RUN;
        since = now;
        tries = 0;
        if (!blown) go(Shelters.of(level).again(mob, place.cell(), shut));
    }

    private void hide(ServerLevel level, Detonation d, long now) {
        assert place != null;
        // synced to every client by itself, those who come later too, and not saved: how low it sits is the client's (client.nuclear.FrightPose)
        if (mob.getPose() == Pose.STANDING) mob.setPose(exposed ? Pose.SITTING : Pose.CROUCHING);
        if (exposed && blown && now >= up && footing()) {
            // thrown out of its corner: it flees as everyone does then
            end();
            return;
        }
        if (now >= out) {
            MobPanic.calm(mob);
            over(now);
            return;
        }
        // the navigation puts a new search off for up to a second, and then finds its way to whatever target was left there last (astray)
        Path p = mob.getNavigation().getPath();
        if (p != null && !p.isDone() && !p.getTarget().equals(place.cell())) halt();
        if ((now + mob.getId()) % CHECK == 0) {
            // the house is gone: nothing to stay for. A villager hurt by the wave in one that holds stays.
            if (!exposed && Shelters.ruined(level, place.cell())) {
                over(now);
                return;
            }
            Shelters.shut(level, mob, place.doors());
            if (tries < TRIES && mob.getNavigation().isDone() && mob.blockPosition().distManhattan(place.cell()) > 2 && footing()
                    && Shelters.of(level).admit(now)) {
                tries++;
                go(Shelters.of(level).again(mob, place.cell(), shut));
            }
        }
        if (!mob.getNavigation().isDone()) Shelters.open(level, mob);
        else lookAlong((float) Math.toDegrees(Math.atan2(-(mob.getX() - d.burst().x), mob.getZ() - d.burst().z)));
    }

    /** It does not reach its shelter: a villager runs on as the others do; a wandering trader may be in a house by now and has to be led out. */
    private void giveUp(long now) {
        if (mob instanceof WanderingTrader) over(now);
        else end();
    }

    /** Nothing more to hide for or in: who ran here comes out, a villager to look at what is there, a wandering trader back to where it stood. */
    private void over(long now) {
        if (from == null) {
            end();
            return;
        }
        beat = Beat.LEAVE;
        shut.clear();
        headway.forget();
        since = now;
        looks = next = 0;
        blown = false;
        rise();
    }

    private void rise() {
        if (mob.getPose() == Pose.CROUCHING || mob.getPose() == Pose.SITTING) mob.setPose(Pose.STANDING);
    }

    /** Back towards where it stood, through the doors; a villager stops under the open sky, looks up at the cloud for some seconds and lives on. */
    private void leave(ServerLevel level, Detonation d, long now) {
        if (looks == 0 && mob instanceof Villager && Shelters.open(level, mob.blockPosition()) && now - since > CHECK + mob.getId() % CHECK) {
            looks = now + LOOK + (long) (LOOK * fright.voice());
            halt();
        }
        if (looks > now) {
            lookAt(d.burst().add(0, d.burst().y - d.groundY(), 0));
            return;
        }
        if (looks != 0 || stuck(now) || now - since > RUN || from == null || mob.blockPosition().distManhattan(from) <= 2) end();
        else if (!mob.getNavigation().isDone()) Shelters.open(level, mob);
        else if (now >= next && footing() && Shelters.of(level).admit(now)) {
            next = now + CHECK;
            mob.getNavigation().moveTo(Shelters.of(level).again(mob, from, shut), 0.6);
        }
    }

    /**
     * Its way leads elsewhere: vanilla's search for a bed or a work place ({@code AcquirePoi}, in every villager's core) asks the same navigation
     * for ways of its own and leaves its last target there, and the next door that opens nearby makes the navigation find its way anew, to that one.
     * Its panic of the hurt sends a burnt one elsewhere too.
     */
    private boolean astray(ServerLevel level, long now, int near) {
        Path p = mob.getNavigation().getPath();
        // stopped, by itself as stuck or by the fright of the hurt: its next try finds a new way
        if (aim == null || p == null || p.isDone() || p.getTarget().equals(aim)) return false;
        // back to its own way while that is still near, at no cost
        if (way != null && !way.isDone() && way.getNextNodePos().closerToCenterThan(mob.position(), 3)) {
            mob.getNavigation().moveTo(way, MobPanic.speed(mob));
            return true;
        }
        if (footing() && Shelters.of(level).admit(now)) go(Shelters.of(level).again(mob, aim, Shelters.REACH, near, shut));
        return true;
    }

    private void go(@Nullable Path path) {
        way = path;
        headway.begin(mob, now(mob));
        if (path == null) return;
        aim = path.getTarget();
        Brain<?> b = mob.getBrain();
        b.eraseMemory(MemoryModuleType.LOOK_TARGET);
        mob.getNavigation().moveTo(path, MobPanic.speed(mob));
        if (b.checkMemory(MemoryModuleType.PATH, MemoryStatus.REGISTERED)) b.setMemory(MemoryModuleType.PATH, path);
    }

    /** Whether a way can be searched from where it is ({@link Ways#find}): not in a jump or a fall. A swimmer whose way ended would else drift until all is over. */
    private boolean footing() {
        return mob.onGround() || mob.isInLiquid();
    }

    /** Stands still: nothing it wanted before moves it. */
    private void halt() {
        mob.getNavigation().stop();
        Brain<?> b = mob.getBrain();
        if (b.checkMemory(MemoryModuleType.PATH, MemoryStatus.REGISTERED)) b.eraseMemory(MemoryModuleType.PATH);
    }

    private void holdBrain() {
        Brain<?> b = mob.getBrain();
        if (b.checkMemory(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED)) b.eraseMemory(MemoryModuleType.WALK_TARGET);
        if (mob instanceof Villager v) quiet(v, beat == Beat.COVER);
    }

    /**
     * A frightened villager has nothing else in mind: work, sleep and a chat with a neighbour wait. To be said again at least every second.
     *
     * @param begin the fright has just begun
     */
    public static void quiet(Villager v, boolean begin) {
        Brain<Villager> brain = v.getBrain();
        // the bell tells it nothing new: vanilla's hiding at a bell would send it to another bed
        brain.eraseMemory(MemoryModuleType.HEARD_BELL_TIME);
        brain.eraseMemory(MemoryModuleType.HIDING_PLACE);
        if (!brain.isActive(ModActivities.TAKE_COVER.get())) {
            // what already runs outlives its activity: two in a chat would go on walking to each other under the cloud
            brain.eraseMemory(MemoryModuleType.INTERACTION_TARGET);
            brain.eraseMemory(MemoryModuleType.BREED_TARGET);
            brain.setActiveActivityIfPossible(ModActivities.TAKE_COVER.get());
            if (!brain.isActive(ModActivities.TAKE_COVER.get())) {
                // a brain that does not know it yet: every villager before its first flash, or after it changed its profession
                brain.addActivity(ModActivities.TAKE_COVER.get(), ImmutableList.of(Pair.of(99, UpdateActivityFromSchedule.create())));
                brain.setActiveActivityIfPossible(ModActivities.TAKE_COVER.get());
            }
        }
        // vanilla's own word for "a golem is near": the burnt and the thrown do not call one against a detonation
        if (begin || (v.level().getGameTime() + v.getId()) % 100 < 2) GolemSensor.golemDetected(v);
    }

    /** Where it turns from the ball: aside, on the side it already faces; one that stands with its back to the ball stays so. */
    private float aside(Detonation d) {
        float ball = (float) Math.toDegrees(Math.atan2(-(d.burst().x - mob.getX()), d.burst().z - mob.getZ()));
        float off = net.minecraft.util.Mth.wrapDegrees(mob.getYHeadRot() - ball), turn = (float) Math.toDegrees(fright.turn());
        if (Math.abs(off) >= turn) return mob.getYHeadRot();
        return ball + (Math.abs(off) < 20 ? fright.side() : Math.signum(off)) * turn;
    }

    private void lookAlong(float yaw) {
        double a = Math.toRadians(yaw);
        lookAt(mob.getEyePosition().add(-Math.sin(a) * 16, 0, Math.cos(a) * 16));
    }

    private void lookAt(Vec3 at) {
        Brain<?> b = mob.getBrain();
        if (b.checkMemory(MemoryModuleType.LOOK_TARGET, MemoryStatus.REGISTERED)) b.setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(at));
        mob.getLookControl().setLookAt(at.x, at.y, at.z, 30, 30);
    }

    /** A wandering trader's ways lead through doors only to the shelter and out of it. */
    private void doors(boolean open) {
        if (mob instanceof WanderingTrader && mob.getNavigation() instanceof GroundPathNavigation g) g.setCanOpenDoors(open);
    }

    private void end() {
        d = null;
        doors(false);
        if (search != null) search.drop();
        if (mob.level() instanceof ServerLevel level) Shelters.of(level).tocsin.pass(this);
        search = null;
        place = null;
        bell = null;
        waits = 0;
        led = false;
        blown = balked = detour = exposed = false;
        rise();
        Brain<?> b = mob.getBrain();
        if (b.checkMemory(MemoryModuleType.LOOK_TARGET, MemoryStatus.REGISTERED)) b.eraseMemory(MemoryModuleType.LOOK_TARGET);
        halt();
    }

    @Override
    public void stop() {
        if (d != null) end();
        if (mob instanceof Villager v) calm(v);
    }

    /** Back to what the hour of the day says. */
    public static void calm(Villager v) {
        v.getBrain().updateActivityFromSchedule(v.level().getDayTime(), v.level().getGameTime());
    }
}
