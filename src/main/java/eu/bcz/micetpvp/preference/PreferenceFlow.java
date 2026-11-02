package eu.bcz.micetpvp.preference;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.arena.menu.select.SelectArenaMenu;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.Micet.botduel.*;
import eu.revils.revilspvp.kt.util.Callback;
import org.bukkit.*;
import org.bukkit.entity.Player;
import java.util.*;
import java.util.function.*;
public final class PreferenceFlow {
    private PreferenceFlow() {}
    public interface BotStart { void start(Set<String> range, BotDifficulty difficulty, int latency,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection); }
    public static void bot(Player player, KitType kit, IntSupplier size, BooleanSupplier valid, BotStart start, Runnable back) {
        bot(player, kit, size, valid, (range, difficulty, latency, kb, mode) ->
                start.start(range, difficulty, latency, kb), back);
    }
    public interface BotModeStart { void start(Set<String> range, BotDifficulty difficulty, int latency,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode mode); }
    public static void bot(Player player, KitType kit, IntSupplier size, BooleanSupplier valid, BotModeStart start, Runnable back) {
        maps(player, kit, size, valid, range -> botWithRange(player, kit, size, valid, start, back, range), back);
    }
    private static void botWithRange(Player player, KitType kit, IntSupplier size, BooleanSupplier valid,
            BotModeStart start, Runnable back, Set<String> range) {
        new SelectBotDifficultyMenu(kit, difficulty -> {
            if (!valid.getAsBoolean()) return;
            latency(player, kit, difficulty, latency -> {
                if (!valid.getAsBoolean()) return;
                if (Collections.disjoint(range, available(kit, size.getAsInt()))) {
                    player.sendMessage(ChatColor.RED + "所选地图已失效，请重新选择。");
                    new SelectArenaMenu(kit, size, valid,
                            updated -> botWithRange(player, kit, size, valid, start, back, updated), back, "menu.select-map").openMenu(player);
                    return;
                }
                eu.bcz.micetpvp.match.MatchOptionFlow.choose(player, kit, (selection, mode) -> {
                    if (!valid.getAsBoolean() || !eu.bcz.micetpvp.nomisplace.NoMisplaceKb.validate(kit, selection, player)) return;
                    player.closeInventory(); start.start(range, difficulty, latency, selection, mode);
                });
            }, () -> botWithRange(player, kit, size, valid, start, back, range));
        }, true, () -> new SelectArenaMenu(kit, size, valid,
                updated -> botWithRange(player, kit, size, valid, start, back, updated), back, "menu.select-map").openMenu(player)).openMenu(player);
    }
    public static boolean duelPlayersReady(Player initiator, Collection<UUID> participants) {
        MicetPvP plugin = MicetPvP.getInstance();
        for (UUID uuid : participants) {
            Player player = Bukkit.getPlayer(uuid);
            eu.bcz.micetpvp.match.Match match = player == null ? null : plugin.getMatchHandler().getMatchPlayingOrSpectating(player);
            if (player == null || !player.isOnline() || plugin.getQueueHandler().isQueued(uuid)
                    || BotDuelHandler.getInstance().hasPendingParticipant(uuid, null)
                    || (match != null && match.getState() != eu.bcz.micetpvp.match.MatchState.ENDING
                        && match.getState() != eu.bcz.micetpvp.match.MatchState.TERMINATED)
                    || (match == null && !plugin.getLobbyHandler().isInLobby(player))) {
                initiator.sendMessage(ChatColor.RED + "参赛玩家状态已变更，请稍后重试。"); return false;
            }
        }
        return true;
    }
    public static boolean validateRange(Player player, KitType kit, int size, Set<String> range) {
        if (range == null) return true;
        if (Collections.disjoint(range, available(kit, size))) {
            player.sendMessage(ChatColor.RED + "所选地图已失效，请重新选择地图。"); return false;
        }
        if (!MicetPvP.getInstance().getArenaHandler().hasUnusedArena(s ->
                range.contains(s.getName()) && MatchHandler.isEligibleSchematic(kit, s, size))) {
            player.sendMessage(ChatColor.RED + "所选地图全部被占用，请稍后重试。"); return false;
        }
        return true;
    }
    public static Set<String> available(KitType kit, int size) {
        Set<String> names = new LinkedHashSet<>();
        MicetPvP.getInstance().getArenaHandler().getSchematics().stream()
                .filter(s -> MatchHandler.isEligibleSchematic(kit, s, size)).forEach(s -> names.add(s.getName()));
        return names;
    }
    public static void maps(Player player, KitType kit, IntSupplier size, BooleanSupplier valid,
            Callback<Set<String>> callback, Runnable back) {
        if (!valid.getAsBoolean() || !MicetPvP.getInstance().getPreferenceHandler().ready(player)) return;
        PlayerPreferences preferences = MicetPvP.getInstance().getPreferenceHandler().get(player);
        Set<String> range = preferences.selection(kit.getId(), available(kit, size.getAsInt()));
        if (preferences.getHiddenModes().contains(kit.getId()) && !range.isEmpty()) {
            callback.callback(PlayerPreferences.snapshot(range)); return;
        }
        if (range.isEmpty() && preferences.getMaps().containsKey(kit.getId()))
            player.sendMessage(ChatColor.RED + "保存的地图范围已失效，请重新选择。");
        new SelectArenaMenu(kit, size, valid, callback, back, "menu.select-map").openMenu(player);
    }
    public static void latency(Player player, KitType kit, BotDifficulty difficulty, Callback<Integer> callback, Runnable back) {
        if (!MicetPvP.getInstance().getPreferenceHandler().ready(player)) return;
        PlayerPreferences preferences = MicetPvP.getInstance().getPreferenceHandler().get(player);
        if (!preferences.isShowLatency()) { callback.callback(preferences.getLatency()); return; }
        new SelectBotLatencyMenu(kit, difficulty, value -> {
            if (MicetPvP.getInstance().getPreferenceHandler().update(player, p -> p.withLatency(value, p.isShowLatency()))) callback.callback(value);
        }, back).openMenu(player);
    }
}
