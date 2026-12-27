package ua.zentix.incoming.client.map;

import net.minecraft.world.phys.Vec3;

/**
 * North-up map: world (x, z) → screen. North (−Z) up, east (+X) right; {@code (ox, oy)} is the screen point
 * for view centre {@code (cx, cz)}; {@code k} is pixels per block.
 */
public record MapProjection(double ox, double oy, double cx, double cz, double k) {
    public int x(double worldX) {
        return (int) Math.round(ox + (worldX - cx) * k);
    }

    public int y(double worldZ) {
        return (int) Math.round(oy + (worldZ - cz) * k);
    }

    public int[] at(Vec3 p) {
        return at(p.x, p.z);
    }

    public int[] at(double worldX, double worldZ) {
        return new int[] {x(worldX), y(worldZ)};
    }

    public double worldX(double screenX) {
        return cx + (screenX - ox) / k;
    }

    public double worldZ(double screenY) {
        return cz + (screenY - oy) / k;
    }
}
