package ua.zentix.incoming.client.fx.layer;

import ua.zentix.incoming.client.far.FarBlasts;
import ua.zentix.incoming.client.far.FarFlightView;
import ua.zentix.incoming.client.far.FarRenderer;
import ua.zentix.incoming.client.far.SmokeRibbons;
import ua.zentix.incoming.client.matter.MatterPass;
import ua.zentix.incoming.client.nuclear.NukeLight;
import ua.zentix.incoming.client.render.PlumeRenderer;
import ua.zentix.scene.view.FxViews;
import ua.zentix.scene.view.OpenAir;
import ua.zentix.scene.view.OwnLight;
import ua.zentix.scene.view.SceneDepth;

/** What another view of the world keeps of our layer ({@link FxViews}). */
public final class LayerView implements FxViews.Kept {
    final LayerTimes.ViewState timing = new LayerTimes.ViewState();
    final FarFlightView.ViewState flight = new FarFlightView.ViewState();
    final FarBlasts.ViewState blasts = new FarBlasts.ViewState();
    final SceneDepth.ViewState depth = new SceneDepth.ViewState();
    final NukePass.ViewState nuke = new NukePass.ViewState();
    final RingPass.ViewState rings = new RingPass.ViewState();
    final HalfPass.ViewState half = new HalfPass.ViewState();
    final FxBloom.ViewState bloom = new FxBloom.ViewState();
    final HeatPass.ViewState heat = new HeatPass.ViewState();
    final OpenAir.ViewState air = new OpenAir.ViewState();
    final OwnLight.ViewState flames = new OwnLight.ViewState();
    final Solids.ViewState solids = new Solids.ViewState();
    final FxLayer.ViewState layer = new FxLayer.ViewState();
    final WaterDecal.ViewState water = new WaterDecal.ViewState();
    final FarRenderer.ViewState far = new FarRenderer.ViewState();
    final SmokeRibbons.ViewState puffs = new SmokeRibbons.ViewState();
    final PlumeRenderer.ViewState plumes = new PlumeRenderer.ViewState();
    final NukeLight.ViewState light = new NukeLight.ViewState();
    final MatterPass.ViewState matter = new MatterPass.ViewState();

    @Override
    public void swap() {
        timing.swap(); flight.swap(); blasts.swap();
        depth.swap(); nuke.swap(); rings.swap(); half.swap(); bloom.swap(); heat.swap(); air.swap(); flames.swap(); solids.swap();
        layer.swap(); water.swap(); far.swap(); puffs.swap(); plumes.swap(); light.swap(); matter.swap();
    }

    /** It samples its own light. */
    @Override
    public void entered() { NukeLight.newView(); }

    @Override
    public void close() {
        timing.close();
        depth.close(); nuke.close(); rings.close(); half.close(); bloom.close(); heat.close(); air.close(); flames.close(); solids.close();
        layer.close(); water.close(); matter.close();
    }
}
