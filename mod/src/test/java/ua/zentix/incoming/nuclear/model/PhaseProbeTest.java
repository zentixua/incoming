package ua.zentix.incoming.nuclear.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.StringWriter;
import java.nio.file.Path;
import java.util.List;
import javax.tools.ToolProvider;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@code tools/media/check.py} compiles the probe as it runs, against the mod's jar: no build would tell that the model has moved on without it. */
class PhaseProbeTest {
    @Test void theProbeOfTheFilmCheckFitsTheModel(@TempDir Path out) throws Exception {
        var compiler = ToolProvider.getSystemJavaCompiler();
        StringWriter said = new StringWriter();
        try (var files = compiler.getStandardFileManager(null, null, null)) {
            var task = compiler.getTask(said, files, null, List.of("-proc:none", "-d", out.toString(), "-cp", System.getProperty("java.class.path")), null, files.getJavaFileObjects(new File("../tools/media/PhaseProbe.java")));
            assertTrue(task.call(), said::toString);
        }
    }
}
