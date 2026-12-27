package ua.zentix.incoming.client.screen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import ua.zentix.base.api.Craft;
import ua.zentix.base.api.Visibility;
import ua.zentix.base.api.Wind;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.aim.Designator;
import ua.zentix.incoming.client.hud.ClientFlights;
import ua.zentix.incoming.client.hud.HudDraw;
import ua.zentix.incoming.client.map.FalloutLayer;
import ua.zentix.incoming.client.map.FrontLook;
import ua.zentix.incoming.client.map.MapPlayers;
import ua.zentix.incoming.client.map.MapProjection;
import ua.zentix.incoming.client.map.MapSymbols;
import ua.zentix.incoming.client.map.MapTarget;
import ua.zentix.incoming.client.map.TerrainTiles;
import ua.zentix.incoming.client.nuclear.ClientNuclear;
import ua.zentix.incoming.client.render.WeaponView;
import ua.zentix.incoming.client.ui.PopupMenu;
import ua.zentix.incoming.client.ui.PushButton;
import ua.zentix.incoming.client.ui.Ui;
import ua.zentix.incoming.client.ui.ValueSlider;
import ua.zentix.incoming.compat.SubLevels;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.net.C2S;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.BlastModel;
import ua.zentix.incoming.nuclear.model.ImpactPreview;
import ua.zentix.incoming.strike.Loadout;
import ua.zentix.incoming.strike.NuclearReview;
import ua.zentix.incoming.strike.Waypoints;
import ua.zentix.incoming.strike.WeaponSpec;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.target.Sightings;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * The console: one map over the whole screen on which a strike is ordered. Weapons on the left (keys 1–6), the order on
 * the right, own flights with "Call off" at the top left, everything else on the map itself. Left click aims at a place,
 * a player's face or a craft; the right button opens a menu (strike here, route point, launch from here) and removes a
 * point under it; dragging moves the map or a point, the wheel zooms at the pointer. Shift+click and Ctrl+click are the
 * menu's shortcuts, Enter launches, Space returns to the player.
 * <p>
 * Shown is what the player decides by: target with its spread or zones, distance, time to impact, who stands there. What
 * is wrong stands in one red line over the launch button, only while it is wrong. A nuclear launch is held for
 * {@link NuclearReview#HOLD_TICKS}: the server reviews the order when the press begins and launches at its end; letting go
 * earlier launches nothing.
 */
public class MapScreen extends Screen {
    /** Pixels per block: from 1024 blocks per pixel to 8 pixels per block. */
    private static final double MIN_SCALE = 1.0 / 1024, MAX_SCALE = 8, ZOOM_STEP = 1.25;
    /** Mouse movement beyond this, pixels, drags instead of clicking; a sign answers the pointer within {@link #PICK}. */
    private static final double DRAG = 3;
    private static final int PICK = 9;
    /** Players and crafts are asked for every this many ticks. */
    private static final int PLAYERS_PERIOD = 10;
    private static final double CRAFT_RADIUS = 600;
    /** A look nearer than this, blocks, is not taken for a target when the map opens. */
    private static final double NEAR_LOOK = 16;
    /** Weapon slot, order panel, its model's height, flight list. */
    private static final int SLOT = 26, ORDER_W = 136, MODEL_H = 46, FLIGHTS_W = 136, MODEL_UP = 6, LEGEND_H = 54;
    private static final int BG = 0xFF0E1512, SPREAD_FILL = 0x46E23220;
    /** Hold: the server's own three seconds and a little for the way there. */
    private static final int HOLD = NuclearReview.HOLD_TICKS + 2;
    /** Ticks without the server's review after which the press counts as refused. */
    private static final int NO_REVIEW = 40;
    private static final int NOTICE_TICKS = 100;

    /** Map view retained between openings while the player stays in the same world and dimension. */
    private static double viewX, viewZ, scale = 1;
    @Nullable
    private static ResourceKey<Level> placedIn;

    /** A line of the order panel; {@code y} is set by {@link #arrange}. */
    private static final class Row {
        final java.util.function.IntSupplier height;
        final BooleanSupplier shown;
        final List<AbstractWidget> widgets;
        final List<Integer> offsets;
        @Nullable
        final Supplier<Component[]> text;
        int y;

        Row(int height, BooleanSupplier shown, List<AbstractWidget> widgets, List<Integer> offsets, @Nullable Supplier<Component[]> text) {
            this(() -> height, shown, widgets, offsets, text);
        }

        Row(java.util.function.IntSupplier height, BooleanSupplier shown, List<AbstractWidget> widgets, List<Integer> offsets, @Nullable Supplier<Component[]> text) {
            this.height = height;
            this.shown = shown;
            this.widgets = widgets;
            this.offsets = offsets;
            this.text = text;
        }
    }

    private record CraftMark(UUID id, Component name, Vec3 at) {}

    private final Order order = new Order();
    private final List<Row> rows = new ArrayList<>();
    private final List<PushButton> slots = new ArrayList<>();
    private final Map<Integer, FalloutLayer> traces = new HashMap<>();
    private final FalloutLayer forecast = new FalloutLayer("forecast");
    private PushButton launch, callOff;
    /** Lower edge of the flight list. */
    private int flightsBottom;
    private int orderX, orderY, orderH, stripY, legendX, legendY, legendW;
    /** Panels over the map in this frame (x0, y0, x1, y1): words of the map keep out of them. */
    private final List<int[]> panels = new ArrayList<>();
    @Nullable
    private PopupMenu menu;
    @Nullable
    private ImpactPreview preview;
    /** Yield under the slider's handle, not yet let go; −1 when none. */
    private int liveYield = -1, liveSpread = -1;

    private double pressX, pressY;
    private boolean pressing, dragging, grabbedLaunch;
    /** Route point under the press, or −1. */
    private int grabbed = -1;
    private int ticks;
    private List<MapPlayers.Mark> marks = List.of();
    private List<CraftMark> crafts = List.of();
    /** Refusal from the server, shown over the launch button for a while. */
    @Nullable
    private Component notice;
    private int noticeLeft;

    /** Nuclear hold: button or key held, ticks since the server's review came, its id. */
    private boolean holding;
    private int holdKey, held, waited;
    @Nullable
    private UUID review;
    /** The press that opened the screen must be let go before a hold can begin. */
    private boolean inputReady;

    private long openedNs;
    private TerrainTiles.Progress atOpen = new TerrainTiles.Progress(0, 0, "");
    private boolean readyLogged;

    public MapScreen() {
        super(Component.translatable("incoming.map.title"));
    }

    /** World changed: map will reopen centred on player. */
    public static void reset() {
        placedIn = null;
        scale = 1;
    }

    // ---------------------------------------------------------------- layout

    @Override
    protected void init() {
        Minecraft mc = Minecraft.getInstance();
        TerrainTiles.opened();
        LocalPlayer p = mc.player;
        if (openedNs == 0) suggestLook();
        // Old view in another dimension has foreign coordinates: open map on selected site or player.
        if (p != null && mc.level != null && !mc.level.dimension().equals(placedIn)) {
            viewX = p.getX();
            viewZ = p.getZ();
            placedIn = mc.level.dimension();
        }
        slots.clear();
        List<WeaponType> weapons = WeaponType.menu();
        int stripH = weapons.size() * SLOT + 8;
        stripY = Math.max(4, (height - stripH) / 2 - (height < 270 ? 6 : 0));
        for (int i = 0; i < weapons.size(); i++) {
            WeaponType w = weapons.get(i);
            PushButton slot = new PushButton(SLOT, w.displayName(), () -> choose(w)) {
                @Override
                protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
                    drawSlot(g, this, w);
                }
            };
            slot.setRectangle(SLOT, SLOT, Ui.MARGIN + 4, stripY + 4 + i * SLOT);
            slot.setTooltip(Tooltip.create(w.displayName().copy().append("\n").append(w.description().copy().withStyle(ChatFormatting.GRAY))));
            slots.add(addRenderableWidget(slot));
        }
        PushButton settings = new PushButton(Ui.H, Component.translatable("incoming.remote.settings"), this::openConfig).sign(MapScreen::sliders);
        settings.setPosition(Ui.MARGIN + 7, height - 28);
        settings.setTooltip(Tooltip.create(Component.translatable("incoming.remote.settings")));
        addRenderableWidget(settings);
        callOff = new PushButton(flightsWidth() - 2 * Ui.MARGIN, Component.translatable("incoming.remote.clear"), () -> PacketDistributor.sendToServer(new C2S.Clear()));
        callOff.setTooltip(Tooltip.create(Component.translatable("incoming.remote.clear.tooltip")));
        callOff.setX(flightsX() + Ui.MARGIN);
        addRenderableWidget(callOff);
        buildOrder();
        arrange();
        selected().ifPresent(t -> {
            if (!order.nuclear() && !ceiling()) preload(t);
        });
    }

    private void buildOrder() {
        rows.clear();
        liveYield = liveSpread = -1;
        int w = ORDER_W - 2 * Ui.MARGIN;
        Loadout l = order.loadout();
        WeaponSpec.Warhead warhead = l.weapon().spec().warhead();
        rows.add(new Row(Ui.LINE, () -> true, List.of(), List.of(), () -> new Component[]{l.weapon().displayName()}));
        if (order.nuclear()) {
            int cap = IncomingConfig.SERVER.nukeMaxYield.get();
            widgets(new ValueSlider(w, v -> Component.translatable("incoming.map.yield", v), 1, cap, true, l.nuke().yieldKt(), v -> liveYield = v,
                    v -> order.set(order.loadout().withNuke(order.loadout().nuke().withYield(v)))));
            if (warhead.chooseBurst()) {
                int half = (w - Ui.GAP) / 2;
                widgets(new PushButton(half, Component.translatable("incoming.map.burst.ground"), () -> burst(false)).choice(!l.nuke().airBurst()),
                        new PushButton(half, Component.translatable("incoming.map.burst.air"), () -> burst(true)).choice(l.nuke().airBurst()));
            }
        } else {
            PushButton less = new PushButton(Ui.H, Component.literal("-"), () -> count(-1)), more = new PushButton(Ui.H, Component.literal("+"), () -> count(1));
            rows.add(new Row(Ui.H, () -> true, List.of(less, more), List.of(0, w - Ui.H), this::countText));
            addRenderableWidget(less);
            addRenderableWidget(more);
            widgets(new ValueSlider(w, v -> Component.translatable("incoming.map.spread", v), 0, order.maxSpread(), false, l.spread(), v -> liveSpread = v,
                    v -> order.set(order.loadout().withSpread(v))));
        }
        if (Loadout.carriesNuke(l.weapon()) && IncomingConfig.SERVER.carrierNukes.get() && IncomingConfig.SERVER.nukeEnabled.get()) {
            PushButton b = new PushButton(w, Component.translatable(l.nuke().onCarrier() ? "incoming.remote.warhead.nuclear" : "incoming.remote.warhead.conventional"), () -> {
                Loadout now = order.loadout();
                change(now.withNuke(now.nuke().withOnCarrier(!now.nuke().onCarrier())));
            });
            b.setTooltip(Tooltip.create(Component.translatable("incoming.remote.warhead.tooltip")));
            widgets(b);
        }
        rows.add(new Row(Ui.LINE + 4, () -> aimPoint().isPresent(), List.of(), List.of(), this::timeText));
        rows.add(new Row(() -> saidLines().size() * Ui.LINE + 4, () -> said() != null, List.of(), List.of(), () -> new Component[]{said(), null}));
        int linked = order.linked();
        launch = new PushButton(w, linked > 0 ? Component.translatable("incoming.remote.assign", linked)
                : Component.translatable(order.nuclear() ? "incoming.map.hold" : "incoming.remote.fire"), this::fire).launch();
        widgets(launch);
    }

    private void widgets(AbstractWidget... w) {
        List<Integer> at = new ArrayList<>();
        int x = 0;
        for (AbstractWidget b : w) {
            at.add(x);
            x += b.getWidth() + Ui.GAP;
            addRenderableWidget(b);
        }
        rows.add(new Row(Ui.H, () -> true, List.of(w), at, null));
    }

    /** Rows stand on the bottom right corner; a line that has nothing to say takes no place. */
    private void arrange() {
        int h = Ui.MARGIN + MODEL_H + Ui.MARGIN - Ui.GAP;
        for (Row r : rows) if (r.shown.getAsBoolean()) h += r.height.getAsInt() + Ui.GAP;
        orderX = width - ORDER_W - Ui.MARGIN;
        orderY = height - h - Ui.MARGIN;
        orderH = h;
        int y = orderY + Ui.MARGIN + MODEL_H;
        for (Row r : rows) {
            if (!r.shown.getAsBoolean()) continue;
            r.y = y;
            for (int i = 0; i < r.widgets.size(); i++) r.widgets.get(i).setPosition(orderX + Ui.MARGIN + r.offsets.get(i), y);
            y += r.height.getAsInt() + Ui.GAP;
        }
        launch.active = problem() == null && !(order.nuclear() && !holding && !inputReady);
        launch.fill(!holding ? -1 : (float) held / HOLD);
        // what carries a nuclear warhead is not called back: the server leaves it flying
        callOff.visible = ClientFlights.all().stream().anyMatch(f -> !f.nuclear());
        int kinds = flightKinds().size(), flightsH = kinds == 0 ? 0 : 6 + kinds * 21 + (callOff.visible ? Ui.H + Ui.MARGIN : 0);
        callOff.setY(Ui.MARGIN + 6 + kinds * 21);
        panels.clear();
        panels.add(new int[]{Ui.MARGIN, stripY, left(), stripY + slots.size() * SLOT + 8});
        panels.add(new int[]{orderX, orderY, orderX + ORDER_W, height - Ui.MARGIN});
        flightsBottom = Ui.MARGIN + flightsH;
        if (kinds > 0) panels.add(new int[]{flightsX(), Ui.MARGIN, flightsX() + flightsWidth(), flightsBottom});
        legendW = legendWidth();
        legendX = orderX - legendW - Ui.MARGIN;
        legendY = height - Ui.MARGIN - LEGEND_H;
        if (legendW > 0) panels.add(new int[]{legendX, legendY, legendX + legendW, height - Ui.MARGIN});
    }

    /** Words of the map at the first of {@code tops} where they are whole on the screen and clear of the panels; moved sideways off the screen's edge. */
    private void say(GuiGraphics g, Component text, int cx, int color, int... tops) {
        int half = font.width(text) / 2 + 2, x = Mth.clamp(cx, half, Math.max(half, width - half));
        for (int y : tops) {
            int[] p = under(x, y, half);
            if (p == null && fits(y)) {
                Ui.label(g, text, x, y, color);
                return;
            }
        }
        // a sign at a panel's edge: the words step aside, no farther than their own width
        for (int y : tops) {
            int[] p = under(x, y, half);
            if (p == null || !fits(y)) continue;
            for (int aside : new int[]{p[2] + half, p[0] - half}) {
                if (Math.abs(aside - cx) > 2 * half || aside < half || aside > width - half || under(aside, y, half) != null) continue;
                Ui.label(g, text, aside, y, color);
                return;
            }
        }
    }

    private boolean fits(int y) {
        return y >= 2 && y <= height - 11;
    }

    /** The panel words of half-width {@code half} centred at {@code x} would lie over; null if none. */
    @Nullable
    private int[] under(int x, int y, int half) {
        for (int[] p : panels) if (x + half > p[0] && x - half < p[2] && y + 10 > p[1] && y - 1 < p[3]) return p;
        return null;
    }

    private int flightsX() {
        return Ui.MARGIN + SLOT + 8 + Ui.MARGIN;
    }

    private int flightsWidth() {
        return Math.min(FLIGHTS_W, width - ORDER_W - 2 * Ui.MARGIN - flightsX());
    }

    /** The map between the panels: what is centred and fitted goes here; the map itself is under everything. */
    private int left() {
        return Ui.MARGIN + SLOT + 8;
    }

    private int right() {
        return width - ORDER_W - Ui.MARGIN;
    }

    // ---------------------------------------------------------------- order

    private void choose(WeaponType w) {
        if (order.weapon() == w) return;
        change(order.loadout().withWeapon(w));
    }

    /** A change that changes the panel's own rows. */
    private void change(Loadout l) {
        boolean was = order.nuclear();
        release();
        order.set(l);
        rebuildWidgets();
        if (order.nuclear() && !was) fit();
    }

    private void burst(boolean air) {
        change(order.loadout().withNuke(order.loadout().nuke().withAirBurst(air)));
    }

    private void count(int d) {
        int n = order.loadout().count();
        order.set(order.loadout().withCount(Mth.clamp(n + d * (hasShiftDown() ? 5 : 1), 1, Math.max(n, order.maxCount()))));
    }

    private Component[] countText() {
        int n = Math.min(order.loadout().count(), IncomingConfig.SERVER.maxSalvo.get());
        return new Component[]{order.pays() ? Component.translatable("incoming.map.count", n, order.stock()) : Component.literal(Integer.toString(n))};
    }

    private Component[] timeText() {
        Vec3 me = me();
        double s = order.seconds(order.launchFrom().orElse(me), aimPoint().orElse(me));
        String key = order.nuclear() ? "incoming.map.burst_in" : order.loadout().count() > 1 ? "incoming.map.arrive_many" : "incoming.map.arrive_one";
        return new Component[]{Component.translatable(key), Ui.time(s)};
    }

    @Nullable
    private Component problem() {
        return ceiling() ? Component.translatable("incoming.map.problem.ceiling") : order.problem(me(), aimPoint().orElse(null));
    }

    /** The red line: the server's refusal while it is fresh, else what stands in the way now. */
    @Nullable
    private Component said() {
        return noticeLeft > 0 && notice != null ? notice : problem();
    }

    /** One line for the console's own words; a server's reason may take more, and the panel grows by them. */
    private List<net.minecraft.util.FormattedCharSequence> saidLines() {
        Component said = said();
        return said == null ? List.of() : font.split(said, ORDER_W - 6);
    }

    /** The server's refusal ({@code ServerActions.refuse}: red on the action bar, which the map covers); the map stays open with it. */
    public static void heard(ClientChatReceivedEvent.System e) {
        if (e.isOverlay() && Minecraft.getInstance().screen instanceof MapScreen map
                && TextColor.fromLegacyFormat(ChatFormatting.RED).equals(e.getMessage().getStyle().getColor())) map.notice(e.getMessage().copy().withStyle(ChatFormatting.RESET));
    }

    private void notice(Component text) {
        notice = text;
        noticeLeft = NOTICE_TICKS;
        release();
    }

    private static Vec3 me() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p == null ? Vec3.ZERO : p.position();
    }

    private static Optional<MapTarget.Place> selected() {
        return MapTarget.get(Minecraft.getInstance().level);
    }

    /** Where the strike goes, on the ground plan; empty if nothing is chosen or the chosen one is not on the map. */
    private Optional<Vec3> aimPoint() {
        if (order.player().isPresent()) {
            for (MapPlayers.Mark m : marks) {
                if (m.target() && m.name().equalsIgnoreCase(order.player().get())) return Optional.of(new Vec3(m.x(), 0, m.z()));
            }
            return Optional.empty();
        }
        if (order.craft().isPresent()) {
            for (CraftMark c : crafts) if (c.id.equals(order.craft().get())) return Optional.of(new Vec3(c.at.x, 0, c.at.z));
            return Optional.empty();
        }
        return ceiling() ? Optional.empty() : selected().map(t -> new Vec3(t.x(), 0, t.z()));
    }

    private C2S.Fire packet() {
        if (order.player().isEmpty() && order.craft().isEmpty()) order.aimAtPlace();
        return order.packet(selected().map(t -> C2S.AimHint.ground(t.x(), t.z(), TerrainTiles.height(Mth.floor(t.x()), Mth.floor(t.z())))));
    }

    /** Enter or the button: a conventional order goes at once; a nuclear one is held ({@link #begin}). */
    private void fire() {
        if (order.nuclear() || problem() != null) return;
        PacketDistributor.sendToServer(packet());
        Minecraft.getInstance().setScreen(null);
    }

    // ---------------------------------------------------------------- nuclear hold

    private void begin(int key) {
        if (!inputReady || holding || problem() != null) return;
        holding = true;
        holdKey = key;
        held = waited = 0;
        review = null;
        noticeLeft = 0;
        PacketDistributor.sendToServer(new C2S.ReviewNuclear(packet()));
    }

    /** Let go before the end: nothing is launched and the server forgets the order. */
    private void release() {
        if (holding && review != null) {
            PacketDistributor.sendToServer(new C2S.NuclearAction(review, C2S.NuclearAction.RELEASE));
            PacketDistributor.sendToServer(new C2S.NuclearAction(review, C2S.NuclearAction.DISCARD));
        }
        holding = false;
        review = null;
        held = 0;
    }

    /** The server's review of the order held here; one that comes after the release is thrown away. */
    public void reviewed(S2C.NuclearReview p) {
        if (!holding || review != null) {
            PacketDistributor.sendToServer(new C2S.NuclearAction(p.id(), C2S.NuclearAction.DISCARD));
            return;
        }
        review = p.id();
        PacketDistributor.sendToServer(new C2S.NuclearAction(p.id(), C2S.NuclearAction.BEGIN));
    }

    /** Only the server finishes a launch: it has gone, or it was called off; a refusal has come before this and ended the hold ({@link #heard}). */
    public void complete(UUID id) {
        if (id.equals(review)) abort();
    }

    /** Server-wide abort. */
    public void abort() {
        if (!holding) return;
        holding = false;
        review = null;
        Minecraft.getInstance().setScreen(null);
    }

    /** Binoculars asked for a review: the same place on the map, where the launch is held. */
    public static void review(S2C.NuclearReview p) {
        PacketDistributor.sendToServer(new C2S.NuclearAction(p.id(), C2S.NuclearAction.DISCARD));
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        MapTarget.set(mc.level, new MapTarget.Place(p.target().x, p.target().z));
        MapScreen map = new MapScreen();
        map.openedNs = System.nanoTime();
        mc.setScreen(map);
        map.order.aimAtPlace();
        map.fit();
    }

    /** The key ({@code 0}: left mouse button) is physically down and the game is in front; scripted checks press here. */
    protected boolean down(int key) {
        if (!Minecraft.getInstance().isWindowActive()) return false;
        long window = Minecraft.getInstance().getWindow().getWindow();
        return key == 0 ? GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS : GLFW.glfwGetKey(window, key) == GLFW.GLFW_PRESS;
    }

    private void holdTick() {
        if (!down(0) && !down(GLFW.GLFW_KEY_ENTER) && !down(GLFW.GLFW_KEY_KP_ENTER)) inputReady = true;
        if (!holding) return;
        if (!down(holdKey) || holdKey == 0 && !launch.isHovered()) {
            release();
            return;
        }
        if (review == null) {
            if (++waited > NO_REVIEW) release();
        } else if (++held >= HOLD && (held - HOLD) % 10 == 0) {
            PacketDistributor.sendToServer(new C2S.NuclearAction(review, C2S.NuclearAction.COMMIT));
        }
    }

    // ---------------------------------------------------------------- view

    /** The player opened the map looking at something: that is the target until they pick another. */
    private static void suggestLook() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || ceiling()) return;
        Vec3 at = Designator.look(mc.level, mc.player);
        if (at != null && Math.hypot(at.x - mc.player.getX(), at.z - mc.player.getZ()) >= NEAR_LOOK) MapTarget.suggest(mc.level, new MapTarget.Place(at.x, at.z));
    }

    /** Show the widest ring whole, if the present view hides it or draws it too small to read. */
    private void fit() {
        Vec3 at = aimPoint().orElse(null);
        if (at == null) return;
        double r = contour("glass") * scale, room = Math.min(right() - left(), height);
        if (r > room * 0.2 && r < room * 0.48) return;
        viewX = at.x;
        viewZ = at.z;
        scale = ImpactPreview.fitScale(contour("glass"), right() - left(), height);
    }

    private double contour(String key) {
        for (ImpactPreview.Contour c : preview().contours()) if (c.key().startsWith(key)) return c.radius();
        return 0;
    }

    private int yieldKt() {
        return liveYield > 0 ? liveYield : order.loadout().nuke().yieldKt();
    }

    private ImpactPreview preview() {
        var level = Minecraft.getInstance().level;
        double visibility = level != null && level.isThundering() ? Visibility.THUNDER : level != null && level.isRaining() ? Visibility.RAIN : Visibility.CLEAR;
        double world = IncomingConfig.SERVER.effectsScale();
        if (preview == null || preview.yieldKt() != yieldKt() || preview.air() != order.airBurst() || preview.visibility() != visibility || preview.scale() != world)
            preview = ImpactPreview.of(yieldKt(), order.airBurst(), visibility, world);
        return preview;
    }

    private MapProjection projection() {
        return new MapProjection((left() + right()) / 2.0, height / 2.0, viewX, viewZ, scale);
    }

    /** The point belongs to the map, not to a panel over it. */
    private boolean onMap(double x, double y) {
        return panels.stream().noneMatch(p -> x >= p[0] && x < p[2] && y >= p[1] && y < p[3]);
    }

    /** Start loading target area on server now: usually ready by order time. */
    private static void preload(MapTarget.Place place) {
        PacketDistributor.sendToServer(new C2S.Pick(place.x(), place.z()));
    }

    /** Ceiling world (Nether): map sees only the roof; no site selection, server rejects such a strike. */
    private static boolean ceiling() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.dimensionType().hasCeiling();
    }

    private void centerOnPlayer() {
        viewX = me().x;
        viewZ = me().z;
    }

    private MapTarget.Place placeAt(double x, double y) {
        MapProjection map = projection();
        return new MapTarget.Place(map.worldX(x), map.worldZ(y));
    }

    /** Left click: the player's face or craft under the pointer, else the place; own arrow means "around me". */
    private void select(double x, double y) {
        MapPlayers.Mark who = playerAt(x, y);
        CraftMark craft = craftAt(x, y);
        if (who != null) order.aimAtPlayer(who.name());
        else if (craft != null) order.aimAtCraft(craft.id);
        else if (!ceiling()) {
            int[] own = projection().at(me());
            strikeAt(near(own, x, y) ? new MapTarget.Place(me().x, me().z) : placeAt(x, y));
        }
    }

    private void strikeAt(MapTarget.Place place) {
        MapTarget.set(Minecraft.getInstance().level, place);
        order.aimAtPlace();
        if (!order.nuclear()) preload(place);
    }

    private void addWaypoint(double x, double y) {
        if (!ceiling() && order.routed()) MapTarget.add(Minecraft.getInstance().level, placeAt(x, y));
    }

    private void placeLaunch(double x, double y) {
        if (!ceiling() && Order.mayPickLaunchSite()) MapTarget.setLaunch(Minecraft.getInstance().level, placeAt(x, y));
    }

    private static boolean near(int[] at, double x, double y) {
        return Mth.square(at[0] - x) + Mth.square(at[1] - y) <= PICK * PICK;
    }

    private static Optional<MapTarget.Place> launchSite() {
        return Order.mayPickLaunchSite() ? MapTarget.launch(Minecraft.getInstance().level) : Optional.empty();
    }

    private boolean launchAt(double x, double y) {
        return launchSite().map(s -> near(projection().at(s.x(), s.z()), x, y)).orElse(false);
    }

    private static List<MapTarget.Place> route() {
        return MapTarget.route(Minecraft.getInstance().level);
    }

    private int waypointAt(double x, double y) {
        MapProjection map = projection();
        List<MapTarget.Place> route = route();
        for (int i = route.size() - 1; i >= 0; i--) if (near(map.at(route.get(i).x(), route.get(i).z()), x, y)) return i;
        return -1;
    }

    @Nullable
    private MapPlayers.Mark playerAt(double x, double y) {
        MapProjection map = projection();
        for (MapPlayers.Mark m : marks) {
            int[] at = map.at(m.x(), m.z()), edge = edge(at[0], at[1]);
            if (m.target() && near(edge == null ? at : edge, x, y)) return m;
        }
        return null;
    }

    @Nullable
    private CraftMark craftAt(double x, double y) {
        MapProjection map = projection();
        for (CraftMark c : crafts) if (near(map.at(c.at), x, y)) return c;
        return null;
    }

    // ---------------------------------------------------------------- mouse and keys

    private void openMenu(double x, double y) {
        List<PopupMenu.Item> items = new ArrayList<>();
        items.add(new PopupMenu.Item((g, sx, sy) -> {
            g.fill(sx + 2, sy + 6, sx + 9, sy + 7, Ui.RED);
            g.fill(sx + 5, sy + 3, sx + 6, sy + 10, Ui.RED);
        }, Component.translatable("incoming.map.menu.strike"), () -> select(x, y)));
        if (order.routed() && route().size() < Waypoints.MAX)
            items.add(new PopupMenu.Item((g, sx, sy) -> g.fill(sx + 3, sy + 4, sx + 8, sy + 9, Ui.YELLOW), Component.translatable("incoming.map.menu.point"), () -> addWaypoint(x, y)));
        if (Order.mayPickLaunchSite() && order.linked() == 0)
            items.add(new PopupMenu.Item((g, sx, sy) -> {
                g.fill(sx + 5, sy + 3, sx + 6, sy + 10, Ui.BLUE);
                g.fill(sx + 4, sy + 4, sx + 7, sy + 9, Ui.BLUE);
                g.fill(sx + 3, sy + 6, sx + 8, sy + 7, Ui.BLUE);
            }, Component.translatable("incoming.map.menu.launch"), () -> placeLaunch(x, y)));
        menu = new PopupMenu(items, (int) x + 4, (int) y + 4, width, height);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (menu != null) {
            PopupMenu open = menu;
            menu = null;
            open.press(x, y);
            return true;
        }
        if (button == 0 && order.nuclear() && launch.active && launch.isMouseOver(x, y)) {
            setFocused(launch);
            begin(0);
            return true;
        }
        if (super.mouseClicked(x, y, button)) return true;
        if (!onMap(x, y)) return false;
        setFocused(null);
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            int i = waypointAt(x, y);
            if (i >= 0) MapTarget.remove(Minecraft.getInstance().level, i);
            else if (launchAt(x, y)) MapTarget.clearLaunch();
            else if (!ceiling()) openMenu(x, y);
            return true;
        }
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        pressX = x;
        pressY = y;
        pressing = true;
        dragging = false;
        grabbed = waypointAt(x, y);
        grabbedLaunch = grabbed < 0 && launchAt(x, y);
        return true;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dragX, double dragY) {
        if (super.mouseDragged(x, y, button, dragX, dragY)) return true;
        if (!pressing) return false;
        if (!dragging && Math.hypot(x - pressX, y - pressY) < DRAG) return true;
        dragging = true;
        if (grabbedLaunch) MapTarget.setLaunch(Minecraft.getInstance().level, placeAt(x, y));
        else if (grabbed >= 0) MapTarget.move(Minecraft.getInstance().level, grabbed, placeAt(x, y));
        else {
            viewX -= dragX / scale;
            viewZ -= dragY / scale;
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        boolean handled = super.mouseReleased(x, y, button);
        boolean click = pressing && !dragging && button == GLFW.GLFW_MOUSE_BUTTON_LEFT && onMap(x, y), sign = grabbed >= 0 || grabbedLaunch;
        pressing = dragging = grabbedLaunch = false;
        grabbed = -1;
        if (click && !sign) {
            if (hasControlDown() && Order.mayPickLaunchSite()) placeLaunch(x, y);
            else if (hasShiftDown()) addWaypoint(x, y);
            else select(x, y);
        }
        return click || handled;
    }

    /** Wheel: a slider or the count under the pointer; on the map, zoom with the world point under the pointer in place. */
    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        menu = null;
        if (super.mouseScrolled(x, y, scrollX, scrollY)) return true;
        if (scrollY == 0) return false;
        if (!onMap(x, y)) {
            if (!order.nuclear() && y >= rows.get(1).y && y < rows.get(1).y + Ui.H && x >= orderX) count(scrollY > 0 ? 1 : -1);
            return true;
        }
        MapProjection before = projection();
        double wx = before.worldX(x), wz = before.worldZ(y);
        scale = Mth.clamp(scale * Math.pow(ZOOM_STEP, scrollY), MIN_SCALE, MAX_SCALE);
        MapProjection after = projection();
        viewX += wx - after.worldX(x);
        viewZ += wz - after.worldZ(y);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (menu != null && key == GLFW.GLFW_KEY_ESCAPE) {
            menu = null;
            return true;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (getFocused() != null && getFocused() != launch) return super.keyPressed(key, scan, modifiers);
            if (order.nuclear()) begin(key);
            else fire();
            return true;
        }
        if (key == GLFW.GLFW_KEY_SPACE && getFocused() == null) {
            centerOnPlayer();
            return true;
        }
        int slot = key - GLFW.GLFW_KEY_1;
        if (slot >= 0 && slot < slots.size()) {
            choose(WeaponType.menu().get(slot));
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
            return true;
        }
        // the key that opened the map closes it, as the inventory's does
        if (ua.zentix.incoming.client.Keys.MAP.matches(key, scan) || ua.zentix.incoming.client.Keys.MENU.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public void tick() {
        if (ticks++ % PLAYERS_PERIOD == 0) MapPlayers.request();
        if (noticeLeft > 0) noticeLeft--;
        crafts = crafts();
        holdTick();
    }

    private static List<CraftMark> crafts() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return List.of();
        return Craft.near(mc.level, mc.player.position(), CRAFT_RADIUS).stream().map(s -> new CraftMark(s.getUniqueId(), SubLevels.describe(s), Craft.center(s))).toList();
    }

    private void openConfig() {
        ModList.get().getModContainerById(Incoming.MOD_ID).ifPresent(c -> minecraft.setScreen(new IncomingConfigScreen(c, this)));
    }

    @Override
    public void removed() {
        release();
        forecast.close();
        traces.values().forEach(FalloutLayer::close);
        traces.clear();
        if (openedNs == 0 || readyLogged) return;
        TerrainTiles.Progress p = TerrainTiles.progress();
        Incoming.LOG.info("Targeting map closed after {} ms with view terrain incomplete: {} of {} tiles ({}), from memory at once {} ({}); {}",
                (System.nanoTime() - openedNs) / 1_000_000, p.ready(), p.visible(), p.layers(), atOpen.ready(), atOpen.layers(), TerrainTiles.stats());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---------------------------------------------------------------- map

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        g.fill(0, 0, width, height, BG);
        if (p == null || mc.level == null) return;
        marks = MapPlayers.marks(mc.level, partial);
        arrange();
        MapProjection map = projection();
        TerrainTiles.render(g, map, 0, 0, width, height);
        logReady();
        Vec3 me = p.getPosition(partial);
        int[] own = map.at(me);
        Vec3 aim = aimPoint().orElse(null);
        int[] at = aim == null ? null : map.at(aim);

        bursts(g, map, me, own, partial);
        boolean nuclear = order.nuclear() && at != null;
        if (nuclear && !order.airBurst() && IncomingConfig.SERVER.nukeFallout.get()) forecast(g, map, aim, p.getY());
        if (!nuclear && at != null) spread(g, at);
        path(g, map, own, at, mouseX, mouseY);
        if (nuclear) zones(g, at);
        flights(g, map, partial);
        people(g, map, aim, mouseX, mouseY);
        if (at != null && order.player().isEmpty() && order.craft().isEmpty() && !(nuclear && contour("ball") * scale > 5)) MapSymbols.cross(g, at[0], at[1]);
        launchPlace(g, map, mouseX, mouseY);

        int[] away = edge(own[0], own[1]);
        if (away == null) MapSymbols.arrow(g, own[0], own[1], p.getViewYRot(partial), Ui.WHITE);
        else pointer(g, away, own, Ui.WHITE);
        captions(g, me, own, aim, at, mouseX, mouseY);
    }

    private void spread(GuiGraphics g, int[] at) {
        float r = (float) (spreadBlocks() * scale);
        if (r < 2) return;
        HudDraw.disc(g, at[0], at[1], r, SPREAD_FILL);
        MapSymbols.ring(g, at[0] + 0.5f, at[1] + 0.5f, r, Ui.RED);
    }

    private int spreadBlocks() {
        return order.nuclear() ? 0 : liveSpread >= 0 ? liveSpread : order.loadout().spread();
    }

    /** From the launch place over the route's points to the target; grey points a weapon without a route leaves out. */
    private void path(GuiGraphics g, MapProjection map, int[] own, @Nullable int[] at, int mouseX, int mouseY) {
        List<MapTarget.Place> route = route();
        boolean routed = order.routed() && !route.isEmpty();
        Vec3 from = order.launchFrom().orElse(null);
        int[] prev = from == null ? own : map.at(from);
        if (routed) {
            boolean over = aimPoint().map(a -> !order.via().within(order.weapon(), from == null ? me() : from, a)).orElse(false);
            int color = over ? Ui.RED : Ui.YELLOW;
            for (MapTarget.Place p : route) {
                int[] next = map.at(p.x(), p.z());
                MapSymbols.path(g, prev[0], prev[1], next[0], next[1], color);
                prev = next;
            }
            if (at != null) MapSymbols.path(g, prev[0], prev[1], at[0], at[1], color);
        } else if (from != null && at != null) {
            MapSymbols.path(g, prev[0], prev[1], at[0], at[1], Ui.YELLOW);
        }
        int hover = grabbed >= 0 ? grabbed : onMap(mouseX, mouseY) ? waypointAt(mouseX, mouseY) : -1;
        for (int i = 0; i < route.size(); i++) {
            int[] c = map.at(route.get(i).x(), route.get(i).z());
            MapSymbols.point(g, c[0], c[1], i + 1, i == hover ? Ui.WHITE : order.routed() ? Ui.YELLOW : 0xFF9A9C9F);
        }
    }

    private void launchPlace(GuiGraphics g, MapProjection map, int mouseX, int mouseY) {
        launchSite().ifPresent(s -> {
            int[] c = map.at(s.x(), s.z());
            boolean used = order.launchFrom().isPresent();
            MapSymbols.launch(g, c[0], c[1], !used ? 0xFF9A9C9F : launchAt(mouseX, mouseY) ? Ui.WHITE : Ui.BLUE);
            Ui.label(g, Component.translatable("incoming.map.launch.label"), c[0], c[1] + 10, used ? Ui.WHITE : Ui.DIM);
        });
    }

    /** What the burst does and how far: white rings, the ball red. */
    private void zones(GuiGraphics g, int[] at) {
        String[] keys = {"glass", "burn", "psi5"};
        for (String k : keys) {
            float r = (float) (contour(k) * scale);
            if (r >= 6 && r < 4000) MapSymbols.ring(g, at[0] + 0.5f, at[1] + 0.5f, r, Ui.WHITE);
        }
        float ball = (float) Math.max(2, contour("ball") * scale);
        HudDraw.disc(g, at[0] + 0.5f, at[1] + 0.5f, ball + 1, Ui.BLACK);
        HudDraw.disc(g, at[0] + 0.5f, at[1] + 0.5f, ball, 0xFFFF3C28);
    }

    private void zoneNames(GuiGraphics g, int[] at) {
        for (String k : new String[]{"glass", "burn", "psi5"}) {
            double r = contour(k);
            int px = (int) Math.round(r * scale), over = at[1] - px - 12, under = at[1] + px + 5;
            if (px < 14) continue;
            Component name = Component.translatable("incoming.map.zone." + k, Ui.distance(r));
            if (k.equals("psi5")) say(g, name, at[0], Ui.WHITE, under, over);
            else say(g, name, at[0], Ui.WHITE, over, under);
        }
    }

    private void forecast(GuiGraphics g, MapProjection map, Vec3 aim, double y) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        long burst = level.getGameTime() + Math.round(order.seconds(order.launchFrom().orElse(me()), aim) * 20);
        // the wind turns slowly: a new forecast twice a minute is enough
        Wind wind = Wind.at(burst / 600 * 600);
        float world = (float) IncomingConfig.SERVER.effectsScale();
        Detonation d = new Detonation(-1, new Vec3(aim.x, y, aim.z), y, yieldKt(), true, burst, (float) wind.direction(), (float) wind.speed(),
                (float) preview().visibility(), 0, world, true, 1);
        forecast.draw(g, map, 0, 0, width, height, d, List.of(Math.round(aim.x), Math.round(aim.z), yieldKt(), world, burst / 600), Double.NaN, Double.NaN, 0);
    }

    /** Bursts of this world: the place, the shock front while it runs, the fallout where it lies and where it goes. */
    private void bursts(GuiGraphics g, MapProjection map, Vec3 me, int[] own, float partial) {
        for (ClientNuclear.Active a : ClientNuclear.detonations()) {
            Detonation d = a.d;
            int[] c = map.at(d.burst().x, d.burst().z);
            double air = a.airTicks(partial) / 20, ground = a.clockSeconds(partial);
            if (d.fallout() && d.falloutModel().surfaceFraction() > 0)
                traces.computeIfAbsent(d.id(), id -> new FalloutLayer("burst_" + id)).draw(g, map, 0, 0, width, height, d, d.id(), air, ground, ticks);
            double now = a.ticks(partial), front = d.groundFront(now);
            if (!Double.isNaN(front)) {
                double psi = BlastModel.psi(d.groundOverpressureKpa(front));
                float r = (float) (front * scale), tail = (float) (d.groundOf(d.phaseEndRadius(now)) * scale);
                if (r - tail >= 1) HudDraw.annulus(g, c[0], c[1], tail, r, FrontLook.wake(psi));
                MapSymbols.ring(g, c[0], c[1], r, FrontLook.color(psi));
            }
            MapSymbols.burst(g, c[0], c[1]);
            if (inside(c)) {
                int minutes = (int) (air / 60);
                Ui.label(g, minutes < 1 ? Component.translatable("incoming.map.burst_now") : Component.translatable("incoming.map.burst_ago", minutes), c[0], c[1] + 9, Ui.WHITE);
            }
        }
    }

    /** What the last bursts still hold for the player: the front's seconds, the fallout's minutes. */
    @Nullable
    private Component threat(Vec3 me) {
        Component said = null;
        double soonest = Double.MAX_VALUE;
        for (ClientNuclear.Active a : ClientNuclear.detonations()) {
            Detonation d = a.d;
            double now = a.ticks(0), way = me.distanceTo(d.burst());
            if (way > d.frontRadius(now) && way <= d.blastReach()) {
                double s = (d.arrivalTicks(way) - now) / 20;
                if (s < soonest) said = Component.translatable("incoming.map.front_in", Ui.time(soonest = s));
            }
            if (!d.fallout() || d.falloutModel().surfaceFraction() <= 0) continue;
            double s = d.falloutArrivalSeconds(me.x, me.z) - a.airTicks(0) / 20;
            if (s > 0 && s < soonest && d.falloutH1(me.x, me.z) >= 1) {
                soonest = s;
                said = s < 60 ? Component.translatable("incoming.map.fallout_soon") : Component.translatable("incoming.map.fallout_in", (int) Math.ceil(s / 60));
            }
        }
        return said;
    }

    private void flights(GuiGraphics g, MapProjection map, float partial) {
        for (ClientFlights.Tracked f : ClientFlights.all()) {
            if (f.phase() == FlightPhase.READY) continue;
            int[] c = map.at(f.position(partial)), t = map.at(f.target()), edge = edge(c[0], c[1]);
            MapSymbols.path(g, c[0], c[1], t[0], t[1], Ui.YELLOW);
            MapSymbols.square(g, t[0], t[1], 2, Ui.RED);
            Vec3 v = f.velocity();
            if (edge == null) MapSymbols.arrow(g, c[0], c[1], (float) Math.toDegrees(Math.atan2(-v.x, v.z)), Ui.YELLOW);
            else pointer(g, edge, c, Ui.YELLOW);
        }
        for (S2C.NukeWarning w : ownIcbms()) {
            int[] t = map.at(w.target());
            MapSymbols.square(g, t[0], t[1], 3, Ui.RED);
        }
    }

    /** Players as faces, crafts and what the side has seen as squares; the aimed one ringed. */
    private void people(GuiGraphics g, MapProjection map, @Nullable Vec3 aim, int mouseX, int mouseY) {
        double zone = order.nuclear() ? contour("glass") : spreadBlocks() + 10;
        MapPlayers.Mark hover = onMap(mouseX, mouseY) ? playerAt(mouseX, mouseY) : null;
        for (MapPlayers.Mark m : marks) {
            if (m.kind() == Sightings.Kind.AIRCRAFT && crafts.stream().anyMatch(c -> Math.hypot(c.at.x - m.x(), c.at.z - m.z()) < 32)) continue;
            int[] at = map.at(m.x(), m.z()), edge = edge(at[0], at[1]), c = edge == null ? at : edge;
            boolean aimed = m.target() && order.player().map(m.name()::equalsIgnoreCase).orElse(false), player = m.kind() == Sightings.Kind.PLAYER;
            if (aimed) {
                HudDraw.disc(g, c[0], c[1], 14, SPREAD_FILL);
                MapSymbols.ring(g, c[0], c[1], 14, Ui.RED);
            }
            if (player) MapSymbols.face(g, m.name(), c[0], c[1], m == hover ? Ui.WHITE : Ui.BLACK);
            else MapSymbols.square(g, c[0], c[1], 3, m.friendly() ? 0xFF7CE08A : Ui.RED);
            Component name = m.name().isBlank() ? Component.translatable("incoming.target.aircraft") : Component.literal(m.name());
            if (aimed) name = Component.translatable("incoming.map.named_distance", name, Ui.distance(Math.hypot(m.x() - me().x, m.z() - me().z)));
            else if (m.age() > 0) name = Component.translatable("incoming.map.last_seen", name, m.age());
            boolean hit = m.friendly() && aim != null && Math.hypot(m.x() - aim.x, m.z() - aim.z) < zone;
            if (edge == null || m == hover || aimed) Ui.label(g, name, c[0], c[1] + (aimed ? 18 : 7), hit ? Ui.BAD : m.age() > 0 ? Ui.DIM : Ui.WHITE);
        }
        for (CraftMark m : crafts) {
            int[] c = map.at(m.at);
            if (!inside(c)) continue;
            boolean aimed = order.craft().map(m.id::equals).orElse(false);
            if (aimed) MapSymbols.ring(g, c[0], c[1], 12, Ui.RED);
            MapSymbols.square(g, c[0], c[1], 4, near(c, mouseX, mouseY) ? Ui.WHITE : 0xFFC58B4A);
            Ui.label(g, aimed ? Component.translatable("incoming.map.named_distance", m.name, Ui.distance(Math.hypot(m.at.x - me().x, m.at.z - me().z))) : m.name, c[0], c[1] + (aimed ? 15 : 7), Ui.WHITE);
        }
    }

    /** Words over everything drawn: distance at the target, the player's own danger, exact figures under the pointer. */
    private void captions(GuiGraphics g, Vec3 me, int[] own, @Nullable Vec3 aim, @Nullable int[] at, int mouseX, int mouseY) {
        boolean nuclear = order.nuclear() && at != null;
        if (nuclear) zoneNames(g, at);
        double way = aim == null ? 0 : Math.hypot(aim.x - me.x, aim.z - me.z);
        boolean struck = aim != null && way < (nuclear ? contour("glass") : spreadBlocks() > 0 ? spreadBlocks() + 10 : 0);
        Component threat = threat(me), said = threat != null ? threat
                : nuclear ? struck ? Component.translatable("incoming.map.you_hit", Ui.distance(way)) : Ui.distance(way)
                : struck ? Component.translatable("incoming.map.you_hit_near") : Component.translatable("incoming.map.you");
        int[] edge = edge(own[0], own[1]), mine = edge == null ? own : edge;
        boolean up = nuclear || threat != null;
        say(g, edge != null && aim != null && !struck && threat == null ? Ui.distance(way) : said, mine[0], struck || threat != null ? Ui.BAD : Ui.WHITE,
                mine[1] + (up ? -17 : 8), mine[1] + (up ? 8 : -17));
        if (at == null) return;
        if (!nuclear && order.player().isEmpty() && order.craft().isEmpty() && inside(at)) {
            int r = Math.max(9, (int) Math.round(spreadBlocks() * scale));
            say(g, Ui.distance(way), at[0], Ui.WHITE, at[1] + r + 5, at[1] - r - 13, at[1] + 12);
        }
        if (menu == null && !dragging && onMap(mouseX, mouseY) && near(at, mouseX, mouseY)) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable("incoming.map.at", Mth.floor(aim.x), Mth.floor(aim.z)));
            if (!order.via().isEmpty()) lines.add(Component.translatable("incoming.map.way", Ui.distance(order.via().length(order.launchFrom().orElse(me), aim))));
            if (nuclear) lines.add(Component.translatable("incoming.map.zone.psi1", Ui.distance(contour("psi1"))));
            setTooltipForNextRenderPass(lines.stream().map(Component::getVisualOrderText).toList());
        }
    }

    private boolean inside(int[] c) {
        return c[0] > 0 && c[0] < width && c[1] > 0 && c[1] < height;
    }

    /** Arrow at the edge towards something off the map. */
    private void pointer(GuiGraphics g, int[] edge, int[] at, int color) {
        MapSymbols.arrow(g, edge[0], edge[1], (float) Math.toDegrees(Math.atan2(-(at[0] - (left() + right()) / 2.0), at[1] - height / 2.0)), color);
    }

    /** Where the ray from the middle to an off-map point leaves the free part of the map; null if the point is on it. */
    @Nullable
    private int[] edge(int x, int y) {
        int m = 10;
        if (x >= m && x <= width - m && y >= m && y <= height - m) return null;
        double cx = (left() + right()) / 2.0, cy = height / 2.0, dx = x - cx, dy = y - cy, half = (right() - left()) / 2.0 - m;
        double f = Math.min(dx == 0 ? Double.MAX_VALUE : half / Math.abs(dx), dy == 0 ? Double.MAX_VALUE : (cy - m) / Math.abs(dy));
        return new int[]{(int) Math.round(cx + dx * f), (int) Math.round(cy + dy * f)};
    }

    // ---------------------------------------------------------------- panels

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g, mouseX, mouseY, partial);
        g.pose().pushPose();
        // models stand 100 deep in their panels: panels over the map, words over the models
        g.pose().translate(0, 0, 50);
        Ui.panel(g, Ui.MARGIN, stripY, SLOT + 8, slots.size() * SLOT + 8);
        Ui.panel(g, orderX, orderY, ORDER_W, orderH);
        flightPanel(g);
        legend(g);
        int over = menu != null ? -1 : mouseX;
        for (var r : renderables) r.render(g, over, mouseY, partial);
        WeaponView.draw(g, order.weapon(), orderX + 10, orderY + 4 - MODEL_UP, ORDER_W - 20, MODEL_H + MODEL_UP - 1, false);
        for (Row r : rows) if (r.text != null && r.shown.getAsBoolean()) text(g, r);
        note(g);
        if (menu != null) menu.render(g, mouseX, mouseY);
        g.pose().popPose();
    }

    private void text(GuiGraphics g, Row r) {
        Component[] t = r.text.get();
        int x = orderX + Ui.MARGIN, end = orderX + ORDER_W - Ui.MARGIN;
        if (!r.widgets.isEmpty()) {
            // the count between its buttons
            Ui.slot(g, x + Ui.H + 1, r.y, end - x - 2 * Ui.H - 2, Ui.H, false);
            boolean short_ = order.pays() && order.stock() < order.loadout().count();
            g.drawCenteredString(font, t[0], (x + end) / 2, r.y + 6, short_ ? Ui.BAD : Ui.WHITE);
        } else if (t.length == 1) {
            g.drawString(font, t[0], x, r.y, Ui.WHITE);
        } else if (t[1] == null) {
            int y = r.y + 2;
            for (var line : saidLines()) {
                g.drawCenteredString(font, line, (x + end) / 2, y, Ui.BAD);
                y += Ui.LINE;
            }
        } else {
            g.drawString(font, t[0], x, r.y + 2, Ui.DIM);
            g.drawString(font, t[1], end - font.width(t[1]), r.y + 2, Ui.WHITE);
        }
    }

    private void drawSlot(GuiGraphics g, PushButton b, WeaponType w) {
        int x = b.getX(), y = b.getY();
        boolean on = order.weapon() == w;
        Ui.slot(g, x, y, SLOT, SLOT, on || b.isHoveredOrFocused());
        WeaponView.draw(g, w, x + 3, y + 3, SLOT - 6, SLOT - 6, true);
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        if (on) {
            g.renderOutline(x - 1, y - 1, SLOT + 2, SLOT + 2, Ui.WHITE);
            g.renderOutline(x, y, SLOT, SLOT, Ui.WHITE);
        }
        g.drawString(font, Integer.toString(WeaponType.menu().indexOf(w) + 1), x + 2, y + SLOT - 9, on ? Ui.WHITE : Ui.DIM);
        g.pose().popPose();
    }

    /** Settings: three sliders. */
    private static void sliders(GuiGraphics g, int x, int y) {
        int[] knob = {3, 7, 2};
        for (int i = 0; i < 3; i++) {
            g.fill(x + 5, y + 6 + i * 4, x + 15, y + 7 + i * 4, Ui.WHITE);
            g.fill(x + 5 + knob[i], y + 5 + i * 4, x + 7 + knob[i], y + 8 + i * 4, Ui.WHITE);
        }
    }

    /** One line of the flight list: a kind of weapon, how many fly, the first one's time and the way each has made. */
    private record Kind(WeaponType weapon, int count, double seconds, double[] progress) {}

    /** What of the player's own flies, by weapon; at most three kinds fit. */
    private static List<Kind> flightKinds() {
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        List<Kind> kinds = new ArrayList<>();
        Map<WeaponType, List<ClientFlights.Tracked>> by = new java.util.LinkedHashMap<>();
        for (ClientFlights.Tracked f : ClientFlights.all()) by.computeIfAbsent(f.weapon(), w -> new ArrayList<>()).add(f);
        List<S2C.NukeWarning> icbms = ownIcbms();
        if (!icbms.isEmpty()) {
            double now = Minecraft.getInstance().level.getGameTime();
            kinds.add(new Kind(WeaponType.NUKE, icbms.size(), icbms.stream().mapToDouble(w -> Math.max(0, w.detonateTime() - now - partial) / 20).min().orElse(0),
                    icbms.stream().mapToDouble(w -> Mth.clamp((now + partial - w.launchTime()) / Math.max(1, w.detonateTime() - w.launchTime()), 0, 1)).toArray()));
        }
        by.forEach((w, group) -> kinds.add(new Kind(w, group.size(), group.stream().mapToDouble(f -> f.etaSeconds(partial)).min().orElse(0),
                group.stream().mapToDouble(f -> f.progress(partial)).toArray())));
        return kinds.size() > 3 ? kinds.subList(0, 3) : kinds;
    }

    private static List<S2C.NukeWarning> ownIcbms() {
        List<S2C.NukeWarning> own = new ArrayList<>();
        if (Minecraft.getInstance().level != null) for (S2C.NukeWarning w : ClientNuclear.warnings()) if (w.mine()) own.add(w);
        return own;
    }

    private void flightPanel(GuiGraphics g) {
        List<Kind> kinds = flightKinds();
        if (kinds.isEmpty()) return;
        int x = flightsX(), w = flightsWidth(), y = Ui.MARGIN;
        Ui.panel(g, x, y, w, flightsBottom - y);
        y += 7;
        for (Kind k : kinds) {
            WeaponView.draw(g, k.weapon, x + 7, y - 1, 16, 16, true);
            Component kind = k.weapon == WeaponType.MISSILE ? Component.translatable("incoming.map.flights.missile") : k.weapon.displayName();
            Component name = k.count > 1 ? Component.translatable("incoming.map.flights", kind, k.count) : kind;
            Component eta = Ui.time(k.seconds);
            int x0 = x + 26, x1 = x + w - 8;
            g.drawString(font, font.plainSubstrByWidth(name.getString(), x1 - x0 - font.width(eta) - 4), x0, y, Ui.WHITE);
            g.drawString(font, eta, x1 - font.width(eta), y, Ui.WHITE);
            g.fill(x0, y + 11, x1, y + 14, Ui.BLACK);
            g.fill(x0 + 1, y + 12, x1 - 1, y + 13, 0xFFC8CACD);
            for (double way : k.progress) {
                int c = x0 + 2 + (int) Math.round((x1 - x0 - 5) * way);
                g.fill(c - 2, y + 10, c + 3, y + 15, Ui.BLACK);
                g.fill(c - 1, y + 11, c + 2, y + 14, Ui.YELLOW);
            }
            y += 21;
        }
    }

    private static final String[] LEGEND = {"hour", "day", "sick"};

    /** Width of the legend; 0 while there is no fallout to explain. */
    private int legendWidth() {
        boolean plume = order.nuclear() && !order.airBurst() && aimPoint().isPresent() && IncomingConfig.SERVER.nukeFallout.get()
                || ClientNuclear.detonations().stream().anyMatch(a -> a.d.fallout() && a.d.falloutModel().surfaceFraction() > 0);
        if (!plume) return 0;
        int w = font.width(Component.translatable("incoming.map.fallout")) + 14;
        for (String k : LEGEND) w = Math.max(w, font.width(Component.translatable("incoming.map.fallout." + k)) + 27);
        return w;
    }

    /** What the bands of fallout mean; only while there are any. */
    private void legend(GuiGraphics g) {
        if (legendW == 0) return;
        int[] colors = {FalloutLayer.RED, FalloutLayer.ORANGE, FalloutLayer.YELLOW};
        int x = legendX, y = legendY;
        Ui.panel(g, x, y, legendW, LEGEND_H);
        g.drawString(font, Component.translatable("incoming.map.fallout"), x + 7, y + 6, Ui.DIM);
        for (int i = 0; i < 3; i++) {
            g.fill(x + 7, y + 17 + i * 11, x + 15, y + 25 + i * 11, Ui.BLACK);
            g.fill(x + 8, y + 18 + i * 11, x + 14, y + 24 + i * 11, colors[i]);
            g.drawString(font, Component.translatable("incoming.map.fallout." + LEGEND[i]), x + 19, y + 17 + i * 11, Ui.WHITE);
        }
    }

    /** One line where the map shows less than the player may expect: why there is nothing farther off. */
    private void note(GuiGraphics g) {
        String key = TerrainTiles.farTerrain() ? TerrainTiles.farPendingNote() : "incoming.map.near_only";
        double seen = Minecraft.getInstance().options.getEffectiveRenderDistance() * 16;
        if (key == null || height / 2.0 / scale < seen) return;
        say(g, Component.translatable(key), (left() + right()) / 2, Ui.DIM, 4, height - 13, flightsBottom + 4);
    }

    /** Time from map opening until view terrain fully built, logged once (measurement on player's hardware). */
    private void logReady() {
        TerrainTiles.Progress p = TerrainTiles.progress();
        if (p.visible() == 0) return;
        if (openedNs == 0 || atOpen.visible() == 0) {
            openedNs = System.nanoTime();
            atOpen = p;
        }
        if (readyLogged || !p.done()) return;
        readyLogged = true;
        Incoming.LOG.info("Targeting map: view terrain ready in {} ms — tiles {}, from memory at once {} ({}); {}",
                (System.nanoTime() - openedNs) / 1_000_000, p.visible(), atOpen.ready(), atOpen.layers(), TerrainTiles.stats());
    }
}
