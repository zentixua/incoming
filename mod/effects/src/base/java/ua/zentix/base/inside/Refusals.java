package ua.zentix.base.inside;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import ua.zentix.base.Base;

/**
 * Chunks closed to all writers of an event: a wall, a pane and a fire of one blast have a writer each. What a question is refused stays with the writer that
 * asked: the others ask too, and an ordinary fire has one id for good. Not saved: what outlives a restart asks anew.
 */
public final class Refusals {
    /** Events remembered, those asked about last; one that no claim refuses takes no place. */
    private static final int EVENTS = 1024;

    private static final class Held extends LinkedHashMap<UUID, LongOpenHashSet> {
        Held() {
            super(16, .75F, true);
        }

        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, LongOpenHashSet> eldest) {
            return size() > EVENTS;
        }
    }

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Base.ID);
    private static final Supplier<AttachmentType<Held>> HELD = ATTACHMENTS.register("refusals", () -> AttachmentType.builder(() -> new Held()).build());
    private static final LongOpenHashSet NONE = new LongOpenHashSet(0);

    private Refusals() {}

    public static void register(IEventBus bus) {
        ATTACHMENTS.register(bus);
    }

    /** To read only. */
    static LongOpenHashSet of(ServerLevel level, UUID event) {
        return level.hasData(HELD) ? level.getData(HELD).getOrDefault(event, NONE) : NONE;
    }

    static void add(ServerLevel level, UUID event, long chunk) {
        level.getData(HELD).computeIfAbsent(event, e -> new LongOpenHashSet()).add(chunk);
    }
}
