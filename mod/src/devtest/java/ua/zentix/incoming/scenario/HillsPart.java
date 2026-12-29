package ua.zentix.incoming.scenario;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiDistantGeneratorMode;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiGeneratorPlan;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiWorldGenerationStep;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiWorldGeneratorReturnType;
import com.seibel.distanthorizons.api.interfaces.override.worldGenerator.IDhApiWorldGenerator;
import com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper;
import com.seibel.distanthorizons.api.objects.data.DhApiTerrainDataPoint;
import com.seibel.distanthorizons.api.objects.data.IDhApiFullDataSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import ua.zentix.incoming.Incoming;
import ua.zentix.sandbox.Command;
import ua.zentix.sandbox.Sandbox;
import ua.zentix.sandbox.SandboxPart;

/**
 * {@code hills 0}, {@code wait 60}, {@code hills <chunks>}: land for the far view in Distant Horizons alone ({@code start --beside distanthorizons} or {@code dh}), made by a formula in a minute where the game would need hours: a plain
 * with hills up to 230 m on both sides of the point and behind it, so that a far cloud has hills beside it as far as it is. Seen out to {@code chunks}.
 */
@SandboxPart.Here
final class HillsPart implements SandboxPart {
    @Override public String name() { return "hills"; }
    @Override public Set<String> effects() { return Set.of(); }
    @Override public Set<String> actions() { return Set.of("hills"); }

    @Override
    public void check(Command c) {
        c.need(1, 1); c.number(0);
        if (!ModList.get().isLoaded("distanthorizons")) throw new IllegalArgumentException("hills: needs Distant Horizons (start dh)");
    }

    @Override public String state() { return ModList.get().isLoaded("distanthorizons") ? "hills " + Far.made : ""; }
    @Override public void run(Command c, Sandbox box) { Far.make(box.site(), (int) c.number(0)); }

    /** Classes of Distant Horizons only here. */
    private static final class Far implements IDhApiWorldGenerator {
        private final Vec3 at; private final IDhApiLevelWrapper level; private final int ground;

        Far(Vec3 at, IDhApiLevelWrapper level) { this.at = at; this.level = level; ground = (int) at.y; }

        static void make(Vec3 at, int chunks) {
            var plan = DhApi.Delayed.configs.worldGenerator().GeneratorPlan();
            if (chunks == 0) {
                // it asks for the maker of its land only when it begins to make any
                plan.setValue(EDhApiGeneratorPlan.DISABLED, "hills");
                for (IDhApiLevelWrapper l : DhApi.Delayed.worldProxy.getAllLoadedLevelWrappers()) {
                    var said = DhApi.worldGenOverrides.registerWorldGeneratorOverride(l, new Far(at, l)); if (!said.success) Incoming.LOG.warn("SANDBOX hills: {}", said.message);
                }
                return;
            }
            DhApi.Delayed.configs.multiThreading().threadCount().setValue(Runtime.getRuntime().availableProcessors(), "hills");
            DhApi.Delayed.configs.graphics().chunkRenderDistance().setValue(chunks, "hills"); plan.setValue(EDhApiGeneratorPlan.SURFACE_ONLY, "hills");
        }

        private static volatile int made;

        private double height(double x, double z) {
            double e = x - at.x, s = z - at.z, side = Math.abs(e), up = 0;
            up = Math.max(up, bump(side - 1700, 700) * (.6 + .4 * Math.sin(s / 310 + (e > 0 ? 1 : 0)) * Math.cos(s / 830)));      // both sides, along the way to the point
            up = Math.max(up, bump(s + 2600, 600) * (.55 + .45 * Math.sin(e / 420) * Math.cos(e / 970 + 1)));           // behind it, for an eye in the south ({@code cam <m> <m> 0}), lower
            return 230 * up * (.9 + .1 * Math.sin(e / 47) * Math.sin(s / 59));
        }

        private static double bump(double off, double wide) { return Math.exp(-off * off / (wide * wide)); }

        @Override public byte getLargestDataDetailLevel() { return 12; }
        @Override public byte getSmallestDataDetailLevel() { return 0; }
        @Override public EDhApiWorldGeneratorReturnType getReturnType() { return EDhApiWorldGeneratorReturnType.API_DATA_SOURCES; }
        @Override public boolean runApiValidation() { return false; }
        @Override public void preGeneratorTaskStart() {}
        @Override public void close() {}

        @Override
        public CompletableFuture<Void> generateLod(int chunkX, int chunkZ, int lodX, int lodZ, byte detail, IDhApiFullDataSource into, EDhApiDistantGeneratorMode mode, ExecutorService pool,
                Consumer<IDhApiFullDataSource> result) {
            made++;
                try {
                    var f = DhApi.Delayed.wrapperFactory; var grass = f.getDefaultBlockStateWrapper("minecraft:grass_block", level); var stone = f.getDefaultBlockStateWrapper("minecraft:stone", level);
                    var air = f.getAirBlockStateWrapper(); var biome = f.getBiomeWrapper("minecraft:plains", level); int wide = into.getWidthInDataColumns(), cell = 1 << detail, low = level.getMinHeight(), top = level.getMaxHeight() - low;
                    List<DhApiTerrainDataPoint> column = new ArrayList<>();
                    for (int z = 0; z < wide; z++) for (int x = 0; x < wide; x++) {
                        int h = Math.clamp((int) height(chunkX * 16 + (x + .5) * cell, chunkZ * 16 + (z + .5) * cell) + ground - low, 3, top - 2); column.clear();
                        column.add(DhApiTerrainDataPoint.create((byte) 0, 0, 0, 0, h - 1, stone, biome));
                        column.add(DhApiTerrainDataPoint.create((byte) 0, 0, 15, h - 1, h, grass, biome));
                        column.add(DhApiTerrainDataPoint.create((byte) 0, 0, 15, h, top, air, biome));
                        into.setApiDataPointColumn(x, z, EDhApiWorldGenerationStep.LIGHT, column);
                    }
                    result.accept(into); return CompletableFuture.completedFuture(null);
                } catch (java.io.IOException e) { return CompletableFuture.failedFuture(e); }
        }
    }
}
