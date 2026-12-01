package ua.zentix.incoming.client.fx.particle;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Smoke-trail chains of effects particles (technique "ribbon"): links, reuse of pooled objects, the strip's opacity. */
class FxChainTest {
    private static FxParticle node(int serial, double x) {
        FxParticle p = new FxParticle();
        p.serial = serial;
        p.x = x;
        return p;
    }

    @Test
    void chainLinksItsNodesAndForgetsReusedOnes() {
        Fx.Chain chain = new Fx.Chain();
        FxParticle a = node(1, 0), b = node(2, 0.5), c = node(3, 1.25);
        chain.append(a, 0.45);
        chain.append(b, 0.45);
        chain.append(c, 0.45);
        assertTrue(FxParticle.live(chain.node, chain.serial));
        assertSame(c, chain.node);
        // the pool reuses b's object for another particle: c's link to it is dead, and so is a chain that held it
        b.serial = 99;
        assertFalse(FxParticle.live(b, 2));
        a.dead = true;
        assertFalse(FxParticle.live(a, 1), "a dead node ends its chain");
        chain.cut();
        FxParticle d = node(4, 40);
        chain.append(d, 0.45);
        assertSame(d, chain.node, "after a cut the next node starts a chain");
    }

    @Test
    void stripCoversWhatTheOverlappingBillowsCovered() {
        // billows of half-size 0.5 spaced 0.45: 2·0.7·0.5/0.45 ≈ 1.56 over each point
        float a = 0.55f, size = 0.5f, gap = 0.45f;
        double n = 2 * FxParticle.DENSE * size / gap;
        assertEquals(1 - Math.pow(1 - a * FxParticle.TEXTURE, n), FxParticle.stripAlpha(a, size, gap), 1e-6);
        // spaced wider than a billow: one billow's cover
        assertEquals(a * FxParticle.TEXTURE, FxParticle.stripAlpha(a, size, 5), 1e-6);
        assertTrue(FxParticle.stripAlpha(a, size, 0.01f) <= 0.98f, "never a solid sheet");
    }
}
