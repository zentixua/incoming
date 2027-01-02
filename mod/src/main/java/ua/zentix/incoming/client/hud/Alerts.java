package ua.zentix.incoming.client.hud;

import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.client.LeftWorld;
import ua.zentix.incoming.client.sound.Sources;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.registry.ModSounds;
import ua.zentix.incoming.strike.WeaponType;

/**
 * Alert for those under attack: sirens on both sides of the city; the words are a boss bar ({@link BossBars}).
 * Each player has their own siren with 26 s memory (recording length): no second siren over it, but text updates.
 * Also how much of the player's own salvo has left, for {@link FlightList}.
 */
public final class Alerts {
    static {
        LeftWorld.session(Alerts::reset);
    }

    private static final int SIREN_MEMORY = 530;
    private static final int BANNER_TICKS = 100;

    private static long ticks;
    private static long lastSiren = -SIREN_MEMORY;
    private static int bannerLeft;
    private static Component banner = Component.empty();

    private static int salvoFired, salvoTotal, salvoWeapon, salvoLeft;

    private Alerts() {}

    public static void siren(S2C.Siren p) {
        boolean missile = p.kind() == S2C.Siren.MISSILE;
        banner = Component.translatable(missile ? "incoming.alert.missile" : "incoming.alert.air_raid");
        bannerLeft = BANNER_TICKS;
        if (ticks - lastSiren < SIREN_MEMORY) return;
        lastSiren = ticks;
        // Two sirens on opposite sides of the target, with slightly different pitch, as on city streets.
        Vec3 c = p.pos();
        Vec3 a = missile ? c.add(125, 15, -65) : c.add(115, 15, 80);
        Vec3 b = missile ? c.add(-95, 15, 115) : c.add(-130, 15, -70);
        // Volume follows street siren power and path to the ear (Sources), arriving at the speed of sound.
        Sources.play(ModSounds.SIREN.get(), a, Sources.SIREN, 1.0f);
        Sources.play(ModSounds.SIREN.get(), b, Sources.SIREN, 0.97f);
    }

    public static void salvo(S2C.SalvoStatus p) {
        salvoWeapon = p.weapon();
        salvoFired = p.fired();
        salvoTotal = p.total();
        salvoLeft = p.fired() >= p.total() ? 60 : 20 * 20;
    }

    public static void tick() {
        ticks++;
        if (bannerLeft > 0) bannerLeft--;
        if (salvoLeft > 0) salvoLeft--;
    }

    public static void reset() {
        bannerLeft = salvoLeft = 0;
        lastSiren = ticks - SIREN_MEMORY;
    }

    /** Own abort: clear salvo progress; alert remains, since hostile strikes may still be flying over the player. */
    public static void salvoCancelled() {
        salvoLeft = 0;
    }

    /** Share of the alarm's time left, 0 with none; what it says. */
    static float raid() {
        return bannerLeft / (float) BANNER_TICKS;
    }

    static Component words() {
        return banner;
    }

    /** A salvo of the player's has rounds that have not left yet. */
    public static boolean waiting() {
        return salvoLeft > 0 && salvoFired < salvoTotal;
    }

    /** Rounds of a running salvo of {@code weapon} that have not left yet. */
    static int waiting(WeaponType weapon) {
        return salvoLeft > 0 && salvoWeapon == weapon.id() ? Math.max(0, salvoTotal - salvoFired) : 0;
    }
}
