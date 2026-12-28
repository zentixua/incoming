package ua.zentix.incoming.gametest;

import com.mojang.authlib.GameProfile;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Consequences;
import ua.zentix.base.api.WorldRules;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.api.ClaimQuery;
import ua.zentix.incoming.claim.Claims;
import ua.zentix.incoming.claim.NuclearClaims;
import ua.zentix.incoming.entity.BunkerBusterEntity;
import ua.zentix.incoming.entity.DebrisEntity;
import ua.zentix.incoming.entity.WreckPart;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.NuclearStrikes;
import ua.zentix.incoming.nuclear.NuclearWarhead;
import ua.zentix.incoming.registry.ModDamageTypes;
import ua.zentix.incoming.registry.ModEntities;
import ua.zentix.incoming.strike.RoundRef;
import ua.zentix.incoming.strike.StrikeRules;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.warhead.Warheads;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Claim protection with FTB Chunks itself instead of a stand-in: claims are made and their settings changed by its own
 * commands, a strike of every weapon goes off on both sides of a claim's edge. Only with the mod beside ours, else there is
 * no such test: {@code ./gradlew runGameTestServer -PwithFtbChunks '-PgametestOnly=ftb_.*'}. FTB Chunks filters {@code
 * Detonate} by the claim's {@code allow_explosions}, whoever the explosion belongs to; one without a source entity only under
 * {@code protect_unknown_explosions}.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FtbChunksGameTests {
    private FtbChunksGameTests() {}

    private enum Owner { NOBODY, MEMBER, STRANGER }

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> out = new ArrayList<>();
        if (!ModList.get().isLoaded("ftbchunks")) return out;
        for (WeaponType weapon : WeaponType.menu()) {
            if (weapon == WeaponType.NUKE) continue;
            for (Owner owner : Owner.values()) add(out, weapon.getSerializedName() + "_" + owner.name().toLowerCase(Locale.ROOT), h -> strike(h, weapon, owner, Mode.FORBIDDEN));
        }
        add(out, "allowed", h -> strike(h, WeaponType.MISSILE, Owner.STRANGER, Mode.ALLOWED));
        add(out, "unknown", h -> strike(h, WeaponType.MISSILE, Owner.STRANGER, Mode.UNKNOWN_PASS));
        add(out, "actor", FtbChunksGameTests::whoAsksChangesNothing);
        add(out, "wreck", FtbChunksGameTests::theClaimsOwnPlayerClearsAWreck);
        add(out, "nuke", h -> nuke(h, true));
        add(out, "nuke_unknown", h -> nuke(h, false));
        return out;
    }

    private static void add(List<TestFunction> out, String name, Consumer<GameTestHelper> test) {
        out.add(new TestFunction("ftb_" + name, "ftbchunks." + name, "incoming:range", Rotation.NONE, 20000, 0, true, true, 1, 1, true, test));
    }

    /** What the claim and FTB Chunks' config say. */
    private enum Mode {
        /** Defaults: explosions damage nothing in a claim. */
        FORBIDDEN,
        /** The claim's team lets explosions in. */
        ALLOWED,
        /** Explosions without a source pass, the claim still forbids the others: a strike always names its projectile. */
        UNKNOWN_PASS
    }

    /**
     * One hit two blocks inside the claim and one three blocks outside it, over glass, planks, wool, hay, grass, stone bricks
     * and a plank shed across the edge: nothing changes in the claim that forbids it, the ground beside it does.
     */
    private static void strike(GameTestHelper h, WeaponType weapon, Owner who, Mode mode) {
        ServerLevel level = h.getLevel();
        int edge = ClaimGameTests.edge(h);
        LongOpenHashSet claimed = ClaimGameTests.claimWest(h, edge);
        ClaimGameTests.arena(h, edge);
        Ftb ftb = new Ftb(h);
        claimed.forEach(ftb::claim);
        if (mode == Mode.ALLOWED) ftb.allowExplosions();
        if (mode == Mode.UNKNOWN_PASS) ftb.protectUnknown(false);
        Map<BlockPos, BlockState> was = RuleGameTests.snapshot(h);
        UUID owner = switch (who) {
            case NOBODY -> null;
            case MEMBER -> ftb.member;
            case STRANGER -> ftb.stranger;
        };
        List<Entity> bombs = new ArrayList<>();
        hit(h, weapon, new BlockPos(edge - 2, 12, 20), owner, bombs);
        hit(h, weapon, new BlockPos(edge + 3, 12, 40), owner, bombs);
        long start = level.getGameTime();
        h.startSequence().thenWaitUntil(() -> {
            h.assertTrue(level.getGameTime() > start + 2 && bombs.stream().allMatch(Entity::isRemoved) && StrikeWorld.get(level).idle(), "strikes still running");
            h.assertTrue(level.getEntitiesOfClass(DebrisEntity.class, RuleGameTests.overPlatform(h), d -> !d.lying()).isEmpty(), "debris still falling");
        }).thenExecute(() -> {
            int outside = 0;
            List<String> inside = new ArrayList<>();
            for (var e : was.entrySet()) {
                BlockState now = h.getBlockState(e.getKey());
                if (now.equals(e.getValue())) continue;
                BlockPos at = h.absolutePos(e.getKey());
                if (claimed.contains(ChunkPos.asLong(at.getX() >> 4, at.getZ() >> 4))) inside.add(e.getKey().toShortString() + " " + e.getValue() + " -> " + now);
                else outside++;
            }
            Incoming.LOG.info("FTBCLAIM {} | owner {} | {} | inside {} | outside {}", weapon.getSerializedName(), who, mode, inside.size(), outside);
            if (mode == Mode.ALLOWED) h.assertTrue(inside.size() > 5, "only " + inside.size() + " blocks changed in a claim that allows explosions");
            else h.assertTrue(inside.isEmpty(), inside.size() + " blocks changed in the claim, first " + inside.subList(0, Math.min(8, inside.size())));
            h.assertTrue(outside > 5, "only " + outside + " blocks changed beside the claim");
        }).thenSucceed();
    }

    private static void hit(GameTestHelper h, WeaponType weapon, BlockPos at, @Nullable UUID owner, List<Entity> bombs) {
        ServerLevel level = h.getLevel();
        Vec3 surface = Vec3.atBottomCenterOf(h.absolutePos(at));
        RoundRef round = RoundRef.of(UUID.randomUUID(), 0, "ftb");
        if (weapon == WeaponType.BUNKER) {
            // dropped as an entity: its bore asks too
            BunkerBusterEntity bomb = ModEntities.BUNKER_BUSTER.get().create(level);
            bomb.drop(surface.add(0, 26, 0), new Vec3(0, -4, 0), surface, null, owner);
            bomb.attachRound(round);
            level.addFreshEntity(bomb);
            bombs.add(bomb);
            return;
        }
        Entity body = switch (weapon) {
            case DRONE -> ModEntities.DRONE.get().create(level);
            case SHAHED_238 -> ModEntities.SHAHED_238.get().create(level);
            case MISSILE -> ModEntities.CRUISE_MISSILE.get().create(level);
            case KH_101 -> ModEntities.KH_101.get().create(level);
            case ROCKET -> ModEntities.ROCKET.get().create(level);
            default -> ModEntities.LOITER.get().create(level);
        };
        body.setDeltaMovement(0, -1, 0);
        Warheads.detonate(level, weapon, surface, body, owner, round);
    }

    /**
     * FTB Chunks answers an explosion by the claim alone: a question in the name of the claim's player, a stranger or another
     * mod's fake player is refused alike, also with fake players let into claims.
     */
    private static void whoAsksChangesNothing(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos at = h.absolutePos(new BlockPos(32, 11, 32));
        Ftb ftb = new Ftb(h);
        Entity fake = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "ftb_fake"));
        List<Entity> all = List.of(ftb.memberHere, ftb.strangerHere, fake);
        for (Entity e : all) h.assertTrue(allows(level, e, at), "unclaimed ground is refused to " + e.getScoreboardName());
        ftb.claim(ChunkPos.asLong(at.getX() >> 4, at.getZ() >> 4));
        for (Entity e : all) h.assertFalse(allows(level, e, at), "a claim let the explosion of " + e.getScoreboardName() + " in");
        h.assertFalse(allows(level, null, at), "a claim let an explosion of unknown source in");
        ftb.allowFakePlayers();
        h.assertFalse(allows(level, fake, at), "fake players let in to interact also blew up blocks");
        ftb.protectUnknown(false);
        h.assertTrue(allows(level, null, at), "protect_unknown_explosions = false is not followed");
        for (Entity e : all) h.assertFalse(allows(level, e, at), "protect_unknown_explosions = false let a known source in");
        h.succeed();
    }

    private static boolean allows(ServerLevel level, @Nullable Entity by, BlockPos at) {
        return Claims.allows(level, new ClaimQuery(level, by, ModDamageTypes.source(level, ModDamageTypes.STRIKE, by, null), Vec3.atCenterOf(at)), at);
    }

    /** A wreck lying in a claim that forbids explosions: a stranger's hand leaves it, the claim's own player clears it away. */
    private static void theClaimsOwnPlayerClearsAWreck(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos floor = h.absolutePos(new BlockPos(32, 15, 32));
        level.setBlock(floor, Blocks.DIRT.defaultBlockState(), 2);
        DebrisEntity wreck = DebrisEntity.wreck(level, floor.above(2).getCenter(), WreckPart.DRONE_PROP, 0, new Vec3(0, -0.2, 0)).under(StrikeRules.ALL, null);
        level.addFreshEntity(wreck);
        StrikeGameTests.afterTest(h, wreck::discard);
        Ftb ftb = new Ftb(h);
        ftb.claim(ChunkPos.asLong(floor.getX() >> 4, floor.getZ() >> 4));
        h.startSequence().thenWaitUntil(() -> h.assertTrue(wreck.lying(), "not landed yet")).thenExecute(() -> {
            ftb.strangerHere.attack(wreck);
            h.assertFalse(wreck.isRemoved(), "a stranger cleared a wreck in the claim");
            ftb.memberHere.attack(wreck);
            h.assertTrue(wreck.isRemoved(), "the claim's own player cannot clear a wreck from their claim");
        }).thenSucceed();
    }

    /**
     * A nuclear detonation over a claimed chunk ({@link ClaimGameTests#claimedChunkKeepsItsBlocksUnderANuke} with the claim of
     * FTB Chunks). It names an ICBM, so its wave stays out with {@code protect_unknown_explosions} off too.
     */
    private static void nuke(GameTestHelper h, boolean protectUnknown) {
        StrikeGameTests.gameSpeed(h);
        ServerLevel level = h.getLevel();
        BlockPos centre = NuclearGameTests.CENTER;
        LevelChunk home = level.getChunkAt(h.absolutePos(centre)), beside = level.getChunkAt(h.absolutePos(centre.east(16)));
        BlockPos glassHome = ClaimGameTests.glassIn(h, home), glassBeside = ClaimGameTests.glassIn(h, beside);
        Map<BlockPos, BlockState> was = ClaimGameTests.chunkBlocks(level, home), wasBeside = ClaimGameTests.chunkBlocks(level, beside);
        Ftb ftb = new Ftb(h);
        ftb.claim(home.getPos().toLong());
        ftb.protectUnknown(protectUnknown);
        StrikeGameTests.afterTest(h, () -> NuclearStrikes.resetForTest(level));
        Detonation d = NuclearWarhead.detonate(level, Vec3.atBottomCenterOf(h.absolutePos(centre)), 1, false, ftb.stranger, 0.1f);
        h.startSequence().thenWaitUntil(() -> {
            h.assertTrue(ClaimGameTests.scarred(level, home, d) && ClaimGameTests.scarred(level, beside, d), "ruins not done yet");
            h.assertTrue(level.getBlockState(glassBeside).isAir(), "the unclaimed chunk kept its glass");
        }).thenExecute(() -> {
            int inside = changed(level, was), outside = changed(level, wasBeside);
            Incoming.LOG.info("FTBCLAIM nuke | owner STRANGER | protect_unknown_explosions {} | inside {} | outside {}", protectUnknown, inside, outside);
            h.assertTrue(NuclearClaims.get(level).denied(d.id(), home.getPos().toLong()), "no stored denial");
            h.assertTrue(inside == 0, inside + " blocks changed in the claimed chunk");
            h.assertTrue(level.getBlockState(glassHome).is(Blocks.GLASS), "the claimed chunk lost its glass");
            // what falls and burns later is asked by the libraries, in the name of the same detonation
            Cause after = new Cause(UUID.randomUUID(), Incoming.id("nuke"), null, null, WorldRules.ALL);
            Explosion asked = Consequences.of(after).question(level, Vec3.atCenterOf(glassHome), null, after);
            h.assertTrue(asked instanceof ClaimQuery q && !Claims.allows(level, q, glassHome), "the fires of the nuke are let into the claim");
        }).thenSucceed();
    }

    static int changed(ServerLevel level, Map<BlockPos, BlockState> was) {
        int n = 0;
        for (var e : was.entrySet()) if (!level.getBlockState(e.getKey()).equals(e.getValue())) n++;
        return n;
    }

    /** For tests that know no claim mod by name ({@link ClaimModsGameTests}). */
    static void claimForTest(GameTestHelper h, LongOpenHashSet chunks) {
        Ftb ftb = new Ftb(h);
        chunks.forEach(ftb::claim);
    }

    /**
     * FTB Chunks for one test: a player with claims, a stranger, and the settings, put back after the test. All by the mod's
     * commands; players and its server config, which have none for a console, by its classes ({@code FTB Teams} is on the class
     * path of the compiler, FTB Chunks is not).
     */
    private static final class Ftb {
        private final GameTestHelper h;
        final UUID member = UUID.randomUUID(), stranger = UUID.randomUUID();
        final ServerPlayer memberHere, strangerHere;
        /** The member's party, by the name the commands take. */
        private final String team;

        Ftb(GameTestHelper h) {
            this.h = h;
            memberHere = player(member, "ftb_member");
            strangerHere = player(stranger, "ftb_stranger");
            Teams.know(member);
            Teams.know(stranger);
            h.getLevel().getServer().getCommands().performPrefixedCommand(memberHere.createCommandSourceStack(), "ftbteams party create base" + member.toString().substring(0, 8));
            team = Teams.name(member);
            // how much a team may claim is counted from its players who have been online
            try {
                Object manager = Class.forName("dev.ftb.mods.ftbchunks.data.ClaimedChunkManagerImpl").getMethod("getInstance").invoke(null);
                Object data = manager.getClass().getMethod("getOrCreateData", ServerPlayer.class).invoke(manager, memberHere);
                data.getClass().getMethod("updateLimits").invoke(data);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("FTB Chunks counts claims in another way now", e);
            }
            StrikeGameTests.afterTest(h, () -> {
                run("ftbchunks admin unclaim_everything");
                protectUnknown(true);
            });
        }

        void claim(long chunk) {
            ServerLevel level = h.getLevel();
            BlockPos in = new BlockPos((ChunkPos.getX(chunk) << 4) + 8, h.absolutePos(BlockPos.ZERO).getY() + 5, (ChunkPos.getZ(chunk) << 4) + 8);
            run("ftbchunks admin claim_as " + team + " 0 " + in.getX() + " " + in.getZ() + " " + level.dimension().location());
            if (Claims.allows(level, new ClaimQuery(level, null, null, Vec3.atCenterOf(in)), in)) throw new IllegalStateException("FTB Chunks did not claim " + in.toShortString());
        }

        void allowExplosions() {
            set("allow_explosions");
        }

        void allowFakePlayers() {
            set("allow_fake_players");
        }

        private void set(String property) {
            run("ftbteams party settings_for " + team + " ftbchunks:" + property + " true");
            if (!Teams.on(member, property)) throw new IllegalStateException("FTB Teams did not set " + property);
        }

        void protectUnknown(boolean on) {
            try {
                Object value = Class.forName("dev.ftb.mods.ftbchunks.FTBChunksWorldConfig").getField("PROTECT_UNKNOWN_EXPLOSIONS").get(null);
                value.getClass().getMethod("set", Object.class).invoke(value, on);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("FTB Chunks has another config now", e);
            }
        }

        /** A real player (FTB Chunks has rules of its own for fake ones), standing on the platform. */
        private ServerPlayer player(UUID id, String name) {
            ServerPlayer p = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), new GameProfile(id, name), ClientInformation.createDefault());
            PermissionGameTests.online(h, p);
            p.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(32, 17, 30))));
            return p;
        }

        private void run(String command) {
            CommandSourceStack console = h.getLevel().getServer().createCommandSourceStack().withLevel(h.getLevel());
            h.getLevel().getServer().getCommands().performPrefixedCommand(console, command);
        }

        /** Loaded only with FTB Teams there. */
        private static final class Teams {
            /** As at a player's first login. */
            static void know(UUID id) {
                dev.ftb.mods.ftbteams.data.TeamManagerImpl.INSTANCE.playerLoggedIn(null, id, "p" + id.toString().substring(0, 8));
            }

            /** Whether the party of {@code player} has this property of FTB Chunks on. */
            static boolean on(UUID player, String property) {
                var team = dev.ftb.mods.ftbteams.data.TeamManagerImpl.INSTANCE.getTeamForPlayerID(player).orElseThrow();
                boolean[] on = {false};
                team.getProperties().forEach((p, v) -> {
                    if (p.getId().getPath().equals(property)) on[0] = Boolean.TRUE.equals(v.getValue());
                });
                return on[0];
            }

            static String name(UUID player) {
                return dev.ftb.mods.ftbteams.data.TeamManagerImpl.INSTANCE.getTeamForPlayerID(player).orElseThrow().getShortName();
            }
        }
    }
}
