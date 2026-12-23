package ua.zentix.blast.run;

import net.minecraft.world.level.block.state.BlockState;
import ua.zentix.base.api.BlockFacts;
import ua.zentix.base.api.Material;
import ua.zentix.blast.law.Blast;
import ua.zentix.destruction.game.Materials;
import ua.zentix.destruction.law.Stuff;

/** What a block is to a blast: destruction's answer, and two rules of the game kept. */
final class Matter {
    /** A charge in its casing, whatever it sounds like underfoot: chains of TNT are built on it going off. */
    private static final Stuff CHARGE = Stuff.of(Material.GOODS, 1);

    private Matter() {}

    static Stuff of(BlockState s) {
        if (BlockFacts.of(s).wet()) return Blast.WATER;
        Stuff m = Materials.of(s);
        return m.form() != Stuff.Form.FIRM && Reaction.own(s) ? CHARGE : m;
    }
}
