package eu.bcz.micetpvp.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.leaderboard.LeaderboardHologramHandler;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.Collection;

public final class LeaderboardHologramCommand {

    private LeaderboardHologramCommand() {
    }

    @Command(names = { "leaderboardhologram", "lbholo" }, permission = "op")
    public static void help(Player sender) {
        sender.sendMessage(ChatColor.AQUA + "Leaderboard hologram commands:");
        sender.sendMessage(ChatColor.GRAY + "/lbholo setglobal <id>" + ChatColor.WHITE + " - create/move Global Top 10 here");
        sender.sendMessage(ChatColor.GRAY + "/lbholo setkit <id> <kit>" + ChatColor.WHITE + " - create/move Kit Top 10 here");
        sender.sendMessage(ChatColor.GRAY + "/lbholo setrotating <id>" + ChatColor.WHITE + " - create/move a shared rotating Kit Top 10 here");
        sender.sendMessage(ChatColor.GRAY + "/lbholo remove <id>" + ChatColor.WHITE + " - remove a board");
        sender.sendMessage(ChatColor.GRAY + "/lbholo list" + ChatColor.WHITE + " - list active boards");
        sender.sendMessage(ChatColor.GRAY + "/lbholo reload" + ChatColor.WHITE + " - reload boards from config");
    }

    @Command(names = { "leaderboardhologram setglobal", "lbholo setglobal" }, permission = "op")
    public static void setGlobal(Player sender, @Param(name = "id") String id) {
        LeaderboardHologramHandler handler = requireHandler(sender);
        if (handler == null || !validateId(sender, id)) {
            return;
        }

        try {
            handler.saveGlobalBoard(id, placementLocation(sender));
            sender.sendMessage(ChatColor.GREEN + "Created Global ELO hologram '" + id + "' near your location.");
        } catch (IllegalArgumentException | IllegalStateException exception) {
            sender.sendMessage(ChatColor.RED + exception.getMessage());
        }
    }

    @Command(names = { "leaderboardhologram setkit", "lbholo setkit" }, permission = "op")
    public static void setKit(Player sender, @Param(name = "id") String id,
                              @Param(name = "kit") KitType kitType) {
        LeaderboardHologramHandler handler = requireHandler(sender);
        if (handler == null || !validateId(sender, id) || kitType == null) {
            return;
        }

        try {
            handler.saveKitBoard(id, kitType, placementLocation(sender));
            sender.sendMessage(ChatColor.GREEN + "Created " + kitType.getDisplayName()
                    + " ELO hologram '" + id + "' near your location.");
        } catch (IllegalArgumentException | IllegalStateException exception) {
            sender.sendMessage(ChatColor.RED + exception.getMessage());
        }
    }

    @Command(names = { "leaderboardhologram setrotating", "lbholo setrotating" }, permission = "op")
    public static void setRotating(Player sender, @Param(name = "id") String id) {
        LeaderboardHologramHandler handler = requireHandler(sender);
        if (handler == null || !validateId(sender, id)) {
            return;
        }

        try {
            handler.saveRotatingBoard(id, placementLocation(sender));
            sender.sendMessage(ChatColor.GREEN + "Created rotating ELO hologram '" + id
                    + "' near your location.");
        } catch (IllegalArgumentException | IllegalStateException exception) {
            sender.sendMessage(ChatColor.RED + exception.getMessage());
        }
    }

    @Command(names = { "leaderboardhologram remove", "lbholo remove" }, permission = "op")
    public static void remove(Player sender, @Param(name = "id") String id) {
        LeaderboardHologramHandler handler = requireHandler(sender);
        if (handler == null) {
            return;
        }

        if (handler.removeBoard(id)) {
            sender.sendMessage(ChatColor.GREEN + "Removed leaderboard hologram '" + id + "'.");
        } else {
            sender.sendMessage(ChatColor.RED + "No leaderboard hologram named '" + id + "' exists.");
        }
    }

    @Command(names = { "leaderboardhologram list", "lbholo list" }, permission = "op")
    public static void list(Player sender) {
        LeaderboardHologramHandler handler = requireHandler(sender);
        if (handler == null) {
            return;
        }

        Collection<String> descriptions = handler.getBoardDescriptions();
        if (descriptions.isEmpty()) {
            sender.sendMessage(ChatColor.YELLOW + "No valid leaderboard holograms are configured.");
            return;
        }

        sender.sendMessage(ChatColor.AQUA + "Active leaderboard holograms:");
        for (String description : descriptions) {
            sender.sendMessage(ChatColor.GRAY + "- " + ChatColor.WHITE + description);
        }
    }

    @Command(names = { "leaderboardhologram reload", "lbholo reload" }, permission = "op")
    public static void reload(Player sender) {
        LeaderboardHologramHandler handler = requireHandler(sender);
        if (handler == null) {
            return;
        }

        MicetPvP.getInstance().reloadConfig();
        MicetPvP.getInstance().getHologramService().reloadText();
        handler.reloadFromConfig();
        sender.sendMessage(ChatColor.GREEN + "Reloaded leaderboard holograms. Running: " + handler.isRunning());
    }

    private static LeaderboardHologramHandler requireHandler(Player sender) {
        MicetPvP plugin = MicetPvP.getInstance();
        LeaderboardHologramHandler handler = plugin == null ? null : plugin.getLeaderboardHologramHandler();
        if (handler == null || !handler.isHookAvailable()) {
            sender.sendMessage(ChatColor.RED + "The hologram service is not running.");
            return null;
        }
        return handler;
    }

    private static boolean validateId(Player sender, String id) {
        if (LeaderboardHologramHandler.isValidBoardId(id)) {
            return true;
        }
        sender.sendMessage(ChatColor.RED + "Board id must use 1-32 letters, numbers, '_' or '-'.");
        return false;
    }

    private static Location placementLocation(Player player) {
        Location location = player.getLocation();
        if (player.isOnGround()) {
            location.add(0.0, 1.2, 0.0);
        }
        return location;
    }
}
