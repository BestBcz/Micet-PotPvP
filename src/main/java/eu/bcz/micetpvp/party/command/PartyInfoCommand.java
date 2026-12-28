package eu.bcz.micetpvp.party.command;

import com.google.common.base.Joiner;

import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.MicetPvPLang;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.util.LegacyFeedback;
import eu.bcz.micetpvp.util.PatchedPlayerUtils;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;

import org.bukkit.entity.Player;

public final class PartyInfoCommand {

    @Command(names = { "party info", "p info", "t info", "team info", "f info", "p i", "t i", "f i", "party i",
            "team i" }, permission = "")
    public static void partyInfo(Player sender, @Param(name = "player", defaultValue = "self") Player target) {
        Party party = MicetPvP.getInstance().getPartyHandler().getParty(target);

        if (party == null) {
            if (sender == target) {
                sender.sendMessage(MicetPvPLang.NOT_IN_PARTY);
            } else {
                sender.sendMessage(ChatColor.RED + target.getName() + " isn't in a party.");
            }

            return;
        }

        String leaderName = MicetPvP.getInstance().getUuidCache().name(party.getLeader());
        int memberCount = party.getMembers().size();
        String members = Joiner.on(", ").join(PatchedPlayerUtils.mapToNames(party.getMembers()));

        sender.sendMessage(ChatColor.GRAY + MicetPvPLang.LONG_LINE);

        String statusStr = "";
        String headerFormat = MicetPvP.getInstance().getMessageConfig().get("party.info.header")
                .replace("<player>", target.getName())
                .replace("<members>", String.valueOf(party.getMembers().size()))
                .replace("<max>", String.valueOf(Party.MAX_SIZE));

        switch (party.getAccessRestriction()) {
            case PUBLIC:
                statusStr = MicetPvP.getInstance().getMessageConfig().get("party.info.status-open");
                sender.sendMessage(headerFormat.replace("<status>", statusStr));
                break;
            case INVITE_ONLY:
                statusStr = MicetPvP.getInstance().getMessageConfig().get("party.info.status-invite");
                sender.sendMessage(headerFormat.replace("<status>", statusStr));
                break;
            case PASSWORD:
                statusStr = MicetPvP.getInstance().getMessageConfig().get("party.info.status-password");
                // leader can see password by hovering
                if (party.isLeader(sender.getUniqueId())) {
                    HoverEvent.Action showText = HoverEvent.Action.SHOW_TEXT;
                    BaseComponent[] passwordComponent = { new TextComponent(party.getPassword()) };

                    // Reconstruct header with hoverable part?
                    // The config has "<status>" placeholder.
                    // If I want to match the exact style "Password Protected [Hover]" where hover
                    // is a separate component...
                    // The original code appended [Hover] separately.
                    // I will construct a BaseComponent[] manually using the parts.

                    // Actually, simpler: just send the message normally if not leader or if leader
                    // just append the password/hover if I can.
                    // But if I want to strictly follow the config string:
                    // "Your Party [Password Protected...]"

                    // Let's try to parse the header format carefully.
                    // It's: &7<player>'s Party &6[<status>&7 - ...

                    // If I treat <status> as "Password Protected [Hover]", I can build a
                    // TextComponent for that.

                    TextComponent statusComponent = new TextComponent(statusStr);
                    statusComponent.setColor(ChatColor.RED);

                    TextComponent hoverComponent = new TextComponent(
                            " " + MicetPvP.getInstance().getMessageConfig().get("party.info.password-hover"));
                    hoverComponent.setHoverEvent(new HoverEvent(showText, passwordComponent));

                    statusComponent.addExtra(hoverComponent);

                    // Now replacing in the string... is hard with Components.
                    // I'll just fall back to manual construction for this specific case to preserve
                    // feature, but using config strings.

                    String[] parts = headerFormat.split("<status>");
                    if (parts.length > 0) {
                        TextComponent root = new TextComponent("");

                        // Parse first part (before status)
                        for (BaseComponent component : TextComponent.fromLegacyText(parts[0])) {
                            root.addExtra(component);
                        }

                        // Append status + hover
                        root.addExtra(statusComponent);

                        // Append rest
                        if (parts.length > 1) {
                            for (BaseComponent component : TextComponent.fromLegacyText(parts[1])) {
                                root.addExtra(component);
                            }
                        }

                        sender.spigot().sendMessage(root);
                    } else {
                        // Fallback
                        sender.sendMessage(headerFormat.replace("<status>", statusStr));
                    }

                } else {
                    sender.sendMessage(headerFormat.replace("<status>", statusStr));
                }

                break;
            default:
                break;
        }

        sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.info.leader-entry").replace("<leader>",
                leaderName));
        sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.info.members-entry")
                .replace("<count>", String.valueOf(memberCount))
                .replace("<members>", members));
        sender.sendMessage(ChatColor.GRAY + MicetPvPLang.LONG_LINE);
        LegacyFeedback.playOrb(sender);
    }

}