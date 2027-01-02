package ua.zentix.blast.run;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import ua.zentix.base.api.BlockFacts;
import ua.zentix.base.api.Material;
import ua.zentix.blast.law.Blast;
import ua.zentix.destruction.game.Materials;
import ua.zentix.destruction.law.Stuff;

/** What a block is to a blast: destruction's answer, and two rules of the game kept. */
final class Matter {
    /** A charge in its casing, whatever it sounds like underfoot: chains of TNT are built on it going off. */
    private static final Stuff CHARGE = charge();

    /** By state number. An answer is an immutable object, so threads may race to write the same one. */
    private static volatile Stuff[] known = new Stuff[0];

    private Matter() {}

    /** Data was loaded anew. */
    static void forget() {
        known = new Stuff[0];
    }

    /** Each by itself, never a part of a wall: a row of them is no thick mass, a blow of 100 kPa (est.) sets each off before it has moved. */
    private static Stuff charge() {
        Stuff g = Stuff.of(Material.GOODS, 1);
        return new Stuff("charge", Stuff.Form.LOOSE, g.density(), g.thickness(), 100e3, .005, g.opens(), 1, g.cut(), false, 0, g.hold());
    }

    /** A block that answers an explosion itself. */
    static boolean charge(Stuff s) {
        return s == CHARGE;
    }

    static Stuff of(BlockState s) {
        Stuff[] all = known;
        if (all.length == 0) known = all = new Stuff[Block.BLOCK_STATE_REGISTRY.size()];
        int id = Block.getId(s);
        Stuff m = all[id];
        return m != null ? m : (all[id] = judge(s));
    }

    private static Stuff judge(BlockState s) {
        if (BlockFacts.of(s).wet()) return Blast.WATER;
        Stuff m = Materials.of(s);
        return m.form() != Stuff.Form.FIRM && Reaction.own(s) ? CHARGE : m;
    }
}
