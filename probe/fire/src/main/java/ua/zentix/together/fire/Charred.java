package ua.zentix.together.fire;

import java.util.*;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.client.resources.model.*;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.*;
import net.neoforged.neoforge.client.model.data.*;
import org.jetbrains.annotations.Nullable;

/**
 * Char and embers on any block of any mod, by the loader's own channel: the model of every block is wrapped, and where {@link Marks} knows
 * the place its faces come out darker, with a skin of char over them. Flames: {@link Flames}. The world's blocks stay what they are.
 */
public final class Charred extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<Marks.Mark> MARK = new ModelProperty<>(); private static final ModelProperty<Long> WHERE = new ModelProperty<>();
    private static final ChunkRenderTypeSet CUTOUT = ChunkRenderTypeSet.of(RenderType.cutoutMipped());
    private static final class Skins { TextureAtlasSprite[] charred = new TextureAtlasSprite[5], ember = new TextureAtlasSprite[3]; }
    private final Skins skins;
    private Charred(BakedModel of, Skins skins) { super(of); this.skins = skins; }

    @EventBusSubscriber(modid = "together", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT) static final class Wrap {
        @SubscribeEvent static void baked(ModelEvent.ModifyBakingResult e) {
            Skins s = new Skins(); java.util.function.BiFunction<String, String, TextureAtlasSprite> get = (ns, n) -> e.getTextureGetter().apply(new Material(TextureAtlas.LOCATION_BLOCKS, ResourceLocation.fromNamespaceAndPath(ns, "block/" + n)));
            for (int i = 1; i < 5; i++) s.charred[i] = get.apply("together", "char_" + i); for (int i = 1; i < 3; i++) s.ember[i] = get.apply("together", "ember_" + i);
            e.getModels().replaceAll((k, m) -> k.variant().equals("inventory") || k.variant().equals("standalone") || m.isCustomRenderer() ? m : new Charred(m, s));
        }
    }
    @Override public ModelData getModelData(BlockAndTintGetter level, BlockPos p, BlockState s, ModelData d) {
        d = super.getModelData(level, p, s, d); var m = Marks.at(p); return m == null ? d : d.derive().with(MARK, m).with(WHERE, p.asLong() * 0x9E3779B97F4A7C15L >>> 32).build();
    }
    @Override public ChunkRenderTypeSet getRenderTypes(BlockState s, RandomSource r, ModelData d) { var t = super.getRenderTypes(s, r, d); return d.get(MARK) == null ? t : ChunkRenderTypeSet.union(t, CUTOUT); }

    @Override public List<BakedQuad> getQuads(@Nullable BlockState s, @Nullable Direction side, RandomSource r, ModelData d, @Nullable RenderType type) {
        var m = d.get(MARK); if (m == null) return super.getQuads(s, side, r, d, type); List<BakedQuad> out = new ArrayList<>(); long seed = d.get(WHERE);
        for (RenderType t : super.getRenderTypes(s, RandomSource.create(seed), d)) for (BakedQuad q : super.getQuads(s, side, r, d, t)) {
            if (t == type || type == null) out.add(dark(q, m.dark()));
            if (type != RenderType.cutoutMipped()) continue;
            if (m.charred() > 0) out.add(skin(q, skins.charred[m.charred()], false)); if (m.ember() > 0 && m.charred() > 1 && (seed + q.getDirection().ordinal() * 5 & 7) < 4) out.add(skin(q, skins.ember[(seed & 8) == 0 ? 1 : m.ember()], true));
        }
        return out;
    }
    /** ints of a vertex: x y z colour u v light normal */
    private static final int N = 8, COLOUR = 3, U = 4, V = 5, LIGHT = 6;
    private static BakedQuad dark(BakedQuad q, float k) {
        int[] v = q.getVertices().clone(); for (int i = 0; i < 4; i++) { int c = v[i * N + COLOUR]; v[i * N + COLOUR] = c & 0xFF000000 | (int) ((c >> 16 & 255) * k) << 16 | (int) ((c >> 8 & 255) * k) << 8 | (int) ((c & 255) * k); }
        return new BakedQuad(v, q.getTintIndex(), q.getDirection(), q.getSprite(), q.isShade(), q.hasAmbientOcclusion());
    }
    /** The same face again with another picture: at the very same depth, so it never flickers. */
    private static BakedQuad skin(BakedQuad q, TextureAtlasSprite to, boolean glows) {
        int[] v = q.getVertices().clone(); var from = q.getSprite();
        for (int i = 0; i < 4; i++) {
            float a = (Float.intBitsToFloat(v[i * N + U]) - from.getU0()) / (from.getU1() - from.getU0()), b = (Float.intBitsToFloat(v[i * N + V]) - from.getV0()) / (from.getV1() - from.getV0());
            v[i * N + U] = Float.floatToRawIntBits(to.getU(a)); v[i * N + V] = Float.floatToRawIntBits(to.getV(b)); v[i * N + COLOUR] = -1; if (glows) v[i * N + LIGHT] = 0xF000F0;
        }
        return new BakedQuad(v, -1, q.getDirection(), to, !glows && q.isShade(), !glows && q.hasAmbientOcclusion());
    }
}
