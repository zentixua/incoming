package ua.zentix.incoming.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.core.BlockPos;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.nuclear.NuclearStrikes;
import ua.zentix.incoming.strike.Loadout;
import ua.zentix.incoming.strike.Orders;
import ua.zentix.incoming.strike.RoundRef;
import ua.zentix.incoming.strike.ServerActions;
import ua.zentix.incoming.strike.Waypoints;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.target.Target;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

/** Exercise the registered Brigadier tree and its real permission predicates without starting a server. */
class IncomingCommandTest {
    private static final Set<String> WEAPONS = Set.of("drone", "shahed", "shahed_238", "missile", "kh_101", "bunker", "rocket", "grad", "loiter", "lancet");
    private CommandDispatcher<CommandSourceStack> dispatcher;

    @BeforeAll
    static void bootstrap() {
        CommandFixture.bootstrap();
    }

    @BeforeEach
    void register() throws ReflectiveOperationException {
        CommandFixture.loadConfig();
        IncomingConfig.SERVER.designatorForEveryone.set(true);
        IncomingConfig.SERVER.nukeEnabled.set(true);
        IncomingConfig.SERVER.nukeOpsOnly.set(true);
        dispatcher = CommandFixture.dispatcher();
    }

    @AfterEach
    void unloadConfig() {
        CommandFixture.unloadConfig();
    }

    private static CommandSourceStack source(int permission, boolean player) {
        return source(permission, player, null);
    }

    private static CommandSourceStack source(int permission, boolean player, ServerLevel level) {
        return source(permission, player, level, false);
    }

    /** {@code host}: the player owns the single-player world (cheats or not). */
    private static CommandSourceStack source(int permission, boolean player, ServerLevel level, boolean host) {
        Player entity = null;
        if (player) {
            net.minecraft.server.level.ServerPlayer p = mock(net.minecraft.server.level.ServerPlayer.class);
            when(p.hasPermissions(2)).thenReturn(permission >= 2);
            net.minecraft.server.MinecraftServer server = mock(net.minecraft.server.MinecraftServer.class);
            when(server.isSingleplayerOwner(any())).thenReturn(host);
            try {
                var f = net.minecraft.server.level.ServerPlayer.class.getDeclaredField("server");
                f.setAccessible(true);
                f.set(p, server);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            entity = p;
        }
        return new CommandSourceStack(CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, level, permission, "test", Component.literal("test"), null, entity);
    }

    private CommandNode<CommandSourceStack> node(String... path) {
        CommandNode<CommandSourceStack> node = dispatcher.getRoot();
        for (String name : path) {
            node = node.getChild(name);
            assertNotNull(node, String.join(" ", path));
        }
        return node;
    }

    private void parses(String input) {
        var parsed = dispatcher.parse(input, source(2, false));
        assertFalse(parsed.getReader().canRead(), () -> input + ": " + parsed.getExceptions());
        assertNotNull(parsed.getContext().getCommand(), input);
    }

    private static Set<String> children(CommandNode<CommandSourceStack> node) {
        return node.getChildren().stream().map(CommandNode::getName).collect(Collectors.toSet());
    }

    /** A strike call that admits its order with {@code rounds} rounds and hands it to the command ({@code made}, the last argument). */
    private static org.mockito.stubbing.Answer<Boolean> admits(int rounds) {
        return inv -> {
            ua.zentix.incoming.strike.Order o = mock(ua.zentix.incoming.strike.Order.class);
            when(o.admitted()).thenReturn(rounds);
            when(o.id()).thenReturn(new java.util.UUID(0, 1));
            inv.<java.util.function.Consumer<ua.zentix.incoming.strike.Order>>getArgument(inv.getArguments().length - 1).accept(o);
            return true;
        };
    }

    @Test
    void rootAndAllWeaponAliasesHaveExecutableTargets() {
        assertEquals(Set.of("incoming"), children(dispatcher.getRoot()));
        assertEquals(Set.of("help", "menu", "clear", "give", "nuke", "grid", "launcher", "radiation", "rule", "salvo", "status",
                "drone", "shahed", "shahed_238", "missile", "kh_101", "bunker", "rocket", "grad", "loiter", "lancet"), children(node("incoming")));
        assertEquals(WEAPONS, children(node("incoming", "salvo")));
        for (String weapon : WEAPONS) {
            for (String target : List.of("", " at 10 64 20", " at ~ ~", " target")) parses("incoming " + weapon + target);
            for (String target : List.of("", " me", " look", " at 10 64 20", " at ~ ~", " target")) {
                parses("incoming salvo " + weapon + " 2 5" + target);
                parses("incoming salvo " + weapon + " 2 5" + target + " tag wave1");
            }
        }
        for (String command : List.of("help", "menu", "clear", "clear tag wave1", "status", "status tag wave1", "status @a", "give", "give @a",
                "radiation", "radiation clear @a",
                "grid status", "grid node list", "launcher 0 64 0", "launcher 0 64 0 fire", "launcher 0 64 0 clear",
                "launcher 0 64 0 load 1", "launcher 0 64 0 owner none")) parses("incoming " + command);
    }

    @Test
    void aliasesDispatchTheIntendedWeaponAndExactPoint() throws CommandSyntaxException {
        ServerLevel level = mock(ServerLevel.class);
        Vec3 point = new Vec3(10.25, 64.5, 20.75);
        ServerActions.Aim aim = new ServerActions.Aim(new Target.Point(point), point, null);
        Map<String, WeaponType> aliases = Map.of("drone", WeaponType.DRONE, "shahed", WeaponType.DRONE,
                "missile", WeaponType.MISSILE, "bunker", WeaponType.BUNKER, "rocket", WeaponType.ROCKET,
                "grad", WeaponType.ROCKET, "loiter", WeaponType.LOITER, "lancet", WeaponType.LOITER, "shahed_238", WeaponType.SHAHED_238, "kh_101", WeaponType.KH_101);
        for (var alias : aliases.entrySet()) {
            try (var actions = mockStatic(ServerActions.class)) {
                actions.when(() -> ServerActions.dispatch(isNull(), eq(level), eq("test"), eq(0f), eq(alias.getValue()), eq(1), eq(0), eq(aim), eq(Loadout.Nuke.DEFAULT), eq(Waypoints.NONE), isNull(), isNull(), any(), any())).thenAnswer(admits(1));
                assertEquals(1, dispatcher.execute("incoming " + alias.getKey() + " at 10.25 64.5 20.75", source(2, false, level)), alias.getKey());
                actions.verify(() -> ServerActions.dispatch(isNull(), eq(level), eq("test"), eq(0f), eq(alias.getValue()), eq(1), eq(0), eq(aim), eq(Loadout.Nuke.DEFAULT), eq(Waypoints.NONE), isNull(), isNull(), any(), any()));
            }
        }
    }

    @Tag("manual")
    @Test
    void nuclearCommandsShareGroundDefaultAndKeepExplicitAir() throws CommandSyntaxException {
        ServerLevel level = mock(ServerLevel.class);
        Vec3 point = new Vec3(10.25, 64.5, 20.75);
        ServerActions.Aim aim = new ServerActions.Aim(new Target.Point(point), point, null);
        IncomingConfig.SERVER.nukeDefaultYield.set(6);
        for (String suffix : List.of("", " 4", " 4 ground", " 4 air")) {
            int yield = suffix.isEmpty() ? 6 : 4;
            boolean air = suffix.endsWith(" air");
            Loadout.Nuke expected = new Loadout.Nuke(yield, air);
            try (var actions = mockStatic(ServerActions.class); var nuclear = mockStatic(NuclearStrikes.class); var orders = mockStatic(Orders.class)) {
                // admission runs its body here; events and their world queue are outside this test
                orders.when(() -> Orders.admit(any(), any())).thenAnswer(inv -> inv.<Orders.Admission>getArgument(1).run(inv.getArgument(0)));
                actions.when(() -> ServerActions.dispatch(isNull(), eq(level), eq("test"), eq(0f), eq(WeaponType.NUKE), eq(1), eq(0), eq(aim), eq(expected), eq(Waypoints.NONE), isNull(), isNull(), any(), any())).thenAnswer(admits(1));
                assertEquals(1, dispatcher.execute("incoming nuke at 10.25 64.5 20.75" + suffix, source(2, false, level)));
                actions.verify(() -> ServerActions.dispatch(isNull(), eq(level), eq("test"), eq(0f), eq(WeaponType.NUKE), eq(1), eq(0), eq(aim), eq(expected), eq(Waypoints.NONE), isNull(), isNull(), any(), any()));
                nuclear.when(() -> NuclearStrikes.ground(level, point)).thenReturn(point);
                assertEquals(1, dispatcher.execute("incoming nuke now at 10.25 64.5 20.75" + suffix, source(2, false, level)));
                nuclear.verify(() -> NuclearStrikes.detonateNow(eq(level), eq(point), eq((double) yield), eq(air), isNull(), any(RoundRef.class)));
            }
        }
    }

    /**
     * A salvo's tag reaches its order and the command returns the admitted rounds (A2); an over-long tag is refused before
     * anything is ordered.
     */
    @Test
    void salvoTagReachesTheOrderAndTheResultIsTheAdmittedCount() throws CommandSyntaxException {
        ServerLevel level = mock(ServerLevel.class);
        Vec3 point = new Vec3(10.25, 64.5, 20.75);
        ServerActions.Aim aim = new ServerActions.Aim(new Target.Point(point), point, null);
        try (var actions = mockStatic(ServerActions.class)) {
            actions.when(() -> ServerActions.dispatch(isNull(), eq(level), eq("test"), eq(0f), eq(WeaponType.DRONE), eq(12), eq(5), eq(aim), eq(Loadout.Nuke.DEFAULT),
                    eq(Waypoints.NONE), isNull(), eq("wave1"), any(), any())).thenAnswer(admits(12));
            assertEquals(12, dispatcher.execute("incoming salvo drone 12 5 at 10.25 64.5 20.75 tag wave1", source(2, false, level)));
            assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("incoming salvo drone 12 5 at 10.25 64.5 20.75 tag " + "x".repeat(33),
                    source(2, false, level)));
            actions.verify(() -> ServerActions.dispatch(any(), any(), any(), any(Float.class), any(), any(Integer.class), any(Integer.class), any(), any(), any(),
                    any(), any(), any(), any()), org.mockito.Mockito.times(1));
        }
    }

    /** What follows a target is one branch of the tree under all of them: it runs the order of the target and weapon it was read after. */
    @Test
    void whatFollowsATargetReachesThatTargetsOrder() throws CommandSyntaxException {
        ServerLevel level = mock(ServerLevel.class);
        Vec3 point = new Vec3(10.25, 64.5, 20.75);
        var from = new ua.zentix.incoming.strike.LaunchOrigin.Place(new Vec3(30.25, 0, 40.75));
        Waypoints via = new Waypoints(List.of(new Vec3(1.5, 0, 2.5), new Vec3(3.5, 0, 4.5)));
        for (var weapon : Map.of("missile", WeaponType.MISSILE, "lancet", WeaponType.LOITER).entrySet()) {
            for (var target : Map.of("at 10.25 64.5 20.75", point, "me", Vec3.ZERO).entrySet()) {
                try (var actions = mockStatic(ServerActions.class)) {
                    dispatcher.execute("incoming salvo " + weapon.getKey() + " 3 7 " + target.getKey() + " from 30.25 40.75 via 1.5 2.5 3.5 4.5 tag wave1", source(2, false, level));
                    ServerActions.Aim aim = new ServerActions.Aim(new Target.Point(target.getValue()), target.getValue(), null);
                    actions.verify(() -> ServerActions.dispatch(isNull(), eq(level), eq("test"), eq(0f), eq(weapon.getValue()), eq(3), eq(7), eq(aim), eq(Loadout.Nuke.DEFAULT),
                            eq(via), eq(from), eq("wave1"), any(), any()));
                }
            }
        }
    }

    /** The same through a redirect: {@code /execute … run incoming …}, and an alias of another mod that leads straight to a target. */
    @Test
    void whatFollowsATargetReachesItThroughARedirect() throws CommandSyntaxException {
        ServerLevel level = mock(ServerLevel.class);
        dispatcher.register(net.minecraft.commands.Commands.literal("run").redirect(dispatcher.getRoot()));
        dispatcher.register(net.minecraft.commands.Commands.literal("volley").redirect(node("incoming", "salvo", "missile", "count", "spread", "me")));
        for (String command : List.of("run incoming nuke at 10.25 64.5 20.75 50 air prep 10 from 30 40 tag a", "run incoming salvo missile 1 0 me from 30 40 tag a")) {
            try (var actions = mockStatic(ServerActions.class)) {
                dispatcher.execute(command, source(2, false, level));
                actions.verify(() -> ServerActions.dispatch(isNull(), eq(level), any(), any(Float.class), any(), eq(1), eq(0), any(), any(), eq(Waypoints.NONE),
                        eq(new ua.zentix.incoming.strike.LaunchOrigin.Place(new Vec3(30.5, 0, 40.5))), eq("a"), any(), any()));
            }
        }
        // the alias skipped the count: what is missing is told as such
        assertThrows(IllegalArgumentException.class, () -> dispatcher.execute("volley tag a", source(2, false, level)));
    }

    /** The whole tree goes to every player who joins: its repeated branches are the same nodes, sent once (they were 2300, 23 KB of it). */
    @Test
    void repeatedBranchesAreSharedNodes() {
        Set<CommandNode<CommandSourceStack>> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        var next = new java.util.ArrayDeque<>(dispatcher.getRoot().getChildren());
        while (!next.isEmpty()) {
            CommandNode<CommandSourceStack> node = next.poll();
            if (seen.add(node)) next.addAll(node.getChildren());
        }
        assertTrue(seen.size() < 300, seen.size() + " nodes");
    }

    @Test
    void nuclearCommandPassesSelectedSiteToLaunch() throws CommandSyntaxException {
        ServerLevel level = mock(ServerLevel.class);
        Vec3 point = new Vec3(10.25, 64.5, 20.75);
        ServerActions.Aim aim = new ServerActions.Aim(new Target.Point(point), point, null);
        var from = new ua.zentix.incoming.strike.LaunchOrigin.Place(new Vec3(30.25, 0, 40.75));
        Loadout.Nuke nuke = new Loadout.Nuke(3, true);
        try (var actions = mockStatic(ServerActions.class)) {
            actions.when(() -> ServerActions.dispatch(isNull(), eq(level), eq("test"), eq(0f), eq(WeaponType.NUKE), eq(1), eq(0), eq(aim), eq(nuke), eq(Waypoints.NONE), eq(from), isNull(), any(), any())).thenAnswer(admits(1));
            assertEquals(1, dispatcher.execute("incoming nuke at 10.25 64.5 20.75 3 air from 30.25 40.75", source(2, false, level)));
            actions.verify(() -> ServerActions.dispatch(isNull(), eq(level), eq("test"), eq(0f), eq(WeaponType.NUKE), eq(1), eq(0), eq(aim), eq(nuke), eq(Waypoints.NONE), eq(from), isNull(), any(), any()));
        }
    }

    @Test
    void nuclearCommandPassesPreparationToLaunch() throws CommandSyntaxException {
        ServerLevel level = mock(ServerLevel.class);
        Vec3 point = new Vec3(10.25, 64.5, 20.75);
        ServerActions.Aim aim = new ServerActions.Aim(new Target.Point(point), point, null);
        for (boolean air : new boolean[]{true, false}) {
            Loadout.Nuke nuke = new Loadout.Nuke(3, air).withPreparation(90);
            try (var actions = mockStatic(ServerActions.class)) {
                actions.when(() -> ServerActions.dispatch(any(), any(), any(), org.mockito.ArgumentMatchers.anyFloat(), any(), org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt(), any(), any(), any(), any(), any(), any(), any())).thenAnswer(admits(1));
                assertEquals(1, dispatcher.execute("incoming nuke at 10.25 64.5 20.75 3 " + (air ? "air " : "") + "prep 90", source(2, false, level)));
                actions.verify(() -> ServerActions.dispatch(isNull(), eq(level), eq("test"), eq(0f), eq(WeaponType.NUKE), eq(1), eq(0), eq(aim), eq(nuke), eq(Waypoints.NONE), isNull(), isNull(), any(), any()));
            }
        }
        assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("incoming nuke now at 10 64 20 3 prep 90", source(2, false, level)));
    }

    @Test
    void rootAndAdministrativeBranchesRespectPermissionLevels() {
        for (boolean everyone : new boolean[]{false, true}) {
            IncomingConfig.SERVER.designatorForEveryone.set(everyone);
            for (boolean player : new boolean[]{false, true}) {
                for (int permission = 0; permission <= 4; permission++) {
                    CommandSourceStack s = source(permission, player);
                    assertEquals(permission >= 2 || player && everyone, node("incoming").canUse(s));
                    for (String branch : List.of("give", "grid", "launcher", "radiation", "rule")) {
                        assertEquals(permission >= 2, node("incoming", branch).canUse(s), branch);
                    }
                    assertEquals(permission >= 2, node("incoming", "salvo", "missile", "count", "spread", "from").canUse(s));
                }
            }
        }
    }

    @Test
    void nuclearEnablementAndOperatorOnlyRulesApplyToTheActualTree() {
        for (boolean enabled : new boolean[]{false, true}) {
            IncomingConfig.SERVER.nukeEnabled.set(enabled);
            for (boolean opsOnly : new boolean[]{false, true}) {
                IncomingConfig.SERVER.nukeOpsOnly.set(opsOnly);
                for (boolean player : new boolean[]{false, true}) {
                    for (int permission = 0; permission <= 4; permission++) {
                        CommandSourceStack s = source(permission, player);
                        assertEquals(enabled && (permission >= 2 || !opsOnly && player), node("incoming", "nuke").canUse(s));
                        assertEquals(permission >= 2, node("incoming", "nuke", "now").canUse(s));
                    }
                }
            }
        }
        // the world host without cheats launches as an operator does, but detonation without flight stays an operator tool
        IncomingConfig.SERVER.designatorForEveryone.set(true);
        IncomingConfig.SERVER.nukeOpsOnly.set(true);
        assertTrue(node("incoming", "nuke").canUse(source(0, true, null, true)));
        assertFalse(node("incoming", "nuke").canUse(source(0, true, null, false)));
        assertFalse(node("incoming", "nuke", "now").canUse(source(0, true, null, true)));
        IncomingConfig.SERVER.designatorForEveryone.set(false);
        IncomingConfig.SERVER.nukeOpsOnly.set(false);
        IncomingConfig.SERVER.nukeEnabled.set(true);
        assertFalse(node("incoming", "nuke").canUse(source(0, true)));
    }

    @Test
    void routeAndLauncherSyntaxPreservesWeaponCapabilities() {
        for (String weapon : WEAPONS) {
            parses("incoming salvo " + weapon + " 1 0 at 10 20 from 30 40");
        }
        for (String weapon : List.of("drone", "shahed", "shahed_238", "missile", "loiter", "lancet")) {
            parses("incoming salvo " + weapon + " 1 0 at 10 20 from 30 40 via 50 60");
            parses("incoming launcher 0 64 0 mission " + weapon + " 1 0 10 64 20 via 30 40");
        }
        parses("incoming salvo bunker 1 0 at 10 20 from 30 40 via 50 60");
        parses("incoming salvo kh_101 1 0 at 10 20 from 30 40 via 50 60");
        for (String suffix : List.of("", " 1", " 1 air", " 1 ground")) {
            parses("incoming nuke at 10 64 20" + suffix + " from 30 40");
            parses("incoming nuke at 10 64 20" + suffix + " from 30 40 tag wave1");
            parses("incoming nuke now at 10 64 20" + suffix + " tag wave1");
            assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("incoming nuke at 10 64 20" + suffix + " via 30 40", source(2, false)));
        }
        assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("incoming nuke now at 10 64 20 from 30 40", source(2, false)));

        String route = "incoming salvo missile 1 0 me via" + " 10 20".repeat(Waypoints.MAX);
        parses(route);
        assertThrows(CommandSyntaxException.class, () -> dispatcher.execute(route + " 30 40", source(2, false)));
        for (String weapon : List.of("rocket", "grad")) {
            assertEquals(Set.of("me", "look", "at", "target", "from", "tag"), children(node("incoming", "salvo", weapon, "count", "spread")));
        }
        assertEquals(Set.of("drone", "shahed", "shahed_238", "missile", "rocket", "grad", "loiter", "lancet"),
                children(node("incoming", "launcher", "launcher", "mission")));
    }

    @Test
    void invalidArgumentsAndInsufficientPermissionsAreRefusedBeforeExecution() {
        for (String command : List.of("salvo missile 0 0", "salvo missile " + (Loadout.MAX_COUNT + 1) + " 0",
                "salvo missile 1 -1", "salvo missile 1 " + (Loadout.MAX_SPREAD + 1), "nuke 0", "nuke " + (Loadout.Nuke.MAX_YIELD + 1),
                "launcher 0 64 0 load 0", "missile at 10", "salvo nuke 1 0", "unknown")) {
            assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("incoming " + command, source(2, false)), command);
        }
        for (String command : List.of("give", "grid status", "launcher 0 64 0", "radiation", "nuke now at 0 64 0",
                "salvo missile 1 0 me from 0 0", "nuke at 10 64 20 from 30 40")) {
            assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("incoming " + command, source(1, true)), command);
        }
        assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("incoming help", source(1, false)));
        IncomingConfig.SERVER.designatorForEveryone.set(false);
        assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("incoming help", source(1, true)));
    }

    @Test
    void consoleGetsThePlayerOnlyRefusalForLookAndItemCommands() throws CommandSyntaxException {
        for (String command : List.of("menu", "give", "radiation", "radiation clear", "nuke", "nuke now", "drone", "shahed",
                "missile", "bunker", "rocket", "grad", "loiter", "lancet", "salvo missile 1 0 look")) {
            CommandSyntaxException refusal = assertThrows(CommandSyntaxException.class,
                    () -> dispatcher.execute("incoming " + command, source(2, false)), command);
            Component message = (Component) refusal.getRawMessage();
            assertEquals("permissions.requires.player", ((TranslatableContents) message.getContents()).getKey(), command);
        }
        assertEquals(1, dispatcher.execute("incoming help", source(2, false)));
    }

    @Test
    void launcherLookupRefusesUnloadedChunksWithoutReadingOrLoadingThem() {
        ServerLevel level = mock(ServerLevel.class);
        ServerChunkCache chunks = mock(ServerChunkCache.class);
        when(level.getChunkSource()).thenReturn(chunks);
        CommandSourceStack source = source(2, false, level);
        CommandSyntaxException unloaded = assertThrows(CommandSyntaxException.class,
                () -> dispatcher.execute("incoming launcher 0 64 0 fire", source));
        assertEquals("incoming.fixed_launcher.not_loaded", ((TranslatableContents) ((Component) unloaded.getRawMessage()).getContents()).getKey());
        verify(chunks).getChunkNow(0, 0);
        verify(level, never()).getBlockEntity(any(BlockPos.class));

        when(chunks.getChunkNow(0, 0)).thenReturn(mock(LevelChunk.class));
        CommandSyntaxException missing = assertThrows(CommandSyntaxException.class,
                () -> dispatcher.execute("incoming launcher 0 64 0 fire", source));
        assertEquals("incoming.fixed_launcher.none_here", ((TranslatableContents) ((Component) missing.getRawMessage()).getContents()).getKey());
        verify(level).getBlockEntity(new BlockPos(0, 64, 0));
    }
}
