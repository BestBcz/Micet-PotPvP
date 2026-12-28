package eu.revils.revilspvp.kt.util;

import com.google.common.collect.ImmutableSet;
import java.net.URL;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import org.bukkit.plugin.Plugin;
import org.reflections.util.ClasspathHelper;
import org.reflections.vfs.Vfs;

public final class ClassUtils {
    private ClassUtils() {}

    public static Collection<Class<?>> getClassesInPackage(Plugin plugin, String packageName) {
        Set<Class<?>> classes = new HashSet<>();
        ClassLoader loader = plugin.getClass().getClassLoader();
        for (URL url : ClasspathHelper.forClassLoader(ClasspathHelper.contextClassLoader(),
                ClasspathHelper.staticClassLoader(), loader)) {
            Vfs.Dir dir = Vfs.fromURL(url);
            try {
                for (Vfs.File file : dir.getFiles()) {
                    String path = file.getRelativePath();
                    if (!path.endsWith(".class")) continue;
                    String name = path.substring(0, path.length() - 6).replace('/', '.');
                    if (!name.startsWith(packageName + ".")) continue;
                    try {
                        classes.add(Class.forName(name, false, loader));
                    } catch (ClassNotFoundException e) {
                        plugin.getLogger().fine("Skipping unavailable class " + name);
                    } catch (LinkageError e) {
                        plugin.getLogger().fine("Skipping optional class " + name);
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
            } finally {
                dir.close();
            }
        }
        return ImmutableSet.copyOf(classes);
    }
}
