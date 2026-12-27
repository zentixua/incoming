package ua.zentix.lab;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import ua.zentix.blast.api.Detonation;

/**
 * What people have built, from structure files ({@code .nbt}) of a folder that is not in the repository: {@code LAB_BUILDS=<folder>}. The tests strike each
 * ({@link FallGameTests#whatPeopleBuiltFallsAndNothingHangs}); the scene {@code build} plays the first by name, or {@code LAB_BUILD=<name>}.
 */
record Builds(int charges, double lasts) implements LabScene {
    private static final String FOLDER = System.getProperty("lab.builds", ""), ONE = System.getProperty("lab.build", "");
    private static final double KG = 50, FUEL = 8, FAR = 90;

    static List<Path> all() {
        if (FOLDER.isEmpty()) return List.of();
        try (var files = Files.list(Path.of(FOLDER))) {
            return files.filter(f -> f.toString().endsWith(".nbt")).sorted().toList();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static Vec3i build(ServerLevel l, Path file, BlockPos o) {
        try {
            StructureTemplate t = l.getStructureManager().readStructure(NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()));
            // some are kept with the ground or nothing under them: the lowest floor worth the name stands on the ground
            CompoundTag tag = t.save(new CompoundTag());
            int[] floor = new int[t.getSize().getY()];
            var states = tag.contains("palettes") ? tag.getList("palettes", Tag.TAG_LIST).getList(0) : tag.getList("palette", Tag.TAG_COMPOUND);
            for (Tag b : tag.getList("blocks", Tag.TAG_COMPOUND)) {
                String name = states.getCompound(((CompoundTag) b).getInt("state")).getString("Name");
                if (!name.endsWith("air") && !name.endsWith("jigsaw") && !name.endsWith("structure_void")) floor[((CompoundTag) b).getList("pos", Tag.TAG_INT).getInt(1)]++;
            }
            int down = 0;
            while (floor[down] * 10 < Arrays.stream(floor).max().orElse(0)) down++;
            o = o.below(down);
            t.placeInWorld(l, o, o, new StructurePlaceSettings().addProcessor(JigsawReplacementProcessor.INSTANCE), l.random, 2);
            return t.getSize().below(down);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The {@code n}-th charge at a building: from the north into its lower half, along its width by turns. */
    static void strike(ServerLevel l, BlockPos o, Vec3i size, int n, Runnable done) {
        double x = size.getX() * (.2 + .6 * (n * .618 % 1)), y = 2 + Math.min(30, size.getY() * .4) * (n * .382 % 1);
        Vec3 from = Vec3.atLowerCornerOf(o).add(x, y, -25);
        BlockHitResult at = l.clip(new ClipContext(from, from.add(0, 0, FAR), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        if (at.getType() == HitResult.Type.MISS) done.run();
        else Detonation.of(at.getLocation(), KG, House.cause()).on(at.getDirection().getOpposite(), 0).flying(new Vec3(0, 0, 1), List.of()).fuel(FUEL).go(l, a -> done.run());
    }

    static Path chosen() {
        return all().stream().filter(f -> ONE.isEmpty() || f.getFileName().toString().equals(ONE + ".nbt")).findFirst().orElseThrow(() -> new IllegalStateException("no building " + ONE + " in LAB_BUILDS=" + FOLDER));
    }

    private static Vec3i size = Vec3i.ZERO;

    @Override
    public void build(ServerLevel level, BlockPos at) {
        size = build(level, chosen(), at);
    }

    @Override
    public void start(ServerLevel level, BlockPos at) {
        for (int i = 0; i < charges; i++) strike(level, at, size, i, () -> {});
    }

    @Override
    public Vec3 eye() {
        // the sandbox puts the eye in its place before it builds
        if (size.equals(Vec3i.ZERO)) try {
            var of = NbtIo.readCompressed(chosen(), NbtAccounter.unlimitedHeap()).getList("size", Tag.TAG_INT);
            size = new Vec3i(of.getInt(0), of.getInt(1), of.getInt(2));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        double far = Math.max(30, Math.max(size.getX(), size.getY()) * .9);
        return new Vec3(size.getX() / 2. - far * .6, size.getY() * .35 + 3, -far);
    }

    @Override
    public Vec3 target() {
        return new Vec3(size.getX() / 2., size.getY() * .4, size.getZ() / 2.);
    }
}
