package ua.zentix.lab;

import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.destruction.law.Opening;
import ua.zentix.destruction.law.Removals;

/** A charge under one end of a block of flats: the ground sinks into its hollow, and that end with it. */
record DeepCharge(double kg, double deep) implements LabScene {
    @Override
    public void build(ServerLevel level, BlockPos at) {
        House.flats(level, at, 33, 13, 9);
    }

    @Override
    public void start(ServerLevel level, BlockPos at) {
        go(level, at.offset(2, 0, 9), kg, deep);
    }

    /** {@code at}: the block over the charge, first air over the ground. */
    static void go(ServerLevel level, BlockPos at, double kg, double deep) {
        BlockWindow w = BlockWindow.shot(level, new BoundingBox(at).inflatedBy(40));
        CompletableFuture.supplyAsync(() -> Opening.contact(Destruction.cells(w), at.getX() + .5, at.getY(), at.getZ() + .5, 0, -1, 0, deep, kg, 1, new Removals())).thenAcceptAsync(r -> {
            Destruction.grind(level, House.cause(), r);
            Destruction.Event e = Destruction.open(level, at, House.cause());
            e.take(r);
            e.close();
        }, level.getServer());
    }

    @Override
    public Vec3 eye() {
        return KnockedOut.CORNER.eye();
    }

    @Override
    public Vec3 target() {
        return KnockedOut.CORNER.target();
    }

    @Override
    public double lasts() {
        return 20;
    }
}
