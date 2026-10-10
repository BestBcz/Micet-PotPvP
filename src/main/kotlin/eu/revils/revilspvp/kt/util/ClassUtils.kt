package eu.revils.revilspvp.kt.util

import com.google.common.collect.ImmutableSet
import org.bukkit.plugin.Plugin
import org.reflections.util.ClasspathHelper
import org.reflections.vfs.Vfs

object ClassUtils {
    @JvmStatic
    fun getClassesInPackage(plugin: Plugin, packageName: String): Collection<Class<*>> {
        val classes = HashSet<Class<*>>()
        for (url in ClasspathHelper.forClassLoader(ClasspathHelper.contextClassLoader(), ClasspathHelper.staticClassLoader(), plugin.javaClass.classLoader)) {
            val dir = Vfs.fromURL(url)
            try {
                for (file in dir.files) {
                    if (!file.relativePath.endsWith(".class")) continue
                    val name = file.relativePath.removeSuffix(".class").replace("/", ".")
                    if (name.startsWith(packageName)) {
                        try {
                            classes.add(Class.forName(name, false, plugin.javaClass.classLoader))
                        } catch (ex: ClassNotFoundException) {
                            plugin.logger.fine("Skipping unavailable class " + name)
                        } catch (ex: LinkageError) {
                            plugin.logger.fine("Skipping optional class " + name)
                        }
                    }
                }
            } catch (ex: Exception) {
                ex.printStackTrace()
            } finally {
                dir.close()
            }
        }
        return ImmutableSet.copyOf(classes)
    }
}