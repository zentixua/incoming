package ua.zentix.lab.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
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
        Scene.paint(e -> {
            if (!burning.isEmpty()) flames(e);
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> burning.values().forEach(b -> {
            long age = Minecraft.getInstance().level.getGameTime() - b.born();
            if (age % 10 == 0 && !Minecraft.getInstance().isPaused()) smoke(b, .5);
        }));
    }

    private static void burst(Vec3 at, double kg, long seed) {
        Scene.add(ua.zentix.matter.source.Cause.STRIKE, MatterSource.of(Emitter.steady(Amounts.heat(kg * 2e6).plus(Amounts.matter(kg * 40, kg * 120, kg * 40, 0)).plus(Amounts.outward(kg * 160)), 0, .1,
                Shape.ball(0, 0, 0, 1.2), Dust.EARTH, .8, seed)), at, at.y, seed).sudden();
        Scene.flash(at, 1.5, 20, .15);
        Scene.shake(.4);
        Scene.sound(SoundEvents.GENERIC_EXPLODE.value(), at, 300, 4, 1, 0);
    }

    /** Smoke of {@code seconds} of the smouldering wood: 15 MJ/kg, 2 % of it leaves as smoke of 4500 m²/kg. */
    private static void smoke(Running.Shown<Example.Smoulder> b, double seconds) {
        double joules = b.state().watts() * seconds;
        Scene.add(ua.zentix.matter.source.Cause.FIRE, MatterSource.of(Emitter.steady(Amounts.heat(joules * .7).plus(Amounts.matter(0, joules / 15e6 * .02 * 4500, 0, 0)), 0, seconds,
                Shape.disc(0, 0, 0, 1, .8), Dust.GREY, .5, b.id())), b.at(), b.at().y, b.id()).piece();
    }

    /** A stand-in for a flame: two crossed blades over each fire, to see its place in the frame. */
    private void flames(RenderLevelStageEvent e) {
        Vec3 eye = e.getCamera().getPosition();
        BufferBuilder to = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (var b : burning.values()) {
            // the event's model view turns with the camera, places are from the eye
            float x = (float) (b.at().x - eye.x), y = (float) (b.at().y - eye.y), z = (float) (b.at().z - eye.z);
            for (int i = 0; i < 2; i++) {
                float dx = i == 0 ? .4f : 0, dz = i == 0 ? 0 : .4f;
                to.addVertex(x - dx, y, z - dz).setColor(1, .75f, .25f, 1).addVertex(x + dx, y, z + dz).setColor(1, .75f, .25f, 1)
                        .addVertex(x + dx * .1f, y + 1.2f, z + dz * .1f).setColor(1, .35f, .05f, 1).addVertex(x - dx * .1f, y + 1.2f, z - dz * .1f).setColor(1, .35f, .05f, 1);
            }
        }
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        BufferUploader.drawWithShader(to.buildOrThrow());
        RenderSystem.enableCull();
    }
}
