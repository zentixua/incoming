package ua.zentix.destruction.run;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.ZipInputStream;

/**
 * The rigid body library (Jolt through jolt-jni), kept apart in a class loader of its own. Two mods of a game may each carry the
 * library: on the game's class path the same package in two jars stops the start, and a native library answers only the classes of the
 * loader that loaded it. Where it cannot run, falls go without motion ({@link ua.zentix.destruction.law.Fall}).
 */
public final class Physics {
    private static final String OURS = "ua.zentix.destruction.jolt.", THEIRS = "com.github.stephengold.joltjni.", DATA = "/META-INF/jolt/";

    private static Constructor<?> maker;
    private static Throwable why;
    private static boolean tried;

    private Physics() {}

    /** Once per game; {@code folder}: where the native library may be unpacked. Whether pieces can move. */
    public static synchronized boolean load(Path folder) {
        if (tried) return maker != null;
        tried = true;
        if (Boolean.getBoolean("zentix.physics.off")) return false;
        try {
            Class<?> c = Class.forName(OURS + "Solids", true, new Apart(Physics.class.getClassLoader()));
            c.getMethod("load", Path.class).invoke(null, unpack(folder));
            maker = c.getConstructor(Motion.Full.class, float.class, int.class);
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

    static Motion make(Motion.Full full, float gravity, int most) {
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

    private static Path unpack(Path folder) throws IOException {
        String os = System.getProperty("os.name"), arch = System.getProperty("os.arch"), name = machine(os, arch);
        if (name == null) throw new IOException("no physics for " + os + " " + arch);
        byte[] bytes = data(name);
        CRC32 sum = new CRC32();
        sum.update(bytes);
        Files.createDirectories(folder);
        String file = name.substring(name.indexOf('/') + 1);
        Path to = folder.resolve(Long.toHexString(sum.getValue()) + "-" + file);
        // another game of the same folder may hold it open: it is written once and never again
        if (Files.isRegularFile(to) && Files.size(to) == bytes.length) return to;
        Path part = Files.createTempFile(folder, "part", file);
        Files.write(part, bytes);
        try {
            Files.move(part, to, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Files.deleteIfExists(part);
            if (!Files.isRegularFile(to) || Files.size(to) != bytes.length) throw e;
        }
        return to;
    }

    private static byte[] data(String name) throws IOException {
        try (InputStream in = Physics.class.getResourceAsStream(DATA + name)) {
            if (in == null) throw new IOException("not in the jar: " + name);
            return in.readAllBytes();
        }
    }

    /** Jolt's classes and our one user of them; everything else is the game's. */
    private static final class Apart extends ClassLoader {
        private final Map<String, byte[]> classes = new HashMap<>();

        Apart(ClassLoader game) throws IOException {
            super("zentix-physics", game);
            try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(data("classes.zip")))) {
                for (var e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) if (e.getName().endsWith(".class"))
                    classes.put(e.getName().substring(0, e.getName().length() - 6).replace('/', '.'), zip.readAllBytes());
            }
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!name.startsWith(OURS) && !name.startsWith(THEIRS)) return super.loadClass(name, resolve);
            synchronized (getClassLoadingLock(name)) {
                Class<?> c = findLoadedClass(name);
                if (c != null) return c;
                byte[] b = classes.remove(name);
                if (b == null && name.startsWith(OURS)) try (InputStream in = Physics.class.getResourceAsStream("/" + name.replace('.', '/') + ".class")) {
                    if (in != null) b = in.readAllBytes();
                } catch (IOException e) {
                    throw new ClassNotFoundException(name, e);
                }
                if (b == null) throw new ClassNotFoundException(name);
                return defineClass(name, b, 0, b.length);
            }
        }
    }
}
