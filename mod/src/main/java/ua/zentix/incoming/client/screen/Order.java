package ua.zentix.incoming.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.wrapper.PlayerInvWrapper;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.map.MapPlayers;
import ua.zentix.incoming.client.map.MapTarget;
import ua.zentix.incoming.guidance.FlightController;
import ua.zentix.incoming.item.DesignatorItem;
import ua.zentix.incoming.launcher.LauncherLinks;
import ua.zentix.incoming.net.C2S;
import ua.zentix.incoming.registry.ModDataComponents;
import ua.zentix.incoming.strike.FlightTime;
import ua.zentix.incoming.strike.LaunchPreparation;
import ua.zentix.incoming.strike.Loadout;
import ua.zentix.incoming.strike.Munitions;
import ua.zentix.incoming.strike.ServerActions;
import ua.zentix.incoming.strike.TargetMode;
import ua.zentix.incoming.strike.Waypoints;
import ua.zentix.incoming.strike.WeaponSpec;
import ua.zentix.incoming.strike.WeaponType;

import java.util.Optional;
import java.util.UUID;

/**
 * The order being made on the map: the settings of the remote in hand (kept in it and sent to the server at every change)
 * and what follows from them for the player: stock, launch place, time to impact and what stands in the way. The server
 * checks the order again.
 */
public final class Order {
    /** Largest count and spread offered; commands go further. */
    static final int MAX_COUNT = 30, MAX_SPREAD = 150;
    /** Warning a non-operator's ICBM gives its target at least, ticks ({@code NuclearKeys}). */
    private static final int MIN_WARNING = 1800;
    /** Settings for those without a remote in hand (map opened by key or command). */
    private static Loadout detached = Loadout.DEFAULT;

    @Nullable
    private final InteractionHand hand;
    private Loadout loadout;
    /** Made in the binoculars: the target is what the eye rests on, and the map's route and launch place stay out of it. */
    private final boolean look;
    /** Craft picked as target. */
    @Nullable
    private UUID craft;

    Order() {
        this(false);
    }

    public Order(boolean look) {
        this.look = look;
        LocalPlayer p = Minecraft.getInstance().player;
        InteractionHand held = null;
        if (p != null) {
            for (InteractionHand x : InteractionHand.values()) {
                if (held == null && p.getItemInHand(x).getItem() instanceof DesignatorItem) held = x;
            }
        }
        hand = held;
        loadout = held != null ? DesignatorItem.loadout(p.getItemInHand(held)) : detached;
        // an older remote may hold more than this world allows: the console shows what will really fly
        int cap = IncomingConfig.SERVER.nukeMaxYield.get();
        if (loadout.nuke().yieldKt() > cap) loadout = loadout.withNuke(loadout.nuke().withYield(cap));
        if (loadout.nuke().onCarrier() && !IncomingConfig.SERVER.carrierNukes.get()) loadout = loadout.withNuke(loadout.nuke().withOnCarrier(false));
    }

    public Loadout loadout() {
        return loadout;
    }

    public WeaponType weapon() {
        return loadout.weapon();
    }

    public WeaponSpec spec() {
        return loadout.weapon().spec();
    }

    public boolean nuclear() {
        return loadout.nuclear();
    }

    /** Burst above the ground: only where the warhead lets choose. */
    public boolean airBurst() {
        return spec().warhead().chooseBurst() && loadout.nuke().airBurst();
    }

    public void set(Loadout l) {
        if (l.equals(loadout)) return;
        loadout = l;
        LocalPlayer p = Minecraft.getInstance().player;
        if (hand == null || p == null) {
            detached = l;
            return;
        }
        ItemStack stack = p.getItemInHand(hand);
        if (!(stack.getItem() instanceof DesignatorItem)) return;
        stack.set(ModDataComponents.LOADOUT.get(), l);
        PacketDistributor.sendToServer(new C2S.SetLoadout(hand, l));
    }

    // ---------------------------------------------------------------- target

    void aimAtPlace() {
        craft = null;
        set(loadout.withMode(TargetMode.MAP));
    }

    void aimAtPlayer(String name) {
        craft = null;
        set(loadout.withMode(TargetMode.PLAYER).withPlayer(name));
    }

    void aimAtCraft(UUID id) {
        craft = id;
        set(loadout.withMode(TargetMode.AIRCRAFT));
    }

    /** Name of the player aimed at. */
    Optional<String> player() {
        return !look && loadout.mode() == TargetMode.PLAYER && !loadout.player().isEmpty() ? Optional.of(loadout.player()) : Optional.empty();
    }

    Optional<UUID> craft() {
        return !look && loadout.mode() == TargetMode.AIRCRAFT ? Optional.ofNullable(craft) : Optional.empty();
    }

    // ---------------------------------------------------------------- where from and by what

    /** Fixed launchers linked to the remote: the order becomes their mission ({@link LauncherLinks}). */
    public int linked() {
        LocalPlayer p = Minecraft.getInstance().player;
        return hand != null && p != null ? LauncherLinks.of(p.getItemInHand(hand)).size() : 0;
    }

    /** Operator or world host may pick the launch place, as the server checks ({@code ServerActions.launchSiteProblem}). */
    static boolean mayPickLaunchSite() {
        return trusted();
    }

    /** Operator or world host, as the server tells them ({@code NuclearKeys.trusted}). */
    public static boolean trusted() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && (mc.player.hasPermissions(2) || mc.hasSingleplayerServer());
    }

    /** Launch place this strike uses; empty: near the player, or the linked launchers' own places. */
    Optional<Vec3> launchFrom() {
        return look || linked() > 0 || !mayPickLaunchSite() ? Optional.empty() : MapTarget.launchPoint(Minecraft.getInstance().level);
    }

    boolean routed() {
        return spec().route().waypoints();
    }

    /** Points of the route the weapon will fly; none for a weapon without one. */
    Waypoints via() {
        return !look && routed() ? MapTarget.waypoints(Minecraft.getInstance().level) : Waypoints.NONE;
    }

    /** Whether the player pays for the munitions: survival, and not a mission for launchers with their own stock. */
    public boolean pays() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p != null && !p.hasInfiniteMaterials() && linked() == 0;
    }

    /** Rounds with the player. */
    public int stock() {
        WeaponSpec.Munition m = spec().munition();
        return held(m.item().get(), m.rounds());
    }

    private static int held(Item item, int perItem) {
        LocalPlayer p = Minecraft.getInstance().player;
        return p == null ? 0 : Munitions.held(new PlayerInvWrapper(p.getInventory()), item, perItem);
    }

    public int maxCount() {
        return Math.min(MAX_COUNT, IncomingConfig.SERVER.maxSalvo.get());
    }

    public int maxSpread() {
        return Math.min(MAX_SPREAD, IncomingConfig.SERVER.maxSpread.get());
    }

    // ---------------------------------------------------------------- what comes of it

    /** What {@link #ticks} was counted for: a missile's flight is flown ahead whole, too much for every frame. */
    private record Asked(WeaponType weapon, Vec3 from, Vec3 aim, int yaw, Waypoints via, boolean launcher, boolean airBurst) {}

    @Nullable
    private static Asked asked;
    private static int ticks;
    private static long askedAt;
    private static final long ASK_NANOS = 200_000_000L;

    /** The ICBM: it is made ready on the ground first ({@link LaunchPreparation}). */
    boolean prepared() {
        return spec().launch() == WeaponSpec.Launch.ICBM;
    }

    public double seconds(Vec3 me, Vec3 aim) {
        return seconds(me, aim, loadout.nuke());
    }

    /**
     * Seconds from the order to the first impact at {@code aim} by the weapon's own flight law ({@link FlightTime}), an ICBM's
     * preparation included; the player at {@code me}, {@code nuke} as it is being set.
     */
    double seconds(Vec3 me, Vec3 aim, Loadout.Nuke nuke) {
        if (prepared()) {
            int set = IncomingConfig.SERVER.nukeFlightTime.get();
            return LaunchPreparation.seconds(nuke) + (mayPickLaunchSite() ? set : Math.max(set, MIN_WARNING)) / 20.0;
        }
        Optional<Vec3> site = launchFrom();
        Vec3 from = whole(site.orElse(me)), at = whole(aim);
        // as the server takes the course: from the launch site, else where the player looks
        float yaw = site.isPresent() ? FlightController.anglesTo(from, at)[0] : Minecraft.getInstance().player.getYRot();
        Asked now = new Asked(weapon(), from, at, Math.round(yaw / 5) * 5, via(), site.isPresent() || linked() > 0 || IncomingConfig.SERVER.launchNearPlayer.get(),
                nuclear() && loadout.nuke().airBurst());
        // a moving aim asks anew every frame; the time it had is as good for a few ticks
        if (!now.equals(asked) && (asked == null || asked.weapon != now.weapon || System.nanoTime() - askedAt > ASK_NANOS)) {
            asked = now;
            askedAt = System.nanoTime();
            ticks = FlightTime.ticks(now.weapon, now.from, now.aim, now.yaw, now.via, now.launcher, now.airBurst);
        }
        // the alarm goes to the target first, the carrier after it (NuclearKeys)
        return (nuclear() && !mayPickLaunchSite() ? ticks + MIN_WARNING : ticks) / 20.0;
    }

    private static Vec3 whole(Vec3 v) {
        return new Vec3(Math.floor(v.x), Math.floor(v.y), Math.floor(v.z));
    }

    /**
     * What keeps the order from flying, the first thing the player can put right, in a few words; null when it can go.
     *
     * @param aim where it strikes; null if no target is chosen or the chosen one is not on the map
     */
    @Nullable
    public Component problem(Vec3 me, @Nullable Vec3 aim) {
        if (nuclear()) {
            if (!IncomingConfig.SERVER.nukeEnabled.get()) return Component.translatable("incoming.map.problem.nuke_off");
            if (linked() > 0) return Component.translatable("incoming.map.problem.linked_nuke");
        }
        // a player the server no longer shows as a target is not one, though the remote remembers the name
        if (aim == null && player().filter(name -> MapPlayers.targets(Minecraft.getInstance().level).stream().anyMatch(name::equalsIgnoreCase)).isEmpty())
            return Component.translatable("incoming.map.problem.no_target");
        if (pays()) {
            Munitions.Bill bill = Munitions.Bill.of(ServerActions.clamp(loadout));
            if (stock() < bill.shots()) return Component.translatable("incoming.map.problem.no_rounds", spec().munition().item().get().getDescription());
            if (held(Munitions.warhead(), 1) < bill.warheads()) return Component.translatable("incoming.map.problem.no_warhead");
        }
        if (aim == null) return null;
        int range = IncomingConfig.SERVER.mapRange.get();
        if (Math.hypot(aim.x - me.x, aim.z - me.z) > range) return Component.translatable("incoming.map.problem.far");
        Vec3 from = launchFrom().orElse(me);
        if (Math.hypot(from.x - me.x, from.z - me.z) > range) return Component.translatable("incoming.map.problem.launch_far");
        Waypoints via = via();
        return !via.isEmpty() && !via.within(weapon(), from, aim) ? Component.translatable("incoming.map.problem.route") : null;
    }

    /** The order for the server; {@code place} is the picked place, for a map target. */
    C2S.Fire packet(Optional<C2S.AimHint> place) {
        return new C2S.Fire(loadout, loadout.mode() == TargetMode.MAP ? place : Optional.empty(), craft(), via(), launchFrom());
    }
}
