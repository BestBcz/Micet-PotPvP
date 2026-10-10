package eu.bcz.micetpvp.listener;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.Micet.botduel.BotIdentityBridge;
import eu.bcz.micetpvp.match.wins.MatchWinService;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

import redis.clients.jedis.Jedis;

public final class RankedMatchQualificationListener implements Listener {

    // Changed from potpvp: to revilspvp:
    public static final String KEY_PREFIX = "revilspvp:rankedMatchQualification:";
    public static final int MIN_MATCH_WINS = 10;
    private static final Map<UUID, Long> rankedMatchQualificationWins = new ConcurrentHashMap<>();

    public static int getWinsNeededToQualify(UUID playerUuid) {
        return (int) Math.max(0L, MIN_MATCH_WINS - rankedMatchQualificationWins.getOrDefault(playerUuid, 0L));
    }

    public static boolean isQualified(UUID playerUuid) {
        return rankedMatchQualificationWins.getOrDefault(playerUuid, 0L) >= MIN_MATCH_WINS;
    }

    public static void cacheWins(UUID uuid, long wins) {
        rankedMatchQualificationWins.put(uuid, Math.max(0L, wins));
    }

    @EventHandler(priority = EventPriority.LOWEST) // LOWEST runs first
    public void onAsyncPlayerPreLogin(AsyncPlayerPreLoginEvent event) {
        UUID uuid = event.getUniqueId();
        rankedMatchQualificationWins.remove(uuid);
        try {
            if (BotIdentityBridge.queryRegisteredBot(uuid)) return;
            try (Jedis jedis = MicetPvP.getInstance().redis.getLocalJedisPool().getResource()) {
                String existing = jedis.get(KEY_PREFIX + uuid);
                cacheWins(uuid, existing == null ? 0L : Long.parseLong(existing));
            }
        } catch (RuntimeException error) {
            MicetPvP.getInstance().getLogger().log(Level.WARNING, "Could not verify ranked qualification for " + uuid, error);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR) // MONITOR runs last
    public void onPlayerQuit(PlayerQuitEvent event) {
        rankedMatchQualificationWins.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        rankedMatchQualificationWins.remove(uuid);
        MatchWinService wins = MicetPvP.getInstance().getMatchWinService();
        if (wins != null) wins.refreshQualification(uuid);
    }

    @Command(names = {"rmqRead"}, permission = "op")
    public static void rmqRead(Player sender, @Param(name="target",defaultValue="self") Player target) {
        sender.sendMessage(ChatColor.DARK_PURPLE + "Wins: " + ChatColor.GRAY.toString() + rankedMatchQualificationWins.getOrDefault(target.getUniqueId(), 0L));
        sender.sendMessage(ChatColor.DARK_PURPLE + "Qualified: " + ChatColor.GRAY.toString() + isQualified(target.getUniqueId()));
    }

    @Command(names = {"rmqSet"}, permission = "op")
    public static void rmqSet(Player sender, @Param(name="target") Player target, @Param(name="count") int count) {
        MatchWinService wins = MicetPvP.getInstance().getMatchWinService();
        if (count < 0 || wins == null || !wins.isReady()) {
            sender.sendMessage(ChatColor.RED + "胜场数必须非负，且胜场迁移必须已完成。");
            return;
        }
        wins.setQualification(target.getUniqueId(), count, updated -> sender.sendMessage(updated
                ? ChatColor.GOLD + "Updated!" : ChatColor.RED + "无法为 bot 设置排位资格。"));
    }

    @Command(names = {"rmqImport"}, permission = "op")
    public static void rmqImport(Player sender) {
        sender.sendMessage(ChatColor.YELLOW + "旧比赛明细导入已停用，首次启动会自动迁移。matches 总胜场不能作为排位资格胜场。");
    }

}
