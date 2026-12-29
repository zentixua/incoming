package ua.zentix.incoming.client.fx;

import ua.zentix.incoming.client.far.FarFlightView;
import ua.zentix.incoming.client.fx.smoke.SmokeClock;
import ua.zentix.incoming.client.matter.MatterGame;
import ua.zentix.incoming.client.sound.BlastSounds;

/**
 * A jump nobody in this dimension saw (a night everyone slept through, {@code WorldClock#counted}): conventional
 * strikes age by it at once ({@code docs/design/time.md} §8.3, rules 2 and 7). Their air lives on the motion age M:
 * fireballs ({@link BlastTime}), the thin smoke's clock ({@link SmokeClock}) and trails ({@link FarFlightView}). Their crater fuel burns in place within its show, where
 * the strike clock is M, so it ages alike: its smoke source ({@link FireSmoke#jump}) and its roar ({@link BlastSounds#jump}),
 * as the server's cells do (recordings before the fires library). Nobody watched, so no crossfade. The matter engine crosses the jump, or begins anew
 * at the later age where the wind has taken all away ({@link MatterGame#jump}). The detonations read the count
 * themselves ({@code ClientNuclear.Active#motionTicksAt}).
 */
public final class CountedJump {
    private CountedJump() {}

    /** The jump, real ticks (an hour of the day is 72 000). */
    public static void apply(long ticks) {
        if (ticks <= 0) return;
        BlastTime.jump(ticks);
        SmokeClock.jump(ticks);
        FireSmoke.jump();
        FarFlightView.jump(ticks);
        BlastSounds.jump(ticks);
        MatterGame.jump(ticks);
    }
}
