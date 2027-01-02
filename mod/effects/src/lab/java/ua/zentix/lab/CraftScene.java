package ua.zentix.lab;

import dev.ryanhcode.sable.companion.SubLevelAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ua.zentix.base.api.Craft;
import ua.zentix.blast.api.Detonation;

/**
 * A hull of planks with a deck, and a charge in it or by it: on the ground, in the air, in a hall. Beside Sable ({@code tools/craft_films.sh}); without it only its blocks stand there.
 *
 * @param kg     the charge, {@code in} the hull's frame from its least corner
 * @param high   over the ground, {@code turned} degrees, {@code speed} m/s at the burst
 */
record CraftScene(double kg, Vec3 in, double high, double turned, Vec3 speed, boolean hall) implements LabScene {
    static final CraftScene INSIDE = new CraftScene(1, new Vec3(5.5, 2.5, 3.5), 9, 25, new Vec3(8, 3, 0), false);
    static final CraftScene STRUCK = new CraftScene(40, new Vec3(6.5, 3.5, -.1), 9, 15, new Vec3(8, 3, 0), false);
    static final CraftScene BESIDE = new CraftScene(40, new Vec3(5.5, -3, 3.5), 11, 15, new Vec3(0, 5, 0), false);
    static final CraftScene HALL = new CraftScene(2, new Vec3(5.5, 2.5, 3.5), 4, 30, Vec3.ZERO, true);

    private BlockPos ship(BlockPos at) {
        return at.offset(hall ? 4 : -6, 30, hall ? 5 : -4);
    }

    @Override
    public void build(ServerLevel level, BlockPos at) {
        if (hall) {
            CraftGameTests.fill(level, at, at.offset(20, 14, 17), Blocks.SPRUCE_PLANKS);
            CraftGameTests.fill(level, at.offset(1, 0, 1), at.offset(19, 13, 16), Blocks.AIR);
            CraftGameTests.fill(level, at.offset(3, 0, 0), at.offset(17, 9, 0), Blocks.AIR);
        }
        CraftGameTests.ship(level, ship(at));
    }

    @Override
    public void start(ServerLevel level, BlockPos at) {
        if (!ModList.get().isLoaded("sable")) return;
        BlockPos c = ship(at);
        var server = level.getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(level), "sable assemble area %d %d %d %d %d %d".formatted(c.getX(), c.getY(), c.getZ(), c.getX() + 12, c.getY() + 7, c.getZ() + 7));
        int[] tick = {0};
        IEventBus bus = NeoForge.EVENT_BUS;
        bus.register(new Object() {
            @net.neoforged.bus.api.SubscribeEvent
            public void tick(ServerTickEvent.Post e) {
                tick[0]++;
                var near = Craft.near(level, tick[0] < 4 ? Vec3.atCenterOf(c.offset(6, 4, 4)) : Vec3.atCenterOf(at).add(0, high, 0), 20);
                if (near.isEmpty()) {
                    if (tick[0] > 60) bus.unregister(this);
                    return;
                }
                SubLevelAccess s = near.getFirst();
                // ten ticks of flight before it, so that it is seen to fly; it is where it should be when the charge comes
                if (tick[0] == 3) CraftGameTests.Body.set(s, Vec3.atCenterOf(at).add(hall ? 10 : 0, high, hall ? 8.5 : 0).subtract(speed.scale(.5)), turned, speed);
                if (tick[0] < 13) return;
                var b = Craft.plotBox(s);
                Detonation.of(Craft.toWorld(level, new Vec3(b.minX() + in.x, b.minY() + in.y, b.minZ() + in.z)), kg, House.cause()).go(level);
                bus.unregister(this);
            }
        });
    }

    @Override
    public Vec3 eye() {
        return hall ? new Vec3(10, 6, -17) : new Vec3(3, 7, -24);
    }

    @Override
    public Vec3 target() {
        return hall ? new Vec3(10, 5, 8) : new Vec3(3, high * .75, 0);
    }

    @Override
    public double lasts() {
        return 6;
    }
}
