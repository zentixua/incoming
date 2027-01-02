package ua.zentix.world;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;

/**
 * The power goes in the middle of an event, in a real server (tools/laws_cut.sh): each life of the process looks at what the last one left, builds houses anew, gives a charge to each and is halted at a moment
 * drawn by chance, while the game saves now and then. In the end each house has all it held once, and the sums close.
 */
@Mod(Base.ID)
public final class Cut {
    private static final int HOUSES = 4, APART = 160;
    private static final int LIVES = Integer.getInteger("lab.cut", 0);

    private final Path notes = Path.of("cut.txt");
    private final Random chance = new Random();
    /** What is being looked at: nothing, the houses of the last life, those nobody disturbs. */
    private int life, waited;
    private boolean judges, began;

    public Cut() {
        if (LIVES == 0) return;
        NeoForge.EVENT_BUS.addListener(this::starts);
        NeoForge.EVENT_BUS.addListener(this::tick);
    }

    private static BlockPos corner(int life, int house) {
        return new BlockPos(life * APART, -60, house * APART);
    }

    private void starts(ServerStartedEvent e) {
        try {
            if (Files.exists(notes)) {
                List<String> l = Files.readAllLines(notes);
                life = Integer.parseInt(l.getFirst());
                judges = true;
            }
        } catch (IOException x) {
            throw new UncheckedIOException(x);
        }
    }

    private void note() {
        try {
            Files.write(notes, List.of("" + life));
        } catch (IOException x) {
            throw new UncheckedIOException(x);
        }
    }

    private void tick(ServerTickEvent.Post e) {
        MinecraftServer server = e.getServer();
        ServerLevel level = server.overworld();
        LevelLaws laws = WorldLaws.of(level);
        if (began) {
            // the game saves while it goes on, as it does every five minutes; here the cut is to fall on either side of one
            if (chance.nextInt(12) == 0) level.save(null, false, false);
            if (life > 0 || laws.goes()) return;
            judges = true;
            began = false;
        }
        if (judges) {
            if (laws.goes() || waited++ < 40) return;
            for (int h = 0; h < HOUSES; h++) {
                // where pieces come to lie hangs on their flight, which is another each time; that the engine alone ends the same is for its own trials (mod/laws/trials.sh)
                String is = census(level, corner(life, h));
                boolean once = is.endsWith("in all 1 chests, 7 diamonds");
                Base.LOG.info("CUT life {} house {}: {}", life, h, is.startsWith("whole") ? "nothing was given" : once ? "all there once" : "NOT ALL THERE ONCE: " + is);
            }
            for (long off : laws.engine.audit()) if (off != 0) Base.LOG.info("CUT life {}: NOT ALL THERE ONCE, the sum is off by {}", life, off);
            judges = false;
            life++;
            if (life > LIVES) {
                server.halt(false);
                return;
            }
        }
        build(level);
        level.save(null, true, false);
        note();
        for (int h = 0; h < HOUSES; h++) WorldLaws.burst(level, corner(life, h).offset(3, 0, 3), "tnt", 200, Cause.of(Base.id("cut"), null, null, WorldRules.ALL), 1 + h);
        began = true;
        waited = 0;
        if (life == 0) return;
        int ms = chance.nextInt(2600);
        Base.LOG.info("CUT life {} ends in {} ms", life, ms);
        ends(ms);
    }

    /** The power goes in so many milliseconds. */
    static void ends(int ms) {
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(ms);
            } catch (InterruptedException x) {
                return;
            }
            Runtime.getRuntime().halt(137);
        });
        t.setDaemon(true);
        t.start();
    }

    private void build(ServerLevel level) {
        level.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(0, level.getServer());
        for (int h = 0; h < HOUSES; h++) house(level, corner(life, h));
    }

    /** Boards all round and a chest with seven diamonds, on land that stays in memory. */
    static void house(ServerLevel level, BlockPos o) {
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) level.setChunkForced((o.getX() >> 4) + x, (o.getZ() >> 4) + z, true);
        for (int x = 0; x <= 6; x++) for (int z = 0; z <= 6; z++) for (int y = 0; y <= 3; y++)
            if (x == 0 || x == 6 || z == 0 || z == 6 || y == 3) level.setBlockAndUpdate(o.offset(x, y, z), Blocks.OAK_PLANKS.defaultBlockState());
        level.setBlockAndUpdate(o.offset(1, 0, 1), Blocks.CHEST.defaultBlockState());
        ((Container) level.getBlockEntity(o.offset(1, 0, 1))).setItem(0, new ItemStack(Items.DIAMOND, 7));
    }

    /** All blocks round the house and all that lies there, by its corner. */
    private static String census(ServerLevel level, BlockPos o) {
        Map<String, Integer> lies = new TreeMap<>(), in = new TreeMap<>();
        List<String> blocks = new ArrayList<>();
        int stands = 0, chests = 0;
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-20, 0, -20), o.offset(26, 30, 26))) {
            BlockState s = level.getBlockState(p);
            if (s.isAir()) continue;
            if (level.getBlockEntity(p) instanceof Container c) for (int k = 0; k < c.getContainerSize(); k++) add(in, c.getItem(k));
            if (s.is(Blocks.CHEST)) chests++;
            BlockPos r = p.subtract(o);
            if (s.is(Blocks.OAK_PLANKS) && r.getX() >= 0 && r.getX() <= 6 && r.getZ() >= 0 && r.getZ() <= 6 && r.getY() <= 3) stands++;
            blocks.add(r.toShortString() + " " + BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath());
        }
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(26, 30, 26))) {
            add(lies, e.getItem());
            e.getItem().getOrDefault(DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.EMPTY).nonEmptyItems().forEach(i -> add(lies, i));
        }
        return (stands == 121 ? "whole " : "") + stands + " of 121 in place, " + blocks.size() + " blocks (" + Integer.toHexString(blocks.hashCode()) + "), in chests " + in + ", lying " + lies + "; in all " + (chests + lies.getOrDefault("chest", 0)) + " chests, " + (in.getOrDefault("diamond", 0) + lies.getOrDefault("diamond", 0)) + " diamonds";
    }

    private static void add(Map<String, Integer> to, ItemStack i) {
        if (!i.isEmpty()) to.merge(BuiltInRegistries.ITEM.getKey(i.getItem()).getPath(), i.getCount(), Integer::sum);
    }
}
