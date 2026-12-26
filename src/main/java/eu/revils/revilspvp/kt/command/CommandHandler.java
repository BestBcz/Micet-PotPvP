package eu.revils.revilspvp.kt.command;

import eu.revils.revilspvp.kt.command.bukkit.ExtendedCommand;
import eu.revils.revilspvp.kt.command.bukkit.ExtendedCommandMap;
import eu.revils.revilspvp.kt.command.bukkit.ExtendedHelpTopic;
import eu.revils.revilspvp.kt.command.data.method.MethodProcessor;
import eu.revils.revilspvp.kt.command.data.parameter.ParameterType;
import eu.revils.revilspvp.kt.command.data.parameter.impl.*;
import eu.revils.revilspvp.kt.util.ClassUtils;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.command.SimpleCommandMap;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

public final class CommandHandler {
    @Getter private static final CommandNode rootNode = new CommandNode();
    @Getter private final Map<Class<?>, ParameterType<?>> parameterTypeMap = new HashMap<>();
    private final Field commandMapField;
    private final Field knownCommandsField;
    private CommandMap commandMap;
    private final Map<String, Command> knownCommands;

    @SuppressWarnings("unchecked")
    public CommandHandler() {
        try {
            commandMapField = Bukkit.getServer().getClass().getDeclaredField("commandMap");
            commandMapField.setAccessible(true);
            commandMap = (CommandMap) commandMapField.get(Bukkit.getServer());
            knownCommandsField = SimpleCommandMap.class.getDeclaredField("knownCommands");
            knownCommandsField.setAccessible(true);
            knownCommands = (Map<String, Command>) knownCommandsField.get(commandMap);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot access Bukkit command map", e);
        }
    }

    public void load() {
        registerParameterType(boolean.class, new BooleanParameterType());
        registerParameterType(Integer.class, new IntegerParameterType());
        registerParameterType(int.class, new IntegerParameterType());
        registerParameterType(double.class, new DoubleParameterType());
        registerParameterType(float.class, new FloatParameterType());
        registerParameterType(String.class, new StringParameterType());
        registerParameterType(GameMode.class, new GameModeParameterType());
        registerParameterType(Player.class, new PlayerParameterType());
        registerParameterType(World.class, new WorldParameterType());
        registerParameterType(OfflinePlayer.class, new OfflinePlayerParameterType());
        registerParameterType(UUID.class, new UUIDParameterType());
        swapCommandMap();
    }

    public void registerParameterType(Class<?> type, ParameterType<?> parameterType) {
        parameterTypeMap.put(type, parameterType);
    }

    public ParameterType<?> getParameterType(Class<?> type) {
        return parameterTypeMap.get(type);
    }

    private void swapCommandMap() {
        if (commandMap instanceof ExtendedCommandMap) return;
        try {
            ExtendedCommandMap replacement = new ExtendedCommandMap(Bukkit.getServer());
            // Retain the map shared with Bukkit and plugins registered before us.
            knownCommandsField.set(replacement, knownCommands);
            commandMapField.set(Bukkit.getServer(), replacement);
            commandMap = replacement;
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot install Bukkit command map", e);
        }
    }

    public void registerClass(Class<?> type) {
        MethodProcessor processor = new MethodProcessor();
        for (Method method : type.getMethods()) {
            Set<CommandNode> nodes = processor.process(method);
            if (nodes == null) continue;
            method.setAccessible(true);
            for (CommandNode node : nodes) {
                register(new ExtendedCommand(node, JavaPlugin.getProvidingPlugin(method.getDeclaringClass())));
                for (CommandNode child : node.getChildren().values()) {
                    registerHelpTopic(child, node.getAliases());
                }
            }
        }
    }

    private void register(ExtendedCommand command) {
        Iterator<Command> iterator = knownCommands.values().iterator();
        while (iterator.hasNext()) {
            Command existing = iterator.next();
            if (existing.getName().equalsIgnoreCase(command.getName())) {
                existing.unregister(commandMap);
                iterator.remove();
            }
        }
        for (String alias : command.getAliases()) knownCommands.put(alias, command);
        command.register(commandMap);
        knownCommands.put(command.getName(), command);
    }

    private void registerHelpTopic(CommandNode node, Set<String> aliases) {
        if (node.getMethod() != null) Bukkit.getHelpMap().addTopic(new ExtendedHelpTopic(node, aliases));
        for (CommandNode child : node.getChildren().values()) registerHelpTopic(child, null);
    }

    public void registerPackage(Plugin plugin, String packageName) {
        ClassUtils.getClassesInPackage(plugin, packageName).forEach(this::registerClass);
    }

    public void registerAll(Plugin plugin) {
        registerPackage(plugin, plugin.getClass().getPackage().getName());
    }
}
