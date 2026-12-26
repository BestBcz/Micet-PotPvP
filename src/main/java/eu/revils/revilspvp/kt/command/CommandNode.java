package eu.revils.revilspvp.kt.command;

import com.google.common.base.Strings;
import eu.bcz.micetpvp.MicetPvP;
import eu.revils.revilspvp.kt.command.data.Data;
import eu.revils.revilspvp.kt.command.data.argument.Arguments;
import eu.revils.revilspvp.kt.command.data.flag.FlagData;
import eu.revils.revilspvp.kt.command.data.parameter.ParameterData;
import eu.revils.revilspvp.kt.command.data.parameter.ParameterType;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import lombok.Getter;
import lombok.Setter;
import mkremins.fanciful.FancyMessage;
import org.apache.commons.lang.StringUtils;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandException;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;

@Getter
@Setter
public final class CommandNode {
    private String name;
    private String permission;
    private String description;
    private boolean async;
    private boolean hidden;
    private final Set<String> aliases = new HashSet<>();
    private final Map<String, CommandNode> children = new TreeMap<>();
    private List<String> validFlags = new ArrayList<>();
    private List<Data> parameters = new ArrayList<>();
    private CommandNode parent;
    private boolean logToConsole;
    private Method method;
    private Class<?> owningClass;

    public CommandNode(String name, String permission, String description) {
        this.name = name;
        this.permission = permission;
        this.description = description;
    }

    public CommandNode(Class<?> owner) {
        this(null, null, "ROOT NODE");
        owningClass = owner;
    }

    public CommandNode() {
        this(null, null, null);
    }

    public CommandNode(String name) {
        this(name, null);
    }

    public CommandNode(String name, String permission) {
        this(name, permission, "");
    }

    public boolean getAsync() { return async; }
    public boolean getHidden() { return hidden; }
    public boolean getLogToConsole() { return logToConsole; }

    public void registerCommand(CommandNode child) {
        if (child.name == null) throw new IllegalArgumentException("Cannot register command without a name to root node");
        child.parent = this;
        children.put(child.name, child);
    }

    public boolean hasCommand(String name) {
        return getCommand(name) != null;
    }

    public CommandNode getCommand(String name) {
        return children.get(name.toLowerCase(Locale.ROOT));
    }

    public boolean hasCommands() {
        return !children.isEmpty();
    }

    public CommandNode findCommand(Arguments arguments) {
        CommandNode node = this;
        List<String> args = arguments.getArguments();
        while (!args.isEmpty()) {
            CommandNode child = node.getCommand(args.get(0));
            if (child == null) break;
            args.remove(0);
            node = child;
        }
        return node;
    }

    public boolean isValidFlag(String test) {
        return validFlags.contains(test.length() == 1 ? test : test.toLowerCase(Locale.ROOT));
    }

    public boolean canUse(CommandSender sender) {
        if (Strings.isNullOrEmpty(permission)) return true;
        if ("console".equals(permission)) return sender instanceof ConsoleCommandSender;
        if ("op".equals(permission)) return sender.isOp();
        return sender.hasPermission(permission);
    }

    public FancyMessage getUsage(String realLabel) {
        FancyMessage usage = new FancyMessage("Usage: /" + realLabel).color(ChatColor.RED);
        usage.tooltip(ChatColor.YELLOW + description);
        return appendUsage(usage, true);
    }

    public FancyMessage getUsage() {
        return appendUsage(new FancyMessage(""), false);
    }

    private FancyMessage appendUsage(FancyMessage usage, boolean includeParameters) {
        String tooltip = ChatColor.YELLOW + description;
        boolean hasFlags = false;
        for (Data data : parameters) {
            if (!(data instanceof FlagData)) continue;
            FlagData flag = (FlagData) data;
            usage.then(hasFlags ? " | " : "(").color(ChatColor.RED).tooltip(tooltip);
            usage.then("-" + flag.getNames().get(0)).color(ChatColor.AQUA).tooltip(ChatColor.GRAY + flag.getDescription());
            hasFlags = true;
        }
        if (hasFlags) usage.then(") ").color(ChatColor.RED).tooltip(tooltip);
        if (includeParameters) {
            List<ParameterData> params = getPositionalParameters();
            for (int i = 0; i < params.size(); i++) {
                ParameterData param = params.get(i);
                boolean required = param.getDefaultValue().isEmpty();
                String label = (required ? "<" : "[") + param.getName() + (param.getWildcard() ? "..." : "")
                        + (required ? ">" : "]") + (i < params.size() - 1 ? " " : "");
                usage.then(label).color(ChatColor.RED).tooltip(tooltip);
            }
        }
        return usage;
    }

    public List<ParameterData> getPositionalParameters() {
        return parameters.stream().filter(ParameterData.class::isInstance)
                .map(ParameterData.class::cast).collect(Collectors.toList());
    }

    public boolean invoke(CommandSender sender, Arguments arguments) throws CommandException {
        if (method == null) {
            if (!hasCommands()) {
                sender.sendMessage(CommandCompat.INSTANCE.getUnknownCommandMessage());
            } else if (getSubCommands(sender, true).isEmpty()) {
                sender.sendMessage(hidden ? CommandCompat.INSTANCE.getUnknownCommandMessage() : ChatColor.RED + "No permission.");
            }
            return true;
        }

        Object[] values = new Object[method.getParameterCount()];
        values[0] = sender;
        int index = 0;
        for (Data data : parameters) {
            if (data instanceof FlagData) {
                FlagData flag = (FlagData) data;
                boolean present = flag.getNames().stream().anyMatch(arguments::hasFlag);
                values[flag.getMethodIndex()] = flag.getDefaultValue() ^ present;
            } else if (data instanceof ParameterData) {
                ParameterData param = (ParameterData) data;
                String value;
                if (index < arguments.getArguments().size()) {
                    value = arguments.getArguments().get(index);
                } else {
                    if (param.getDefaultValue().isEmpty()) return false;
                    value = param.getDefaultValue();
                }
                if (param.getWildcard() && (value.isEmpty() || !value.equals(param.getDefaultValue()))) {
                    value = arguments.join(index);
                }
                ParameterType<?> type = resolveType(param);
                if (type == null) {
                    sender.sendMessage(ChatColor.RED + "No data type found: " + param.getType().getSimpleName());
                    return true;
                }
                Object result = type.transform(sender, value);
                if (result == null) return true;
                values[param.getMethodIndex()] = result;
                index++;
            }
        }

        try {
            long start = System.currentTimeMillis();
            method.invoke(null, values);
            long elapsed = System.currentTimeMillis() - start;
            if (!async && logToConsole && elapsed >= 10) {
                MicetPvP.getInstance().getLogger().warning("Command '/" + getFullLabel() + "' took " + elapsed + "ms!");
            }
            return true;
        } catch (IllegalAccessException | InvocationTargetException e) {
            throw new CommandException("An error occurred while executing the command", e);
        }
    }

    private ParameterType<?> resolveType(ParameterData param) {
        if (param.getParameterType() == null) {
            return MicetPvP.getInstance().commandHandler.getParameterType(param.getType());
        }
        try {
            return (ParameterType<?>) param.getParameterType().getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new CommandException("Failed to create ParameterType instance: " + param.getParameterType().getName(), e);
        }
    }

    public List<String> getSubCommands(CommandSender sender, boolean print) {
        List<String> commands = new ArrayList<>();
        if (!canUse(sender)) return commands;
        if (parent == null || (parent.name != null && CommandHandler.getRootNode().getCommand(parent.name) != parent)) {
            commands.add((sender instanceof Player ? "/" : "") + getFullLabel() + " " + getUsage().toOldMessageFormat()
                    + (Strings.isNullOrEmpty(description) ? "" : ChatColor.GRAY + " - " + description));
        }
        for (CommandNode child : children.values()) commands.addAll(child.getSubCommands(sender, false));
        if (print && !commands.isEmpty()) {
            String line = ChatColor.BLUE.toString() + ChatColor.STRIKETHROUGH + StringUtils.repeat("-", 35);
            sender.sendMessage(line);
            for (String command : commands) sender.sendMessage(ChatColor.RED + " " + command);
            sender.sendMessage(line);
        }
        return commands;
    }

    public Set<String> getRealAliases() {
        aliases.remove(name);
        return aliases;
    }

    public String getFullLabel() {
        LinkedList<String> path = new LinkedList<>();
        for (CommandNode node = this; node != null; node = node.parent) {
            if (node.name != null) path.addFirst(node.name);
        }
        if (!path.isEmpty()) path.removeFirst();
        return String.join(" ", path).trim();
    }

    public String getUsageForHelpTopic() {
        return method == null ? "" : "/" + getFullLabel() + " " + ChatColor.stripColor(getUsage().toOldMessageFormat());
    }
}
