package eu.revils.revilspvp.kt.util;

import com.google.common.primitives.Primitives;
import java.lang.reflect.AccessibleObject;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.UUID;
import java.util.concurrent.Callable;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Entity;

public final class Reflections {
    public static final Reflections INSTANCE = new Reflections();

    @Getter private final Class<?> ENTITY_PLAYER_CLASS = getNMSClass("EntityPlayer");
    @Getter private final Class<?> CRAFT_HUMAN_ENTITY_CLASS = getCBClass("entity.CraftHumanEntity");
    @Getter private final Class<?> WORLD_CLASS = getNMSClass("World");
    @Getter private final Class<?> WORLD_SERVER_CLASS = getNMSClass("WorldServer");
    @Getter private final Class<?> MINECRAFT_SERVER_CLASS = getNMSClass("MinecraftServer");
    @Getter private final Class<?> PLAYER_INTERACT_MANAGER_CLASS = getNMSClass("PlayerInteractManager");
    private final Class<?> legacyProfile = getClass("net.minecraft.util.com.mojang.authlib.GameProfile");
    private final Class<?> profile = getClass("com.mojang.authlib.GameProfile");

    private Reflections() {}

    public String cbVer() { return "org.bukkit.craftbukkit." + ver() + "."; }
    public String nmsVer() { return "net.minecraft.server." + ver() + "."; }

    public String ver() {
        String pkg = Bukkit.getServer().getClass().getPackage().getName();
        return pkg.substring(pkg.lastIndexOf('.') + 1);
    }

    public Class<?> wrapperToPrimitive(Class<?> type) {
        return Primitives.unwrap(type);
    }

    public Class<?>[] toParamTypes(Object... params) {
        Class<?>[] types = new Class<?>[params.length];
        for (int i = 0; i < types.length; i++) types[i] = wrapperToPrimitive(params[i].getClass());
        return types;
    }

    public Object getMinecraftServer() { return callMethod(Bukkit.getServer(), "getServer"); }
    public double getTPS() { return ((double[]) getFieldValue(getMinecraftServer(), "recentTps"))[0]; }
    public Object getHandle(Entity entity) { return callMethod(entity, "getHandle"); }
    public Object getHandle(World world) { return callMethod(world, "getHandle"); }

    public Class<?> getGameProfileClass() {
        return legacyProfile != null ? legacyProfile : profile;
    }

    public Object createGameProfile(UUID uuid, String name) {
        return callConstructor(getGameProfileClass(), uuid, name);
    }

    public Class<?> getClass(String name) {
        try {
            return Class.forName(name);
        } catch (ClassNotFoundException e) {
            return null;
        }
    }

    public Class<?> getNMSClass(String name) { return getClass(nmsVer() + name); }
    public Class<?> getCBClass(String name) { return getClass(cbVer() + name); }

    public Method getMethod(Class<?> type, String name, Class<?>... params) {
        return lookup(() -> type.getMethod(name, params), false);
    }

    public Method getDeclaredMethod(Class<?> type, String name, Class<?>... params) {
        return getDeclaredMethod(false, type, name, params);
    }

    public Method getDeclaredMethod(boolean suppressed, Class<?> type, String name, Class<?>... params) {
        return lookup(() -> type.getDeclaredMethod(name, params), suppressed);
    }

    public Object callMethod(Object target, String method, Object... params) {
        Method m = resolve(types -> target.getClass().getMethod(method, types), params);
        return m == null ? null : invoke(() -> m.invoke(target, params), false);
    }

    public Object callConstructor(Class<?> type, Object... params) {
        Constructor<?> constructor = resolve(type::getConstructor, params);
        return constructor == null ? null : invoke(() -> constructor.newInstance(params), false);
    }

    @FunctionalInterface
    private interface MemberLookup<T> {
        T find(Class<?>[] types) throws NoSuchMethodException;
    }

    private <T extends AccessibleObject> T resolve(MemberLookup<T> member, Object[] params) {
        // The original helper matched boxed arguments exactly. Only unbox as a fallback.
        return lookup(() -> {
            Class<?>[] exact = new Class<?>[params.length];
            for (int i = 0; i < params.length; i++) exact[i] = params[i].getClass();
            try {
                return member.find(exact);
            } catch (NoSuchMethodException missing) {
                return member.find(toParamTypes(params));
            }
        }, false);
    }

    public Constructor<?> getConstructor(Class<?> type, Class<?>... params) {
        return lookup(() -> type.getConstructor(params), false);
    }

    public Field getField(Class<?> type, String name) {
        return lookup(() -> type.getField(name), false);
    }

    public Object getFieldValue(Object target, String name) {
        return read(target, getField(target.getClass(), name));
    }

    public void setFieldValue(Object target, String name, Object value) {
        write(target, getField(target.getClass(), name), value);
    }

    public void setDeclaredField(Object target, String name, Object value) {
        write(target, lookup(() -> target.getClass().getDeclaredField(name), false), value);
    }

    public Object getDeclaredField(Object target, String name) {
        return read(target, lookup(() -> target.getClass().getDeclaredField(name), false));
    }

    private Object read(Object target, Field field) {
        return field == null ? null : invoke(() -> field.get(target), false);
    }

    private void write(Object target, Field field, Object value) {
        if (field != null) invoke(() -> {
            field.set(target, value);
            return null;
        }, false);
    }

    private <T extends AccessibleObject> T lookup(Callable<T> lookup, boolean suppressed) {
        return invoke(() -> {
            T member = lookup.call();
            member.setAccessible(true);
            return member;
        }, suppressed);
    }

    private <T> T invoke(Callable<T> operation, boolean suppressed) {
        try {
            return operation.call();
        } catch (Exception e) {
            if (!suppressed) e.printStackTrace();
            return null;
        }
    }
}
