package ua.zentix.incoming.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * Most of our mixins are not required: one may be absent while the game runs on. An interface of ours that a class of another has only through a mixin must therefore be
 * asked for ({@code instanceof}) in the method that takes it; a bare cast stops the game. An accessor lends its type even when its field was not found and its methods
 * are missing: there a method is asked for.
 */
class MixinBorrowTest {
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String BUILT = "ua/zentix/incoming/mixin/sodium/BuiltSectionInfoAccess";
    /** Casts asked for elsewhere, and where: nothing is built ahead unless the accessor is there. */
    private static final String ASKED_BEFORE = "ua/zentix/incoming/client/sodium/SectionsAhead takes " + BUILT, ASKS = "ua/zentix/incoming/mixin/sodium/RenderSectionManagerMixin", METHOD = "incoming$flags";

    @Test
    void whatOnlyAMixinGivesIsAskedForFirst() throws IOException {
        List<ClassNode> all = ours();
        Set<String> lent = new HashSet<>();
        for (ClassNode c : all) {
            if (!mixin(c)) continue;
            if ((c.access & Opcodes.ACC_INTERFACE) != 0) lent.add(c.name);
            for (String i : c.interfaces) if (i.startsWith("ua/zentix/")) lent.add(i);
        }
        assertFalse(lent.isEmpty(), "no mixin of ours found on the class path");

        Set<String> bare = new TreeSet<>();
        boolean asks = false;
        for (ClassNode c : all) for (MethodNode m : c.methods) {
            Set<String> cast = new HashSet<>(), asked = new HashSet<>();
            for (AbstractInsnNode i : m.instructions) {
                if (i instanceof TypeInsnNode t && lent.contains(t.desc)) {
                    if (t.getOpcode() == Opcodes.CHECKCAST) cast.add(t.desc);
                    if (t.getOpcode() == Opcodes.INSTANCEOF) asked.add(t.desc);
                }
                asks |= c.name.equals(ASKS) && i instanceof LdcInsnNode l && METHOD.equals(l.cst);
            }
            cast.removeAll(asked);
            for (String t : cast) bare.add(c.name + " takes " + t);
        }
        assertEquals(Set.of(ASKED_BEFORE), bare);
        assertEquals(true, asks, ASKS + " no longer asks for " + METHOD);
    }

    private static boolean mixin(ClassNode c) {
        return c.invisibleAnnotations != null && c.invisibleAnnotations.stream().anyMatch(a -> a.desc.equals(MIXIN));
    }

    /** The mod and the libraries: folders of classes on the class path. */
    private static List<ClassNode> ours() throws IOException {
        List<ClassNode> all = new ArrayList<>();
        for (String root : System.getProperty("java.class.path").split(File.pathSeparator)) {
            Path at = Path.of(root, "ua", "zentix");
            if (!Files.isDirectory(at)) continue;
            try (var files = Files.walk(at)) {
                for (Path f : files.filter(f -> f.toString().endsWith(".class")).toList()) {
                    ClassNode c = new ClassNode();
                    new ClassReader(Files.readAllBytes(f)).accept(c, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                    all.add(c);
                }
            }
        }
        return all;
    }
}
