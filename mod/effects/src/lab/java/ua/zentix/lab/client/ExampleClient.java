package ua.zentix.lab.client;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import ua.zentix.base.Base;
import ua.zentix.base.api.Running;
import ua.zentix.lab.Example;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;
import ua.zentix.scene.Scene;

/** Shows {@link Example}: smoke, flash, sound and a push, all through {@link Scene}. */
@Mod(value = Base.ID, dist = Dist.CLIENT)
public final class ExampleClient {
    private final Map<Integer, Running.Shown<Example.Smoulder>> burning = new HashMap<>();

    public ExampleClient() {
        Running.watch(Example.SMOULDER, new Running.Watcher<>() {
            @Override
            public void began(Running.Shown<Example.Smoulder> e) {
                burning.put(e.id(), e);
                // a late joiner sees it smoulder, not explode again
                if (Minecraft.getInstance().level.getGameTime() - e.born() < 20) burst(e.at(), e.state().kg(), e.id());
            }

            @Override
            public void ended(Running.Shown<Example.Smoulder> e) {
                burning.remove(e.id());
            }
        });
        Scene.lamps(to -> burning.values().forEach(e -> to.at(e.at().x, e.at().y + .5, e.at().z, .8, 2, .8, .2)));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> burning.values().forEach(b -> {
            long age = Minecraft.getInstance().level.getGameTime() - b.born();
            if (age % 10 == 0 && !Minecraft.getInstance().isPaused()) smoke(b, .5);
        }));
    }

    private static void burst(Vec3 at, double kg, long seed) {
        Scene.add(MatterSource.of(Emitter.steady(Amounts.heat(kg * 2e6).plus(Amounts.matter(kg * 40, kg * 120, kg * 40, 0)).plus(Amounts.outward(kg * 160)), 0, .1,
                Shape.ball(0, 0, 0, 1.2), Dust.EARTH, .8, seed)), at, at.y, seed).sudden();
        Scene.flash(at, 1.5, 20, .15);
        Scene.shake(.4);
        Scene.sound(SoundEvents.GENERIC_EXPLODE.value(), at, 300, 4, 1, 0);
    }

    /** Smoke of {@code seconds} of the smouldering wood: 15 MJ/kg, 2 % of it leaves as smoke of 4500 m²/kg. */
    private static void smoke(Running.Shown<Example.Smoulder> b, double seconds) {
        double joules = b.state().watts() * seconds;
        Scene.add(MatterSource.of(Emitter.steady(Amounts.heat(joules * .7).plus(Amounts.matter(0, joules / 15e6 * .02 * 4500, 0, 0)), 0, seconds,
                Shape.disc(0, 0, 0, 1, .8), Dust.GREY, .5, b.id())), b.at(), b.at().y, b.id());
    }
}
