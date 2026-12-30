package ua.zentix.fire.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.fire.inside.Seen;
import ua.zentix.fire.law.Looks;

/**
 * Char, soot and embers on any block of any mod, by the loader's own channel: the model of every block is wrapped, and where a place is known to be burnt
 * its faces come out darker, with a skin of char over them. The world's blocks stay what they are: without this mod they are whole again.
 */
final class Charred extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<Integer> LOOKS = new ModelProperty<>();
    private static final ModelProperty<Long> WHERE = new ModelProperty<>();
    private static final ChunkRenderTypeSet CUTOUT = ChunkRenderTypeSet.of(RenderType.cutoutMipped());

    /** One for all blocks: found when the models are baked. */
    private record Skins(TextureAtlasSprite[] charred, TextureAtlasSprite[] ember) {}

    private final Skins skins;

    private Charred(BakedModel of, Skins skins) {
        super(of);
        this.skins = skins;
    }

    static void register(IEventBus bus) {
        bus.addListener((ModelEvent.ModifyBakingResult e) -> {
            Skins s = new Skins(new TextureAtlasSprite[5], new TextureAtlasSprite[3]);
            for (int i = 1; i < 5; i++) s.charred[i] = e.getTextureGetter().apply(new Material(InventoryMenu.BLOCK_ATLAS, Base.id("block/fire_char_" + i)));
            for (int i = 1; i < 3; i++) s.ember[i] = e.getTextureGetter().apply(new Material(InventoryMenu.BLOCK_ATLAS, Base.id("block/fire_ember_" + i)));
            e.getModels().replaceAll((k, m) -> k.variant().equals("inventory") || k.variant().equals("standalone") || m.isCustomRenderer() ? m : new Charred(m, s));
        });
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos p, BlockState s, ModelData d) {
        d = super.getModelData(level, p, s, d);
        var world = Minecraft.getInstance().level;
        int looks = world == null ? 0 : Looks.skin(Seen.looks(world, p, s));
        return looks == 0 ? d : d.derive().with(LOOKS, looks).with(WHERE, p.asLong() * 0x9E3779B97F4A7C15L >>> 32).build();
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState s, RandomSource r, ModelData d) {
        var t = super.getRenderTypes(s, r, d);
        return d.get(LOOKS) == null ? t : ChunkRenderTypeSet.union(t, CUTOUT);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState s, @Nullable Direction side, RandomSource r, ModelData d, @Nullable RenderType type) {
        Integer looks = d.get(LOOKS);
        if (looks == null || s == null) return super.getQuads(s, side, r, d, type);
        List<BakedQuad> out = new ArrayList<>();
        long seed = d.get(WHERE);
        int charred = Math.min(4, Looks.charred(looks)), ember = Math.min(2, Looks.ember(looks));
        float dark = (1 - .8f * charred / 4) * (1 - .55f * Looks.soot(looks) / 3);
        for (RenderType t : super.getRenderTypes(s, RandomSource.create(seed), d)) {
            for (BakedQuad q : super.getQuads(s, side, r, d, t)) {
                if (t == type || type == null) out.add(dark(q, dark));
                if (type != RenderType.cutoutMipped()) continue;
                if (charred > 0) out.add(skin(q, skins.charred[charred], false));
                // embers sit in the cracks of some faces, not on all
                if (ember > 0 && charred > 1 && (seed + q.getDirection().ordinal() * 5 & 7) < 4) out.add(skin(q, skins.ember[(seed & 8) == 0 ? 1 : ember], true));
            }
        }
        return out;
    }

    /** Ints of a vertex: x y z colour u v light normal. */
    private static final int N = 8, COLOUR = 3, U = 4, V = 5, LIGHT = 6;

    private static BakedQuad dark(BakedQuad q, float k) {
        int[] v = q.getVertices().clone();
        for (int i = 0; i < 4; i++) {
            int c = v[i * N + COLOUR];
            v[i * N + COLOUR] = c & 0xFF000000 | (int) ((c >> 16 & 255) * k) << 16 | (int) ((c >> 8 & 255) * k) << 8 | (int) ((c & 255) * k);
        }
        return new BakedQuad(v, q.getTintIndex(), q.getDirection(), q.getSprite(), q.isShade(), q.hasAmbientOcclusion());
    }

    /** The same face again with another picture: at the very same depth, so it never flickers. */
    private static BakedQuad skin(BakedQuad q, TextureAtlasSprite to, boolean glows) {
        int[] v = q.getVertices().clone();
        TextureAtlasSprite from = q.getSprite();
        for (int i = 0; i < 4; i++) {
            float a = (Float.intBitsToFloat(v[i * N + U]) - from.getU0()) / (from.getU1() - from.getU0()), b = (Float.intBitsToFloat(v[i * N + V]) - from.getV0()) / (from.getV1() - from.getV0());
            v[i * N + U] = Float.floatToRawIntBits(to.getU(a));
            v[i * N + V] = Float.floatToRawIntBits(to.getV(b));
            v[i * N + COLOUR] = -1;
            if (glows) v[i * N + LIGHT] = 0xF000F0;
        }
        return new BakedQuad(v, -1, q.getDirection(), to, !glows && q.isShade(), !glows && q.hasAmbientOcclusion());
    }
}
