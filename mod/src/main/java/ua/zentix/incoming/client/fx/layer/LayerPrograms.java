package ua.zentix.incoming.client.fx.layer;

import net.minecraft.client.renderer.ShaderInstance;

import java.util.function.Consumer;

/**
 * The two programs of the layer's quads: {@code tubes} draws any of them, {@code plain} all but smoke tubes ({@link FxQuads#tube}). A card keeps as many registers for every
 * pixel of a program as its dearest branch takes: 117 with the tubes in it, 48 without, and the more a pixel keeps, the fewer are worked on at once.
 */
record LayerPrograms(ShaderInstance tubes, ShaderInstance plain) {
    void each(Consumer<ShaderInstance> to) {
        to.accept(plain);
        if (tubes != plain) to.accept(tubes);
    }
}
