package ua.zentix.incoming.compat;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Our hooks inside another mod run in its own calls, in every world. What they call must load whatever became of that mod: a class of ours that extends one of its own does not once that one is
 * renamed, and the error comes out in the middle of that mod's work, before any {@code catch} of ours.
 */
class OptionalHookTest {
    private static final String PSEUDO = "Lorg/spongepowered/asm/mixin/Pseudo;";

    @Test
    void whatAHookCallsIsNoKindOfTheOtherMods() throws IOException {
        Set<String> bound = new TreeSet<>();
        int hooks = 0;
        for (ClassNode c : mixins()) {
            if (c.invisibleAnnotations == null && c.visibleAnnotations == null || !pseudo(c)) continue;
            hooks++;
            for (MethodNode m : c.methods) for (AbstractInsnNode i : m.instructions) {
                if (!(i instanceof MethodInsnNode call) || !call.owner.startsWith("ua/zentix/")) continue;
                ClassNode of = read(call.owner);
                if (of == null) continue;
                List<String> kinds = new ArrayList<>(of.interfaces);
                kinds.add(of.superName);
                for (String k : kinds) if (!k.startsWith("java/") && !k.startsWith("ua/zentix/") && !k.startsWith("net/minecraft/") && !k.startsWith("net/neoforged/")) bound.add(c.name + " calls " + of.name + ", a " + k);
            }
        }
        assertFalse(hooks == 0, "no hook into an optional mod found on the class path");
        assertEquals(Set.of(), bound);
    }

    /** Voxy's far land changes on its own threads: with another Voxy the first class asked there loads and does nothing. */
    @Test
    void recorderLoadsWithoutVoxy() throws ReflectiveOperationException {
        ClassLoader without = new WithoutVoxy();
        assertThrows(NoClassDefFoundError.class, () -> Class.forName("ua.zentix.incoming.client.replay.FarCopy", true, without), "the check hides nothing");
        Class.forName("ua.zentix.incoming.client.replay.FarRecorder", true, without).getMethod("changing", Object.class, Object.class).invoke(null, this, this);
    }

    /** Every world is left through these: with another Voxy they have nothing to end, and what is reset after them has its turn. */
    @Test
    void worldIsLeftWithoutVoxy() throws ReflectiveOperationException {
        ClassLoader without = new WithoutVoxy();
        for (String name : List.of("FarRecorder", "FarReplay")) Class.forName("ua.zentix.incoming.client.replay." + name, true, without).getMethod("reset").invoke(null);
    }

    private static final class WithoutVoxy extends ClassLoader {
        WithoutVoxy() {
            super(OptionalHookTest.class.getClassLoader());
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (name.startsWith("me.cortex.")) throw new ClassNotFoundException(name);
            if (!name.startsWith("ua.zentix.incoming.client.replay.")) return super.loadClass(name, resolve);
            synchronized (getClassLoadingLock(name)) {
                Class<?> had = findLoadedClass(name);
                if (had != null) return had;
                try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                    if (in == null) throw new ClassNotFoundException(name);
                    byte[] b = in.readAllBytes();
                    return defineClass(name, b, 0, b.length);
                } catch (IOException e) {
                    throw new ClassNotFoundException(name, e);
                }
            }
        }
    }

    private static boolean pseudo(ClassNode c) {
        List<AnnotationNode> all = new ArrayList<>();
        if (c.invisibleAnnotations != null) all.addAll(c.invisibleAnnotations);
        if (c.visibleAnnotations != null) all.addAll(c.visibleAnnotations);
        return all.stream().anyMatch(a -> a.desc.equals(PSEUDO));
    }

    private static ClassNode read(String name) throws IOException {
        try (InputStream in = OptionalHookTest.class.getClassLoader().getResourceAsStream(name + ".class")) {
            if (in == null) return null;
            return read(in.readAllBytes());
        }
    }

    private static ClassNode read(byte[] b) {
        ClassNode c = new ClassNode(Opcodes.ASM9);
        new ClassReader(b).accept(c, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return c;
    }

    private static List<ClassNode> mixins() throws IOException {
        List<ClassNode> all = new ArrayList<>();
        for (String root : System.getProperty("java.class.path").split(File.pathSeparator)) {
            Path at = Path.of(root, "ua", "zentix", "incoming", "mixin");
            if (!Files.isDirectory(at)) continue;
            try (var files = Files.walk(at)) {
                for (Path f : files.filter(f -> f.toString().endsWith(".class")).toList()) all.add(read(Files.readAllBytes(f)));
            }
        }
        return all;
    }
}
