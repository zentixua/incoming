package ua.zentix.incoming.client.matter;

import ua.zentix.base.api.CleanAir;
import ua.zentix.base.api.Trace;
import ua.zentix.matter.Matter;
import ua.zentix.matter.MatterSettings;
import ua.zentix.matter.Surroundings;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.TickTime;
import ua.zentix.incoming.client.far.ClientStrikeClouds;
import ua.zentix.incoming.client.fx.BlastTime;
import ua.zentix.incoming.client.fx.FireSmoke;
import ua.zentix.incoming.client.nuclear.ClientNuclear;
import ua.zentix.incoming.client.nuclear.FireStorms;
import ua.zentix.incoming.client.nuclear.NukePall;
import ua.zentix.incoming.compat.FlashbackReplay;
import ua.zentix.scene.Scene;
import ua.zentix.scene.light.WorldLight;

/** What we tell the matter engine: our clock of the air, wind, light and settings, and our ground. */
final class OurSurroundings extends OurLand implements Surroundings {
    private static final boolean DIAG = Boolean.getBoolean("incoming.nukeDiag");

    @Override public double now(float partial) { return TickTime.at(BlastTime.ticks(), partial) / 20; }

    @Override
    public Wind wind(ClientLevel level, double ago) {
        var w = ua.zentix.base.api.Wind.at(level.getGameTime() - Math.round(ago * 20)).low();
        return new Wind(w.x() * w.speed(), w.z() * w.speed(), ClientNuclear.stirred(ago));
    }

    /** The sun as our own sky has it: a detonation's top sees it longer, a flash dims it for the eye. */
    @Override
    public Sky sky(Matter.Frame f) {
        float[] sun = new float[4]; NukePall.sun(f.level(), f.eye(), f.partial(), sun);
        return WorldLight.sky(f, sun[0], sun[1], sun[2], sun[3], MatterPass.far);
    }

    @Override public void lights(Lamps to) { FireSmoke.flames(to::at); FireStorms.lamps(to); Scene.lights(to); }

    @Override
    public MatterSettings settings() {
        return switch (IncomingConfig.CLIENT.effectsQuality.get()) {
            case OFF, LOW -> MatterSettings.LOW;
            case MEDIUM -> MatterSettings.MEDIUM;
            case HIGH -> MatterSettings.HIGH;
        };
    }

    @Override public boolean on() { return IncomingConfig.CLIENT.effectsQuality.get() != IncomingConfig.Client.EffectsQuality.OFF; }
    @Override public boolean live() { return !FlashbackReplay.exporting(); }
    @Override public boolean watched() { return Trace.on(); }
    @Override public void told(String what, double a, double b, String text) { Trace.write("smoke." + what, null, a, b, text); }
    @Override public boolean tells() { return DIAG; }
    @Override public double cleared() { return CleanAir.ago(Minecraft.getInstance().level); }
    @Override public boolean waits() { return ClientStrikeClouds.waits(); }

    /** Why the engine went off; null: it did not. */
    static @Nullable Failure off;

    /** One line for the player. */
    @Override
    public void off(Failure why) {
        off = why;
        MatterGame.reset();
        Minecraft.getInstance().gui.getChat().addMessage(said(why).withStyle(ChatFormatting.YELLOW));
    }

    @Override
    public void back() {
        off = null;
        MatterGame.back();
    }

    static MutableComponent said(Failure why) {
        String line = switch (why) { case NO_GL -> "no_gl"; case STALLED -> "gpu_off"; case RESTS -> "gpu_rests"; case BROKEN -> "failed"; };
        return Component.translatable("incoming.matter." + line, Component.translatable("incoming.matter.what"));
    }
}
