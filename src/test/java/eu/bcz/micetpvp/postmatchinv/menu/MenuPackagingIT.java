package eu.bcz.micetpvp.postmatchinv.menu;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.junit.Test;
import java.io.File;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.jar.JarFile;
import static org.junit.Assert.*;

/** Load the shaded artifact itself so target/classes cannot mask a missing menu class. */
public class MenuPackagingIT {
    @Test public void packagedFromItemLoadsAndDisplaysBothItemsAndEmptySlots() throws Exception {
        File artifact = new File(System.getProperty("packagedPlugin"));
        assertTrue("Missing packaged plugin: " + artifact, artifact.isFile());
        try (JarFile jar = new JarFile(artifact)) {
            assertNotNull(jar.getJarEntry("eu/revils/revilspvp/kt/menu/Button.class"));
            assertNotNull(jar.getJarEntry("eu/revils/revilspvp/kt/menu/ItemButton.class"));
            assertNotNull(jar.getJarEntry("lang/zh_CN.yml"));
            assertNotNull(jar.getJarEntry("lang/en_US.yml"));
            assertNotNull(jar.getJarEntry("eu/bcz/micetpvp/locale/MenuText.class"));
        }
        try (URLClassLoader loader = new URLClassLoader(new URL[]{artifact.toURI().toURL()}, getClass().getClassLoader()) {
            @Override protected synchronized Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (!name.startsWith("eu.revils.revilspvp.kt.menu.")) return super.loadClass(name, resolve);
                Class<?> type = findLoadedClass(name);
                if (type == null) type = findClass(name);
                if (resolve) resolveClass(type);
                return type;
            }
        }) {
            Class<?> button = loader.loadClass("eu.revils.revilspvp.kt.menu.Button");
            assertSame(loader, button.getClassLoader());
            Method factory = button.getMethod("fromItem", ItemStack.class);
            Method display = button.getMethod("getButtonItem", Player.class);
            Player player = ItemButtonTest.viewer();
            ItemStack item = new ItemStack(Material.DIAMOND_SWORD);
            Object wrapped = factory.invoke(null, item);
            assertSame(loader, wrapped.getClass().getClassLoader());
            assertSame(item, display.invoke(wrapped, player));
            Object empty = factory.invoke(null, new Object[]{null});
            assertEquals(Material.AIR, ((ItemStack) display.invoke(empty, player)).getType());
        }
    }
}
