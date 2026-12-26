package eu.revils.revilspvp.kt.command;

import java.lang.reflect.Field;

public final class CommandCompat {
    public static final CommandCompat INSTANCE = new CommandCompat();
    private final Field unknownCommandMessage;

    private CommandCompat() {
        try {
            unknownCommandMessage = Class.forName("org.spigotmc.SpigotConfig").getDeclaredField("unknownCommandMessage");
            unknownCommandMessage.setAccessible(true);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    public String getUnknownCommandMessage() {
        try {
            return (String) unknownCommandMessage.get(null);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
