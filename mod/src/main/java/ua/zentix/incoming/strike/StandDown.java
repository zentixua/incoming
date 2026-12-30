package ua.zentix.incoming.strike;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.CleanAir;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.entity.DebrisEntity;
import ua.zentix.incoming.entity.LauncherEntity;
import ua.zentix.incoming.entity.SpentBoosterEntity;
import ua.zentix.incoming.entity.StrikeProjectile;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.NuclearEvents;
import ua.zentix.incoming.nuclear.NuclearStrikes;
import ua.zentix.incoming.nuclear.world.NuclearWorld;
import ua.zentix.incoming.registry.ModEntities;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Strikes stopped before they land: everybody's by an operator ({@link #clearAll}), one's own ({@link #recall}), an order group's ({@link #clearTag}).
 * What has already burst goes on.
 */
public final class StandDown {
    private StandDown() {}

    /** Takes {@code which} off the flights outside the world: nobody sees them. */
    private static int takeOffWorld(ServerLevel level, Predicate<StrikeProjectile> which, List<UUID> gone) {
        List<UUID> outside = VirtualFlights.get(level).clear(level, which);
        gone.addAll(outside);
        return outside.size();
    }

    /** Takes {@code which} out of the world without a burst; their rounds end recalled. */
    private static int takeOut(ServerLevel level, Predicate<StrikeProjectile> which, List<UUID> gone) {
        int n = 0;
        for (StrikeProjectile p : StrikeWorld.inWorld(level)) {
            if (!which.test(p)) continue;
            p.endRound(RoundEnd.recalled(p.position()));
            p.discard();
            gone.add(p.getUUID());
            n++;
        }
        return n;
    }

    /** Removes {@code which} launchers but those a projectile still on the rail, in the world or outside it, leaves from. */
    private static int removeLaunchers(ServerLevel level, Predicate<LauncherEntity> which) {
        List<StrikeProjectile> onRail = StrikeWorld.projectiles(level);
        onRail.removeIf(p -> !p.flightPhase().onLauncher());
        List<? extends LauncherEntity> idle = level.getEntities(ModEntities.LAUNCHER.get(), l -> which.test(l) && onRail.stream().noneMatch(l::serves));
        idle.forEach(Entity::discard);
        return idle.size();
    }

    /**
     * Clear all (operator/host command, console): remove all players' projectiles, debris, launchers in all
     * worlds without explosion; cancel salvos and refund online owners' paid unlaunched rounds ({@link
     * Munitions}; launched rounds, including on launcher, are not refunded). Nuclear strikes (ICBM, nuclear
     * missile/B-2) canceled only by nuclear abort; launcher carrying such missile remains until launch.
     *
     * Log what was removed and by whom: abort removes others' strikes too, but issuer sees only chat totals;
     * without log, another player's “Abort” would erase a strike without trace.
     * With {@code nuclear} the smoke and dust of ordinary strikes, fires and falls goes too ({@code CleanAir}).
     *
     * @param nuclear cancel nuclear strikes and orders awaiting second key/post-warning launch too (operator/host
     * only, {@link NuclearKeys#trusted})
     * @param who abort issuer for log
     */
    public static int clearAll(MinecraftServer server, boolean nuclear, String who) {
        Predicate<StrikeProjectile> cancelled = p -> nuclear || !p.isNuclear();
        List<ServerPlayer> online = server.getPlayerList().getPlayers();
        // Canceled projectiles: clients stop sound/camera; remaining nuclear projectiles keep theirs.
        List<UUID> projectiles = new ArrayList<>();
        int n = 0, virtual = 0, launchers = 0, salvos = 0, detonations = 0;
        List<String> strikes = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            virtual += takeOffWorld(level, cancelled, projectiles);
            takeOut(level, cancelled, projectiles);
            launchers += removeLaunchers(level, l -> true);
            // Collect first: discard immediately removes from the map traversed by getAllEntities.
            List<Entity> loose = new ArrayList<>();
            for (Entity e : level.getAllEntities()) if (e instanceof DebrisEntity || e instanceof SpentBoosterEntity) loose.add(e);
            loose.forEach(Entity::discard);
            // Nuclear salvo is only one projectile awaiting launch site (ServerActions.clamp, LaunchPlaces); like nuclear projectile,
            // only nuclear abort removes it; refund unlaunched rounds to owners.
            salvos += SalvoData.get(level).cancel(level, null, online, nuclear);
            if (nuclear) {
                NuclearEvents events = NuclearEvents.get(level);
                for (NuclearEvents.ScheduledStrike s : events.scheduled()) {
                    strikes.add("ICBM #" + s.id() + " (" + Math.round(s.yieldKt()) + " kt at " + Mth.floor(s.target().x) + " "
                            + Mth.floor(s.target().y) + " " + Mth.floor(s.target().z) + ")");
                }
                detonations += events.detonations().size();
                n += NuclearStrikes.clear(level);
            }
        }
        if (nuclear) {
            CleanAir.clear(server);
            n += NuclearReview.cancelAll(online);
            n += NuclearKeys.cancelAll(server, online, keyCancelled(), "nuclear clear — " + who);
        }
        PacketDistributor.sendToAllPlayers(new S2C.Cleared(Optional.empty(), nuclear, projectiles));
        Incoming.LOG.info("Clear{} — {}: projectiles {} (off-world {}), launchers {}, salvos {}{}{}", nuclear ? " with nukes" : "", who,
                projectiles.size(), virtual, launchers, salvos, strikes.isEmpty() ? "" : "; " + String.join(", ", strikes),
                detonations == 0 ? "" : "; detonations ended " + detonations + " (their ruins finish where the wave reached)");
        return n + projectiles.size();
    }

    /** {@link #recall(MinecraftServer, UUID, String, String)} of everything {@code owner} has under way. */
    public static Recalled recall(MinecraftServer server, UUID owner, String who) {
        return recall(server, owner, null, who);
    }

    /**
     * Owner recall: stop {@code owner}'s strikes, leave others. Airborne projectiles self-destruct in air without
     * warhead, pre-release B-2 turns away ({@link StrikeProjectile#recall}); outside loaded world they simply
     * vanish (nobody sees); remove own on-launcher projectiles with launchers; cancel salvos, refund paid
     * unlaunched rounds ({@link SalvoData#cancel}); stand down own ICBMs still being prepared ({@link
     * NuclearStrikes#standDown}). Cannot recall nuclear ICBM/carriers in flight (operator only, {@link #clearAll}) or unguided airborne projectiles: MLRS rockets and released bombs complete flight ({@link
     * StrikeProjectile#recallable}). Debris and dropped boosters remain.
     *
     * @param tag only rounds carrying this group name (null means all): untagged and other-tagged strikes go on; launchers stay (a launcher
     * is matched to its shots only by owner and weapon, so a tag cannot tell which one served it), and clients are told only which
     * projectiles are gone, not that the owner's salvo stopped
     * @param who abort issuer for log
     * @return projectiles that stopped attacking and canceled salvos
     */
    public static Recalled recall(MinecraftServer server, UUID owner, @Nullable String tag, String who) {
        Predicate<StrikeProjectile> mine = p -> owner.equals(p.ownerId()) && !p.isNuclear() && (tag == null || tagged(p, tag));
        List<ServerPlayer> online = server.getPlayerList().getPlayers();
        // Projectiles now gone: clients stop sound/camera (turned-away B-2 sounds while departing).
        List<UUID> gone = new ArrayList<>();
        int destroyed = 0, turned = 0, unlaunched = 0, virtual = 0, launchers = 0, salvos = 0, salvoRounds = 0, prepared = 0;
        Set<UUID> stoppedSalvo = new HashSet<>();
        for (ServerLevel level : server.getAllLevels()) {
            prepared += NuclearStrikes.standDown(level, owner, tag, online);
            virtual += takeOffWorld(level, p -> mine.test(p) && (p.flightPhase().onLauncher() || p.recallable()), gone);
            List<StrikeProjectile> flying = StrikeWorld.inWorld(level);
            flying.removeIf(p -> p.flightPhase().onLauncher() || !mine.test(p));
            unlaunched += takeOut(level, p -> p.flightPhase().onLauncher() && mine.test(p), gone);
            if (tag == null) launchers += removeLaunchers(level, l -> owner.equals(l.ownerId()));
            for (StrikeProjectile p : flying) {
                if (!p.recall(level)) continue;
                if (p.isRemoved()) {
                    gone.add(p.getUUID());
                    destroyed++;
                } else {
                    turned++;
                }
            }
            // Player abort leaves nuclear salvo (projectile awaiting launch site), like nuclear projectile.
            if (tag == null) salvos += SalvoData.get(level).cancel(level, owner, online, false);
            else salvoRounds += SalvoData.get(level).cancelTagged(level, owner, tag, online, false, stoppedSalvo::add);
        }
        if (tag == null) {
            PacketDistributor.sendToAllPlayers(new S2C.Cleared(Optional.of(owner), false, gone));
        } else {
            tellGone(gone);
            endSalvoLines(server, stoppedSalvo);
        }
        Incoming.LOG.info("Stand down{} — {}: self-destructed {}, turned away {}, taken off launchers {} (launchers {}), off-world {}, ICBMs on the pad {}, salvos {}{}",
                tag == null ? "" : " (tag " + tag + ")", who, destroyed, turned, unlaunched, launchers, virtual, prepared, salvos,
                tag == null ? "" : ", unlaunched salvo rounds " + salvoRounds);
        return new Recalled(destroyed + turned + unlaunched + virtual + prepared, salvos, salvoRounds);
    }

    /** {@link #recall(MinecraftServer, UUID, String)} for {@code player}: report to them. */
    public static MutableComponent recall(ServerPlayer player) {
        Recalled r = recall(player.server, player.getUUID(), player.getGameProfile().getName());
        return Component.translatable("incoming.recalled", r.projectiles(), r.salvos());
    }

    /**
     * Own-abort result: projectiles that stopped attacking, cancelled salvos and, for a tagged recall, their unlaunched
     * rounds that ended (cancelled salvos are not counted there).
     */
    public record Recalled(int projectiles, int salvos, int salvoRounds) {
        /** Rounds of a tagged recall that stopped: projectiles and unlaunched salvo rounds. */
        public int rounds() {
            return projectiles + salvoRounds;
        }
    }

    /** Projectile {@code p} carries a round of an order tagged {@code tag}. */
    private static boolean tagged(StrikeProjectile p, String tag) {
        return p.round() != null && tag.equals(p.round().tag());
    }

    /**
     * {@code clear tag} by an operator, the host, the console or a command block: every round carrying group name
     * {@code tag} in every dimension, nuclear included, as {@link #clearAll} does: projectiles removed without exploding,
     * salvos cancelled with refunds to online owners, scheduled ICBMs and orders waiting for a second key cancelled.
     * Rounds already detonated keep their impact work; debris, launchers and other strikes stay (see {@link #recall(MinecraftServer,
     * UUID, String, String)} for launchers).
     *
     * @return rounds that ended
     */
    public static int clearTag(MinecraftServer server, String tag, String who) {
        Predicate<StrikeProjectile> cancelled = p -> tagged(p, tag);
        List<ServerPlayer> online = server.getPlayerList().getPlayers();
        List<UUID> gone = new ArrayList<>();
        Set<UUID> stoppedSalvo = new HashSet<>();
        int rounds = 0;
        for (ServerLevel level : server.getAllLevels()) {
            takeOffWorld(level, cancelled, gone);
            takeOut(level, cancelled, gone);
            rounds += SalvoData.get(level).cancelTagged(level, null, tag, online, true, stoppedSalvo::add);
            rounds += NuclearStrikes.cancelTagged(level, tag);
        }
        rounds += NuclearKeys.cancel(server, online, tag, keyCancelled(), "tag clear — " + who);
        tellGone(gone);
        endSalvoLines(server, stoppedSalvo);
        Incoming.LOG.info("Clear tag {} — {}: projectiles {}, unlaunched rounds {}", tag, who, gone.size(), rounds);
        return rounds + gone.size();
    }

    private static Component keyCancelled() {
        return Component.translatable("incoming.nuke.key.cancelled").withStyle(ChatFormatting.GRAY);
    }

    /** Only which projectiles are gone, as nobody's notice (NIL_UUID): an empty owner would reset every player's alerts, an owner their salvo progress. */
    private static void tellGone(List<UUID> gone) {
        if (!gone.isEmpty()) PacketDistributor.sendToAllPlayers(new S2C.Cleared(Optional.of(Util.NIL_UUID), false, gone));
    }

    /**
     * A tagged clear stopped these owners' salvos: end their salvo progress line, unless another salvo of theirs still
     * launches (it shows its own progress at its next launch).
     */
    private static void endSalvoLines(MinecraftServer server, Set<UUID> owners) {
        for (UUID owner : owners) {
            boolean more = false;
            for (ServerLevel level : server.getAllLevels()) more |= SalvoData.get(level).remaining(owner) > 0;
            if (!more) PacketDistributor.sendToAllPlayers(new S2C.Cleared(Optional.of(owner), false, List.of()));
        }
    }

    /** Abort result to issuer: whether nuclear strikes were canceled too; after a nuclear clear, whose ruins keep settling. */
    public static MutableComponent clearedMessage(MinecraftServer server, int n, boolean nuclear) {
        MutableComponent message = Component.translatable(nuclear ? "incoming.cleared" : "incoming.cleared.conventional", n);
        if (!nuclear) return message;
        int ruins = 0;
        for (ServerLevel level : server.getAllLevels()) ruins += NuclearWorld.get(level).settling(level).size();
        return ruins == 0 ? message : message.append(" ").append(Component.translatable("incoming.cleared.ruins", ruins));
    }
}
