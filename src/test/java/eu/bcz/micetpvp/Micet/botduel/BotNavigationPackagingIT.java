package eu.bcz.micetpvp.Micet.botduel;

import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.jar.JarFile;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.Test;
import static org.junit.Assert.*;

/** Check the deployed artifact so incremental output cannot hide missing or obsolete classes. */
public class BotNavigationPackagingIT {
    @Test public void packagedPluginRetainsDuelAndNavigationWithoutGuide() throws Exception {
        File artifact = new File(System.getProperty("packagedPlugin"));
        assertTrue("Missing packaged plugin: " + artifact, artifact.isFile());
        try (JarFile jar = new JarFile(artifact)) {
            assertNull(jar.getJarEntry("eu/bcz/micetpvp/Micet/botduel/BotGuideTask.class"));
            assertNotNull(jar.getJarEntry("eu/bcz/micetpvp/MicetPvP.class"));
            assertNotNull(jar.getJarEntry("eu/bcz/micetpvp/Micet/botduel/BotDuelListener.class"));
            assertNotNull(jar.getJarEntry("eu/bcz/micetpvp/Micet/botduel/BotNavigationTask.class"));
            assertNotNull(jar.getJarEntry("eu/bcz/micetpvp/Micet/botduel/NavigationWire.class"));
            assertNotNull(jar.getJarEntry("eu/bcz/micetpvp/Micet/botduel/BedFightWire.class"));
            assertNotNull(jar.getJarEntry("eu/bcz/micetpvp/match/MatchBuildRules.class"));
            YamlConfiguration defaults = new YamlConfiguration();
            defaults.load(jar.getInputStream(jar.getJarEntry("config.yml")));
            assertFalse(defaults.contains("BotGuide"));
            YamlConfiguration metadata = new YamlConfiguration();
            metadata.load(jar.getInputStream(jar.getJarEntry("plugin.yml")));
            assertEquals("eu.bcz.micetpvp.MicetPvP", metadata.getString("main"));
            assertTrue(metadata.getStringList("depend").containsAll(
                    java.util.List.of("packetevents", "qLib", "AquaCore", "WorldEdit")));
            assertFalse(metadata.getStringList("depend").contains("ProtocolLib"));
            assertFalse(jar.stream().anyMatch(entry -> entry.getName().startsWith("com/comphenix/")
                    || entry.getName().startsWith("com/github/retrooper/packetevents/")
                    || entry.getName().startsWith("org/bukkit/")));
        }
        try (URLClassLoader loader = new URLClassLoader(new URL[]{artifact.toURI().toURL()}, getClass().getClassLoader()) {
            @Override protected synchronized Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (!name.startsWith("eu.bcz.micetpvp.Micet.botduel.")) return super.loadClass(name, resolve);
                Class<?> type = findLoadedClass(name);
                if (type == null) type = findClass(name);
                if (resolve) resolveClass(type);
                return type;
            }
        }) {
            for (String simpleName : new String[]{"BotDuelListener", "BotNavigationTask"}) {
                Class<?> type = loader.loadClass("eu.bcz.micetpvp.Micet.botduel." + simpleName);
                assertSame(loader, type.getClassLoader());
                assertNotNull(type.getDeclaredConstructor().newInstance());
            }
        }
    }
}
