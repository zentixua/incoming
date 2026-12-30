package ua.zentix.incoming.scenario;

import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.util.ReferenceCountUtil;
import net.minecraft.client.Minecraft;
import ua.zentix.incoming.Incoming;

import java.util.ArrayDeque;
import java.util.Random;
import java.util.concurrent.TimeUnit;

/**
 * {@code diag line=<ticks>}: what the server sends comes to this client unevenly, as over the internet, and in order (TCP): the packets of each 50 ms wait for a
 * time of their own, evenly from 0 to so many ticks, one in fifty {@link #LATE} ticks longer. The same waits every time it is set; 0: as it is.
 */
final class UnevenLine extends ChannelDuplexHandler {
    private static final String NAME = "incoming_uneven_line";
    private static final long TICK = 50_000_000L;
    private static final double LATE_SHARE = 0.02, LATE = 6;

    private record Held(long due, Object packet) {}

    private final double ticks;
    private final Random random = new Random(1459);
    private final ArrayDeque<Held> held = new ArrayDeque<>();
    private long slot = Long.MIN_VALUE, wait, last = Long.MIN_VALUE;

    private UnevenLine(double ticks) {
        this.ticks = ticks;
    }

    static void set(double ticks) {
        var listener = Minecraft.getInstance().getConnection();
        if (listener == null) throw new IllegalArgumentException("diag: line outside a world");
        var channel = listener.getConnection().channel();
        channel.eventLoop().execute(() -> {
            var pipeline = channel.pipeline();
            if (pipeline.get(NAME) != null) pipeline.remove(NAME);
            if (ticks > 0) pipeline.addBefore("packet_handler", NAME, new UnevenLine(ticks));
            Incoming.LOG.info("SCENARIO line: {} ticks", ticks);
        });
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object packet) {
        long now = System.nanoTime();
        if (Math.floorDiv(now, TICK) != slot) {
            slot = Math.floorDiv(now, TICK);
            wait = (long) (TICK * (ticks * random.nextDouble() + (random.nextDouble() < LATE_SHARE ? LATE : 0)));
        }
        last = Math.max(last, now + wait);
        held.add(new Held(last, packet));
        ctx.executor().schedule(() -> pass(ctx, System.nanoTime()), last - now, TimeUnit.NANOSECONDS);
    }

    private void pass(ChannelHandlerContext ctx, long now) {
        while (!held.isEmpty() && held.peek().due() <= now) ctx.fireChannelRead(held.poll().packet());
    }

    /** Taken out: what it holds goes on at once, in order. */
    @Override
    public void handlerRemoved(ChannelHandlerContext ctx) {
        if (ctx.channel().isActive()) pass(ctx, Long.MAX_VALUE);
        for (Held h : held) ReferenceCountUtil.release(h.packet());
        held.clear();
    }
}
