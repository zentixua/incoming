package ua.zentix.incoming.client.matter;

import ua.zentix.matter.Matter;
import ua.zentix.matter.MatterSettings;
import ua.zentix.matter.Surroundings;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import org.joml.Vector3f;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.TickTime;
import ua.zentix.incoming.client.far.ClientStrikeClouds;
import ua.zentix.incoming.client.far.Daylight;
import ua.zentix.incoming.client.far.FarView;
import ua.zentix.incoming.client.far.Sight;
import ua.zentix.incoming.client.fx.BlastTime;
import ua.zentix.incoming.client.fx.ClientAir;
import ua.zentix.incoming.client.fx.FireSmoke;
import ua.zentix.incoming.client.fx.layer.OpenAir;
import ua.zentix.incoming.client.nuclear.NukePall;
import ua.zentix.incoming.compat.FlashbackReplay;
import ua.zentix.scene.Scene;

/** What we tell the matter engine: our clock of the air, wind, light and settings, and our ground. */
final class OurSurroundings extends OurLand implements Surroundings {
    /** World wind near the ground over the wind of its height (est.). */
    private static final double WIND = .45;
    private static final boolean DIAG = Boolean.getBoolean("incoming.nukeDiag");

    @Override public double now(float partial) { return TickTime.at(BlastTime.ticks(), partial) / 20; }

    @Override
    public Wind wind(ClientLevel level, double ago) {
        var w = ua.zentix.incoming.util.Wind.at(level.getGameTime() - Math.round(ago * 20));
        return new Wind(w.x() * w.speed() * WIND, w.z() * w.speed() * WIND);
    }

    @Override
    public Sky sky(Matter.Frame f) {
        ClientLevel level = f.level(); float[] sun = new float[3], light = new float[3], sky = new float[3]; NukePall.sun(level, f.eye(), f.partial(), sun);
        Vector3f s = FarView.sky(Minecraft.getInstance().gameRenderer.lightTexture(), level, f.partial(), new Vector3f());
        Daylight.part(sun[1], sun[2], linear(s.x, s.y, s.z), light, sky);
        Sight.Air air = Sight.Air.at(f.eye().y - ClientAir.now().sea(), Sight.range(level.getRainLevel(f.partial()), level.getThunderLevel(f.partial())));
        int[] low = new int[3]; int around = OpenAir.around(level, f.eye(), low); float day = 0; for (int c = 0; c < 3; c++) day += (sky[c] + light[c] * Math.max(sun[1], 0)) / 3;
        return new Sky(new Vector3f(sun[0], sun[1], 0).normalize(), light, sky, linear(MatterPass.far[0], MatterPass.far[1], MatterPass.far[2]),
                new float[]{(float) air.haze(), (float) air.clean(), (float) air.weather(), (float) (1 / Sight.HAZE_HEIGHT)}, near(around, low, day));
    }

    private static @Nullable Near near(int texture, int[] low, float day) {
        return texture == 0 ? null : new Near(texture, low[0], low[1], low[2], OpenAir.SIZE_XZ, OpenAir.SIZE_Y, day);
    }

    private static float[] linear(float... shown) {
        float[] out = new float[3]; for (int c = 0; c < 3; c++) out[c] = (float) Math.pow(Math.max(shown[c], 0), 2.2);
        return out;
    }

    @Override public void lights(Lamps to) { FireSmoke.flames(to::at); Scene.lights(to); }

    @Override
    public MatterSettings settings() {
        return switch (IncomingConfig.CLIENT.effectsQuality.get()) {
            case OFF, LOW -> new MatterSettings(320, 64, .018f, 4);
            case MEDIUM -> new MatterSettings(448, 102, .011f, 7);
            case HIGH -> new MatterSettings(640, 205, .008f, 12);
        };
    }

    @Override public boolean on() { return IncomingConfig.CLIENT.effectsQuality.get() != IncomingConfig.Client.EffectsQuality.OFF; }
    @Override public boolean live() { return !FlashbackReplay.exporting(); }
    @Override public boolean tells() { return DIAG; }
    @Override public boolean waits() { return ClientStrikeClouds.waits(); }

    /** One line for the player. */
    @Override
    public void off(Failure why) {
        MatterGame.reset();
        String line = switch (why) { case NO_GL -> "no_gl"; case STALLED -> "gpu_off"; case BROKEN -> "failed"; };
        Component what = Component.translatable("incoming.matter.what");
        Minecraft.getInstance().gui.getChat().addMessage(Component.translatable("incoming.matter." + line, what).withStyle(ChatFormatting.YELLOW));
    }
}
