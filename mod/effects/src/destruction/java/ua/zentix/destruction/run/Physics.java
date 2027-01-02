package ua.zentix.destruction.run;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Locale;
import ua.zentix.base.api.Checks;
import ua.zentix.destruction.law.Column;

/**
 * The rigid body library (Jolt through jolt-jni, unchanged from Maven Central; what lies where: {@code META-INF/jolt/README.txt}), kept
 * apart in a class loader of its own. Two mods of a game may each carry the library: on the game's class path the same package in two
 * jars stops the start (Velthoric carries it so), and a native library answers only the classes of the loader that loaded it. Where it cannot run, falls go without motion ({@link ua.zentix.destruction.law.Fall}).
 */
public final class Physics {
    private static final String OURS = "ua.zentix.destruction.jolt.", THEIRS = "com.github.stephengold.joltjni.", DATA = "/META-INF/jolt/";
    /** Version of jolt-jni, as in {@code effects/build.gradle}. */
    static final String VERSION = "8.0.0";

    private static Constructor<?> maker;
    private static Throwable why;
    private static boolean tried;

    private Physics() {}

    /** Once per game; {@code folder}: the native library is copied into it, the system loads only from a file. Whether pieces can move. */
    public static synchronized boolean load(Path folder) {
        if (tried) return maker != null;
        tried = true;
        if (Checks.physicsOff) return false;
        try {
            Class<?> c = Class.forName(OURS + "Solids", true, new Apart(Physics.class.getClassLoader()));
            c.getMethod("load", Path.class).invoke(null, library(folder));
            maker = c.getConstructor(Column.Full.class, float.class, int.class);
        } catch (InvocationTargetException e) {
            why = e.getCause();
        } catch (ReflectiveOperationException | IOException | LinkageError e) {
            why = e;
        }
        return maker != null;
    }

    public static synchronized boolean ready() {
        return maker != null;
    }

    /** Why there is no motion on this machine, or null. */
    public static synchronized Throwable why() {
        return why;
    }

    static Motion make(Column.Full full, float gravity, int most) {
        Constructor<?> m;
        synchronized (Physics.class) {
            m = maker;
        }
        if (m == null) throw new IllegalStateException("physics not loaded", why);
        try {
            return (Motion) m.newInstance(full, gravity, most);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Name of the native library for this machine inside {@link #DATA}. */
    static String machine(String os, String arch) {
        os = os.toLowerCase(Locale.ROOT);
        arch = arch.toLowerCase(Locale.ROOT);
        boolean arm = arch.equals("aarch64") || arch.equals("arm64");
        if (!arm && !arch.equals("amd64") && !arch.equals("x86_64")) return null;
        if (os.contains("win")) return arm ? null : "windows64/joltjni.dll";
        if (os.contains("mac")) return arm ? "macarm64/libjoltjni.dylib" : "mac64/libjoltjni.dylib";
        if (os.contains("linux")) return arm ? "linuxarm64/libjoltjni.so" : "linux64/libjoltjni.so";
        return null;
    }

    /** The native library as a file, {@code <folder>/jolt-jni-<version>/<machine>/<its own name>}. */
    static Path library(Path folder) throws IOException {
        String os = System.getProperty("os.name"), arch = System.getProperty("os.arch"), name = machine(os, arch);
        if (name == null) throw new IOException("no physics for " + os + " " + arch);
        byte[] bytes = data(name);
        Path to = folder.resolve("jolt-jni-" + VERSION).resolve(name);
        // another game of the same folder may hold it open: what is already right is not written again
        if (holds(to, bytes)) return to;
        Files.createDirectories(to.getParent());
        // whole or not at all: a second game starting now must not load half a file
        Path part = Files.createTempFile(to.getParent(), "part", null);
        try {
            Files.write(part, bytes);
            Files.move(part, to, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Files.deleteIfExists(part);
            if (!holds(to, bytes)) throw e;
        }
        return to;
    }

    private static boolean holds(Path file, byte[] bytes) throws IOException {
        return Files.isRegularFile(file) && Files.size(file) == bytes.length && Arrays.equals(Files.readAllBytes(file), bytes);
    }

    private static byte[] data(String name) throws IOException {
        try (InputStream in = Physics.class.getResourceAsStream(DATA + name)) {
            if (in == null) throw new IOException("not in the jar: " + name);
            return in.readAllBytes();
        }
    }

    /** Where the class files begin that lie at {@code path} in our jar, or in a class folder of a development run. */
    private static URL root(String prefix, String path) throws IOException {
        URL at = Physics.class.getResource(prefix + path);
        if (at == null) throw new IOException("not in the jar: " + prefix + path);
        String all = at.toString();
        try {
            return URI.create(all.substring(0, all.length() - path.length())).toURL();
        } catch (IllegalArgumentException | MalformedURLException e) {
            throw new IOException("no folder of classes at " + all, e);
        }
    }

    /** Jolt's classes and our one user of them, looked for here first; everything else is the game's. */
    private static final class Apart extends URLClassLoader {
        Apart(ClassLoader game) throws IOException {
            super("zentix-physics", new URL[]{
                root(DATA + "classes/", THEIRS.replace('.', '/') + "Jolt.class"),
                root("/", OURS.replace('.', '/') + "Solids.class"),
            }, game);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!name.startsWith(OURS) && !name.startsWith(THEIRS)) return super.loadClass(name, resolve);
            synchronized (getClassLoadingLock(name)) {
                Class<?> c = findLoadedClass(name);
                return c != null ? c : findClass(name);
            }
        }
    }
}
