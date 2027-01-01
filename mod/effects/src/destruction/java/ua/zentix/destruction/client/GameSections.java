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
    /** The builds of one section since it is asked about. One the game calls off, because the section changed again, begins like any other and is never drawn. */
    static final class Builds {
        private int begun, drawn;
        /** The picture it had when the last one began. */
        @Nullable
        private Object before;

        void begins(@Nullable Object picture) {
            drawn = shown(picture);
            begun++;
            before = picture;
        }

        int shown(@Nullable Object picture) {
            return begun > 0 && picture != before ? begun : drawn;
        }
    }

    private final Long2ObjectOpenHashMap<Builds> asked = new Long2ObjectOpenHashMap<>();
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
        Builds a = asked.get(SectionPos.asLong(o));
        RenderSection s = a == null ? null : at(SectionPos.asLong(o));
        if (s == null) return;
        a.begins(s.getCompiled());
    }

    @Override
    public void about(long section) {
        asked.computeIfAbsent(section, k -> new Builds());
    }

    @Override
    public int asked(long section, int looks) {
        RenderSection s = at(section);
        Builds a = asked.get(section);
        if (s == null || a == null || s.getCompiled() == CompiledSection.UNCOMPILED) return Drawn.NOTHING;
        // what is behind the eye or a hill is built when it comes into sight
        if (looks > 2 && !sees(section)) return Drawn.NOTHING;
        return s.isDirty() ? Drawn.WAITS : a.begun;
    }

    @Override
    public boolean waits(long section) {
        RenderSection s = at(section);
        // never drawn yet: nothing old is there to stay
        if (s == null || !s.isDirty() || s.getCompiled() == CompiledSection.UNCOMPILED) return false;
        s.setNotDirty();
        return true;
    }

    @Override
    public int begun(long section) {
        Builds a = asked.get(section);
        return a == null ? 0 : a.begun;
    }

    @Override
    public int shown(long section) {
        RenderSection s = at(section);
        Builds a = asked.get(section);
        return s == null || a == null ? 0 : a.shown(s.getCompiled());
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
