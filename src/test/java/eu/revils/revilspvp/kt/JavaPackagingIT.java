package eu.revils.revilspvp.kt;

import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import org.apache.commons.io.IOUtils;

import static org.junit.Assert.*;

public class JavaPackagingIT {
    @Test
    public void packagedPluginHasNoKotlinRuntimeOrReferences() throws Exception {
        try (JarFile jar = new JarFile(new File(System.getProperty("packagedPlugin")))) {
            assertNotNull(jar.getEntry("eu/revils/revilspvp/kt/command/Command.class"));
            assertNotNull(jar.getEntry("eu/revils/revilspvp/kt/util/PlayerUtils.class"));
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                String name = entry.getName();
                assertFalse(name, name.startsWith("kotlin/") || name.contains("/libs/kotlin/")
                        || name.endsWith(".kotlin_module") || name.endsWith(".kotlin_builtins"));
                if (!name.endsWith(".class") || !(name.startsWith("eu/revils/") || name.startsWith("eu/bcz/"))) continue;
                try (InputStream input = jar.getInputStream(entry)) {
                    String constants = new String(IOUtils.toByteArray(input), StandardCharsets.ISO_8859_1);
                    assertFalse(name, constants.contains("kotlin/"));
                }
            }
        }
    }
}
