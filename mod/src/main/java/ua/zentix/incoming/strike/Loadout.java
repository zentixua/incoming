package ua.zentix.incoming.strike;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;

/**
 * Designator settings (item component): weapon, count, spread, target mode, selected player, and nuclear
 * yield/burst type. Clamp values on every construction so invalid values cannot enter from packets or NBT.
 */
public record Loadout(WeaponType weapon, int count, int spread, TargetMode mode, String player, Nuke nuke) {
    public static final int MAX_COUNT = 100;
    public static final int MAX_SPREAD = 500;
    public static final Loadout DEFAULT = new Loadout(WeaponType.MISSILE, 1, 0, TargetMode.LOOK, "", Nuke.DEFAULT);

    /**
     * Nuclear warhead: yield, kt, airburst (true) or surface burst, and for cruise missile/B-2 whether carried
     * instead of conventional ({@code onCarrier}; ICBM always nuclear). {@code prepSeconds}: ICBM preparation before
     * lift-off, s, or {@link #AUTO} ({@link LaunchPreparation}); carriers ignore it.
     */
    public record Nuke(int yieldKt, boolean airBurst, boolean onCarrier, int prepSeconds) {
        /** Preparation chosen by yield. */
        public static final int AUTO = -1;
        /**
         * Hard ceiling of yield, kt (1 Mt); the server's {@code nuclear.max_yield} sets the playable limit below it
         * (default {@link #DEFAULT_MAX_YIELD}). Heavy zone (5 psi at ground and above) grows as Y^⅔: 15 kt covers about
         * 33 thousand chunks, 100 kt ~116 thousand, 1 Mt ~540 thousand (most of them on disk, settled in the background).
         * Older designators/saves with higher yield are clamped to this.
         */
        public static final int MAX_YIELD = 1000;
        /** Default server limit, kt. */
        public static final int DEFAULT_MAX_YIELD = 100;
        public static final Nuke DEFAULT = new Nuke(15, false, false);
        public static final Codec<Nuke> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("yield", DEFAULT.yieldKt).forGetter(Nuke::yieldKt),
                Codec.BOOL.optionalFieldOf("air_burst", DEFAULT.airBurst).forGetter(Nuke::airBurst),
                Codec.BOOL.optionalFieldOf("on_carrier", false).forGetter(Nuke::onCarrier),
                Codec.INT.optionalFieldOf("prep", AUTO).forGetter(Nuke::prepSeconds)
        ).apply(i, Nuke::new));
        /**
         * Recorded inside {@code S2C.NuclearReview} (Flashback), so the layout is fixed: the preparation (+1, 0 = automatic)
         * rides above the yield's ten bits, and an older recording reads as automatic.
         */
        public static final StreamCodec<ByteBuf, Nuke> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, n -> n.yieldKt | n.prepSeconds + 1 << 10, ByteBufCodecs.BOOL, Nuke::airBurst, ByteBufCodecs.BOOL, Nuke::onCarrier,
                (packed, air, carrier) -> new Nuke(packed & 1023, air, carrier, (packed >>> 10) - 1));

        public Nuke {
            yieldKt = Mth.clamp(yieldKt, 1, MAX_YIELD);
            prepSeconds = Mth.clamp(prepSeconds, AUTO, LaunchPreparation.MAX_SECONDS);
        }

        public Nuke(int yieldKt, boolean airBurst, boolean onCarrier) {
            this(yieldKt, airBurst, onCarrier, AUTO);
        }

        public Nuke(int yieldKt, boolean airBurst) {
            this(yieldKt, airBurst, false);
        }

        public Nuke withOnCarrier(boolean on) {
            return new Nuke(yieldKt, airBurst, on, prepSeconds);
        }

        public Nuke withYield(int kt) {
            return new Nuke(kt, airBurst, onCarrier, prepSeconds);
        }

        public Nuke withAirBurst(boolean air) {
            return new Nuke(yieldKt, air, onCarrier, prepSeconds);
        }

        public Nuke withPreparation(int seconds) {
            return new Nuke(yieldKt, airBurst, onCarrier, seconds);
        }
    }

    /** This designator setting carries a nuclear warhead: ICBM or nuclear missile/B-2. */
    public boolean nuclear() {
        return weapon.spec().warhead().always() || nuke.onCarrier() && carriesNuke(weapon);
    }

    /** Who can carry a nuclear warhead besides ICBM (spec). */
    public static boolean carriesNuke(WeaponType w) {
        return w.spec().warhead().optional();
    }

    public static final Codec<Loadout> CODEC = RecordCodecBuilder.create(i -> i.group(
            WeaponType.CODEC.optionalFieldOf("weapon", DEFAULT.weapon).forGetter(Loadout::weapon),
            Codec.INT.optionalFieldOf("count", DEFAULT.count).forGetter(Loadout::count),
            Codec.INT.optionalFieldOf("spread", DEFAULT.spread).forGetter(Loadout::spread),
            TargetMode.CODEC.optionalFieldOf("mode", DEFAULT.mode).forGetter(Loadout::mode),
            Codec.STRING.optionalFieldOf("player", "").forGetter(Loadout::player),
            Nuke.CODEC.optionalFieldOf("nuke", Nuke.DEFAULT).forGetter(Loadout::nuke)
    ).apply(i, Loadout::new));

    public static final StreamCodec<ByteBuf, Loadout> STREAM_CODEC = StreamCodec.composite(
            WeaponType.STREAM_CODEC, Loadout::weapon,
            ByteBufCodecs.VAR_INT, Loadout::count,
            ByteBufCodecs.VAR_INT, Loadout::spread,
            TargetMode.STREAM_CODEC, Loadout::mode,
            ByteBufCodecs.stringUtf8(16), Loadout::player,
            Nuke.STREAM_CODEC, Loadout::nuke,
            Loadout::new);

    public Loadout {
        count = Mth.clamp(count, 1, MAX_COUNT);
        spread = Mth.clamp(spread, 0, MAX_SPREAD);
        player = player == null ? "" : player.length() > 16 ? player.substring(0, 16) : player;
        nuke = nuke == null ? Nuke.DEFAULT : nuke;
    }

    public Loadout withWeapon(WeaponType w) {
        // Weapon that cannot fire single shots (MLRS): default to spec burst.
        WeaponSpec.Salvo salvo = w.spec().salvo(), from = weapon.spec().salvo();
        if (salvo.count() > 1 && weapon != w && count == 1) return new Loadout(w, salvo.count(), Math.max(spread, salvo.spread()), mode, player, nuke);
        // The burst stays with that weapon: leaving it for a single-shot weapon is a single shot again. Scrolling past
        // the Grad must not leave the next missile order at its 12-round (or server-capped) burst.
        if (from.count() > 1 && salvo.count() <= 1 && weapon != w) return new Loadout(w, 1, 0, mode, player, nuke);
        return new Loadout(w, count, spread, mode, player, nuke);
    }

    public Loadout withCount(int c) {
        return new Loadout(weapon, c, spread, mode, player, nuke);
    }

    public Loadout withSpread(int s) {
        return new Loadout(weapon, count, s, mode, player, nuke);
    }

    public Loadout withMode(TargetMode m) {
        return new Loadout(weapon, count, spread, m, player, nuke);
    }

    public Loadout withPlayer(String p) {
        return new Loadout(weapon, count, spread, mode, p, nuke);
    }

    public Loadout withNuke(Nuke n) {
        return new Loadout(weapon, count, spread, mode, player, n);
    }
}
