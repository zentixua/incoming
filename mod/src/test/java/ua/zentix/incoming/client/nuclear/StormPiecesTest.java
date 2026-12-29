package ua.zentix.incoming.client.nuclear;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastTime;
import ua.zentix.incoming.client.matter.MatterGame;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.matter.Matter;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.Shape;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The smoke of a fire storm comes in pieces of two seconds: each begins as the one before ends, and is there before the solver, which runs ahead of the clock, asks for it. */
class StormPiecesTest {
    /** The furthest the solver is ahead of a tick, s: it begins a step of a tenth up to a tenth before its time ({@code Pairs.lead}), in a frame up to a tick later. */
    private static final double SOLVED = .25;

    @BeforeEach @AfterEach
    void afresh() { MatterGame.MATTER.events().stream().toList().forEach(Matter.Event::stop); BlastTime.reset(); }

    private static List<Emitter> two() {
        return List.of(Emitter.steady(Amounts.heat(1), 0, 2, Shape.disc(0, 0, 0, 1, 1), Dust.EARTH, 0, 1));
    }

    @Test
    void aStormGivesWithoutAGap() {
        Detonation d = new Detonation(1, new Vec3(0, 64, 0), 64, 15, true, 0, .5f, 6, 20_000, 9, 1, false, 1);
        List<Matter.Event> told = new ArrayList<>(); long given = -FireStorms.GIVE_TICKS;
        for (int tick = 0; tick < 400; tick++, BlastTime.advance()) {
            long now = BlastTime.ticks(); if (!FireStorms.gives(now, given)) continue;
            given = now; MatterGame.columns(d, two(), tick); told.add(MatterGame.MATTER.events().stream().reduce((a, b) -> b).orElseThrow());
            Matter.Event last = told.getLast(); assertTrue(last.born() - now / 20. >= SOLVED - 1e-9, "told of " + (last.born() - now / 20.) + " s before it begins");
        }
        assertEquals(10, told.size());
        for (int i = 1; i < told.size(); i++) assertEquals(told.get(i - 1).born() + 2, told.get(i).born(), 1e-9, "piece " + i);
    }

    /** Another world's clock begins anew. */
    @Test
    void aClockThatBeginsAnewIsNotWaitedFor() {
        assertTrue(FireStorms.gives(0, 5000));
    }
}
