package ua.zentix.incoming.scenario;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.warhead.ContactPath;
import ua.zentix.incoming.warhead.Warheads;

import java.util.Locale;

/**
 * Dev command {@code /incomingtest hit <weapon> <from> <to>}: a weapon's body arriving along from → to strikes the first
 * block on that line exactly as an armed projectile's block contact does ({@code StrikeProjectile.burst}: the fuze path,
 * then the detonation with the punched blocks). Client scenarios use it for aimed before/after frames of house hits,
 * where a guided flight's own approach decides which face it meets.
 */
@Mod(Incoming.MOD_ID)
public final class HitCommand {
    public HitCommand() {
        NeoForge.EVENT_BUS.addListener(HitCommand::register);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, HitCommand::reseed);
    }

    private static void register(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("incomingtest").requires(s -> s.hasPermission(2))
                .then(Commands.literal("hit").then(Commands.argument("weapon", StringArgumentType.word())
                        .then(Commands.argument("from", Vec3Argument.vec3()).then(Commands.argument("to", Vec3Argument.vec3())
                                .executes(ctx -> {
                                    WeaponType w = WeaponType.valueOf(StringArgumentType.getString(ctx, "weapon").toUpperCase(Locale.ROOT));
                                    Vec3 from = Vec3Argument.getVec3(ctx, "from"), to = Vec3Argument.getVec3(ctx, "to");
                                    ServerLevel level = ctx.getSource().getLevel();
                                    BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));
                                    if (hit.getType() != HitResult.Type.BLOCK) return 0;
                                    Vec3 dir = to.subtract(from).normalize(), contact = hit.getLocation();
                                    ContactPath.Burst b = ContactPath.burst(level, w, contact, dir);
                                    Incoming.LOG.info("SCENARIO hit {} contact {} burst {} holed {}", w, contact, b.at(), b.holed().size());
                                    Warheads.detonateHeading(level, w, b.at(), b.holed(), dir);
                                    return 1;
                                })))))
                // bunker-buster bursts at one site (the crater-dust repro): bunkersite takes the executor's column and its ground, bunker
                // drills a one-block bore from the ground there now and bursts depth below it, eye puts the player over the site
                .then(Commands.literal("bunkersite").executes(ctx -> {
                    ServerLevel level = ctx.getSource().getLevel();
                    Vec3 at = ctx.getSource().getPosition();
                    siteX = net.minecraft.util.Mth.floor(at.x);
                    siteZ = net.minecraft.util.Mth.floor(at.z);
                    siteGround = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, siteX, siteZ);
                    Incoming.LOG.info("SCENARIO bunker site {} {} ground {}", siteX, siteZ, siteGround);
                    return 1;
                }))
                .then(Commands.literal("bunker").then(Commands.argument("dx", IntegerArgumentType.integer())
                        .then(Commands.argument("dz", IntegerArgumentType.integer()).then(Commands.argument("depth", IntegerArgumentType.integer(1))
                                .executes(ctx -> {
                                    ServerLevel level = ctx.getSource().getLevel();
                                    int x = siteX + IntegerArgumentType.getInteger(ctx, "dx"), z = siteZ + IntegerArgumentType.getInteger(ctx, "dz");
                                    int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                                    int y = top - IntegerArgumentType.getInteger(ctx, "depth");
                                    for (int b = y; b < top; b++) level.setBlock(new net.minecraft.core.BlockPos(x, b, z), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                                    Vec3 entry = new Vec3(x + 0.5, top, z + 0.5), pos = new Vec3(x + 0.5, y + 0.5, z + 0.5);
                                    Warheads.bunkerEntry(level, entry, 300, null, null);
                                    Warheads.bunker(level, pos, entry, null, null);
                                    Incoming.LOG.info("SCENARIO bunker entry {} burst {}", entry, pos);
                                    return 1;
                                })))))
                .then(Commands.literal("eye").then(Commands.argument("dy", com.mojang.brigadier.arguments.DoubleArgumentType.doubleArg())
                        .then(Commands.argument("yaw", com.mojang.brigadier.arguments.FloatArgumentType.floatArg())
                                .then(Commands.argument("pitch", com.mojang.brigadier.arguments.FloatArgumentType.floatArg()).executes(ctx -> {
                                    var player = ctx.getSource().getPlayerOrException();
                                    double y = siteGround + com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(ctx, "dy");
                                    player.teleportTo(ctx.getSource().getLevel(), siteX + 0.5, y, siteZ + 0.5,
                                            com.mojang.brigadier.arguments.FloatArgumentType.getFloat(ctx, "yaw"),
                                            com.mojang.brigadier.arguments.FloatArgumentType.getFloat(ctx, "pitch"));
                                    return 1;
                                })))))
                // One air in every run: the mod's wind is a function of game time (Wind.at), which /time leaves alone
                .then(Commands.literal("gametime").then(Commands.argument("ticks", com.mojang.brigadier.arguments.LongArgumentType.longArg(0))
                        .executes(ctx -> {
                            var server = ctx.getSource().getServer();
                            var world = server.overworld();
                            ((net.minecraft.world.level.storage.ServerLevelData) world.getLevelData())
                                    .setGameTime(com.mojang.brigadier.arguments.LongArgumentType.getLong(ctx, "ticks"));
                            server.getPlayerList().broadcastAll(new net.minecraft.network.protocol.game.ClientboundSetTimePacket(
                                    world.getGameTime(), world.getDayTime(),
                                    world.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DAYLIGHT)));
                            return 1;
                        })))
                // One launch in every run: a strike's random draws (guidance miss: StrikeService.launch; a salvo's yaw before it) come
                // from the world's random, in the order's command for a launch that goes at once, in the salvo's tick
                // (StrikeWorld.onLevelTick) for one waiting for its site. Seeded before the command and before salvos tick for the
                // next ticks, a replayed strike lands on the same block in every tree
                .then(Commands.literal("seed").then(Commands.argument("seed", com.mojang.brigadier.arguments.LongArgumentType.longArg())
                        .then(Commands.argument("ticks", IntegerArgumentType.integer(0)).then(Commands.argument("command", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    ServerLevel level = ctx.getSource().getLevel();
                                    seed = com.mojang.brigadier.arguments.LongArgumentType.getLong(ctx, "seed");
                                    seedTicks = IntegerArgumentType.getInteger(ctx, "ticks");
                                    Incoming.LOG.info("SCENARIO world random seeded {} for {} ticks", seed, seedTicks);
                                    level.random.setSeed(seed);
                                    ctx.getSource().getServer().getCommands().performPrefixedCommand(ctx.getSource(),
                                            StringArgumentType.getString(ctx, "command"));
                                    return 1;
                                }))))));
    }

    private static void reseed(net.neoforged.neoforge.event.tick.LevelTickEvent.Post e) {
        if (seedTicks <= 0 || !(e.getLevel() instanceof ServerLevel level) || level.dimension() != net.minecraft.world.level.Level.OVERWORLD) return;
        seedTicks--;
        level.random.setSeed(seed);
    }

    private static long seed;
    private static int seedTicks;

    private static int siteX, siteZ, siteGround;
}
