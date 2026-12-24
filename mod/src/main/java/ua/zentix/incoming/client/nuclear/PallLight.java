package ua.zentix.incoming.client.nuclear;

/**
 * Light and screen. Light is linear (a white horizontal wall under noon sun and sky = 1), while the Minecraft frame uses screen
 * values (textures, lightmap and sky are sRGB, without conversion): {@link #display} and {@link #linear} pass between them. Pure
 * power rather than the piecewise sRGB curve: converting a product equals the product of conversions. The shader's copy is
 * {@code pallDisplay} in {@code pall.glsl} (checked by PallGlslTest). How smoke and dust scatter light is the matter engine's.
 */
public final class PallLight {
    /**
     * Sky light is this fraction of the linear sky color drawn by Minecraft: at noon (sky 0.48, 0.64, 1 on
     * screen), about a fifth of daylight, like clear-sky diffuse light. Sun supplies the rest up to white
     * ({@code NukePall.light}): scattering removes sky blue from its beam; together they make white daylight that lights
     * blocks (top of a white block by day = 1).
     */
    static final double SKY = 0.5;
    /** Screen exponent: screen value v is linear v^γ ({@link #linear}, {@link #display}). */
    static final double GAMMA = 2.2;
    /** Brighter than white moves toward white: fraction of brightness above 1 added to every channel ({@code PALL_CROSS} in {@code pall.glsl}). */
    static final double CROSS = 0.15;

    private PallLight() {}

    /** Screen value → linear ({@code pow(v, 2.2)}). */
    static double linear(double display) {
        return Math.pow(Math.max(display, 0), GAMMA);
    }

    /** Linear → screen value ({@code pallDisplay}). */
    static double display(double linear) {
        return Math.pow(Math.max(linear, 0), 1 / GAMMA);
    }
}
