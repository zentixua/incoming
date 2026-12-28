package ua.zentix.incoming.strike;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;
import net.minecraft.util.StringRepresentable;
import net.minecraft.util.RandomSource;
import ua.zentix.incoming.Incoming;

import java.util.List;
import java.util.Locale;
import java.util.function.IntFunction;

/** Weapon types: number, name, spec ({@link WeaponSpec}), everything distinguishing weapons. */
public enum WeaponType implements StringRepresentable {
    /** Shahed-136 kamikaze drone: ≈180 km/h, cruise above terrain, target dive. */
    DRONE(0, "drone", WeaponSpec.DRONE),
    /** Tomahawk cruise missile: terrain-hugging, popup, dive; 160 m/s, slower than real so the approach stays visible. */
    MISSILE(1, "missile", WeaponSpec.MISSILE),
    /** B-2 and bunker-buster: penetrates ground, detonates underground. */
    BUNKER(2, "bunker", WeaponSpec.BUNKER),
    /** Intercontinental ballistic missile with nuclear warhead (see nuclear package). */
    NUKE(3, "nuke", WeaponSpec.NUKE),
    /**
     * BM-21 Grad MLRS: unguided ballistic rockets from 40-tube rack, half-second launch sequence. {@link
     * #id} follows enum order ({@code values()} indices equal ids).
     */
    ROCKET(4, "rocket", WeaponSpec.ROCKET),
    /** Lancet loitering munition: circles above target, dives on command or loiter timeout. */
    LOITER(5, "loiter", WeaponSpec.LOITER),
    /** Shahed-238: the jet Shahed, three times the speed of {@link #DRONE} on its rack; its own type, since everything a player tells it by is the spec's. */
    SHAHED_238(6, "shahed_238", WeaponSpec.SHAHED_238),
    /** Kh-101: an air-launched cruise missile from beyond the map; heavier and farther-reaching than {@link #MISSILE}, drops decoy flares near its target. */
    KH_101(7, "kh_101", WeaponSpec.KH_101);

    public static final Codec<WeaponType> CODEC = StringRepresentable.fromEnum(WeaponType::values);
    private static final IntFunction<WeaponType> BY_ID = ByIdMap.continuous(WeaponType::id, values(), ByIdMap.OutOfBoundsStrategy.CLAMP);
    /** By number; unknown number (old world, other version) gives nearest weapon rather than error. */
    public static WeaponType byId(int id) {
        return BY_ID.apply(id);
    }

    public static final StreamCodec<ByteBuf, WeaponType> STREAM_CODEC = ByteBufCodecs.idMapper(BY_ID, WeaponType::id);

    private final int id;
    private final String name;
    private final WeaponSpec spec;

    WeaponType(int id, String name, WeaponSpec spec) {
        this.id = id;
        this.name = name;
        this.spec = spec;
    }

    /** Weapon spec. */
    public WeaponSpec spec() {
        return spec;
    }

    public int id() {
        return id;
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    public Component displayName() {
        return Component.translatable("incoming.weapon." + name);
    }

    public Component description() {
        return Component.translatable("incoming.weapon." + name + ".desc", Component.keybind(Incoming.CAMERA_KEY));
    }

    public SirenKind siren() {
        return spec.siren();
    }

    /** Salvo launch gap, ticks. */
    public int salvoGap(RandomSource random) {
        return spec.salvoGap(random);
    }

    /** Designator/binocular scroll order: light to nuclear, relatives side by side. */
    public static List<WeaponType> menu() {
        return List.of(DRONE, SHAHED_238, LOITER, MISSILE, KH_101, ROCKET, BUNKER, NUKE);
    }

    public WeaponType next() {
        List<WeaponType> m = menu();
        return m.get((m.indexOf(this) + 1) % m.size());
    }

    public WeaponType previous() {
        List<WeaponType> m = menu();
        return m.get((m.indexOf(this) + m.size() - 1) % m.size());
    }

    /** Command names: English/Russian synonyms (“shahed” means drone). */
    public static WeaponType parse(String s) {
        return switch (s.toLowerCase(Locale.ROOT)) {
            case "drone", "shahed", "шахед", "дрон" -> DRONE;
            case "shahed_238", "shahed-238", "шахед-238" -> SHAHED_238;
            case "kh_101", "kh-101", "х-101" -> KH_101;
            case "missile", "ракета" -> MISSILE;
            case "bunker", "bomb", "бомба" -> BUNKER;
            case "nuke", "icbm", "ядерка", "ядерная" -> NUKE;
            case "rocket", "grad", "mlrs", "град", "рсзо" -> ROCKET;
            case "loiter", "lancet", "ланцет", "барраж" -> LOITER;
            default -> null;
        };
    }

    public enum SirenKind {
        AIR_RAID, MISSILE, NUCLEAR
    }
}
