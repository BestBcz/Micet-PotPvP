package eu.revils.revilspvp.kt.command.bukkit;

import eu.bcz.micetpvp.MicetPvP;
import eu.revils.revilspvp.kt.command.CommandCompat;
import eu.revils.revilspvp.kt.command.CommandNode;
import eu.revils.revilspvp.kt.command.data.argument.ArgumentProcessor;
import eu.revils.revilspvp.kt.command.data.argument.Arguments;
import eu.revils.revilspvp.kt.command.data.flag.Flag;
import eu.revils.revilspvp.kt.command.data.parameter.ParameterData;
import eu.revils.revilspvp.kt.command.data.parameter.ParameterType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import lombok.Getter;
import org.apache.commons.lang.StringUtils;
import org.apache.commons.lang.exception.ExceptionUtils;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandException;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginIdentifiableCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

public final class ExtendedCommand extends Command implements PluginIdentifiableCommand {
    @Getter private final CommandNode node;
    private final JavaPlugin plugin;

    public ExtendedCommand(CommandNode node, JavaPlugin plugin) {
        super(node.getName(), "", "/", new ArrayList<>(node.getRealAliases()));
        this.node = node;
        this.plugin = plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    private String withoutNamespace(String input) {
        return input.replace(plugin.getName().toLowerCase(Locale.ROOT) + ":", "");
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        String[] input = new String[args.length + 1];
        input[0] = withoutNamespace(label);
        System.arraycopy(args, 0, input, 1, args.length);
        Arguments arguments = new ArgumentProcessor().process(input);
        CommandNode target = node.findCommand(arguments);
        if (!target.canUse(sender)) {
            sender.sendMessage(target.getHidden() ? CommandCompat.INSTANCE.getUnknownCommandMessage()
                    : ChatColor.RED + "No permission.");
            return true;
        }

        String realLabel = target.getFullLabel() + " ";
        Runnable task = () -> {
            try {
                if (!target.invoke(sender, arguments)) target.getUsage(realLabel).send(sender);
            } catch (CommandException e) {
                e.printStackTrace();
                target.getUsage(realLabel).send(sender);
                sender.sendMessage(ChatColor.RED + "An error occurred while processing your command.");
                if (sender.isOp()) sendStackTrace(sender, e);
            }
        };
        if (target.getAsync()) plugin.getServer().getScheduler().runTaskAsynchronously(plugin, task);
        else task.run();
        return true;
    }

    public List<String> tabComplete(CommandSender sender, String cmdLine) {
        if (!(sender instanceof Player)) return Collections.emptyList();
        String line = withoutNamespace(cmdLine).replaceFirst("^/+", "");
        boolean trailing = line.endsWith(" ");
        int space = line.indexOf(' ');
        // Resolve completed subcommands before the argument parser consumes tokens.
        if (space >= 0) {
            CommandNode current = node.getCommand(line.substring(0, space));
            if (current == null) current = node;
            String argumentLine = line.substring(space + 1).trim();
            String[] words = argumentLine.isEmpty() ? new String[0] : argumentLine.split("\\s+");
            int count = trailing ? words.length : Math.max(0, words.length - 1);
            String partial = count == words.length ? "" : words[count];
            for (int i = 0; i < count && current != null; i++) current = current.getCommand(words[i]);
            if (current != null && current.canUse(sender)) {
                List<String> matches = children(current, sender, partial);
                if (!matches.isEmpty()) return matches;
            }
        }

        String[] raw = line.split(" ", -1);
        Arguments arguments = new ArgumentProcessor().process(raw);
        CommandNode target = node.findCommand(arguments);
        if (!target.canUse(sender)) return Collections.emptyList();
        List<String> args = arguments.getArguments();
        int index = trailing ? args.size() : Math.max(0, args.size() - 1);
        List<String> completions = children(target, sender, args.isEmpty() ? "" : args.get(args.size() - 1));
        if (!completions.isEmpty()) return completions;

        String last = raw[raw.length - 1];
        if (!trailing && last.equalsIgnoreCase(target.getName())) return completions;
        if ("-".equals(last) || Flag.FLAG_PATTERN.matcher(last).matches()) {
            for (String flag : target.getValidFlags()) completions.add("-" + flag);
            if (!completions.isEmpty()) return completions;
        }

        List<ParameterData> params = target.getPositionalParameters();
        int parameterIndex = Math.max(0, index - 1);
        if (parameterIndex >= params.size()) return completions;
        ParameterData param = params.get(parameterIndex);
        try {
            ParameterType<?> type = MicetPvP.getInstance().commandHandler.getParameterType(param.getType());
            if (type != null) {
                String prefix = index >= args.size() || args.get(index).equalsIgnoreCase(target.getName())
                        ? "" : args.get(index).trim();
                for (String suggestion : type.tabComplete((Player) sender, param.getTabCompleteFlags(), prefix)) {
                    if (StringUtils.startsWithIgnoreCase(suggestion, prefix)) completions.add(suggestion);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return completions;
    }

    private List<String> children(CommandNode parent, CommandSender sender, String prefix) {
        return parent.getChildren().values().stream()
                .filter(child -> child.canUse(sender) && StringUtils.startsWithIgnoreCase(child.getName(), prefix))
                .map(CommandNode::getName).distinct().collect(Collectors.toList());
    }

    private void sendStackTrace(CommandSender sender, Exception exception) {
        sender.sendMessage(ChatColor.RED + "Message: " + ExceptionUtils.getRootCauseMessage(exception));
        Throwable cause = exception.getCause();
        String type = cause == null ? "" : cause.getClass().getName();
        String details = cause == null || cause.getStackTrace().length == 0 ? "" : cause.getStackTrace()[0].toString();
        sender.sendMessage(ChatColor.RED + "Exception: " + type);
        sender.sendMessage(ChatColor.RED + "Details:");
        sender.sendMessage(ChatColor.RED.toString() + details);
    }
}
