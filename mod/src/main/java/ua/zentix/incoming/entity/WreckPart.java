package ua.zentix.incoming.entity;

import ua.zentix.incoming.strike.WeaponType;

import java.util.ArrayList;
import java.util.List;

/**
 * A real-size part of a weapon's own model ({@code client.render.WeaponModels.Mesh} of the same name) flying or lying as debris
 * ({@link DebrisEntity#wreck}): a shot-down projectile falls as all its parts, a blast throws the parts that survive their own
 * warhead. Mass, kg (sources or est.), for the hit it gives and how far the blast throws it.
 *
 * <p>Append new parts at the end only: the ordinal is saved in kept wrecks' NBT ({@link DebrisEntity} {@code part}) and sent to
 * clients, so reordering or removing a constant turns saved wrecks into other parts.
 */
public enum WreckPart {
    /** Shahed-136 airframe with its warhead (200 kg launch mass less engine and fuel, Wikipedia "HESA Shahed 136"; est.). */
    DRONE_BODY(WeaponType.DRONE, 160, false, 1.79),
    /** Its piston engine with the pusher propeller: the part found whole after a Shahed's own blast (~16 kg engine, est. 18 kg). */
    DRONE_PROP(WeaponType.DRONE, 18, true, 0.46),
    /** Its solid booster, while still attached (est.). */
    DRONE_BOOSTER(WeaponType.DRONE, 40, false, 0.71),
    /** Tomahawk airframe with warhead (1310 kg without booster, Wikipedia "Tomahawk (missile)"). */
    MISSILE_BODY(WeaponType.MISSILE, 1100, false, 2.93),
    /** Its folding wings (est. 25 kg each). */
    MISSILE_WING_L(WeaponType.MISSILE, 25, false, 0.55),
    MISSILE_WING_R(WeaponType.MISSILE, 25, false, 0.55),
    /** Its engine intake fairing (est. 10 kg): the model has no separate engine, so no part of the missile is drawn surviving its blast. */
    MISSILE_INTAKE(WeaponType.MISSILE, 10, false, 0.41),
    /** Its booster, while still attached (est.). */
    MISSILE_BOOSTER(WeaponType.MISSILE, 250, false, 0.3),
    /** Lancet-3 airframe (12 kg launch mass, Wikipedia "ZALA Lancet"; est. split). */
    LOITER_BODY(WeaponType.LOITER, 10, false, 0.83),
    /** Its two cruciform wing sets: light enough to be thrown whole by its 3 kg charge (est.). */
    LOITER_WINGS(WeaponType.LOITER, 1.5, true, 0.51),
    LOITER_PROP(WeaponType.LOITER, 0.3, true, 0.23),
    /** B-2 airframe (71.7 t empty, Wikipedia "Northrop Grumman B-2 Spirit"). */
    BOMBER_BODY(WeaponType.BUNKER, 71_700, false, 26.2),
    /** Its bomb-bay doors (est. 200 kg each). */
    BOMBER_DOOR_L_IN(WeaponType.BUNKER, 200, false, 2.35),
    BOMBER_DOOR_L_OUT(WeaponType.BUNKER, 200, false, 2.35),
    BOMBER_DOOR_R_IN(WeaponType.BUNKER, 200, false, 2.35),
    BOMBER_DOOR_R_OUT(WeaponType.BUNKER, 200, false, 2.35),
    /** Its GBU-57 bomb in its own fall (13.6 t, Wikipedia "GBU-57A/B MOP"). */
    BOMB_BODY(WeaponType.BUNKER, 13_600, false, 3.1),
    /** Shahed-238 airframe with its warhead (300 kg launch mass less engine and fuel; est.). */
    SHAHED_238_BODY(WeaponType.SHAHED_238, 205, false, 1.61),
    /** Its turbojet with the nozzle: found whole after its own blast like the Shahed-136's engine (TJ100 class ~20 kg). */
    SHAHED_238_ENGINE(WeaponType.SHAHED_238, 20, true, 0.2),
    /** Its solid booster, while still attached (est.). */
    SHAHED_238_BOOSTER(WeaponType.SHAHED_238, 45, false, 0.71),
    /** Kh-101 airframe with its warhead (2.4 t at launch less fuel, engine and wings, Wikipedia "Kh-101"; est.). */
    KH_101_BODY(WeaponType.KH_101, 1250, false, 3.73),
    /** Its folding wings (est. 30 kg each). */
    KH_101_WING_L(WeaponType.KH_101, 30, false, 0.63),
    KH_101_WING_R(WeaponType.KH_101, 30, false, 0.63),
    /** Its turbofan in the pod under the tail: hangs clear of the charge, thrown whole (TRDD-50 class, est. 95 kg). */
    KH_101_ENGINE(WeaponType.KH_101, 95, true, 0.5);

    public final WeaponType weapon;
    public final double kg;
    /** Survives the weapon's own blast and is thrown by it (an engine, a light wing set, a motor tube). */
    public final boolean survives;
    /** Largest half-extent of its model, m: the OBJ's own bounds (held by {@code DebrisLawTest}); its culling box and air drag. */
    public final double half;

    WreckPart(WeaponType weapon, double kg, boolean survives, double half) {
        this.weapon = weapon;
        this.kg = kg;
        this.survives = survives;
        this.half = half;
    }

    /**
     * Quadratic air drag coefficient k = ρ·C_d·A/(2m), 1/m: air 1.225 kg/m³, C_d 1 and frontal area {@link #half}² of a tumbling
     * plate or tube (est.); per tick a speed v (m/tick) loses k·v².
     */
    public double drag() {
        return 0.5 * 1.225 * half * half / kg;
    }

    /** Hydrocarbon fuel burning rate per area of a pool on the part, kg/(m²·s) (gasoline, Babrauskas, SFPE Handbook). */
    static final double BURN_KG_M2S = 0.055;

    /** Ticks {@code fuelKg} kg of fuel burns on this part: over its face {@link #half}² m² at {@link #BURN_KG_M2S}. */
    public int burnTicks(double fuelKg) {
        return (int) Math.min(Integer.MAX_VALUE / 2, Math.ceil(20 * fuelKg / (BURN_KG_M2S * half * half)));
    }

    /** Booster part (only while still attached). */
    public boolean booster() {
        return this == DRONE_BOOSTER || this == MISSILE_BOOSTER || this == SHAHED_238_BOOSTER;
    }

    /**
     * All parts a shot-down projectile falls as; its booster only while still attached. The B-2 and its bomb share a weapon: {@code bomb}
     * picks the bomb's own body, otherwise the bomber's parts.
     */
    public static List<WreckPart> of(WeaponType weapon, boolean boosterAttached, boolean bomb) {
        List<WreckPart> out = new ArrayList<>();
        for (WreckPart p : values()) {
            if (p.weapon != weapon || p.booster() && !boosterAttached) continue;
            if (weapon == WeaponType.BUNKER && (p == BOMB_BODY) != bomb) continue;
            out.add(p);
        }
        return out;
    }

    /** Parts a weapon's own blast throws whole. */
    public static List<WreckPart> survivors(WeaponType weapon) {
        List<WreckPart> out = new ArrayList<>();
        for (WreckPart p : values()) if (p.weapon == weapon && p.survives) out.add(p);
        return out;
    }

    /** Part by synced id, or null ({@code -1} and out of range: a block piece). */
    public static WreckPart byId(int id) {
        return id >= 0 && id < values().length ? values()[id] : null;
    }
}
