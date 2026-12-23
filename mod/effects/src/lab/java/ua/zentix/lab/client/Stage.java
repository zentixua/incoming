package ua.zentix.lab.client;

import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.flat.FlatLayerInfo;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import ua.zentix.base.Base;
import ua.zentix.lab.LabScene;

/**
 * Plays a {@link LabScene} in a flat world without anyone at the keyboard and leaves pictures: {@code tools/parts_shots.sh <scene> <seconds,…>}. Off without
 * {@code -Dzentix.lab.scene}.
 */
@Mod(value = Base.ID, dist = Dist.CLIENT)
public final class Stage {
    /** Ground of the flat world: first air. */
    private static final BlockPos O = new BlockPos(0, -60, 0);

    private final LabScene scene;
    private final String[] shots = System.getProperty("zentix.lab.shots", "1,4").split(",");
    private boolean opened;
    private int ticks, began = -1, taken;

    public Stage() {
        String name = System.getProperty("zentix.lab.scene", "");
        scene = name.isBlank() ? null : LabScene.ALL.get(name);
        if (scene == null) {
            if (!name.isBlank()) throw new IllegalArgumentException("no lab scene " + name + "; there are " + LabScene.ALL.keySet());
            return;
        }
        NeoForge.EVENT_BUS.addListener(this::open);
        NeoForge.EVENT_BUS.addListener(this::tick);
    }

    private void open(ScreenEvent.Init.Post e) {
        if (opened || !(e.getScreen() instanceof TitleScreen)) return;
        opened = true;
        String name = "lab_" + System.currentTimeMillis();
        var rules = new GameRules();
        for (var r : List.of(GameRules.RULE_DAYLIGHT, GameRules.RULE_WEATHER_CYCLE, GameRules.RULE_DOMOBSPAWNING)) rules.getRule(r).set(false, null);
        Minecraft.getInstance().createWorldOpenFlows().createFreshLevel(name, new LevelSettings(name, GameType.SPECTATOR, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT),
                new WorldOptions(1, false, false), access -> {
                    var biomes = access.lookupOrThrow(Registries.BIOME);
                    var flat = FlatLevelGeneratorSettings.getDefault(biomes, access.lookupOrThrow(Registries.STRUCTURE_SET), access.lookupOrThrow(Registries.PLACED_FEATURE))
                            .withBiomeAndLayers(List.of(new FlatLayerInfo(1, Blocks.BEDROCK), new FlatLayerInfo(2, Blocks.DIRT), new FlatLayerInfo(1, Blocks.GRASS_BLOCK)), Optional.empty(), biomes.getOrThrow(Biomes.PLAINS));
                    return WorldPresets.createNormalWorldDimensions(access).replaceOverworldGenerator(access, new FlatLevelSource(flat));
                }, e.getScreen());
    }

    private void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null) return;
        ServerLevel world = mc.getSingleplayerServer().overworld();
        ticks++;
        if (ticks == 1) {
            mc.options.hideGui = true;
            mc.getSingleplayerServer().execute(() -> {
                world.setDayTime(Long.getLong("zentix.lab.day", 10_200));
                scene.build(world, O);
            });
        }
        look(mc);
        if (began < 0 && ticks > 60 && mc.levelRenderer.hasRenderedAllSections()) {
            began = ticks;
            mc.getSingleplayerServer().execute(() -> scene.start(world, O));
        }
        if (began < 0 || ticks - began < Double.parseDouble(shots[taken]) * 20) return;
        try (var picture = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            File out = new File(String.format(Locale.ROOT, "shots/%s-%05.1f.png", System.getProperty("zentix.lab.scene"), Double.parseDouble(shots[taken])));
            out.getParentFile().mkdirs();
            picture.writeToFile(out);
            System.out.println("LAB shot " + out.getAbsolutePath());
        } catch (java.io.IOException x) {
            throw new java.io.UncheckedIOException(x);
        }
        if (++taken == shots.length) {
            System.out.println("LAB done");
            taken = 0;
            began = Integer.MAX_VALUE;
            Util.ioPool().execute(() -> Runtime.getRuntime().halt(0));
        }
    }

    private void look(Minecraft mc) {
        Vec3 from = scene.eye().add(Vec3.atLowerCornerOf(O)), to = scene.target().add(Vec3.atLowerCornerOf(O)), d = to.subtract(from);
        mc.player.moveTo(from.x, from.y - mc.player.getEyeHeight(), from.z, (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90, (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
        mc.player.setOldPosAndRot();
        mc.player.setDeltaMovement(Vec3.ZERO);
    }
}
