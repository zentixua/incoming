package ua.zentix.incoming.strike;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.api.StrikeRoundEvent;
import ua.zentix.incoming.net.C2S;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.incoming.registry.ModSounds;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Nuclear strike by a non-operator player ({@code nuclear.ops_only = false}; player-rule order, {@code rules} in
 * {@link ServerActions#strike}):
 * <ul>
 * <li><b>second key</b>: paid order waits for another player within {@code second_key_distance} blocks of
 * launcher player to press “Second key” ({@link C2S.NuclearKey}) within {@code second_key_window} seconds. They
 * and nearby players see it as a boss bar ({@link S2C.SecondKey}). Timeout means no launch and payment refunded. Alone online: no key
 * needed. Operator, host, console, command block bypass key ({@link #trusted});
 * <li><b>at least 90 s flight/delay</b> ({@link #MIN_WARNING}): ICBM flies at least 90 s (launch starts target
 * owner countdown); carrier (cruise missile, B-2) launches after a 90 s delay. With the early-warning network, target siren and line within
 * warning radius; non-operator cannot retarget nuclear projectile from camera;
 * <li><b>launch detected</b>: with the early-warning network, all players receive “ICBM launch detected from area X, Z” ({@link #AREA_CELL}-block
 * cell) and air-raid siren.
 * </ul>
 * Orders unsaved (last seconds): nuclear abort (operator/host), server stop, or launching player logout before
 * second key cancel with refund. Launching player can cancel their own ICBM only during its preparation
 * ({@link LaunchPreparation}); any other nuclear abort is only for operator/host. Separate per world (in {@link StrikeWorld}); online players passed as parameter: GameTest
 * {@code FakePlayer} is absent from player list.
 */
public final class NuclearKeys {
    /** Target warning at least this many ticks before impact (90 s). */
    public static final int MIN_WARNING = 90 * 20;
    /** Launch-area cell for “Launch detected” line, blocks. */
    public static final int AREA_CELL = 256;
    /** “Second key” key (client, {@code client.Keys}); player lines render its client binding. */
    public static final String KEY = "key.incoming.second_key";
    /** Ticks between telling the launching player and those near that a key is needed. */
    private static final int PROMPT_EVERY = 20;

    private final List<Order> orders = new ArrayList<>();

    /** For {@link StrikeWorld}: per-world, unsaved. */
    NuclearKeys() {}

    public static NuclearKeys get(ServerLevel level) {
        return StrikeWorld.get(level).keys();
    }

    /** Order awaiting second key or, for carrier, pre-launch warning end. */
    private static final class Order {
        final ServerLevel level;
        final UUID ownerId;
        final String name;
        final Loadout loadout;
        final ServerActions.Aim aim;
        final Waypoints via;
        @Nullable
        final LaunchOrigin from;
        final UUID placeKey = UUID.randomUUID();
        int waited;
        @Nullable
        final Munitions.Bill paid;
        /** The order's one round ({@link Orders}); null outside the order lifecycle. */
        @Nullable
        final RoundRef round;
        final long created;
        final long deadline;
        /** Players asked to turn the key. */
        final Set<UUID> prompted = new HashSet<>();
        /** Last known launching-player object (different after respawn, found by UUID among online players). */
        ServerPlayer owner;
        Vec3 lastPos;
        float lastYaw;
        /** Carrier launch tick after warning; -1 waits for second key. */
        long launchAt = -1;
        @Nullable
        String confirmer;

        Order(ServerPlayer owner, Loadout loadout, ServerActions.Aim aim, Waypoints via, @Nullable LaunchOrigin from, @Nullable Munitions.Bill paid,
              @Nullable RoundRef round, long deadline) {
            this.level = owner.serverLevel();
            this.ownerId = owner.getUUID();
            this.name = owner.getGameProfile().getName();
            this.loadout = loadout;
            this.aim = aim;
            this.via = via;
            this.from = from;
            this.paid = paid;
            this.round = round;
            this.created = level.getGameTime();
            this.deadline = deadline;
            this.owner = owner;
            this.lastPos = owner.position();
            this.lastYaw = owner.getYRot();
        }

        boolean icbm() {
            return loadout.weapon().spec().launch() == WeaponSpec.Launch.ICBM;
        }

        /** Launching player in game: online UUID lookup, otherwise previous object if still in world (GameTest). */
        @Nullable
        ServerPlayer owner(Collection<? extends ServerPlayer> online) {
            ServerPlayer found = null;
            for (ServerPlayer p : online) {
                if (p.getUUID().equals(ownerId)) found = p;
            }
            if (found == null && !owner.isRemoved() && !owner.hasDisconnected()) found = owner;
            if (found != null) {
                owner = found;
                lastPos = found.position();
                lastYaw = found.getYRot();
            }
            return found;
        }
    }

    /** Bypass second key and advance warning: operator and singleplayer/LAN host. Also allowed nuclear abort. */
    public static boolean trusted(ServerPlayer player) {
        return player.hasPermissions(2) || player.server.isSingleplayerOwner(player.getGameProfile());
    }

    /**
     * Non-operator nuclear order (permissions/payment checked): others online means second-key wait; alone,
     * immediate, but at least 90 s warning.
     *
     * @param online online players (server list; GameTest its own)
     * @param paid launching player's payment ({@link Munitions}); null if unpaid (creative)
     * @return order accepted: launched, awaiting second key, or carrier pre-launch warning running
     */
    public static boolean order(ServerPlayer owner, Collection<? extends ServerPlayer> online, Loadout loadout, ServerActions.Aim aim, Waypoints via,
                                @Nullable Munitions.Bill paid) {
        return order(owner, online, loadout, aim, via, null, paid);
    }

    /** Same order with an already-authorized launch origin. */
    public static boolean order(ServerPlayer owner, Collection<? extends ServerPlayer> online, Loadout loadout, ServerActions.Aim aim, Waypoints via,
                                @Nullable LaunchOrigin from, @Nullable Munitions.Bill paid) {
        return order(owner, online, loadout, aim, via, from, paid, null);
    }

    /** Same order as admitted order round {@code round}: every way out of the wait ends it ({@link Orders#ended}). */
    public static boolean order(ServerPlayer owner, Collection<? extends ServerPlayer> online, Loadout loadout, ServerActions.Aim aim, Waypoints via,
                                @Nullable LaunchOrigin from, @Nullable Munitions.Bill paid, @Nullable RoundRef round) {
        ServerLevel level = owner.serverLevel();
        NuclearKeys keys = get(level);
        Order o = new Order(owner, loadout, aim, via, from, paid, round, level.getGameTime() + window());
        boolean alone = true;
        for (ServerPlayer p : online) {
            if (!p.getUUID().equals(owner.getUUID())) alone = false;
        }
        if (alone) return keys.arm(o, online);
        keys.orders.add(o);
        keys.prompt(o, online, owner);
        Incoming.LOG.info("Nuclear launch waits {} s for a second key: {} at {} {} {} — {}", window() / 20, loadout.weapon().getSerializedName(),
                Mth.floor(aim.point().x), Mth.floor(aim.point().y), Mth.floor(aim.point().z), o.name);
        return true;
    }

    /** “Second key” packet. */
    public static void onKey(C2S.NuclearKey p, IPayloadContext ctx) {
        ServerPlayer player = ServerActions.living(ctx);
        if (player != null) confirm(player, player.server.getPlayerList().getPlayers());
    }

    /**
     * {@code by} turned second key: earliest order by a launching player within {@code second_key_distance}
     * (cannot confirm own order).
     *
     * @return order confirmed
     */
    public static boolean confirm(ServerPlayer by, Collection<? extends ServerPlayer> online) {
        double d = distance();
        Order best = null;
        NuclearKeys where = null;
        for (ServerLevel level : by.server.getAllLevels()) {
            if (!level.hasData(ModAttachments.STRIKE_WORLD)) continue;
            NuclearKeys keys = get(level);
            for (Order o : keys.orders) {
                if (o.launchAt >= 0 || o.ownerId.equals(by.getUUID())) continue;
                ServerPlayer owner = o.owner(online);
                if (owner == null || owner.level() != by.level() || owner.distanceToSqr(by) > d * d) continue;
                if (best == null || o.created < best.created) {
                    best = o;
                    where = keys;
                }
            }
        }
        if (best == null) {
            by.displayClientMessage(Component.translatable("incoming.nuke.key.none", distance()).withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        // a key holder needs the right to nuclear weapons themselves (Authority: incoming.nuclear)
        Authority.Denial denied = Authority.check(Authority.Action.SECOND_KEY, Authority.Actor.of(by));
        if (denied != null) {
            ServerActions.refuse(by, denied.line());
            return false;
        }
        // the order asks its owner's rights again as the key turns (Authority, the nuclear flag included); the accepted
        // loadout stays as paid: carrier and yield settings changed meanwhile do not redefine it
        ServerPlayer launching = best.owner(online);
        Authority.Denial revoked = launching == null ? null
                : Authority.check(Authority.Action.launch(best.loadout.weapon(), true), Authority.Actor.of(launching));
        if (revoked != null) {
            where.orders.remove(best);
            asked(best, online);
            ServerActions.refuse(launching, revoked.line());
            drop(best, online, "rights revoked before the second key");
            by.displayClientMessage(Component.translatable("incoming.nuke.key.none", distance()).withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        best.confirmer = by.getGameProfile().getName();
        Incoming.LOG.info("Second key: {} confirmed nuclear launch {} — {}", best.confirmer, best.loadout.weapon().getSerializedName(), best.name);
        Component done = Component.translatable("incoming.nuke.key.confirmed", by.getDisplayName(), what(best.loadout)).withStyle(ChatFormatting.GOLD);
        by.sendSystemMessage(done);
        ServerPlayer owner = best.owner(online);
        if (owner != null) owner.sendSystemMessage(done);
        where.arm(best, online);
        return true;
    }

    /**
     * Keys turned (or launching player alone online): ICBM immediately, at least 90 s flight; carrier warns
     * target now, launches in 90 s.
     */
    private boolean arm(Order o, Collection<? extends ServerPlayer> online) {
        asked(o, online);
        if (o.icbm()) {
            if (LaunchPlaces.waits(o.level, o.loadout.weapon(), o.from)) {
                o.launchAt = o.level.getGameTime();
                if (!orders.contains(o)) orders.add(o);
                LaunchPlaces.hold(o.level, o.from, o.placeKey);
                return true;
            }
            orders.remove(o);
            return launch(o, online).ok();
        }
        o.launchAt = o.level.getGameTime() + MIN_WARNING;
        if (!orders.contains(o)) orders.add(o);
        alarm(o, online);
        ServerPlayer owner = o.owner(online);
        if (owner != null) {
            owner.sendSystemMessage(Component.translatable("incoming.nuke.alarm.armed", MIN_WARNING / 20).withStyle(ChatFormatting.GOLD));
        }
        Incoming.LOG.info("Nuclear alarm at target {} {} {}: {} — launch in {} s — {}", Mth.floor(o.aim.point().x), Mth.floor(o.aim.point().y),
                Mth.floor(o.aim.point().z), o.loadout.weapon().getSerializedName(), MIN_WARNING / 20, o.name);
        return true;
    }

    /**
     * Target warning before carrier launch: siren (as for approaching projectile), line to all within nuclear
     * warning radius.
     */
    private static void alarm(Order o, Collection<? extends ServerPlayer> online) {
        if (!IncomingConfig.SERVER.earlyWarning.get()) return;
        Vec3 at = o.aim.point();
        StrikeService.siren(o.level, o.loadout.weapon(), at);
        double r = IncomingConfig.SERVER.nukeWarningRadius.get();
        Component line = Component.translatable("incoming.nuke.alarm.carrier", what(o.loadout), cell(at.x), cell(at.z), MIN_WARNING / 20)
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD);
        for (ServerPlayer p : online) {
            if (p.level() == o.level && p.position().distanceToSqr(at) <= r * r) p.sendSystemMessage(line);
        }
    }

    /**
     * Execute order: log, launch, report to launcher player; failure refunds, success announces “launch detected”
     * to everyone.
     */
    private static StrikeService.Result launch(Order o, Collection<? extends ServerPlayer> online) {
        ServerPlayer owner = o.owner(online);
        Loadout l = o.loadout;
        ServerActions.Aim aim = o.aim;
        String who = o.name + (o.confirmer == null ? "" : " (second key — " + o.confirmer + ")");
        StrikeService.log(o.level, who, l.weapon(), 1, 0, aim.target(), aim.point(), o.via, o.from);
        StrikeService.Result r;
        String why = "nuclear launch failed";
        try {
            if (o.icbm()) {
                r = StrikeService.launchIcbm(o.level, aim.target(), aim.point(), l.nuke(), owner, o.ownerId, o.from, flightTicks(), o.round);
            } else if (owner != null) {
                r = StrikeService.launchBy(o.level, l.weapon(), aim.target(), aim.point(), owner.getYRot(), owner, true, l.nuke(), o.via, o.from, o.round);
            } else {
                // Carrier after warning, launching player offline: launch from afar, like salvo with offline owner.
                r = StrikeService.launch(o.level, l.weapon(), aim.target(), aim.point(), o.lastYaw, o.ownerId, true, l.nuke(), o.via, o.from, o.round);
            }
        } catch (RuntimeException e) {
            Incoming.LOG.error("Nuclear launch {} failed with an exception — {}", l.weapon().getSerializedName(), who, e);
            r = StrikeService.Result.FAILED;
            why = "nuclear launch failed with an exception";
        }
        int prep = r.ok() && o.icbm() ? ua.zentix.incoming.nuclear.NuclearStrikes.preparing(o.level, o.round, o.ownerId, o.paid != null, launchedFrom(o)) : 0;
        if (owner != null) {
            if (r.ok()) StrikeService.confirm(owner, l.weapon());
            else ServerActions.refuse(owner, Component.translatable("incoming.launch_failed"));
        }
        if (!r.ok()) {
            boolean refunded = o.paid != null && Munitions.refund(owner != null ? List.of(owner) : online, o.ownerId, o.paid, why);
            end(o, StrikeRoundEvent.Outcome.FAILED, refunded);
        } else if (prep == 0) {
            detected(o, online);
        }
        return r;
    }

    /** Order {@code o}, already out of the list, never leaves: refund its owner and end its round. */
    private static void drop(Order o, Collection<? extends ServerPlayer> online, String why) {
        ServerPlayer owner = o.owner(online);
        boolean refunded = o.paid != null && Munitions.refund(owner != null ? List.of(owner) : online, o.ownerId, o.paid, why);
        end(o, StrikeRoundEvent.Outcome.RECALLED, refunded);
        Incoming.LOG.info("Nuclear launch {} cancelled ({}) — {}", o.loadout.weapon().getSerializedName(), why, o.name);
    }

    /** The order's round never left: it ends here ({@link Orders#ended}). */
    private static void end(Order o, StrikeRoundEvent.Outcome outcome, boolean refunded) {
        if (o.round != null) Orders.ended(o.level, o.round, o.loadout.weapon(), o.ownerId, RoundEnd.unreleased(outcome, refunded));
    }

    /** Non-operator ICBM flies at least 90 s: target warning duration. */
    static int flightTicks() {
        return Math.max(IncomingConfig.SERVER.nukeFlightTime.get(), MIN_WARNING);
    }

    /** Place a detected launch of order {@code o} names. */
    private static Vec3 launchedFrom(Order o) {
        return o.from == null ? o.lastPos : o.from.at(o.level);
    }

    /**
     * Launch detected: all online get launch area ({@link #AREA_CELL} cell) and air-raid siren; those already
     * warned by ICBM launch (same world, within target warning radius) get no second siren.
     */
    private static void detected(Order o, Collection<? extends ServerPlayer> online) {
        if (!IncomingConfig.SERVER.earlyWarning.get()) return;
        Vec3 from = launchedFrom(o);
        int x = cell(from.x), z = cell(from.z);
        MutableComponent line = o.icbm() ? Component.translatable("incoming.nuke.launch_detected", x, z)
                : Component.translatable("incoming.nuke.launch_detected.carrier", item(o.loadout).getDescription(), x, z);
        List<ServerPlayer> all = new ArrayList<>(online);
        ServerPlayer owner = o.owner(online);
        if (owner != null && !all.contains(owner)) all.add(owner);
        announce(o.level, o.icbm(), line, o.aim.point(), all);
        Incoming.LOG.info("Nuclear launch detected: {} from area {} {} — {}", o.loadout.weapon().getSerializedName(), x, z, o.name);
    }

    /**
     * “Launch detected” for a player-rule ICBM whose preparation has ended: it leaves {@code pad} now. Same line and siren
     * as {@link #detected}.
     */
    public static void liftedOff(ServerLevel level, Vec3 pad, Vec3 target, Collection<? extends ServerPlayer> online) {
        if (IncomingConfig.SERVER.earlyWarning.get()) announce(level, true, Component.translatable("incoming.nuke.launch_detected", cell(pad.x), cell(pad.z)), target, online);
    }

    private static void announce(ServerLevel level, boolean icbm, MutableComponent line, Vec3 target, Collection<? extends ServerPlayer> to) {
        double r = IncomingConfig.SERVER.nukeWarningRadius.get();
        line.withStyle(ChatFormatting.RED);
        for (ServerPlayer p : to) {
            p.sendSystemMessage(line);
            boolean alarmed = icbm && p.level() == level && p.position().distanceToSqr(target) <= r * r;
            if (!alarmed) p.playNotifySound(ModSounds.SIREN.get(), SoundSource.MASTER, 1.0f, 1.0f);
        }
    }

    /** Area coordinate: nearest multiple of {@link #AREA_CELL}. */
    public static int cell(double v) {
        return (int) (Math.round(v / AREA_CELL) * AREA_CELL);
    }

    /** Invite nearby launching-player companions not yet asked for second key. */
    private void prompt(Order o, Collection<? extends ServerPlayer> online, ServerPlayer owner) {
        double d = distance();
        int left = (int) Math.max(1, o.deadline - o.level.getGameTime());
        PacketDistributor.sendToPlayer(owner, new S2C.SecondKey(owner.getDisplayName(), what(o.loadout), left, window(), distance(), true));
        for (ServerPlayer p : online) {
            if (p.getUUID().equals(o.ownerId) || p.level() != owner.level() || p.distanceToSqr(owner) > d * d) continue;
            // only those who may turn the key are asked (Authority: incoming.nuclear)
            if (!Authority.allows(Authority.Action.SECOND_KEY, p)) continue;
            o.prompted.add(p.getUUID());
            PacketDistributor.sendToPlayer(p, new S2C.SecondKey(owner.getDisplayName(),
                    Component.translatable("incoming.nuke.key.at", what(o.loadout), Mth.floor(o.aim.point().x), Mth.floor(o.aim.point().z)), left, window(), distance(), false));
        }
    }

    /** The wait of {@code o} is over: nobody is asked any more. */
    private static void asked(Order o, Collection<? extends ServerPlayer> online) {
        for (ServerPlayer p : online) {
            if (p.getUUID().equals(o.ownerId) || o.prompted.contains(p.getUUID())) PacketDistributor.sendToPlayer(p, S2C.SecondKey.OVER);
        }
        o.prompted.clear();
    }

    /** World tick end: second-key expiry, carrier launch after warning, invite arrivals. */
    void tick(ServerLevel level, Collection<? extends ServerPlayer> online) {
        if (orders.isEmpty()) return;
        long now = level.getGameTime();
        for (Order o : List.copyOf(orders)) {
            if (o.launchAt >= 0) {
                if (o.from != null && LaunchPlaces.fromPad(o.loadout.weapon())) {
                    LaunchPlaces.hold(level, o.from, o.placeKey);
                    if (!LaunchPlaces.ready(level, o.from) && o.waited++ < LaunchPlaces.WAIT) continue;
                }
                if (now < o.launchAt) continue;
                // the hard gate holds to the last moment: nuclear weapons switched off meanwhile, nothing leaves. A paid
                // order waits for its owner to come back for the refund (an offline inventory takes nothing back), or
                // for nuclear weapons to come back on.
                if (!IncomingConfig.SERVER.nukeEnabled.get()) {
                    ServerPlayer owner = o.owner(online);
                    if (owner == null && o.paid != null) continue;
                    if (!orders.remove(o)) continue;
                    if (owner != null) ServerActions.refuse(owner, Component.translatable("incoming.nuke.disabled"));
                    drop(o, online, "nuclear weapons disabled before launch");
                    continue;
                }
                if (!orders.remove(o)) continue;
                launch(o, online);
            } else if (now >= o.deadline) {
                if (!orders.remove(o)) continue;
                asked(o, online);
                ServerPlayer owner = o.owner(online);
                if (owner != null) {
                    owner.sendSystemMessage(Component.translatable("incoming.nuke.key.expired", window() / 20).withStyle(ChatFormatting.RED));
                }
                boolean refunded = o.paid != null && Munitions.refund(owner != null ? List.of(owner) : online, o.ownerId, o.paid, "no second key");
                end(o, StrikeRoundEvent.Outcome.RECALLED, refunded);
                Incoming.LOG.info("No second key within {} s: nuclear launch {} cancelled — {}", window() / 20, o.loadout.weapon().getSerializedName(), o.name);
            } else if ((now - o.created) % PROMPT_EVERY == 0) {
                ServerPlayer owner = o.owner(online);
                if (owner != null) prompt(o, online, owner);
            }
        }
    }

    /**
     * Rounds of orders waiting for a second key or the carrier's pre-launch warning ({@link OrderStatus}): queued, arrival
     * unknown (a second key may never come; the launch waits for its site).
     */
    void rounds(java.util.function.Consumer<OrderStatus.Round> out) {
        for (Order o : orders) {
            if (o.round != null) out.accept(OrderStatus.Round.queued(o.round, o.ownerId, o.loadout.weapon()));
        }
    }

    /** Whether {@code player} is asked now to turn the key for someone's launch. */
    public boolean asks(ServerPlayer player) {
        return orders.stream().anyMatch(o -> o.prompted.contains(player.getUUID()));
    }

    /** Orders awaiting second key or post-warning launch. */
    public int pending() {
        return orders.size();
    }

    /**
     * Projectiles in player's pending orders: count as active for {@code max_active_per_player} ({@link
     * StrikeWorld#active}).
     */
    public int waiting(UUID owner) {
        int n = 0;
        for (Order o : orders) {
            if (o.ownerId.equals(owner)) n += o.loadout.count();
        }
        return n;
    }

    /**
     * Cancel all pending nuclear orders, refund online owners: operator/host nuclear abort, server stop.
     *
     * @param notice owner message, or null
     * @return canceled count
     */
    public static int cancelAll(MinecraftServer server, Collection<? extends ServerPlayer> online, @Nullable Component notice, String why) {
        return cancel(server, online, null, notice, why);
    }

    /** Same for orders carrying group name {@code tag} ({@link ua.zentix.incoming.strike.Order#tagged}); null means all. */
    public static int cancel(MinecraftServer server, Collection<? extends ServerPlayer> online, @Nullable String tag, @Nullable Component notice, String why) {
        int n = 0;
        for (ServerLevel level : server.getAllLevels()) {
            if (!level.hasData(ModAttachments.STRIKE_WORLD)) continue;
            NuclearKeys keys = get(level);
            for (Order o : List.copyOf(keys.orders)) {
                if (tag != null && (o.round == null || !tag.equals(o.round.tag()))) continue;
                if (!keys.orders.remove(o)) continue;
                asked(o, online);
                n++;
                ServerPlayer owner = o.owner(online);
                if (owner != null && notice != null) owner.sendSystemMessage(notice);
                boolean refunded = o.paid != null && Munitions.refund(owner != null ? List.of(owner) : online, o.ownerId, o.paid, why);
                end(o, StrikeRoundEvent.Outcome.RECALLED, refunded);
                Incoming.LOG.info("Nuclear launch {} cancelled ({}) — {}", o.loadout.weapon().getSerializedName(), why, o.name);
            }
        }
        return n;
    }

    /**
     * Launching player logged out before second key: cancel, refund them (inventory saved after event). Carrier
     * already warning target launches without them.
     */
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer player)) return;
        for (ServerLevel level : player.server.getAllLevels()) {
            if (!level.hasData(ModAttachments.STRIKE_WORLD)) continue;
            NuclearKeys keys = get(level);
            for (Order o : List.copyOf(keys.orders)) {
                if (o.launchAt >= 0 || !o.ownerId.equals(player.getUUID()) || !keys.orders.remove(o)) continue;
                boolean refunded = o.paid != null && Munitions.refund(List.of(player), o.ownerId, o.paid, "launching player left before the second key");
                end(o, StrikeRoundEvent.Outcome.RECALLED, refunded);
                Incoming.LOG.info("Nuclear launch {} cancelled: {} left before the second key", o.loadout.weapon().getSerializedName(), o.name);
            }
        }
    }

    /** Order weapon for messages: “ICBM, 15 kt”, “Cruise missile with nuclear warhead, 15 kt”. */
    private static Component what(Loadout l) {
        return Component.translatable(l.weapon().spec().warhead().always() ? "incoming.nuke.key.what" : "incoming.nuke.key.what.carrier",
                item(l).getDescription(), l.nuke().yieldKt());
    }

    private static Item item(Loadout l) {
        return l.weapon().spec().munition().item().get();
    }

    private static int window() {
        return IncomingConfig.SERVER.nukeSecondKeyWindow.get() * 20;
    }

    private static int distance() {
        return IncomingConfig.SERVER.nukeSecondKeyDistance.get();
    }
}
