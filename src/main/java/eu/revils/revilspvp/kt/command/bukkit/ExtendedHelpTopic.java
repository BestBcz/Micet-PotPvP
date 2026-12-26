package eu.revils.revilspvp.kt.command.bukkit;

import eu.revils.revilspvp.kt.command.CommandNode;
import java.util.Set;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.help.HelpTopic;

public final class ExtendedHelpTopic extends HelpTopic {
    private final CommandNode node;

    public ExtendedHelpTopic(CommandNode node, Set<String> aliases) {
        this.node = node;
        name = "/" + node.getName();
        String description = node.getDescription();
        shortText = description.substring(0, Math.min(32, description.length()));
        fullText = ChatColor.GOLD + "Description: " + ChatColor.WHITE + description
                + "\n" + ChatColor.GOLD + "Usage: " + ChatColor.WHITE + node.getUsageForHelpTopic();
        if (aliases != null && !aliases.isEmpty()) {
            fullText += "\n" + ChatColor.GOLD + "Aliases: " + ChatColor.WHITE + String.join(", ", aliases);
        }
    }

    @Override
    public boolean canSee(CommandSender sender) {
        return node.canUse(sender);
    }
}
