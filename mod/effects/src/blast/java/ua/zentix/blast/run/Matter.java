package ua.zentix.blast.run;

import net.minecraft.world.level.block.state.BlockState;
import ua.zentix.blast.law.Blast;
import ua.zentix.destruction.game.Materials;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.destruction.law.Stuffs;

/** What a block is to a blast, until base's facts take its place: destruction's answer, and two rules of the game kept. */
final class Matter {
    /** The game's own strength of what no explosion breaks: obsidian, anvils, the strongest blocks of other mods. */
    private static final float PROOF = 1200;

    private Matter() {}

    @SuppressWarnings("deprecation") // the resistance without a world
    static Stuff of(BlockState s) {
        if (s.isAir()) return Stuff.AIR;
        if (!s.getFluidState().isEmpty()) return Blast.WATER;
        if (s.getBlock().getExplosionResistance() >= PROOF) return Stuffs.FIRM;
        // a charge in its casing, whatever it sounds like underfoot: chains of TNT are built on it going off
        return Reaction.own(s) ? Stuffs.GOODS : Materials.of(s);
    }
}
