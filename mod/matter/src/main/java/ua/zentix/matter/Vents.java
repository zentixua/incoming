package ua.zentix.matter;

import java.util.ArrayList;
import java.util.List;

/**
 * What the gas of a step takes of the ways out of its rooms. An opening lets out so much, whoever gives it: each breath of a fire, and the gas that still waited from each breath before, asked for
 * the whole of it, and ten of them blew through one hole at ten times the speed, for as long as the house burned (400 m/s).
 */
final class Vents {
    private record Out(double x, double y, double z, double area) {}
    private final List<Out> out = new ArrayList<>();

    /** A new step begins. */
    void clear() { out.clear(); }

    /** Of the way out of a place how much is taken by others that stand in its sight within {@code far} m, m². */
    double taken(MatterBlocks blocks, double x, double y, double z, double far) {
        double sum = 0;
        for (Out o : out) if ((o.x - x) * (o.x - x) + (o.y - y) * (o.y - y) + (o.z - z) * (o.z - z) < far * far && blocks.way(x, y, z, o.x, o.y, o.z) == Double.POSITIVE_INFINITY) sum += o.area;
        return sum;
    }

    /** Gas from there leaves through so many m² of it. */
    void take(double x, double y, double z, double area) { if (area > 0) out.add(new Out(x, y, z, area)); }
}
