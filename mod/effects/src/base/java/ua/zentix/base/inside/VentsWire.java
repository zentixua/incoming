package ua.zentix.base.inside;

import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.function.IntFunction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Vent;
import ua.zentix.base.api.Vents;

/** Openings in bytes: places to an eighth of a metre, amounts in halves of a float (a thousandth of their value). One that is known already goes without its place. */
public final class VentsWire {
    private static final double PLACE = 8;

    private VentsWire() {}

    public static void all(FriendlyByteBuf out, List<Vents.Said> all) {
        out.writeCollection(all, (b, s) -> {
            write(b, s, true);
            b.writeVarLong(s.said());
        });
    }

    public static List<Vents.Said> all(FriendlyByteBuf in) {
        return in.readList(b -> {
            Vents.Said s = read(b, k -> null, 0);
            return new Vents.Said(s.key(), s.vent(), s.fades(), b.readVarLong());
        });
    }

    public static byte[] one(Vents.Said s, boolean fresh) {
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer(32));
        write(b, s, fresh);
        byte[] out = new byte[b.readableBytes()];
        b.readBytes(out);
        return out;
    }

    /** @param known what was said of an opening before; null when one is told of as known and is not */
    public static Vents.@Nullable Said one(byte[] what, IntFunction<Vents.@Nullable Said> known, long now) {
        return read(new FriendlyByteBuf(Unpooled.wrappedBuffer(what)), known, now);
    }

    private static void write(FriendlyByteBuf b, Vents.Said s, boolean fresh) {
        Vent v = s.vent();
        b.writeVarInt(s.key() << 1 | (fresh ? 1 : 0));
        if (fresh) {
            for (double p : new double[]{v.at().x, v.at().y, v.at().z}) {
                int n = (int) Math.round(p * PLACE);
                b.writeVarInt(n << 1 ^ n >> 31);
            }
            for (double p : new double[]{v.way().x, v.way().y, v.way().z}) b.writeByte((int) Math.round(p * 127));
        }
        for (double a : new double[]{v.area(), v.wide(), v.kg(), v.speed(), v.kelvin(), v.soot(), v.dust(), s.fades()}) b.writeShort(Float.floatToFloat16((float) Math.clamp(a, -65504, a == Double.POSITIVE_INFINITY ? a : 65504)));
    }

    private static Vents.@Nullable Said read(FriendlyByteBuf b, IntFunction<Vents.@Nullable Said> known, long now) {
        int key = b.readVarInt();
        Vec3 at, way;
        if ((key & 1) == 1) {
            at = new Vec3(place(b), place(b), place(b));
            way = new Vec3(b.readByte(), b.readByte(), b.readByte()).normalize();
        } else {
            Vents.Said s = known.apply(key >>> 1);
            if (s == null) return null;
            at = s.vent().at();
            way = s.vent().way();
        }
        return new Vents.Said(key >>> 1, new Vent(at, way, half(b), half(b), half(b), half(b), half(b), half(b), half(b)), half(b), now);
    }

    private static double place(FriendlyByteBuf b) {
        int n = b.readVarInt();
        return (n >>> 1 ^ -(n & 1)) / PLACE;
    }

    private static double half(FriendlyByteBuf b) {
        return Float.float16ToFloat(b.readShort());
    }
}
