package ua.zentix.incoming.client.nuclear;

import ua.zentix.incoming.client.matter.MatterGame;
import ua.zentix.incoming.nuclear.model.MushroomModel;

/** What stands where the first detonation is, for {@code MultiplayerScenario}: the shares of its ball and its cloud in the picture, in tenths. */
public final class BurstProbe {
    private BurstProbe() {}

    public static String sky() {
        var all = ClientNuclear.detonations();
        if (all.isEmpty()) return "no burst";
        ClientNuclear.Active a = all.getFirst();
        MushroomModel.Shape s = NukeBall.shape(a, 0);
        return String.format(java.util.Locale.ROOT, "ball %.1f cloud %.1f", s == null ? 0 : NukeBall.left(s.t(), a.d), MatterGame.cloud(a.d.id()));
    }
}
