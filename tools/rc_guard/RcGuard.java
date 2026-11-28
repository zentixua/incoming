import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pre-launch command of a candidate's test instance (tools/rc_instance.py): refuses to start once the friends' pack
 * carries this version or a later one, so the host never keeps playing a test build after its release. Offline: starts.
 *
 * Usage: java -jar rc-guard.jar <candidate version> [incoming.pw.toml URL]
 */
public final class RcGuard {
    static final String PACK_MOD = "https://raw.githubusercontent.com/zentixua/open-skies-friends/main/pack/mods/incoming.pw.toml";

    public static void main(String[] args) throws InterruptedException {
        String candidate = args[0];
        String url = args.length > 1 ? args[1] : PACK_MOD;
        String toml;
        try {
            HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
            HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(8)).build(),
                    HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() != 200) throw new java.io.IOException("HTTP " + r.statusCode());
            toml = r.body();
        } catch (java.io.IOException e) {
            System.out.println("rc-guard: pack not reachable (" + e.getMessage() + "), starting test build " + candidate);
            return;
        }
        String released = packVersion(toml);
        if (released != null && compare(released, candidate) >= 0) {
            System.err.println("This test instance (Incoming " + candidate + ") is finished: the pack already has Incoming "
                    + released + ". Play the main Open Skies instance.");
            System.exit(1);
        }
        System.out.println("rc-guard: pack has Incoming " + released + ", test build " + candidate + " may start");
    }

    /** Incoming version in the pack's incoming.pw.toml (its jar file name). */
    static String packVersion(String toml) {
        Matcher m = Pattern.compile("(?m)^filename\\s*=\\s*\"incoming-([0-9][^\"]*)\\.jar\"").matcher(toml);
        return m.find() ? m.group(1) : null;
    }

    /** Release order of major.minor.patch; a pre-release suffix of the candidate counts as that release. */
    static int compare(String a, String b) {
        int[] x = core(a), y = core(b);
        for (int i = 0; i < 3; i++) if (x[i] != y[i]) return Integer.compare(x[i], y[i]);
        return 0;
    }

    static int[] core(String v) {
        String[] p = v.split("[-+]", 2)[0].split("\\.");
        int[] out = new int[3];
        for (int i = 0; i < 3 && i < p.length; i++) out[i] = Integer.parseInt(p[i]);
        return out;
    }
}
