package ua.zentix.world;

import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.TntBlock;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.BlockFacts;
import ua.zentix.destruction.law.Crater;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.laws.seam.Facts;

/** What the game's blocks are to the laws: by the data map, else by the guess of {@link BlockFacts}, so a block of any mod has an answer. Any thread. */
final class GameFacts implements Facts {
    /** A block of TNT, kg, as its owner has decided: a game's number, not physical. */
    private static final double TNT = 19;

    private final Names names;
    private final Map<Integer, Stuff> stuffs = new ConcurrentHashMap<>();
    private final Facts.Store tnt = new Store("tnt", TNT, 100, 570);
    private final Substances substances;

    GameFacts(Names names, Substances substances) {
        this.substances = substances;
        this.names = names;
    }

    private BlockFacts facts(int code) {
        return BlockFacts.of(names.state(code));
    }

    @Override
    public Stuff stuff(int code) {
        return stuffs.computeIfAbsent(code, c -> {
            BlockFacts f = facts(c);
            return f.wet() && Stuff.of(f.material(), 1).form() == Stuff.Form.VOID ? Stuff.WATER : Stuff.of(f.material(), f.share()).even();
        });
    }

    @Override
    public SortedMap<String, Double> holds(int code) {
        SortedMap<String, Double> all = new TreeMap<>();
        if (code == 0) return all;
        BlockFacts f = facts(code);
        if (stuff(code) == Stuff.WATER) {
            all.put("water", Stuff.WATER.mass());
            return all;
        }
        double wood = Math.min(f.fuel(), f.mass()), rest = f.mass() - wood;
        if (wood > 0) all.put("wood", wood);
        if (rest > 0 || wood <= 0) all.merge(f.material().name(), rest, Double::sum);
        return all;
    }

    @Override
    public double digs() {
        return Crater.GAME;
    }

    /** What the game lets fall lies loose: dry sand at 34 to 37 degrees, gravel the same (est. for powder). */
    @Override
    public double slope(int code) {
        return code != 0 && names.state(code).getBlock() instanceof FallingBlock && facts(code).material().natural() ? .7 : Double.NaN;
    }

    @Override
    public boolean grows(int code) {
        return code != 0 && names.state(code).is(BlockTags.LOGS) && stuff(code).solid();
    }

    @Override
    public int turned(int code, String how) {
        return how.equals("burnt") && code != 0 && facts(code).fuel() > 0 ? 0 : code;
    }

    @Override
    public @Nullable Store store(int code) {
        return names.state(code).getBlock() instanceof TntBlock ? tnt : null;
    }

    @Override
    public @Nullable Substance substance(String name) {
        return substances.of(name);
    }

    @Override
    public String name(int code) {
        return BlockStateParser.serialize(names.state(code));
    }

    @Override
    public int code(String name) {
        throw new UnsupportedOperationException("blocks are known by their numbers: " + name);
    }
}
