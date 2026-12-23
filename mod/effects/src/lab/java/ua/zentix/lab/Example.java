package ua.zentix.lab;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ua.zentix.base.Base;
import ua.zentix.base.api.*;

/**
 * How another mod uses the base, with nothing but {@code ua.zentix.base.api}: a small charge knocks boards out, what burns goes on smouldering, and
 * clients show it, late joiners too. A toy: real laws are the parts'.
 */
@Mod(Base.ID)
public final class Example {
    static final ResourceLocation ORIGIN = Base.id("example");

    /** All a client needs: how strong it was and how hot it is now. */
    public record Smoulder(float kg, float watts) {}

    public static final Running.Type<Smoulder> SMOULDER = Running.type(Base.id("example_smoulder"),
            StreamCodec.composite(ByteBufCodecs.FLOAT, Smoulder::kg, ByteBufCodecs.FLOAT, Smoulder::watts, Smoulder::new));

    /** Heat the wiring below received: a real mod hands it to its fire. */
    static final List<Heat> HEAT = new ArrayList<>();
    private static final List<Running.Event<Smoulder>> BURNING = new ArrayList<>();

    public Example(IEventBus bus) {
        Consequences.register(ORIGIN, new Consequences() {
            @Override
            public void heat(ServerLevel level, Heat heat, Cause cause) {
                HEAT.add(heat);
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            // a state is news for everyone near: once a second, not every tick
            if (e.getServer().getTickCount() % 20 == 0) cool();
        });
    }

    /** @return blocks broken */
    static int pop(ServerLevel level, Vec3 at, double kg) {
        Cause cause = Cause.of(ORIGIN, null, null, WorldRules.ALL);
        BlockPos middle = BlockPos.containing(at);
        BlockWindow.Shot shot = BlockWindow.shot(level, new BoundingBox(middle).inflatedBy(4));

        // the law: a pure function of the window. Asked on this thread here; WorkBudget.background takes it as well
        var gone = new LongOpenHashSet();
        double fuel = 0;
        for (BlockPos p : BlockPos.betweenClosed(middle.offset(-4, -4, -4), middle.offset(4, 4, 4))) {
            BlockFacts f = shot.facts(p.getX(), p.getY(), p.getZ());
            if (f.material() != Material.BOARDS || Shock.reflected(Shock.peak(at.distanceTo(p.getCenter()), kg)) < 40_000) continue;
            gone.add(p.asLong());
            fuel += f.fuel();
        }

        // heat first: what burns must still be there to take it
        Consequences.of(cause).heat(level, new Heat.Pulse(at, kg * 4e6 / 3, .2, 6), cause);

        var changes = new BlockWriter.Portion();
        gone.forEach(l -> {
            BlockPos p = BlockPos.of(l);
            if (shot.current(level, p.getX(), p.getY(), p.getZ())) changes.add(p, shot.at(p.getX(), p.getY(), p.getZ()), Blocks.AIR.defaultBlockState());
        });
        int broken = BlockWriter.of(level, cause).set(changes).size();
        BURNING.add(Running.start(level, SMOULDER, cause, at, 200, new Smoulder((float) kg, (float) Math.min(2e6, fuel * 4000))));
        return broken;
    }

    private static void cool() {
        BURNING.removeIf(e -> {
            Smoulder s = e.state();
            if (s.watts > 1e4) e.state(new Smoulder(s.kg, s.watts * .96f));
            else e.end();
            return !e.live();
        });
    }
}
