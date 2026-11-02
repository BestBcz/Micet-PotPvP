package eu.bcz.micetpvp.duel.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.MicetPvPLang;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.kittype.menu.select.SelectKitTypeMenu;
import eu.bcz.micetpvp.lobby.LobbyHandler;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.party.PartyHandler;
import eu.bcz.micetpvp.validation.MicetPvPValidation;
import eu.bcz.micetpvp.duel.DuelHandler;
import eu.bcz.micetpvp.duel.DuelInvite;
import eu.bcz.micetpvp.duel.PartyDuelInvite;
import eu.bcz.micetpvp.duel.PlayerDuelInvite;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class DuelCommand {

    @Command(names = { "duel", "1v1" }, permission = "")
    public static void duel(Player sender, @Param(name = "player") Player target) {
        if (sender == target) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("duel.cannot-duel-self"));
            return;
        }

        PartyHandler partyHandler = MicetPvP.getInstance().getPartyHandler();
        LobbyHandler lobbyHandler = MicetPvP.getInstance().getLobbyHandler();

        Party senderParty = partyHandler.getParty(sender);
        Party targetParty = partyHandler.getParty(target);

        if (senderParty != null && targetParty != null) {
            // party dueling party (legal)
            if (!MicetPvPValidation.canSendDuel(senderParty, targetParty, sender)) {
                return;
            }

            new SelectKitTypeMenu(kitType -> {
                sender.closeInventory();

                // reassign these fields so that any party changes
                // (kicks, etc) are reflectednow
                Party newSenderParty = partyHandler.getParty(sender);
                Party newTargetParty = partyHandler.getParty(target);

                if (newSenderParty != null && newTargetParty != null) {
                    if (newSenderParty.isLeader(sender.getUniqueId())) {
                        eu.bcz.micetpvp.preference.PreferenceFlow.maps(sender, kitType,
                                () -> newSenderParty.getMembers().size() + newTargetParty.getMembers().size(),
                                () -> partyHandler.getParty(sender) == newSenderParty && partyHandler.getParty(target) == newTargetParty
                                        && newSenderParty.isLeader(sender.getUniqueId()) && !kitType.isHidden()
                                        && MicetPvPValidation.canSendDuel(newSenderParty, newTargetParty, sender),
                                range -> eu.bcz.micetpvp.match.MatchOptionFlow.choose(sender, kitType,
                                        (kb, mode) -> duel(sender, newSenderParty, newTargetParty, kitType, range, kb, mode)),
                                () -> duel(sender, target));
                    } else {
                        sender.sendMessage(MicetPvPLang.NOT_LEADER_OF_PARTY);
                    }
                }
            }, "menu.select-kit-type").openMenu(sender);
        } else if (senderParty == null && targetParty == null) {
            // player dueling player (legal)
            if (!MicetPvPValidation.canSendDuel(sender, target)) {
                return;
            }

            if (target.hasPermission("revilspvp.famous")
                    && System.currentTimeMillis() - lobbyHandler.getLastLobbyTime(target) < 3_000) {
                sender.sendMessage(
                        ChatColor.RED + target.getName() + " just returned to the lobby, please wait a moment.");
                return;
            }

            new SelectKitTypeMenu(kitType -> {
                sender.closeInventory();
                eu.bcz.micetpvp.preference.PreferenceFlow.maps(sender, kitType, () -> 2,
                        () -> sender.isOnline() && target.isOnline() && !kitType.isHidden()
                                && !partyHandler.hasParty(sender) && !partyHandler.hasParty(target)
                                && MicetPvPValidation.canSendDuel(sender, target),
                        range -> eu.bcz.micetpvp.match.MatchOptionFlow.choose(sender, kitType,
                                (kb, mode) -> duel(sender, target, kitType, range, kb, mode)), () -> duel(sender, target));
            }, "menu.select-kit-type").openMenu(sender);
        } else if (senderParty == null) {
            // player dueling party (illegal)
            sender.sendMessage(ChatColor.RED + "You must create a party to duel " + target.getName() + "'s party.");
        } else {
            // party dueling player (illegal)
            sender.sendMessage(ChatColor.RED + "You must leave your party to duel " + target.getName() + ".");
        }
    }

    public static boolean duel(Player sender, Player target, KitType kitType) {
        return duel(sender, target, kitType, null);
    }
    public static boolean duel(Player sender, Player target, KitType kitType, java.util.Set<String> range) {
        return duel(sender, target, kitType, range, null);
    }
    public static boolean duel(Player sender, Player target, KitType kitType, java.util.Set<String> range,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection) {
        return duel(sender, target, kitType, range, kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode.NORMAL);
    }

    public static boolean duel(Player sender, Player target, KitType kitType, java.util.Set<String> range,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
        if (!eu.bcz.micetpvp.nomisplace.NoMisplaceKb.validate(kitType, kbSelection, sender)) return false;
        if (!sender.isOnline() || !target.isOnline() || kitType.isHidden()
                || MicetPvP.getInstance().getPartyHandler().hasParty(sender)
                || MicetPvP.getInstance().getPartyHandler().hasParty(target)
                || !eu.bcz.micetpvp.preference.PreferenceFlow.duelPlayersReady(sender,
                    java.util.Arrays.asList(sender.getUniqueId(), target.getUniqueId()))) return false;
        if (!MicetPvPValidation.canSendDuel(sender, target)) {
            return false;
        }

        DuelHandler duelHandler = MicetPvP.getInstance().getDuelHandler();
        DuelInvite autoAcceptInvite = duelHandler.findInvite(target, sender);

        // if two players duel each other for the same thing automatically
        // accept it to make their life a bit easier.
        if (autoAcceptInvite != null && autoAcceptInvite.getKitType() == kitType
                && autoAcceptInvite.getBuildUhcMode() == mode
                && java.util.Objects.equals(autoAcceptInvite.getKbSelection(), kbSelection)) {
            AcceptCommand.accept(sender, target);
            return true;
        }

        DuelInvite alreadySentInvite = duelHandler.findInvite(sender, target);

        if (alreadySentInvite != null) {
            if (alreadySentInvite.getKitType() == kitType
                    && alreadySentInvite.getBuildUhcMode() == mode
                    && java.util.Objects.equals(alreadySentInvite.getKbSelection(), kbSelection)) {
                sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("duel.already-invited"));
                return false;
            } else {
                // if an invite was already sent (with a different kit type)
                // just delete it (so /accept will accept the 'latest' invite)
                duelHandler.removeInvite(alreadySentInvite);
            }
        }

        target.sendMessage(MicetPvP.getInstance().getMessageConfig().get("duel.received-invite")
                .replace("<sender>", sender.getName())
                .replace("<kit>", kitType.getDisplayName()));
        if (range != null) target.sendMessage(ChatColor.GRAY + "地图: " + String.join(", ", range));
        if (kbSelection != null) target.sendMessage(ChatColor.GRAY + "KB: " + kbSelection.getDisplayName());
        if (eu.bcz.micetpvp.builduhc.BuildUhcRules.isKit(kitType))
            target.sendMessage(ChatColor.GRAY + "玩法: " + mode.getDisplayName());
        target.spigot().sendMessage(createInviteNotification(sender.getName()));

        sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("duel.sent-invite"));
        duelHandler.insertInvite(new PlayerDuelInvite(sender, target, kitType, range, kbSelection, mode));
        return true;
    }

    public static void duel(Player sender, Party senderParty, Party targetParty, KitType kitType) {
        duel(sender, senderParty, targetParty, kitType, null);
    }
    public static void duel(Player sender, Party senderParty, Party targetParty, KitType kitType, java.util.Set<String> range) {
        duel(sender, senderParty, targetParty, kitType, range, null);
    }
    public static void duel(Player sender, Party senderParty, Party targetParty, KitType kitType,
            java.util.Set<String> range, eu.bcz.micetpvp.nomisplace.KbSelection kbSelection) {
        duel(sender, senderParty, targetParty, kitType, range, kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode.NORMAL);
    }

    public static void duel(Player sender, Party senderParty, Party targetParty, KitType kitType,
            java.util.Set<String> range, eu.bcz.micetpvp.nomisplace.KbSelection kbSelection,
            eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
        if (!eu.bcz.micetpvp.nomisplace.NoMisplaceKb.validate(kitType, kbSelection, sender)) return;
        if (kitType.isHidden() || !sender.isOnline()
                || MicetPvP.getInstance().getPartyHandler().getParty(sender) != senderParty
                || !senderParty.isLeader(sender.getUniqueId())) return;
        if (!eu.bcz.micetpvp.party.replay.PartyReplayHandler.getInstance().validate(
                new eu.bcz.micetpvp.match.MatchContext(eu.bcz.micetpvp.match.MatchKind.PARTY_VS_PARTY, senderParty, targetParty), sender, null)) return;
        if (!MicetPvPValidation.canSendDuel(senderParty, targetParty, sender)) {
            return;
        }

        DuelHandler duelHandler = MicetPvP.getInstance().getDuelHandler();
        DuelInvite autoAcceptInvite = duelHandler.findInvite(targetParty, senderParty);
        String targetPartyLeader = MicetPvP.getInstance().getUuidCache().name(targetParty.getLeader());

        // if two players duel each other for the same thing automatically
        // accept it to make their life a bit easier.
        if (autoAcceptInvite != null && autoAcceptInvite.getKitType() == kitType
                && autoAcceptInvite.getBuildUhcMode() == mode
                && java.util.Objects.equals(autoAcceptInvite.getKbSelection(), kbSelection)) {
            AcceptCommand.accept(sender, Bukkit.getPlayer(targetParty.getLeader()));
            return;
        }

        DuelInvite alreadySentInvite = duelHandler.findInvite(senderParty, targetParty);

        if (alreadySentInvite != null) {
            if (alreadySentInvite.getKitType() == kitType
                    && alreadySentInvite.getBuildUhcMode() == mode
                    && java.util.Objects.equals(alreadySentInvite.getKbSelection(), kbSelection)) {
                sender.sendMessage(
                        ChatColor.translateAlternateColorCodes('&', "&cThat party has already been invited."));
                return;
            } else {
                // if an invite was already sent (with a different kit type)
                // just delete it (so /accept will accept the 'latest' invite)
                duelHandler.removeInvite(alreadySentInvite);
            }
        }

        targetParty.message(ChatColor.translateAlternateColorCodes('&', "&3" + sender.getName() + "&7 has sent a ''"
                + kitType.getDisplayName() + "&7'' duel request, type &3/duel accept " + sender.getName() + "&7."));
        if (range != null) targetParty.message(ChatColor.GRAY + "地图: " + String.join(", ", range));
        if (kbSelection != null) targetParty.message(ChatColor.GRAY + "KB: " + kbSelection.getDisplayName());
        if (eu.bcz.micetpvp.builduhc.BuildUhcRules.isKit(kitType))
            targetParty.message(ChatColor.GRAY + "玩法: " + mode.getDisplayName());
        Bukkit.getPlayer(targetParty.getLeader()).spigot().sendMessage(createInviteNotification(sender.getName()));

        sender.sendMessage(ChatColor.translateAlternateColorCodes('&', "&bYou have sent a match request!"));
        duelHandler.insertInvite(new PartyDuelInvite(senderParty, targetParty, kitType, range, kbSelection, mode));
    }

    private static TextComponent[] createInviteNotification(String sender) {
        TextComponent firstPart = new TextComponent((ChatColor.translateAlternateColorCodes('&',"'&8(&7Click Here&8) &7or type ")));
        TextComponent commandPart = new TextComponent((ChatColor.translateAlternateColorCodes('&',"&3/duel accept " + ChatColor.DARK_AQUA + sender)));
        TextComponent secondPart = new TextComponent((ChatColor.translateAlternateColorCodes('&'," &7 to accept the invite")));


        ClickEvent.Action runCommand = ClickEvent.Action.RUN_COMMAND;
        HoverEvent.Action showText = HoverEvent.Action.SHOW_TEXT;

        firstPart.setClickEvent(new ClickEvent(runCommand, "/accept " + sender));
        firstPart.setHoverEvent(
                new HoverEvent(showText,
                        new BaseComponent[] { new TextComponent(ChatColor.GREEN + "Click here to accept") }));

        commandPart.setClickEvent(new ClickEvent(runCommand, "/accept " + sender));
        commandPart.setHoverEvent(
                new HoverEvent(showText,
                        new BaseComponent[] { new TextComponent(ChatColor.GREEN + "Click here to accept") }));

        secondPart.setClickEvent(new ClickEvent(runCommand, "/accept " + sender));
        secondPart.setHoverEvent(
                new HoverEvent(showText,
                        new BaseComponent[] { new TextComponent(ChatColor.GREEN + "Click here to accept") }));

        return new TextComponent[] { firstPart, commandPart, secondPart };
    }

}
