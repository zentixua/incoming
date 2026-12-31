package ua.zentix.base.api;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.neoforged.fml.loading.LoadingModList;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.MultiANewArrayInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Hooks into another mod's own classes, applied only where that mod is as they need it. A mixin whose config is not required still ends the game when a class or a method
 * it names is gone, and some of a set may be worse than none. So before any is applied all that ours name of the other mod is looked up in the copy that is installed, in the
 * bytes, without loading a class: with one name missing none of the set is applied, one line of the log says so, and the game goes on without that part.
 * <p>
 * A mixin config names a subclass as its plugin; a config with hooks into several mods asks {@link #fit} itself.
 */
public abstract class Hooks implements IMixinConfigPlugin {
    private static final Logger LOG = LoggerFactory.getLogger("zentix hooks");

    /** Reads a class by its inner name; null: there is none. */
    public interface Classes {
        @Nullable
        ClassNode read(String name);
    }

    private final String mod, of, lost;
    private final List<String> mixins;
    @Nullable
    private Boolean fit;

    /**
     * @param of     where that mod's classes lie, as {@code net/example/}
     * @param mixins all of the config, full names: none is applied without the others
     * @param lost   what the player goes without, for the log
     */
    protected Hooks(String mod, String of, String lost, List<String> mixins) {
        this.mod = mod;
        this.of = of;
        this.lost = lost;
        this.mixins = mixins;
    }

    /** Whether the mod is there and as these mixins, and what of ours lies in packages of their last name, need it; if it is there but not so, the log is told. */
    public static boolean fit(String mod, String of, String lost, List<String> mixins) {
        var file = LoadingModList.get().getModFileById(mod);
        if (file == null) return false;
        List<String> missing;
        try {
            missing = missing(of, mixins, Hooks::installed);
        } catch (RuntimeException | LinkageError e) {
            missing = List.of("not read: " + e);
        }
        if (missing.isEmpty()) return true;
        LOG.warn("{} {} is not one these hooks were made for ({}{}): {}. Everything else works as usual", mod, file.versionString(), missing.getFirst(),
                missing.size() > 1 ? " and " + (missing.size() - 1) + " more" : "", lost);
        return false;
    }

    @Nullable
    private static ClassNode installed(String name) {
        // the loader of the game's mods; the mixin service gives no class as it lies in its jar
        try (InputStream in = Hooks.class.getClassLoader().getResourceAsStream(name + ".class")) {
            if (in == null) return null;
            ClassNode c = new ClassNode();
            new ClassReader(in).accept(c, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return c;
        } catch (IOException e) {
            throw new UncheckedIOException(name, e);
        }
    }

    /** What {@code mixins} name of the classes under {@code of} and is not there. */
    public static List<String> missing(String of, Collection<String> mixins, Classes classes) {
        return new Look(of, classes).all(mixins);
    }

    private static final class Look {
        final String of;
        final Classes classes;
        final Map<String, ClassNode> read = new HashMap<>();
        final Set<String> seen = new HashSet<>(), absent = new HashSet<>();
        final List<String> missing = new ArrayList<>();

        Look(String of, Classes classes) {
            this.of = of;
            this.classes = classes;
        }

        @Nullable
        ClassNode node(String name) {
            if (!read.containsKey(name)) read.put(name, classes.read(name));
            return read.get(name);
        }

        void no(String what) {
            if (absent.add(what)) missing.add("no " + what);
        }

        List<String> all(Collection<String> mixins) {
            ArrayDeque<String> todo = new ArrayDeque<>();
            for (String m : mixins) todo.add(m.replace('.', '/'));
            Set<String> ours = new HashSet<>(todo);
            while (!todo.isEmpty()) {
                String name = todo.poll();
                ClassNode c = node(name);
                if (c == null) throw new IllegalStateException(name);
                Set<String> beside = new HashSet<>();
                body(c, beside);
                for (AnnotationNode a : annotations(c.invisibleAnnotations, c.visibleAnnotations)) if (a.desc.endsWith("/Mixin;")) targets(c, a);
                // helpers of the same mod: packages of the same last name
                String last = folder(name);
                for (String b : beside) if (folder(b).equals(last) && ours.add(b)) todo.add(b);
            }
            return missing;
        }

        private static String folder(String name) {
            int end = name.lastIndexOf('/');
            return end < 0 ? "" : name.substring(name.lastIndexOf('/', end - 1) + 1, end);
        }

        // ---- what our code calls ----

        private void body(ClassNode c, Set<String> beside) {
            type(c.superName, beside);
            c.interfaces.forEach(i -> type(i, beside));
            c.innerClasses.forEach(i -> { if (i.name.startsWith(c.name + "$")) type(i.name, beside); });
            for (FieldNode f : c.fields) types(Type.getType(f.desc), beside);
            for (MethodNode m : c.methods) {
                types(Type.getMethodType(m.desc), beside);
                for (AbstractInsnNode i : m.instructions) switch (i) {
                    case MethodInsnNode n -> member(c, n.owner, n.name, n.desc, beside);
                    case FieldInsnNode n -> member(c, n.owner, n.name, n.desc, beside);
                    case TypeInsnNode n -> types(Type.getObjectType(n.desc), beside);
                    case MultiANewArrayInsnNode n -> types(Type.getType(n.desc), beside);
                    case LdcInsnNode n when n.cst instanceof Type t -> types(t, beside);
                    case InvokeDynamicInsnNode n -> {
                        types(Type.getMethodType(n.desc), beside);
                        for (Object o : n.bsmArgs) {
                            if (o instanceof Handle h) member(c, h.getOwner(), h.getName(), h.getDesc(), beside);
                            else if (o instanceof Type t) types(t, beside);
                        }
                    }
                    default -> {}
                }
            }
        }

        private void types(Type t, Set<String> beside) {
            switch (t.getSort()) {
                case Type.METHOD -> {
                    types(t.getReturnType(), beside);
                    for (Type a : t.getArgumentTypes()) types(a, beside);
                }
                case Type.ARRAY -> types(t.getElementType(), beside);
                case Type.OBJECT -> type(t.getInternalName(), beside);
                default -> {}
            }
        }

        private void type(@Nullable String name, Set<String> beside) {
            if (name == null) return;
            if (name.startsWith("ua/zentix/")) beside.add(name);
            else if (name.startsWith(of) && node(name) == null) no(name);
        }

        private void member(ClassNode from, String owner, String name, String desc, Set<String> beside) {
            if (owner.startsWith("[")) return;
            type(owner, beside);
            types(desc.startsWith("(") ? Type.getMethodType(desc) : Type.getType(desc), beside);
            if (owner.startsWith(of) && node(owner) != null && !has(owner, name, desc)) no(owner + "." + name + desc);
        }

        /** In the class or what it is made of; what leaves the mod's own classes is not followed, it may be there. */
        private boolean has(@Nullable String owner, String name, String desc) {
            if (owner == null || owner.equals("java/lang/Object")) return false;
            if (!owner.startsWith(of)) return true;
            ClassNode c = node(owner);
            if (c == null) return false;
            if (own(c, name, desc)) return true;
            if (has(c.superName, name, desc)) return true;
            for (String i : c.interfaces) if (has(i, name, desc)) return true;
            // of every record and enum
            return !desc.startsWith("(") ? false : c.superName.equals("java/lang/Record") || c.superName.equals("java/lang/Enum")
                    || Set.of("equals(Ljava/lang/Object;)Z", "hashCode()I", "toString()Ljava/lang/String;", "getClass()Ljava/lang/Class;").contains(name + desc);
        }

        private static boolean own(ClassNode c, String name, String desc) {
            if (desc.startsWith("(")) return c.methods.stream().anyMatch(m -> m.name.equals(name) && m.desc.equals(desc));
            return c.fields.stream().anyMatch(f -> f.name.equals(name) && f.desc.equals(desc));
        }

        // ---- where our mixins take hold ----

        private void targets(ClassNode c, AnnotationNode mixin) {
            List<String> into = new ArrayList<>();
            for (Object v : list(value(mixin, "value"))) into.add(((Type) v).getInternalName());
            for (Object v : list(value(mixin, "targets"))) into.add(((String) v).replace('.', '/'));
            for (String name : into) {
                ClassNode t = node(name);
                if (t == null) {
                    no(name);
                    continue;
                }
                for (FieldNode f : c.fields) if (find(annotations(f.invisibleAnnotations, f.visibleAnnotations), "Shadow") != null && !own(t, f.name, f.desc)) no(name + "." + f.name + " " + f.desc);
                for (MethodNode m : c.methods) method(m, t);
            }
        }

        private void method(MethodNode m, ClassNode t) {
            for (AnnotationNode a : annotations(m.invisibleAnnotations, m.visibleAnnotations)) {
                if (a.desc.endsWith("/Shadow;")) {
                    if (!own(t, m.name, m.desc)) no(t.name + "." + m.name + m.desc);
                } else if (a.desc.endsWith("/Accessor;")) {
                    String field = (String) value(a, "value");
                    Type[] args = Type.getArgumentTypes(m.desc);
                    String desc = (args.length == 0 ? Type.getReturnType(m.desc) : args[0]).getDescriptor();
                    if (!own(t, field, desc)) no(t.name + "." + field + " " + desc);
                } else if (value(a, "method") != null) for (Object at : list(value(a, "method"))) {
                    String s = (String) at;
                    int d = s.indexOf('(');
                    List<MethodNode> found = t.methods.stream().filter(x -> x.name.equals(d < 0 ? s : s.substring(0, d)) && (d < 0 || x.desc.equals(s.substring(d)))).toList();
                    if (found.isEmpty()) no(t.name + "." + s);
                    else if (found.stream().noneMatch(x -> takes(a, m, x) && list(value(a, "at")).stream().allMatch(p -> there((AnnotationNode) p, x)))) no("place for " + m.name.replace('$', ' ') + " in " + t.name + "." + s);
                }
            }
        }

        /** An {@code @Inject} takes none of the method's arguments or all of them, as they are. */
        private static boolean takes(AnnotationNode a, MethodNode ours, MethodNode its) {
            if (!a.desc.endsWith("/Inject;")) return true;
            Type[] have = Type.getArgumentTypes(ours.desc), want = Type.getArgumentTypes(its.desc);
            if (have.length > 0 && have[0].getClassName().contains(".CallbackInfo")) return true;
            if (have.length <= want.length) return false;
            for (int i = 0; i < want.length; i++) if (!have[i].equals(want[i]) && !coerced(ours, i)) return false;
            return have[want.length].getClassName().contains(".CallbackInfo");
        }

        private static boolean coerced(MethodNode m, int arg) {
            for (var all : new List<?>[][]{m.invisibleParameterAnnotations, m.visibleParameterAnnotations})
                if (all != null && arg < all.length && all[arg] != null) for (Object x : all[arg]) if (((AnnotationNode) x).desc.endsWith("/Coerce;")) return true;
            return false;
        }

        /** The call or the {@code new} the hook stands at. */
        private static boolean there(AnnotationNode at, MethodNode in) {
            Object target = value(at, "target");
            if (target == null) return true;
            String s = (String) target;
            for (AbstractInsnNode i : in.instructions) {
                if ("NEW".equals(value(at, "value"))) {
                    if (i instanceof MethodInsnNode n && n.name.equals("<init>") && s.equals(n.desc.substring(0, n.desc.length() - 1) + "L" + n.owner + ";")) return true;
                } else if (i instanceof MethodInsnNode n && s.equals("L" + n.owner + ";" + n.name + n.desc) || i instanceof FieldInsnNode f && s.equals("L" + f.owner + ";" + f.name + ":" + f.desc)) return true;
            }
            return false;
        }

        private static List<AnnotationNode> annotations(@Nullable List<AnnotationNode> a, @Nullable List<AnnotationNode> b) {
            List<AnnotationNode> all = new ArrayList<>();
            if (a != null) all.addAll(a);
            if (b != null) all.addAll(b);
            return all;
        }

        @Nullable
        private static AnnotationNode find(List<AnnotationNode> all, String name) {
            for (AnnotationNode a : all) if (a.desc.endsWith("/" + name + ";")) return a;
            return null;
        }

        @Nullable
        private static Object value(AnnotationNode a, String key) {
            if (a.values != null) for (int i = 0; i < a.values.size(); i += 2) if (a.values.get(i).equals(key)) return a.values.get(i + 1);
            return null;
        }

        private static List<?> list(@Nullable Object v) {
            return v == null ? List.of() : v instanceof List<?> l ? l : List.of(v);
        }
    }

    @Override
    public final boolean shouldApplyMixin(String target, String mixin) {
        if (fit == null) fit = fit(mod, of, lost, mixins);
        return fit;
    }

    @Override
    public void onLoad(String mixins) {}

    @Override
    @Nullable
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> mine, Set<String> others) {}

    @Override
    @Nullable
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String target, ClassNode its, String mixin, IMixinInfo info) {}

    @Override
    public void postApply(String target, ClassNode its, String mixin, IMixinInfo info) {}
}
