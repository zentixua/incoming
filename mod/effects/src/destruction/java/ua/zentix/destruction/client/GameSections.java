package ua.zentix.destruction.client;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.CompiledSection;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.neoforged.neoforge.client.event.AddSectionGeometryEvent;
import org.jetbrains.annotations.Nullable;

/** The game's own renderer. It numbers no builds: they are counted by the event each begins with, and one is drawn when the section has another picture than it had then. */
final class GameSections implements Drawn.Sections {
    private static final class Asked {
        int builds;
        /** The picture it had when the last build began. */
        @Nullable
        CompiledSection before;
    }

    private final Long2ObjectOpenHashMap<Asked> asked = new Long2ObjectOpenHashMap<>();
    private final LongOpenHashSet seen = new LongOpenHashSet();
    private int seenAt = -1, frame;

    @Nullable
    private static RenderSection at(long section) {
        var area = Minecraft.getInstance().levelRenderer.viewArea;
        return area == null ? null : area.getRenderSectionAt(SectionPos.of(section).origin());
    }

    /** Nobody asks any more, or a new frame. */
    void frame(boolean over) {
        frame++;
        if (over && !asked.isEmpty()) asked.clear();
    }

    /** A build begins with the blocks as they are now. */
    void builds(AddSectionGeometryEvent e) {
        if (asked.isEmpty()) return;
        BlockPos o = e.getSectionOrigin();
        Asked a = asked.get(SectionPos.asLong(o));
        RenderSection s = a == null ? null : at(SectionPos.asLong(o));
        if (s == null) return;
        a.builds++;
        a.before = s.getCompiled();
    }

    @Override
    public void about(long section) {
        asked.computeIfAbsent(section, k -> new Asked());
    }

    @Override
    public int asked(long section, int looks) {
        RenderSection s = at(section);
        Asked a = asked.get(section);
        if (s == null || a == null || s.getCompiled() == CompiledSection.UNCOMPILED) return Drawn.NOTHING;
        // what is behind the eye or a hill is built when it comes into sight
        if (looks > 2 && !sees(section)) return Drawn.NOTHING;
        return s.isDirty() ? Drawn.WAITS : a.builds;
    }

    @Override
    public int shown(long section) {
        RenderSection s = at(section);
        Asked a = asked.get(section);
        return s == null || a == null ? 0 : s.getCompiled() != a.before ? a.builds : a.builds - 1;
    }

    private boolean sees(long section) {
        if (seenAt != frame) {
            seenAt = frame;
            seen.clear();
            for (SectionRenderDispatcher.RenderSection s : Minecraft.getInstance().levelRenderer.visibleSections) {
                long k = SectionPos.asLong(s.getOrigin());
                if (asked.containsKey(k)) seen.add(k);
            }
        }
        return seen.contains(section);
    }
}
