package ua.zentix.incoming.scenario;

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
import ua.zentix.incoming.strike.Article;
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
                                    Article a = w.spec().striker().article();
                                    ContactPath.Burst b = ContactPath.burst(level, a, w.spec().fuze(), contact, dir, a.impact().speed());
                                    Incoming.LOG.info("SCENARIO hit {} contact {} burst {} holed {}", w, contact, b.at(), b.holed().size());
                                    Warheads.detonate(level, w, b.at(), null, null, null, b.holed());
                                    return 1;
                                }))))));
    }
}
