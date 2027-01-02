package ua.zentix.incoming.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBossEventPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.Keys;
import ua.zentix.incoming.client.LeftWorld;
import ua.zentix.incoming.client.nuclear.ClientNuclear;
import ua.zentix.incoming.client.ui.Countdown;
import ua.zentix.incoming.client.ui.KeyHints;
import ua.zentix.incoming.client.ui.Ui;
import ua.zentix.incoming.net.S2C;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Danger and what cannot wait, as the game's own boss bars, so they stack with everyone else's: the time to a nuclear burst,
 * an air raid, a launch that needs a second key. Set anew every tick: a bar nobody sets is gone.
 */
public final class BossBars {
    static {
        LeftWorld.session(BossBars::reset);
    }

    private static final UUID BURST = UUID.fromString("5a0f3f0e-3c3b-4c39-9d5e-2d0a6b7f1c01"), RAID = UUID.fromString("5a0f3f0e-3c3b-4c39-9d5e-2d0a6b7f1c02"),
            KEY = UUID.fromString("5a0f3f0e-3c3b-4c39-9d5e-2d0a6b7f1c03");
    /** A request for the second key lives this long after its last packet; the server repeats it every second. */
    private static final int KEY_STALE = 40;
    /** Launches others are told about in the first ten seconds. */
    private static final int NEWS = 200;

    private static Countdown countdown = new Countdown();
    private static final Set<Integer> TOLD = new HashSet<>();
    private static int counted = -1;
    @Nullable
    private static S2C.SecondKey key;
    private static int keyAge;
    /** Bottom of the lowest bar as last drawn, and when that was. */
    private static int bottom;
    private static long drawn;

    private BossBars() {}

    public static void secondKey(S2C.SecondKey p) {
        Minecraft mc = Minecraft.getInstance();
        if (p.over()) {
            key = null;
            return;
        }
        if (key != null && !key.who().equals(p.who())) return;
        if (key == null && !p.mine() && mc.player != null) mc.player.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), net.minecraft.sounds.SoundSource.MASTER, 1, 1.2f);
        key = p;
        keyAge = 0;
    }

    /** Client tick with a level. */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        float raid = burst(mc, level) ? 0 : Alerts.raid();
        set(mc, RAID, raid <= 0 ? null : Alerts.words(), raid);
        if (key != null && ++keyAge > KEY_STALE) key = null;
        S2C.SecondKey k = key;
        set(mc, KEY, k == null ? null : Component.translatable("incoming.nuke.key.needed", k.what()), k == null ? 0 : (float) (k.left() - keyAge) / Math.max(1, k.window()));
    }

    /** The nearest burst that reaches the player; whether there is one. */
    private static boolean burst(Minecraft mc, ClientLevel level) {
        long now = level.getGameTime();
        S2C.NukeWarning next = null;
        for (S2C.NukeWarning w : ClientNuclear.warnings()) {
            if (w.alarm() && (next == null || w.detonateTime() < next.detonateTime())) next = w;
            if (!w.alarm() && !w.mine() && now - w.launchTime() < NEWS && TOLD.add(w.strikeId())) mc.gui.setOverlayMessage(Component.translatable("incoming.nuke.detected"), false);
        }
        if (next == null) {
            set(mc, BURST, null, 0);
            return false;
        }
        if (counted != next.strikeId()) countdown = new Countdown();
        counted = next.strikeId();
        double left = countdown.next(Math.max(0, (next.detonateTime() - now) / 20.0));
        // past its time and still no burst: the server is loading the place; "0 s" would lie
        boolean late = ClientNuclear.detonationOverdue(next, now);
        set(mc, BURST, late ? Component.translatable("incoming.nuke.delayed") : Component.translatable("incoming.nuke.burst_in", Ui.time(left)),
                late ? 0 : (float) (left * 20 / Math.max(1, next.detonateTime() - next.launchTime())));
        return true;
    }

    private static void set(Minecraft mc, UUID id, @Nullable Component name, float share) {
        if (name == null) {
            mc.gui.getBossOverlay().update(ClientboundBossEventPacket.createRemovePacket(id));
            return;
        }
        BossEvent bar = new BossEvent(id, name, BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS) {};
        bar.setProgress(Math.clamp(share, 0, 1));
        mc.gui.getBossOverlay().update(ClientboundBossEventPacket.createAddPacket(bar));
    }

    /** Under the second key's bar: what to press, or whom to ask. */
    public static void onBar(CustomizeGuiOverlayEvent.BossEventProgress e) {
        S2C.SecondKey k = key;
        if (k != null && e.getBossEvent().getId().equals(KEY)) {
            GuiGraphics g = e.getGuiGraphics();
            Font font = Minecraft.getInstance().font;
            int cx = g.guiWidth() / 2, y = e.getY() + 10;
            if (k.mine()) {
                Component ask = Component.translatable("incoming.nuke.key.ask", k.distance());
                g.drawString(font, ask, cx - font.width(ask) / 2, y, Ui.WHITE);
            } else {
                KeyHints.Hint turn = new KeyHints.Hint(KeyHints.name(Keys.SECOND_KEY), KeyHints.Mouse.NONE, Component.translatable("incoming.nuke.key.turn", k.who()));
                KeyHints.draw(g, font, turn, cx - KeyHints.width(font, turn) / 2, y);
            }
            e.setIncrement(e.getIncrement() + 16);
        }
        bottom = e.getY() + e.getIncrement() - 9;
        drawn = System.nanoTime();
    }

    /** Where the bars end, 0 without any: a list reaching under them on a narrow screen goes below. */
    static int bottom() {
        return System.nanoTime() - drawn < 250_000_000L ? bottom : 0;
    }

    public static void reset() {
        key = null;
        counted = -1;
        TOLD.clear();
    }
}
