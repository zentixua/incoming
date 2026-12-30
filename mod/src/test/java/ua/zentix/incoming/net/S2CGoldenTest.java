package ua.zentix.incoming.net;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.flash.FlashMarks;
import ua.zentix.incoming.nuclear.radiation.RetinaScars;
import ua.zentix.incoming.target.Sightings;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Server → client packets in bytes (replay.md, “Packet Format”): replay Flashback stores each mod packet in bytes and
 *  through versions reads them with the current codec. Each packet has samples of bytes of each of its formats
 *  ({@code s2c-golden/<id>.<n>.hex}, n is the format number, the last one is the current one), and the current codec must read each
 *  expected value: the old format - with fields that were not there yet, “like before them.” The current codec writes exactly
 * bytes of the latest sample.
 * <p>
 * Changed the codec - the test crashes. We added a field to the end of the package ({@code StreamCodecs.trailing}) - a new format: the value in
 *  is the end of the package format list, there is no file - the test writes it (and crashes: check and commit), the previous samples
 *  remain and are read with the default value. Everything else (removed a field, changed the type or order, added
 *  inside a nested record followed by other fields) the old samples will not be read: such a package is with the new id.
 */
class S2CGoldenTest {
    private static final String DIR = "s2c-golden/";
    private static final Path SOURCE = Path.of("src/test/resources", DIR);

    @BeforeAll
    static void bootstrap() {
        // states of blocks in a package of debris - game registry numbers. FML is not in the unit test: loading flags NeoForge -
        //  is an empty list of mods, and state numbers are distributed like a game when the registries are frozen (for NeoForge - there, not in Blocks)
        SharedConstants.tryDetectVersion();
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
        if (Block.BLOCK_STATE_REGISTRY.size() == 0) {
            for (Block block : BuiltInRegistries.BLOCK) block.getStateDefinition().getPossibleStates().forEach(Block.BLOCK_STATE_REGISTRY::add);
        }
    }

    /** Packet and its formats in order: the value that the current codec reads from the sample format n (from 1). */
    private record Golden<T extends CustomPacketPayload>(CustomPacketPayload.Type<T> type, StreamCodec<ByteBuf, T> codec, List<T> formats) {
        String file(int n) {
            return type.id().getPath() + "." + n + ".hex";
        }
    }

    @SafeVarargs
    private static <T extends CustomPacketPayload> Golden<T> golden(CustomPacketPayload.Type<T> type, StreamCodec<ByteBuf, T> codec, T... formats) {
        List<T> list = new ArrayList<>();
        for (T f : formats) list.add(f);
        return new Golden<>(type, codec, List.copyOf(list));
    }

    private static final UUID A = new UUID(0x0123456789abcdefL, 0xfedcba9876543210L), B = new UUID(-2, 42);
    private static final Vec3 P = new Vec3(-1234.5, 70.25, 98765.125), Q = new Vec3(0.5, -63, -4096);
    /** Detonation with all fields (time of day - evening of the sixth day). */
    private static final Detonation D = new Detonation(4, new Vec3(-120.5, 640, 2048.25), 64, 15, true, 123_456, 0.5f, 8, 20_000, 7, 2f,
            true, 0.42f, 5 * 24000 + 13000);
    private static final Detonation D2 = new Detonation(5, Q, -12.5, 1000, false, 200_000, -2.25f, 12.5f, 5000, -77, 0.5f, false, 1f, 18000);
    private static final S2C.NukeWarning W = new S2C.NukeWarning(9, P, Q, 100, 2500, 300, true, true, false, 2f);

    /** An ear as the client tells it ({@code client/nuclear/Deafness#save}). */
    private static net.minecraft.nbt.CompoundTag ear() {
        net.minecraft.nbt.CompoundTag t = new net.minecraft.nbt.CompoundTag();
        net.minecraft.nbt.ListTag doses = new net.minecraft.nbt.ListTag();
        for (double v : new double[]{142.5, 12.25, 3.5}) doses.add(net.minecraft.nbt.DoubleTag.valueOf(v));
        t.put("doses", doses);
        t.putDouble("ruptured", -1);
        net.minecraft.nbt.CompoundTag clock = new net.minecraft.nbt.CompoundTag();
        clock.putDouble("clock", 12250);
        clock.putInt("strike", 4);
        t.put("clock", clock);
        return t;
    }

    /** Surroundings of a blast: every column known but one, a roof's and a street's. */
    private static final S2C.Blast.Around AROUND = around();

    private static S2C.Blast.Around around() {
        short[] cells = new short[ua.zentix.incoming.util.DustGround.SECTORS * ua.zentix.incoming.util.DustGround.BANDS.length];
        for (int i = 0; i < cells.length; i++) cells[i] = ua.zentix.incoming.util.DustGround.pack(i % 5 < 2 ? 192 : -12, i % 4);
        cells[7] = ua.zentix.incoming.util.DustGround.UNKNOWN;
        return new S2C.Blast.Around(cells);
    }

    /** Every kind of cloud, the collapse {@code collapse}. */
    private static S2C.StrikeClouds clouds(S2C.Collapse collapse) {
        return clouds(collapse, Optional.empty());
    }

    /** Every kind of cloud, the collapse {@code collapse}, the blast's surroundings {@code around}. */
    private static S2C.StrikeClouds clouds(S2C.Collapse collapse, Optional<S2C.Blast.Around> around) {
        return clouds(collapse, around, false);
    }

    /** The same, the blast's charge in an open void {@code open}. */
    private static S2C.StrikeClouds clouds(S2C.Collapse collapse, Optional<S2C.Blast.Around> around, boolean open) {
        return new S2C.StrikeClouds(List.of(
                new S2C.StrikeClouds.Cloud(S2C.StrikeClouds.BLAST, 123_456L, 2500.5, new ua.zentix.base.api.Air(
                                new ua.zentix.base.api.Wind(1.5, 7.25), 3, 0.5), 64.5f,
                                new S2C.Blast(S2C.Blast.ROCKET, P, 3, 70.5f, -42L, Optional.of(A), 4, new Vec3(0.6, -0.8, 0), true,
                                        Optional.of(new S2C.Blast.Support(false, 1.2f, 1.75f, new Vec3(1, 0, 0), 0.5f)), ua.zentix.incoming.warhead.StrikeShow.NONE,
                                        around, open)),
                        new S2C.StrikeClouds.Cloud(S2C.StrikeClouds.ENTRY, 7L, 0, ua.zentix.base.api.Air.CALM, Float.NaN, new S2C.BunkerImpact(P, 2, 247.5f)),
                        new S2C.StrikeClouds.Cloud(S2C.StrikeClouds.VENT, 8L, 0, ua.zentix.base.api.Air.CALM, Float.NaN, new S2C.Vent(Q, 1, 8.25f)),
                        new S2C.StrikeClouds.Cloud(S2C.StrikeClouds.COLLAPSE, 9L, 0, ua.zentix.base.api.Air.CALM, Float.NaN, collapse),
                        new S2C.StrikeClouds.Cloud(S2C.StrikeClouds.AIRBURST, 10L, 0, ua.zentix.base.api.Air.CALM, Float.NaN, new S2C.Intercept(P, true, Optional.of(B), 99)),
                        new S2C.StrikeClouds.Cloud(S2C.StrikeClouds.FUEL, 123_456_789L, 0, ua.zentix.base.api.Air.CALM, Float.NaN,
                                new S2C.FuelFire(7, List.of(new BlockPos(-1234, 70, 98765), new BlockPos(1, -63, -4096)), 0b10L, 2, 123_456_789L))));
    }

    private static List<Golden<?>> cases() {
        return List.of(
                golden(S2C.Blast.TYPE, S2C.Blast.CODEC,
                        new S2C.Blast(S2C.Blast.ROCKET, P, 3, 70.5f, -42L, Optional.of(A), S2C.Blast.NO_WEAPON),
                        new S2C.Blast(S2C.Blast.ROCKET, P, 3, 70.5f, -42L, Optional.of(A), 4),
                        new S2C.Blast(S2C.Blast.ROCKET, P, 3, 70.5f, -42L, Optional.of(A), 4, new Vec3(0.6, -0.8, 0)),
                        new S2C.Blast(S2C.Blast.ROCKET, P, 3, 70.5f, -42L, Optional.of(A), 4, new Vec3(0.6, -0.8, 0), true),
                        new S2C.Blast(S2C.Blast.ROCKET, P, 3, 70.5f, -42L, Optional.of(A), 4, new Vec3(0.6, -0.8, 0), true,
                                Optional.of(new S2C.Blast.Support(false, 1.2f, 1.75f, new Vec3(1, 0, 0), 0.5f))),
                        new S2C.Blast(S2C.Blast.ROCKET, P, 3, 70.5f, -42L, Optional.of(A), 4, new Vec3(0.6, -0.8, 0), true,
                                Optional.of(new S2C.Blast.Support(false, 1.2f, 1.75f, new Vec3(1, 0, 0), 0.5f)), 19_200),
                        new S2C.Blast(S2C.Blast.ROCKET, P, 3, 70.5f, -42L, Optional.of(A), 4, new Vec3(0.6, -0.8, 0), true,
                                Optional.of(new S2C.Blast.Support(false, 1.2f, 1.75f, new Vec3(1, 0, 0), 0.5f)), 19_200, Optional.of(AROUND)),
                        new S2C.Blast(S2C.Blast.ROCKET, P, 3, 70.5f, -42L, Optional.of(A), 4, new Vec3(0.6, -0.8, 0), true,
                                Optional.of(new S2C.Blast.Support(false, 1.2f, 1.75f, new Vec3(1, 0, 0), 0.5f)), 19_200, Optional.of(AROUND), true)),
                golden(S2C.Ear.TYPE, S2C.Ear.CODEC, new S2C.Ear(ear())),
                golden(S2C.FuelFire.TYPE, S2C.FuelFire.CODEC, new S2C.FuelFire(7, List.of(new BlockPos(-1234, 70, 98765), new BlockPos(1, -63, -4096)), 0b10L, 2, 123_456_789L)),
                // 1 - first; 2 - the collapse's fall
                golden(S2C.StrikeClouds.TYPE, S2C.StrikeClouds.CODEC, clouds(new S2C.Collapse(P, 4, 162.5f)), clouds(new S2C.Collapse(P, 4, 162.5f, 6.5f)),
                        clouds(new S2C.Collapse(P, 4, 162.5f, 6.5f), Optional.of(AROUND)),
                        clouds(new S2C.Collapse(P, 4, 162.5f, 6.5f), Optional.of(AROUND), true)),
                golden(S2C.BunkerImpact.TYPE, S2C.BunkerImpact.CODEC, new S2C.BunkerImpact(P, 2, S2C.BunkerImpact.OLD_SPEED), new S2C.BunkerImpact(P, 2, 247.5f)),
                golden(S2C.Vent.TYPE, S2C.Vent.CODEC, new S2C.Vent(Q, 1, S2C.Vent.OLD_AIR_KG), new S2C.Vent(Q, 1, 8.25f)),
                golden(S2C.Collapse.TYPE, S2C.Collapse.CODEC, new S2C.Collapse(P, 4, S2C.Collapse.OLD_VOLUME), new S2C.Collapse(P, 4, 162.5f),
                        new S2C.Collapse(P, 4, 162.5f, 6.5f)),
                golden(S2C.Clatter.TYPE, S2C.Clatter.CODEC, new S2C.Clatter(P, S2C.Clatter.GLASS, 96.5f, 7.25f, 3.5f)),
                golden(S2C.SubstationFire.TYPE, S2C.SubstationFire.CODEC, new S2C.SubstationFire(new BlockPos(-1234, 70, 98765), 600)),
                golden(S2C.GridFailure.TYPE, S2C.GridFailure.CODEC, new S2C.GridFailure(Q, Long.MIN_VALUE + 7)),
                golden(S2C.GridDistrict.TYPE, S2C.GridDistrict.CODEC, new S2C.GridDistrict(P, true)),
                golden(S2C.Quake.TYPE, S2C.Quake.CODEC, new S2C.Quake(300, true), new S2C.Quake(P, 2391.75, 14.5, 2, 123_456L)),
                golden(S2C.Siren.TYPE, S2C.Siren.CODEC, new S2C.Siren(Q, S2C.Siren.MISSILE)),
                golden(S2C.SecondKey.TYPE, S2C.SecondKey.CODEC, new S2C.SecondKey(Component.literal("Tester"), Component.translatable("incoming.nuke.key.at", 15, -120, 340), 540, 600, 812, false)),
                golden(S2C.SalvoStatus.TYPE, S2C.SalvoStatus.CODEC, new S2C.SalvoStatus(6, 17, 40)),
                golden(S2C.Cleared.TYPE, S2C.Cleared.CODEC, new S2C.Cleared(Optional.of(B), true, List.of(A, B))),
                golden(S2C.NukeApproach.TYPE, S2C.NukeApproach.CODEC,
                        new S2C.NukeApproach(2300, List.of(new ua.zentix.incoming.nuclear.IcbmArrival(9, 2260, 2500,
                                D.withWave(Detonation.OLD_WAVE).withDayTime(Detonation.NO_DAY_TIME), Q)))),
                golden(S2C.NukeWarning.TYPE, S2C.NukeWarning.CODEC, W),
                // 1 - release 3.1.0; 2 - wave (wall speed); 3 - blackout (EMR); 4 — time of day of detonation; 5 - fires;
                // 6 - strike id; 7 - black rain; 8 - material source; 9 - ground class; 10 - block fire
                golden(S2C.NukeDetonation.TYPE, S2C.NukeDetonation.CODEC,
                        new S2C.NukeDetonation(D.withWave(Detonation.OLD_WAVE).withDayTime(Detonation.NO_DAY_TIME), 0f),
                        new S2C.NukeDetonation(D.withDayTime(Detonation.NO_DAY_TIME), 0f),
                        new S2C.NukeDetonation(D.withDayTime(Detonation.NO_DAY_TIME), 242f),
                        new S2C.NukeDetonation(D, 242f),
                        new S2C.NukeDetonation(D.withFires(false), 242f),
                        new S2C.NukeDetonation(D.withFires(false), 242f, 9),
                        new S2C.NukeDetonation(D.withFires(false).withRain(false), 242f, 9),
                        new S2C.NukeDetonation(D.withFires(false).withRain(false), 242f, 9, A),
                        new S2C.NukeDetonation(D.withFires(false).withRain(false), 242f, 9, A, (byte) 2),
                        new S2C.NukeDetonation(D.withFires(false).withRain(false).withBlockFire(false), 242f, 9, A, (byte) 2)),
                golden(S2C.NukeMaterialSources.TYPE, S2C.NukeMaterialSources.CODEC, new S2C.NukeMaterialSources(List.of(A, B))),
                golden(S2C.NukeMaterial.TYPE, S2C.NukeMaterial.CODEC, new S2C.NukeMaterial(A, 0, 0, new byte[]{1, 7, 0})),
                // 1 - release 3.1.0; 2 - clocks: the clock without jumps, the world's rate, jumps and two-age anchors
                golden(S2C.NukeClock.TYPE, S2C.NukeClock.CODEC, new S2C.NukeClock(91_234.5, List.of(new S2C.NukeClock.ShowEnd(3, 81_234.25), new S2C.NukeClock.ShowEnd(7, 0))),
                        new S2C.NukeClock(91_234.5, List.of(), new S2C.NukeClock.Clocks(90_000.25, 72, 13_000, 7_000, List.of(
                                new S2C.NukeClock.Anchor(3, 0, 24_000, 80_000.5, 13_000, 81_200.5),
                                new S2C.NukeClock.Anchor(7, 13_000, -1, Double.NaN, Double.NaN, Double.NaN))))),
                golden(S2C.NukeTick.TYPE, S2C.NukeTick.CODEC, new S2C.NukeTick(2_000_000_123L)),
                golden(S2C.SeaLevel.TYPE, S2C.SeaLevel.CODEC, new S2C.SeaLevel(-63)),
                golden(S2C.MobFright.TYPE, S2C.MobFright.CODEC, new S2C.MobFright(A, 4, List.of(new S2C.MobFright.One(7, 3), new S2C.MobFright.One(300_000, 11)))),
                golden(S2C.NukeCancelled.TYPE, S2C.NukeCancelled.CODEC, new S2C.NukeCancelled(List.of(7, 300_000))),
                golden(S2C.NukeDebris.TYPE, S2C.NukeDebris.CODEC, new S2C.NukeDebris(4, List.of(
                        new S2C.NukeDebris.Piece(new BlockPos(-100, 70, 2000), Blocks.STONE.defaultBlockState()),
                        new S2C.NukeDebris.Piece(new BlockPos(1, -60, -1), Blocks.OAK_PLANKS.defaultBlockState())), S2C.NukeDebris.OLD_REMOVED),
                        new S2C.NukeDebris(4, List.of(
                        new S2C.NukeDebris.Piece(new BlockPos(-100, 70, 2000), Blocks.STONE.defaultBlockState()),
                        new S2C.NukeDebris.Piece(new BlockPos(1, -60, -1), Blocks.OAK_PLANKS.defaultBlockState())), 731)),
                golden(S2C.FlashBurnt.TYPE, S2C.FlashBurnt.CODEC, new S2C.FlashBurnt(-123_456_789_012L, new int[]{0x00112233, 5}, List.of(Blocks.DIRT.defaultBlockState(), Blocks.AIR.defaultBlockState()),
                        new byte[]{1, 2, 3}, new int[]{-64, 70}, new FlashMarks(List.of(new FlashMarks.Layer(3, 100, new int[]{0x12345678, -5}, new int[0], new long[0]))))),
                golden(S2C.BurnAhead.TYPE, S2C.BurnAhead.CODEC, new S2C.BurnAhead(7, net.minecraft.world.level.Level.OVERWORLD.location(), new S2C.FlashBurnt(-123_456_789_012L, new int[]{0x00112233, 5},
                        List.of(Blocks.DIRT.defaultBlockState(), Blocks.AIR.defaultBlockState()), new byte[]{1, 2, 3}, new int[]{-64, 70},
                        new FlashMarks(List.of(new FlashMarks.Layer(3, 100, new int[]{0x12345678, -5}, new int[0], new long[0])))))),
                golden(S2C.NukeFlashMarks.TYPE, S2C.NukeFlashMarks.CODEC, new S2C.NukeFlashMarks(-123_456_789_012L, new FlashMarks(List.of(
                        new FlashMarks.Layer(3, 100, new int[]{0x12345678, -5}, new int[0], new long[0]),
                        new FlashMarks.Layer(4, 123_456, new int[0], new int[]{0x0abcdef0},
                                new long[]{1, 2, 3, 4, 5, 6, 7, Long.MIN_VALUE + 8}))))),
                // 1 - release 3.1.0; 2 - wall speeds and time of day of explosions are listed at the end; 3 - list of fires;
                // 4 - list of black rain
                golden(S2C.NukeSync.TYPE, S2C.NukeSync.CODEC,
                        new S2C.NukeSync(List.of(D.withWave(Detonation.OLD_WAVE).withDayTime(Detonation.NO_DAY_TIME),
                                D2.withWave(Detonation.OLD_WAVE).withDayTime(Detonation.NO_DAY_TIME)), List.of(W)),
                        new S2C.NukeSync(List.of(D, D2), List.of(W)),
                        new S2C.NukeSync(List.of(D.withFires(false), D2), List.of(W)),
                        new S2C.NukeSync(List.of(D.withFires(false), D2.withRain(false)), List.of(W)),
                        new S2C.NukeSync(List.of(D.withFires(false), D2.withRain(false)), List.of(W), Map.of(4, A)),
                        new S2C.NukeSync(List.of(D.withFires(false), D2.withRain(false).withBlockFire(false)), List.of(W), Map.of(4, A))),
                golden(S2C.Radiation.TYPE, S2C.Radiation.CODEC, new S2C.Radiation(1.5f, 250f, 0.125f, 2)),
                // 1 - without target entities; 2 - their network numbers are listed at the end
                golden(S2C.Flights.TYPE, S2C.Flights.CODEC, new S2C.Flights(List.of(
                        new S2C.Flight(A, 2, 1, 340, P, Q, false, S2C.Flight.TARGET_NAMED, "ZentixUA", false),
                        new S2C.Flight(B, 6, 3, 0, Q, P, true, S2C.Flight.TARGET_AIRCRAFT, "", true))),
                        new S2C.Flights(List.of(
                        new S2C.Flight(A, 2, 1, 340, P, Q, false, S2C.Flight.TARGET_NAMED, "ZentixUA", false),
                        new S2C.Flight(B, 6, 3, 0, Q, P, true, S2C.Flight.TARGET_AIRCRAFT, "", true)), List.of(1234, S2C.Flights.NO_ENTITY))),
                // 1 - without the server's tick; 2 - with it, and whether these are all of them
                golden(S2C.FarFlights.TYPE, S2C.FarFlights.CODEC, new S2C.FarFlights(List.of(
                        new S2C.FarFlight(A, 4, true, true, false, P, new Vec3(0.5, -1.25, 12), 90.5f, -30f, 15.25f, 2, 77, Q)), S2C.FarFlights.NO_TICK, false),
                        new S2C.FarFlights(List.of(
                        new S2C.FarFlight(A, 4, true, true, false, P, new Vec3(0.5, -1.25, 12), 90.5f, -30f, 15.25f, 2, 77, Q)), 123456, true)),
                golden(S2C.MapPlayers.TYPE, S2C.MapPlayers.CODEC, new S2C.MapPlayers(List.of(
                        new S2C.MapPlayer(A, "Player01", -100.5, 2000.25, Sightings.Kind.PLAYER, true, 0),
                        new S2C.MapPlayer(B, "", 7, -8, Sightings.Kind.AIRCRAFT, false, 12)), true)),
                golden(S2C.NuclearReview.TYPE, S2C.NuclearReview.CODEC, new S2C.NuclearReview(A,
                        new C2S.Fire(ua.zentix.incoming.strike.Loadout.DEFAULT.withWeapon(ua.zentix.incoming.strike.WeaponType.NUKE),
                                Optional.of(new C2S.AimHint(C2S.AimHint.POINT, P, 0, Vec3.ZERO)), Optional.empty(),
                                ua.zentix.incoming.strike.Waypoints.NONE, Optional.empty()), P, 20000, 1)),
                golden(S2C.OpenRemote.TYPE, S2C.OpenRemote.CODEC, new S2C.OpenRemote()),
                golden(S2C.ReplayTick.TYPE, S2C.ReplayTick.CODEC, new S2C.ReplayTick(123_456, true, S2C.ReplayTick.SAME), new S2C.ReplayTick(123_456, true, S2C.ReplayTick.CUT)),
                golden(S2C.Intercept.TYPE, S2C.Intercept.CODEC, new S2C.Intercept(P, true, Optional.of(B), 99)),
                golden(S2C.RadarScope.TYPE, S2C.RadarScope.CODEC, new S2C.RadarScope(Q, 2000, 1200, 2, 6, List.of(
                        new S2C.Blip(-150.5f, 300.25f, 45f, 1, S2C.Blip.HOSTILE | S2C.Blip.ENGAGED)))),
                golden(S2C.VoxyChunkRaw.TYPE, S2C.VoxyChunkRaw.CODEC, new S2C.VoxyChunkRaw(new S2C.VoxyChunk(
                        net.minecraft.resources.ResourceLocation.withDefaultNamespace("overworld"), -3, 70000, new byte[]{0, 2, 1, (byte) 0x80, 0x7f}))),
                // too short to deflate smaller: stored, so the sample does not depend on the zlib build (deflated: StreamCodecsTest)
                golden(S2C.VoxyChunk.TYPE, S2C.VoxyChunk.CODEC, new S2C.VoxyChunk(net.minecraft.resources.ResourceLocation.withDefaultNamespace("overworld"), -3, 70000,
                        new byte[]{0, 2, 1, (byte) 0x80, 0x7f})),
                golden(S2C.RuinAhead.TYPE, S2C.RuinAhead.CODEC, new S2C.RuinAhead(new S2C.RuinAhead.Of(300, new Vec3(0.5, 80, -7.25), 64, 123456L), -1, true, net.minecraft.resources.ResourceLocation.withDefaultNamespace("overworld"), -3, 70000,
                        new byte[]{0, 2, 1, (byte) 0x80, 0x7f}, S2C.RuinAhead.Coming.NONE),                        new S2C.RuinAhead(new S2C.RuinAhead.Of(300, new Vec3(0.5, 80, -7.25), 64, 123456L), -1, true, net.minecraft.resources.ResourceLocation.withDefaultNamespace("overworld"), -3, 70000,
                        new byte[]{0, 2, 1, (byte) 0x80, 0x7f}, new S2C.RuinAhead.Coming(29, List.of(0, 5, 70000)))),
                golden(S2C.LodBatchFinished.TYPE, S2C.LodBatchFinished.CODEC, new S2C.LodBatchFinished(300, 32)),
                golden(S2C.FlashDone.TYPE, S2C.FlashDone.CODEC, new S2C.FlashDone(300, true)),
                golden(S2C.ChunksStand.TYPE, S2C.ChunksStand.CODEC, new S2C.ChunksStand(new long[] {net.minecraft.world.level.ChunkPos.asLong(-3, 70000), 0})),
                golden(S2C.ChunksSent.TYPE, S2C.ChunksSent.CODEC, new S2C.ChunksSent(300)),
                golden(S2C.RetinaScars.TYPE, S2C.RetinaScars.CODEC, new S2C.RetinaScars(new RetinaScars(List.of(
                        new RetinaScars.Scar(0.125f, -0.25f, 0.0078125f), new RetinaScars.Scar(-0.5f, 0.375f, 0.015625f)))))
        );
    }

    @TestFactory
    List<DynamicTest> everyFormatDecodes() {
        List<DynamicTest> tests = new ArrayList<>();
        for (Golden<?> g : cases()) {
            for (int n = 1; n <= g.formats.size(); n++) {
                int format = n;
                tests.add(DynamicTest.dynamicTest(g.file(n), () -> check(g, format)));
            }
        }
        return tests;
    }

    private static <T extends CustomPacketPayload> void check(Golden<T> g, int n) throws IOException {
        T expected = g.formats.get(n - 1);
        boolean current = n == g.formats.size();
        byte[] bytes = read(g.file(n));
        if (bytes == null) {
            if (!current) fail("no sample of the previous format " + DIR + g.file(n));
            Path file = SOURCE.resolve(g.file(n));
            assertTrue(Files.isDirectory(SOURCE), "launch not from the mod directory: " + SOURCE.toAbsolutePath());
            Files.writeString(file, hex(encode(g.codec, expected)), StandardCharsets.US_ASCII);
            fail("new format: sample recorded in " + file + " - check and commit");
        }
        ByteBuf buf = Unpooled.wrappedBuffer(bytes);
        T decoded = g.codec.decode(buf);
        assertFalse(buf.isReadable(), "extra bytes after parsing: " + buf.readableBytes());
        assertTrue(same(expected, decoded), "read wrong:\n waited    " + expected + "\n read " + decoded);
        if (current) {
            assertArrayEquals(bytes, encode(g.codec, expected), "the codec writes different bytes than the sample " + g.file(n)
                    + ": added a field to the end of the packet - new format to the end of the list (the sample will write this test), previous"
                    + " samples remain; otherwise - package with new id (replay.md)");
        }
    }

    /** Each package to the client who registers {@link IncomingNetwork} contains samples. */
    @Test
    void everyClientboundPayloadHasGoldenBytes() throws IOException {
        String source = Files.readString(Path.of("src/main/java/ua/zentix/incoming/net/IncomingNetwork.java"));
        Matcher m = Pattern.compile("playToClient\\(\\s*S2C\\.(\\w+)\\.TYPE").matcher(source);
        Set<String> covered = new HashSet<>();
        for (Golden<?> g : cases()) covered.add(g.type.id().toString());
        int registered = 0;
        while (m.find()) {
            registered++;
            String id = typeOf(m.group(1)).id().toString();
            assertTrue(covered.contains(id), "no sample packet bytes " + id);
        }
        assertEquals(registered, source.split("playToClient\\(", -1).length - 1, "package for a client not from S2C - add here");
        assertEquals(registered, cases().size(), "samples of a package that IncomingNetwork does not register");
    }

    private static CustomPacketPayload.Type<?> typeOf(String name) {
        try {
            return (CustomPacketPayload.Type<?>) Class.forName(S2C.class.getName() + "$" + name).getField("TYPE").get(null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("S2C." + name + ".TYPE", e);
        }
    }

    private static <T> byte[] encode(StreamCodec<ByteBuf, T> codec, T value) {
        ByteBuf buf = Unpooled.buffer();
        try {
            codec.encode(buf, value);
            return ByteBufUtil.getBytes(buf);
        } finally {
            buf.release();
        }
    }

    private static byte[] read(String name) throws IOException {
        try (InputStream in = S2CGoldenTest.class.getClassLoader().getResourceAsStream(DIR + name)) {
            if (in == null) return null;
            return ByteBufUtil.decodeHexDump(new String(in.readAllBytes(), StandardCharsets.US_ASCII).replaceAll("\\s+", ""));
        }
    }

    /** Hexadecimal text by 32 bytes per line: in the diff you can see where the format has grown. */
    private static String hex(byte[] bytes) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < bytes.length; i += 32) {
            s.append(ByteBufUtil.hexDump(bytes, i, Math.min(32, bytes.length - i))).append('\n');
        }
        return s.toString();
    }

    /** Equality of package values: records - by fields, arrays and lists - by elements (records with an array equals have links). */
    private static boolean same(Object a, Object b) {
        if (a instanceof List<?> x && b instanceof List<?> y) {
            if (x.size() != y.size()) return false;
            for (int i = 0; i < x.size(); i++) if (!same(x.get(i), y.get(i))) return false;
            return true;
        }
        if (a instanceof Optional<?> x && b instanceof Optional<?> y) {
            return x.isPresent() == y.isPresent() && (x.isEmpty() || same(x.get(), y.get()));
        }
        if (a != null && b != null && a.getClass().isRecord() && a.getClass() == b.getClass()) {
            for (RecordComponent c : a.getClass().getRecordComponents()) {
                try {
                    if (!same(c.getAccessor().invoke(a), c.getAccessor().invoke(b))) return false;
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(c.getName(), e);
                }
            }
            return true;
        }
        return Objects.deepEquals(a, b);
    }
}
