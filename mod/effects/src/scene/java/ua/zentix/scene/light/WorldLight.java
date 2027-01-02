package ua.zentix.scene.light;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import ua.zentix.base.api.Sea;
import ua.zentix.matter.Matter;
import ua.zentix.matter.Surroundings.Near;
import ua.zentix.matter.Surroundings.Sky;
import ua.zentix.scene.view.OpenAir;

/** The game's light as smoke and dust take it: one for every mod that draws them. */
public final class WorldLight {
    private WorldLight() {}

    /** The light of a view.
     *
     * @param sunX    to the sun: its east and up at this hour ({@code -sin}, {@code cos} of the game's angle)
     * @param strength share of the sun's beam that weather leaves; 0: no sun
     * @param eye     share of the day's light the frame shows, linear: under 1 while the eye is dazzled; it takes sun, sky and air alike
     * @param haze    what distance fades to, as shown: the colour of the world's fog
     */
    public static Sky sky(Matter.Frame f, float sunX, float sunY, float strength, float eye, float[] haze) {
        ClientLevel level = f.level(); float[] light = new float[3], sky = new float[3];
        Vector3f s = open(Minecraft.getInstance().gameRenderer.lightTexture(), level, f.partial(), new Vector3f());
        Daylight.part(sunY, strength, linear(s.x, s.y, s.z), light, sky);
        Sight.Air air = Sight.Air.far(f.eye().y - Sea.of(level), Sight.range(level.getRainLevel(f.partial()), level.getThunderLevel(f.partial())));
        float day = 0; for (int c = 0; c < 3; c++) day += (sky[c] + light[c] * Math.max(sunY, 0)) / 3;
        float[] airs = {(float) air.haze(), (float) air.clean(), (float) air.weather(), (float) (1 / Sight.HAZE_HEIGHT), 0};
        float[] far = linear(haze[0], haze[1], haze[2]), round = PackAir.into(level, f.partial(), far, f.fog()[1] > 0, f.eye().y, airs);
        float[] white = round == null ? null : packWhite(level, f.partial(), sunY, strength);
        if (eye < 1) { day *= eye; for (float[] of : new float[][]{light, sky, far, round}) dim(of, eye); }
        return new Sky(new Vector3f(sunX, sunY, 0).normalize(), light, sky, far, round,
                airs, near(level, f.eye(), day), white);
    }

    /**
     * {@link Sky#white} for whatever draws smoke by this light and is no matter of the engine: without it a thin trail stands in our evening beside smoke in the pack's. Thick fog before the eye (water, lava) is the caller's to ask: there is none of it then.
     *
     * @return null: all of its light
     */
    public static float @Nullable [] packWhite(ClientLevel level, float partial, float sunY, float strength) {
        return level.dimensionType().hasSkyLight() ? PackAir.white(level, partial, white(level, partial, sunY, strength)) : null;
    }

    /** What white matter shows by our light of this hour and weather alone: the light of a flash or of a potion is no light of the pack's sky, and measured against that sky it would be taken away again. */
    private static double[] white(ClientLevel level, float partial, float sunY, float strength) {
        float dark = level.getSkyDarken(partial), day = dark * .95f + .05f, gamma = Minecraft.getInstance().options.gamma().get().floatValue(); Vec3 cloud = level.getCloudColor(partial);
        // the light map's own law (LightTexture.updateLightTexture) for an open sky without lamps
        float[] map = new float[3]; for (int c = 0; c < 3; c++) { float x = Mth.clamp(day * Mth.lerp(.35f, c == 2 ? 1 : dark, 1) * .96f + .03f, 0, 1), up = 1 - (1 - x) * (1 - x) * (1 - x) * (1 - x); map[c] = Mth.clamp(Mth.lerp(Math.max(0, gamma), x, up) * .96f + .03f, 0, 1); }
        Vector3f s = open(new Vector3f(map), cloud.x, cloud.y, cloud.z, new Vector3f()); float[] sun = new float[3], sky = new float[3]; Daylight.part(sunY, strength, linear(s.x, s.y, s.z), sun, sky); return Daylight.onWhite(sun, sky);
    }

    /**
     * The game's light at a place, packed. Where the client holds no chunk, open sky: the game answers there with what is left of a chunk that went, often darkness, and a house falling
     * among the far land had black blocks.
     */
    public static int at(ClientLevel level, BlockPos p) {
        return level.getChunkSource().hasChunk(p.getX() >> 4, p.getZ() >> 4) ? LevelRenderer.getLightColor(level, p) : LightTexture.FULL_SKY;
    }

    /** The light of a view with nothing but the game's own sun. */
    public static Sky sky(Matter.Frame f, float[] haze) {
        float angle = f.level().getTimeOfDay(f.partial()) * Mth.TWO_PI, up = Mth.cos(angle);
        return sky(f, -Mth.sin(angle), up, Sight.sunAbove(up, 0) ? weather(f.level(), f.partial()) : 0, 1, haze);
    }

    /** Share of the sun that clouds of rain and thunder leave; 0 where no sun shines. */
    public static float weather(ClientLevel level, float partial) {
        boolean sky = level.dimensionType().hasSkyLight() && !level.dimensionType().hasCeiling();
        return sky ? (1 - .55f * level.getRainLevel(partial)) * (1 - .35f * level.getThunderLevel(partial)) : 0;
    }

    /** World skylight 0.12..1: day 1, night 0.17, night thunderstorm 0.12. */
    public static float ambient(ClientLevel level, float partial) {
        return Mth.clamp(level.getSkyDarken(partial) * 1.1f - .05f, .12f, 1);
    }

    private static @Nullable Near near(ClientLevel level, Vec3 eye, float day) {
        int[] low = new int[3]; int texture = OpenAir.around(level, eye, low);
        return texture == 0 ? null : new Near(texture, low[0], low[1], low[2], OpenAir.SIZE_XZ, OpenAir.SIZE_Y, day, OpenAir.lamps());
    }

    /** Each number of {@code light} (null: none) times {@code by}. */
    private static void dim(float @Nullable [] light, float by) { if (light != null) for (int i = 0; i < light.length; i++) light[i] *= by; }

    private static float[] linear(float... shown) {
        float[] out = new float[3]; for (int c = 0; c < 3; c++) out[c] = (float) Math.pow(Math.max(shown[c], 0), 2.2);
        return out;
    }

    /**
     * Screen skylight on airborne matter under open sky (rgb, as shown). Brightness matches Minecraft light
     * map on open-sky blocks and particles (block 0, sky 15): smoke takes it rather than
     * the sky's darkness, which made white smoke darker at night than nearby moonlit stone despite higher reflectance.
     * Tint matches Minecraft clouds ({@link ClientLevel#getCloudColor}: white matter in sky), not light map:
     * map blues linearly with sky darkness ({@code (s, s, 1)} 35 % toward white); at sunset (time 13000, sun 3.5°
     * below horizon, sky still pink) blue/red ratio is 1.47, nearly night (1.58); clouds blue only after light
     * goes (sunset 1.07, night 1.5). Smoke and clouds are same matter under same light: shader-pack sunset frame
     * has grey clouds (blue/red 1.0–1.1), while light-map trail was dark blue.
     */
    public static Vector3f open(LightTexture light, ClientLevel level, float partial, Vector3f into) {
        Vec3 cloud = level.getCloudColor(partial);
        return open(lightmap(light, into), cloud.x, cloud.y, cloud.z, into);
    }

    /** Open-sky light map (block 0, sky 15), screen rgb. */
    public static Vector3f lightmap(LightTexture light, Vector3f into) {
        int c = light.lightPixels.getPixelRGBA(0, 15);
        return into.set((c & 0xFF) / 255f, (c >> 8 & 0xFF) / 255f, (c >> 16 & 0xFF) / 255f);
    }

    /**
     * Open-sky light on airborne matter: {@code map} light-map brightness with cloud tint (r, g, b), written to into
     * (may be same vector as map). Clouds without light (zero brightness) — map unchanged.
     */
    public static Vector3f open(Vector3f map, double r, double g, double b, Vector3f into) {
        double luma = FarAir.luma(map.x(), map.y(), map.z()), cloud = FarAir.luma(r, g, b);
        if (cloud <= 1e-6) return into.set(map);
        double k = luma / cloud;
        return into.set((float) Math.min(1, r * k), (float) Math.min(1, g * k), (float) Math.min(1, b * k));
    }
}
