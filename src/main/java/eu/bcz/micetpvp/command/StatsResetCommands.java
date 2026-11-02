package eu.bcz.micetpvp.command;

import java.util.UUID;

import eu.bcz.micetpvp.MicetPvP;
import eu.revils.revilspvp.kt.menu.menus.ConfirmMenu;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import com.google.common.base.Objects;

import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;

public class StatsResetCommands {
    private static String REDIS_PREFIX = "MicetPvP:statsResetToken:";

    @Command(names = {"statsreset addtoken"}, permission = "op", async = true)
    public static void addToken(CommandSender sender, @Param(name = "player") String playerName, @Param(name = "amount") int amount) {
        UUID uuid = MicetPvP.getInstance().uuidCache.uuid(playerName);

        if (uuid == null) {
            sender.sendMessage(ChatColor.RED + "Unable to locate '" + playerName + "'.");
            return;
        }

        addTokens(uuid, amount);
        sender.sendMessage(ChatColor.GREEN + "Added " + amount + " token" + (amount == 1 ? "" : "s") + " to " + MicetPvP.getInstance().getUuidCache().name(uuid) + ".");
    }

    @Command(names = {"statsreset"}, permission = "", async = true)
    public static void reset(Player sender) {
        int tokens = getTokens(sender.getUniqueId());
        if (tokens <= 0) {
            sender.sendMessage(ChatColor.RED + "You need at least one token to reset your stats.");
            return;
        }

        Bukkit.getScheduler().runTask(MicetPvP.getInstance(), () -> {
            new ConfirmMenu("menu.stats-reset", (reset) -> {
                if (!reset) {
                    sender.sendMessage(ChatColor.RED + "Stats reset aborted.");
                    return null;
                }

                Bukkit.getScheduler().runTaskAsynchronously(MicetPvP.getInstance(), () -> {
                    MicetPvP.getInstance().getEloHandler().resetElo(sender.getUniqueId());
                    removeTokens(sender.getUniqueId(), 1);
                    sender.sendMessage(ChatColor.GREEN + "Reset your stats! Used one token. " + tokens + " token" + (tokens == 1 ? "" : "s") + " left.");
                });

                return null;
            }).openMenu(sender);
        });
    }

    private static int getTokens(UUID player) {
        if (eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy.isBot(player)) return 0;
        return MicetPvP.getInstance().redis.runBackboneRedisCommand((redis) -> {
            return Integer.valueOf(Objects.firstNonNull(redis.get(REDIS_PREFIX + player.toString()), "0"));
        });
    }

    private static void addTokens(UUID player, int amountBy) {
        if (eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy.isBot(player)) return;
        MicetPvP.getInstance().redis.runBackboneRedisCommand((redis) -> {
            eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy.write(player, () -> redis.incrBy(REDIS_PREFIX + player.toString(), amountBy));
            return null;
        });
    }

    public static void removeTokens(UUID player, int amountBy) {
        if (eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy.isBot(player)) return;
        MicetPvP.getInstance().redis.runBackboneRedisCommand((redis) -> {
            eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy.write(player, () -> redis.decrBy(REDIS_PREFIX + player.toString(), amountBy));
            return null;
        });
    }
}
