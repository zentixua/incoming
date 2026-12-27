package ua.zentix.incoming.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import ua.zentix.incoming.client.nuclear.ClientNuclear;
import ua.zentix.incoming.client.render.WeaponView;
import ua.zentix.incoming.client.ui.Ui;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.strike.WeaponType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What of the player's own flies, a line for each kind of weapon: how many, the first one's time, the way each has made. On the screen and on the map. */
public final class FlightList {
    /** Height of a line; width of the list with its model. */
    public static final int LINE = 21, WIDTH = 122;
    private static final int KINDS = 3;

    private FlightList() {}

    /** @param seconds to the first one's arrival, NaN: not shown. @param progress share of the way behind each, 0..1 */
    public record Kind(WeaponType weapon, Component name, double seconds, double[] progress) {
        static Kind of(WeaponType weapon, int count, double seconds, double[] progress) {
            return new Kind(weapon, count > 1 ? Component.translatable("incoming.map.flights", brief(weapon), count) : brief(weapon), seconds, progress);
        }
    }

    private static Component brief(WeaponType weapon) {
        return weapon == WeaponType.MISSILE ? Component.translatable("incoming.map.flights.missile") : weapon.displayName();
    }

    /** One round alone: which of its kind it is. */
    public static Kind one(ClientFlights.Tracked f, float partial) {
        int all = Alerts.waiting(f.weapon()), number = 1;
        for (ClientFlights.Tracked o : ClientFlights.all()) {
            if (o.weapon() != f.weapon()) continue;
            all++;
            if (o.number < f.number) number++;
        }
        Component name = all > 1 ? Component.translatable("incoming.map.flights", brief(f.weapon()), Component.translatable("incoming.map.count", number, all)) : brief(f.weapon());
        return new Kind(f.weapon(), name, Double.NaN, new double[]{f.progress(partial)});
    }

    /** At most three kinds fit; the ICBM first. */
    public static List<Kind> kinds() {
        Minecraft mc = Minecraft.getInstance();
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
        List<Kind> kinds = new ArrayList<>();
        List<S2C.NukeWarning> icbms = icbms();
        if (mc.level != null) {
            long now = mc.level.getGameTime();
            // still on the pad: the time is to lift-off, and none of the way is behind it
            List<S2C.NukeWarning> ready = icbms.stream().filter(w -> w.launchTime() > now).toList();
            if (!ready.isEmpty()) {
                Component what = Component.translatable("incoming.map.flights.preparing", brief(WeaponType.NUKE));
                kinds.add(new Kind(WeaponType.NUKE, ready.size() > 1 ? Component.translatable("incoming.map.flights", what, ready.size()) : what,
                        ready.stream().mapToDouble(w -> w.launchTime() - now - (double) partial).min().orElse(0) / 20, new double[]{0}));
                icbms = icbms.stream().filter(w -> !ready.contains(w)).toList();
            }
        }
        if (!icbms.isEmpty() && mc.level != null) {
            long now = mc.level.getGameTime();
            double[] way = icbms.stream().mapToDouble(w -> Mth.clamp((now - w.launchTime() + (double) partial) / Math.max(1, w.detonateTime() - w.launchTime()), 0, 1)).toArray();
            // past its time and still no burst: the server is loading the place
            if (icbms.stream().anyMatch(w -> ClientNuclear.detonationOverdue(w, now)))
                kinds.add(new Kind(WeaponType.NUKE, Component.translatable("incoming.nuke.delayed"), Double.NaN, way));
            else kinds.add(Kind.of(WeaponType.NUKE, icbms.size(), icbms.stream().mapToDouble(w -> Math.max(0, w.detonateTime() - now - (double) partial) / 20).min().orElse(0), way));
        }
        Map<WeaponType, List<ClientFlights.Tracked>> by = new LinkedHashMap<>();
        for (ClientFlights.Tracked f : ClientFlights.all()) by.computeIfAbsent(f.weapon(), w -> new ArrayList<>()).add(f);
        by.forEach((w, group) -> kinds.add(Kind.of(w, group.size() + Alerts.waiting(w), group.stream().mapToDouble(f -> f.etaSeconds(partial)).min().orElse(0),
                group.stream().mapToDouble(f -> f.progress(partial)).toArray())));
        return kinds.size() > KINDS ? kinds.subList(0, KINDS) : kinds;
    }

    /** An ICBM of the player's is on the pad: it can still be called off. */
    public static boolean preparing() {
        net.minecraft.client.multiplayer.ClientLevel level = Minecraft.getInstance().level;
        return level != null && icbms().stream().anyMatch(w -> w.launchTime() > level.getGameTime());
    }

    /** ICBMs the player has ordered that have not burst yet. */
    public static List<S2C.NukeWarning> icbms() {
        List<S2C.NukeWarning> own = new ArrayList<>();
        for (S2C.NukeWarning w : ClientNuclear.warnings()) if (w.mine()) own.add(w);
        return own;
    }

    /** Width of the picture before a line. */
    private static final int PICTURE = 19;

    /** Lines from {@code (x, y)} down, {@code w} wide. */
    public static void draw(GuiGraphics g, List<Kind> kinds, int x, int y, int w) {
        Font font = Minecraft.getInstance().font;
        int x1 = x + w;
        for (Kind k : kinds) {
            Component eta = Double.isNaN(k.seconds) ? Component.empty() : Ui.time(k.seconds);
            String name = k.name.getString();
            // in a small window the name takes the picture's place, and its end, the number, stays
            int x0 = x + (font.width(name) + font.width(eta) + 4 > w - PICTURE ? 0 : PICTURE), room = x1 - x0 - font.width(eta) - 4;
            if (x0 > x) WeaponView.draw(g, k.weapon, x, y - 1, 16, 16, true);
            if (font.width(name) > room) {
                int comma = name.lastIndexOf(',');
                String end = "…" + (comma < 0 ? "" : name.substring(comma));
                name = font.plainSubstrByWidth(name.substring(0, comma < 0 ? name.length() : comma), room - font.width(end)) + end;
            }
            g.drawString(font, name, x0, y, Ui.WHITE);
            g.drawString(font, eta, x1 - font.width(eta), y, Ui.WHITE);
            g.fill(x0, y + 11, x1, y + 14, Ui.BLACK);
            g.fill(x0 + 1, y + 12, x1 - 1, y + 13, 0xFFC8CACD);
            for (double way : k.progress) {
                int c = x0 + 2 + (int) Math.round((x1 - x0 - 5) * way);
                g.fill(c - 2, y + 10, c + 3, y + 15, Ui.BLACK);
                g.fill(c - 1, y + 11, c + 2, y + 14, Ui.YELLOW);
            }
            y += LINE;
        }
    }
}
