package ua.zentix.incoming.client.fx.layer;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.junit.jupiter.api.Test;
import ua.zentix.scene.view.NoZeros;

import java.lang.reflect.Proxy;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * On the real pictures, so it takes over a second, in CI too: a new picture is where the fault would come back.
 * No block of 8 x 8 texels of the sheet, in any of its copies, is all zero: NVIDIA's 595.84 shows the colour of another clear there, a white rectangle round every fireball ({@link NoZeros}).
 */
class FxAtlasZerosTest {
    private static int empty(int[] sheet, int w) {
        int n = 0, h = sheet.length / w;
        for (int y = 0; y < h; y += NoZeros.BLOCK) for (int x = 0; x < w; x += NoZeros.BLOCK) {
            int any = 0;
            for (int j = y; j < Math.min(y + NoZeros.BLOCK, h); j++) for (int i = x; i < Math.min(x + NoZeros.BLOCK, w); i++) any |= sheet[j * w + i];
            if (any == 0) n++;
        }
        return n;
    }

    @Test
    void theCardGetsNoBlockOfZeros() {
        ResourceManager jar = (ResourceManager) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{ResourceManager.class}, (p, m, a) -> {
            if (!m.getName().equals("getResource")) throw new UnsupportedOperationException(m.getName());
            ResourceLocation at = (ResourceLocation) a[0];
            return Optional.of(new Resource(null, () -> getClass().getResourceAsStream("/assets/" + at.getNamespace() + "/" + at.getPath())));
        });
        int[][] sheets = FxAtlas.sheets(jar), was = new int[sheets.length][];
        for (int l = 0; l < sheets.length; l++) was[l] = sheets[l].clone();
        int plenty = empty(was[0], FxAtlas.WIDTH), all = FxAtlas.WIDTH * FxAtlas.HEIGHT / (NoZeros.BLOCK * NoZeros.BLOCK);
        assertTrue(plenty > all / 4 && plenty < all / 2, "the pictures are there and have plenty: " + plenty + " of " + all);
        FxAtlas.noZeros(sheets);
        for (int l = 0; l < sheets.length; l++) {
            assertEquals(0, empty(sheets[l], FxAtlas.WIDTH >> l), "copy " + l);
            // no texel is changed but an empty one, and that by the least blue there is
            for (int i = 0; i < sheets[l].length; i++) if (sheets[l][i] != was[l][i]) assertEquals(NoZeros.SPECK, sheets[l][i] | was[l][i], "copy " + l + " texel " + i);
        }
    }
}
