package ua.zentix.incoming.scenario;

import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.util.ReferenceCountUtil;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import ua.zentix.incoming.Incoming;

import java.util.ArrayDeque;
import java.util.Random;

/**
 * {@code diag line=<ticks>}: what the server sends comes to this client unevenly, as over the internet, and in order (TCP): the packets of each client tick wait for a
 * time of their own, evenly from 0 to so many ticks, one in fifty {@link #LATE} ticks longer. By client ticks, not by the clock on the wall: so a {@code film}, which goes
 * frame by frame on a slow machine, has the same line. The same waits every time it is set; 0: as it is.
 */
final class UnevenLine extends ChannelDuplexHandler {
    private static final String NAME = "incoming_uneven_line";
    private static final double LATE_SHARE = 0.02, LATE = 6;
    private static UnevenLine line;
    private static boolean hooked;

    private record Held(double due, Object packet) {}

    private final double ticks;
    private final Random random = new Random(1459);
    private final ArrayDeque<Held> held = new ArrayDeque<>();
    private ChannelHandlerContext context;
    private long now, drawn = -1;
    private double wait, last;

    private UnevenLine(double ticks) {
        this.ticks = ticks;
    }

    static void set(double ticks) {
        var listener = Minecraft.getInstance().getConnection();
        if (listener == null) throw new IllegalArgumentException("diag: line outside a world");
        if (!hooked) {
            hooked = true;
            // before the next tick handles what has come
            NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
                UnevenLine l = line;
                if (l != null && l.context != null) l.context.executor().submit(l::tick).syncUninterruptibly();
            });
        }
        var channel = listener.getConnection().channel();
        channel.eventLoop().execute(() -> {
            var pipeline = channel.pipeline();
            if (pipeline.get(NAME) != null) pipeline.remove(NAME);
            line = ticks > 0 ? new UnevenLine(ticks) : null;
            if (line != null) pipeline.addBefore("packet_handler", NAME, line);
            Incoming.LOG.info("SCENARIO line: {} ticks", ticks);
        });
    }

    @Override
    public void handlerAdded(ChannelHandlerContext ctx) {
        context = ctx;
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object packet) {
        if (now != drawn) {
            drawn = now;
            wait = ticks * random.nextDouble() + (random.nextDouble() < LATE_SHARE ? LATE : 0);
        }
        last = Math.max(last, now + wait);
        held.add(new Held(last, packet));
        pass(ctx, now);
    }

    private void tick() {
        now++;
        if (!context.isRemoved()) pass(context, now);
    }

    private void pass(ChannelHandlerContext ctx, double now) {
        while (!held.isEmpty() && held.peek().due() <= now) ctx.fireChannelRead(held.poll().packet());
    }

    /** Taken out: what it holds goes on at once, in order. */
    @Override
    public void handlerRemoved(ChannelHandlerContext ctx) {
        if (ctx.channel().isActive()) pass(ctx, Double.POSITIVE_INFINITY);
        for (Held h : held) ReferenceCountUtil.release(h.packet());
        held.clear();
    }
}
