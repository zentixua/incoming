Jolt Physics for the falling pieces of broken buildings
=======================================================

What: Jolt Physics (https://github.com/jrouwe/JoltPhysics) through its Java binding jolt-jni 8.0.0
(https://github.com/stephengold/jolt-jni), both MIT (LICENSE.txt), unchanged from Maven Central:
https://repo1.maven.org/maven2/com/github/stephengold/

  classes/        the Java classes of jolt-jni-Linux64-8.0.0.jar (they are the same for every system)
  linux64/ linuxarm64/ windows64/ mac64/ macarm64/
                  the native library of jolt-jni-<system>-8.0.0-ReleaseSp.jar, one for each system
  SHA256SUMS.txt  checksums of the original jars and of the native libraries here

What happens in the game: when a world starts, the native library of the player's system is copied to
<game folder>/zentix_effects/jolt-jni-8.0.0/ and loaded from there, because a system loads native code only from a file.
Nothing is downloaded, and nothing is written outside the game folder.

Why the classes are here and not at the root of the jar: another mod may carry jolt-jni too, and the game does not start
when two mods hold the same package. The mod loads these classes with a class loader of its own (java.net.URLClassLoader).

In the source: mod/effects/src/destruction/java/ua/zentix/destruction/run/Physics.java and mod/effects/build.gradle
of https://github.com/zentixua/incoming
