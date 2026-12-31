#!/bin/sh
# Trial for design-b: which shapes of an API can grow without breaking a mod built against the old one? Builds a mod against v1, runs it with v2.
set -e
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
d=$(mktemp -d); mkdir "$d/v1" "$d/v2" "$d/mod"
cat > "$d/v1/Api.java" <<'J'
public interface Api {
  record Rec(double kg) {}
  enum Kind { SMALL }
  sealed interface Heat { record Pulse(double j) implements Heat {} }
  interface Listener { void on(double kg); }
  interface Asked { double kg(); }
  static Heat heat() { return new Heat.Pulse(1); }
  static Kind kind() { return Kind.SMALL; }
  static void tell(Listener l) { l.on(1); }
  static Asked asked() { return () -> 1; }
}
J
cat > "$d/v2/Api.java" <<'J'
public interface Api {
  record Rec(double kg, double fuel) {}
  enum Kind { SMALL, GREAT }
  sealed interface Heat { record Pulse(double j) implements Heat {} record Fall(double kg) implements Heat {} }
  interface Listener { void on(double kg); void after(); }
  interface Asked { double kg(); double fuel(); }
  static Heat heat() { return new Heat.Fall(1); }
  static Kind kind() { return Kind.GREAT; }
  static void tell(Listener l) { l.on(1); l.after(); }
  static Asked asked() { return new Asked() { public double kg() { return 1; } public double fuel() { return 0; } }; }
}
J
cat > "$d/mod/Mod.java" <<'J'
public class Mod {
  static void run(String what, Runnable r) {
    try { r.run(); System.out.println("lives  " + what); } catch (Throwable t) { System.out.println("BREAKS " + what + ": " + t.getClass().getSimpleName()); }
  }
  public static void main(String[] a) {
    run("a record the mod makes gets a field", () -> new Api.Rec(1));
    run("an enum gets a value, the mod switches over it", () -> { int i = switch (Api.kind()) { case SMALL -> 1; }; });
    run("a sealed type gets a case, the mod switches over it", () -> { double i = switch (Api.heat()) { case Api.Heat.Pulse p -> p.j(); }; });
    run("an interface the mod implements gets a method", () -> Api.tell(new Api.Listener() { public void on(double kg) {} }));
    run("an interface only the engine implements gets a method", () -> Api.asked().kg());
  }
}
J
javac -d "$d/v1" "$d/v1/Api.java"; javac -d "$d/v2" "$d/v2/Api.java"
javac -cp "$d/v1" -d "$d/mod" "$d/mod/Mod.java"
java -cp "$d/v2:$d/mod" Mod
rm -r "$d"
