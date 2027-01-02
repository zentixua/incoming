package ua.zentix.world;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;

/**
 * A world played without the engine and given back to it (tools/laws_without.sh): in one life a house with a chest is struck and the power goes in the middle; in the next, without the engine, a player empties what
 * chests he finds and builds; in the third the engine comes back to it. What he built stands, and nobody has a diamond twice.
 */
@Mod(Base.ID)
public final class Without {
    private static final int HOUSES = 6, APART = 160, HAD = 7;
    private static final boolean ON = Boolean.getBoolean("lab.without");

    private final Path notes = Path.of("without.txt");
    private final Random chance = new Random();
    private int round, phase, waited;
    private final int[] has = new int[HOUSES];
    private boolean struck;

    public Without() {
        if (!ON) return;
        NeoForge.EVENT_BUS.addListener(this::tick);
        try {
            if (Files.exists(notes)) {
                String[] w = Files.readString(notes).trim().split(" ");
                round = Integer.parseInt(w[0]);
                phase = Integer.parseInt(w[1]);
                for (int h = 0; h < HOUSES && w.length > 2; h++) has[h] = Integer.parseInt(w[2 + h]);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void note(int phase) {
        StringBuilder s = new StringBuilder(round + " " + phase);
        for (int n : has) s.append(' ').append(n);
        try {
            Files.writeString(notes, s);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private BlockPos corner(int house) {
        return new BlockPos(round * APART, -60, house * APART);
    }

    /** What the player builds: one block in the wall where the charge was strongest, one on the roof, one in the middle of the house. */
    private List<BlockPos> built(int house) {
        BlockPos o = corner(house);
        return List.of(o.offset(3, 1, 0), o.offset(2, 4, 2), o.offset(3, 0, 3));
    }

    private void tick(ServerTickEvent.Post e) {
        ServerLevel level = e.getServer().overworld();
        LevelLaws laws = WorldLaws.of(level);
        if (struck) {
            if (chance.nextInt(12) == 0) level.save(null, false, false);
            return;
        }
        // not as long as the life before: a save is known by the world's time, which goes on from the same one after a cut
        if (laws != null && laws.goes() || waited++ < 60 + 17 * phase) return;
        if (phase == 2 && laws != null) Base.LOG.info("WITHOUT back at tick {} after {} steps", laws.engine.world(), laws.engine.steps);
        switch (phase) {
            case 0 -> {
                level.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(0, level.getServer());
                for (int h = 0; h < HOUSES; h++) Cut.house(level, corner(h));
                level.save(null, true, false);
                note(1);
                for (int h = 0; h < HOUSES; h++) WorldLaws.burst(level, corner(h).offset(3, 0, 3), "tnt", 200, Cause.of(Base.id("without"), null, null, WorldRules.ALL), 1 + h);
                struck = true;
                Cut.ends(1500 + chance.nextInt(9000) / (round % 2 == 0 ? 6 : 1));
            }
            case 1 -> {
                for (int h = 0; h < HOUSES; h++) {
                    has[h] = diamonds(level, h, true);
                    for (BlockPos p : built(h)) level.setBlockAndUpdate(p, Blocks.GOLD_BLOCK.defaultBlockState());
                }
                level.save(null, true, false);
                note(2);
                level.getServer().halt(false);
                struck = true;
            }
            default -> {
                for (int h = 0; h < HOUSES; h++) {
                    int there = diamonds(level, h, false);
                    boolean stands = built(h).stream().allMatch(p -> level.getBlockState(p).is(Blocks.GOLD_BLOCK));
                    Base.LOG.info("WITHOUT round {} house {}: {}, {} diamonds with the player, {} in the world of {}", round, h, stands && has[h] + there <= HAD ? "right" : "WRONG" + (stands ? "" : ", what he built is gone: " + built(h).stream().map(p -> level.getBlockState(p).getBlock() + " over " + level.getBlockState(p.below()).getBlock()).toList()), has[h], there, HAD);
                }
                if (laws != null) for (long off : laws.engine.audit()) if (off != 0) Base.LOG.info("WITHOUT round {}: WRONG, the sum does not close by {}", round, off);
                round++;
                note(0);
                level.getServer().halt(false);
                struck = true;
            }
        }
    }

    /** @param takes the player takes them */
    private int diamonds(ServerLevel level, int house, boolean takes) {
        BlockPos o = corner(house);
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-60, 0, -60), o.offset(66, 30, 66)))
            if (level.hasChunk(p.getX() >> 4, p.getZ() >> 4) && level.getBlockEntity(p) instanceof Container c)
                for (int k = 0; k < c.getContainerSize(); k++) if (c.getItem(k).is(Items.DIAMOND)) {
                    n += c.getItem(k).getCount();
                    if (takes) c.setItem(k, ItemStack.EMPTY);
                }
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(70, 40, 70))) {
            int had = n;
            if (e.getItem().is(Items.DIAMOND)) n += e.getItem().getCount();
            for (ItemStack i : e.getItem().getOrDefault(net.minecraft.core.component.DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.EMPTY).nonEmptyItems()) if (i.is(Items.DIAMOND)) n += i.getCount();
            if (takes && n > had) e.discard();
        }
        return n;
    }
}
