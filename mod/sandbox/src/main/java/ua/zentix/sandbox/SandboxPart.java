package ua.zentix.sandbox;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.Type;

/**
 * What a mod or a library brings to the sandbox: words of its own ({@code fx '<word> …'}) and how to clear up after them. A class with a constructor
 * without arguments, public or not, marked {@link Here}, in the development code of the mod; the sandbox finds it by itself. Render thread.
 */
public interface SandboxPart {
    /** Marks the class. */
    @Target(ElementType.TYPE)
    @Retention(RetentionPolicy.RUNTIME)
    @interface Here {}

    /** Whose words they are, for messages. */
    String name();

    /** Words that play something: {@code again} repeats them, {@code shots} and {@code film} take them. */
    Set<String> effects();

    /** Words that set something, done at once. */
    default Set<String> actions() {
        return Set.of();
    }

    /** Refuses a wrong command, before anything played: {@link IllegalArgumentException} that says how it is written. */
    void check(Command c);

    /** Does it. An effect calls {@link Sandbox#begin()} the moment it begins, now or later ({@link Sandbox#effect}, {@link Sandbox#onSite}, {@link Sandbox#await}). */
    void run(Command c, Sandbox box);

    /** Whether the effect's start is known in advance, so that frames before it can be asked for. */
    default boolean foreseen(Command c) {
        return false;
    }

    /** Its effects are gone, at the client and at the server. The sandbox itself removes entities and the fire at the point. */
    default void clear(Sandbox box) {}

    /** Every client tick of a world that is not paused. */
    default void tick(Sandbox box) {}

    /** After every frame drawn, before it is taken. */
    default void drawn(Sandbox box) {}

    /** A take with sound has ended: what its WAV can be measured against goes to the log. */
    default void recorded(Sandbox box) {}

    /** Where the thing is that {@code track on} looks at, in this frame; null: nothing to follow. */
    default @Nullable Vec3 followed(float partial) {
        return null;
    }

    /** Lines of {@code overlay on}. */
    default void overlay(Sandbox box, float partial, Consumer<String> line) {}

    /** Its state for the log line of every frame taken; empty: nothing. */
    default String state() {
        return "";
    }

    /** Its state for {@code trace}, every frame drawn. */
    default String trace() {
        return "";
    }

    /** Something of it takes every step of its own however long a frame is ({@code zentix.sandbox.exact}): the game then goes a tick a frame. */
    default boolean everyStep() {
        return false;
    }

    /** Those of every mod in this game. */
    static List<SandboxPart> found() {
        List<SandboxPart> out = new ArrayList<>();
        for (var mod : ModList.get().getAllScanData()) {
            for (var a : mod.getAnnotations()) {
                if (!a.annotationType().equals(Type.getType(Here.class))) continue;
                try {
                    var made = Class.forName(a.memberName()).getDeclaredConstructor();
                    made.setAccessible(true);
                    out.add((SandboxPart) made.newInstance());
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException("sandbox part " + a.memberName(), e);
                }
            }
        }
        return out;
    }
}
