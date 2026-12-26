package eu.revils.revilspvp.kt.command.bukkit;

import eu.revils.revilspvp.kt.command.CommandNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Server;
import org.bukkit.command.Command;
import org.bukkit.command.CommandException;
import org.bukkit.command.CommandSender;
import org.bukkit.command.SimpleCommandMap;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;

public final class ExtendedCommandMap extends SimpleCommandMap {
    public ExtendedCommandMap(Server server) {
        super(server);
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String cmdLine) {
        int space = cmdLine.indexOf(' ');
        if (space < 0) {
            List<String> completions = new ArrayList<>();
            String prefix = sender instanceof Player ? "/" : "";
            for (Map.Entry<String, Command> entry : knownCommands.entrySet()) {
                String name = entry.getKey();
                if (!StringUtil.startsWithIgnoreCase(name, cmdLine)) continue;
                Command command = entry.getValue();
                if (command instanceof ExtendedCommand) {
                    CommandNode root = ((ExtendedCommand) command).getNode();
                    CommandNode node = root.getCommand(name);
                    if (node == null) node = root;
                    if (node.hasCommands() ? node.getSubCommands(sender, false).isEmpty() : !node.canUse(sender)) continue;
                } else if (!command.testPermissionSilent(sender)) {
                    continue;
                }
                completions.add(prefix + name);
            }
            completions.sort(String.CASE_INSENSITIVE_ORDER);
            return completions;
        }

        String name = cmdLine.substring(0, space);
        Command target = getCommand(name);
        if (target == null || !target.testPermissionSilent(sender)) return null;
        try {
            String argLine = cmdLine.substring(space + 1);
            List<String> result = target instanceof ExtendedCommand
                    ? ((ExtendedCommand) target).tabComplete(sender, cmdLine)
                    : target.tabComplete(sender, name, argLine.isEmpty() ? new String[0] : argLine.split(" "));
            if (result == null) return null;
            List<String> sorted = new ArrayList<>(result);
            sorted.sort(String.CASE_INSENSITIVE_ORDER);
            return sorted;
        } catch (CommandException e) {
            throw e;
        } catch (Throwable e) {
            throw new CommandException("Unhandled exception executing tab-completer for '" + cmdLine + "' in " + target, e);
        }
    }
}
