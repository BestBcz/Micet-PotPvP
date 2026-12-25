package eu.bcz.micetpvp.match.listener;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.event.EventManager;
import eu.bcz.micetpvp.event.EventSession;
import eu.bcz.micetpvp.event.menu.TournamentLiveMatchesMenu;
import eu.bcz.micetpvp.event.mode.TournamentMode;
import eu.bcz.micetpvp.locale.MenuText;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchUtils;
import eu.bcz.micetpvp.match.SpectatorItems;
import eu.bcz.micetpvp.match.command.LeaveCommand;
import eu.bcz.micetpvp.setting.Setting;
import eu.bcz.micetpvp.setting.SettingHandler;
import eu.bcz.micetpvp.util.FancyPlayerInventory;
import eu.bcz.micetpvp.util.ItemListener;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public final class SpectatorItemListener extends ItemListener {

    private final Map<UUID, Long> toggleVisiblityUsable = new ConcurrentHashMap<>();

    public SpectatorItemListener(MatchHandler matchHandler) {
        setPreProcessPredicate(matchHandler::isSpectatingMatch);

        Consumer<Player> toggleSpectatorsConsumer = player -> {
            SettingHandler settingHandler = MicetPvP.getInstance().getSettingHandler();
            UUID playerUuid = player.getUniqueId();
            boolean togglePermitted = toggleVisiblityUsable.getOrDefault(playerUuid, 0L) < System.currentTimeMillis();

            if (!togglePermitted) {
                player.sendMessage(ChatColor.RED + "Please wait before doing this again!");
                return;
            }

            boolean enabled = !settingHandler.getSetting(player, Setting.VIEW_OTHER_SPECTATORS);
            settingHandler.updateSetting(player, Setting.VIEW_OTHER_SPECTATORS, enabled);

            if (enabled) {
                player.sendMessage(ChatColor.GREEN + "Now showing other spectators.");
            } else {
                player.sendMessage(ChatColor.RED + "Now hiding other spectators.");
            }

            MatchUtils.resetInventory(player);
            toggleVisiblityUsable.put(playerUuid, System.currentTimeMillis() + 3_000L);
        };

        addHandler(SpectatorItems.RETURN_TO_LOBBY_ITEM, LeaveCommand::leave);
        addHandler(SpectatorItems.LEAVE_PARTY_ITEM, LeaveCommand::leave);
        addHandler(SpectatorItems.SHOW_SPECTATORS_ITEM, toggleSpectatorsConsumer);
        addHandler(SpectatorItems.HIDE_SPECTATORS_ITEM, toggleSpectatorsConsumer);
        addHandler(SpectatorItems.TOURNAMENT_NEXT_MATCH_ITEM, player -> {
            Match current = matchHandler.getMatchSpectating(player);
            EventManager eventManager = MicetPvP.getInstance().getEventManager();
            EventSession tournament = eventManager == null ? null : eventManager.getTournamentForMatch(current);
            if (tournament != null && tournament.getMode() instanceof TournamentMode) {
                ((TournamentMode) tournament.getMode()).switchToNextMatch(tournament, player, current);
            } else {
                MenuText.send(player, "event.tournament-spec-no-other-match");
            }
        });
        addHandler(SpectatorItems.TOURNAMENT_MATCH_MENU_ITEM, player -> {
            Match current = matchHandler.getMatchSpectating(player);
            EventManager eventManager = MicetPvP.getInstance().getEventManager();
            EventSession tournament = eventManager == null ? null : eventManager.getTournamentForMatch(current);
            if (tournament != null && tournament.getMode() instanceof TournamentMode) {
                new TournamentLiveMatchesMenu(tournament).openMenu(player);
            } else {
                MenuText.send(player, "event.no-active-tournament");
            }
        });
    }

    @EventHandler
    public void onPlayerInteractEntity(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Player)) {
            return;
        }

        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        Match clickerMatch = matchHandler.getMatchSpectating(event.getPlayer());
        Player clicker = event.getPlayer();

        if (clickerMatch == null || clickerMatch.isRespawning(clicker)) {
            return;
        }

        if (clicker.getItemInHand() != null && clicker.getItemInHand().getType() != org.bukkit.Material.AIR) {
            return;
        }

        Player clicked = (Player) event.getRightClicked();
        event.setCancelled(true);
        if (FancyPlayerInventory.open(clicked, clicker)) {
            clicker.sendMessage(ChatColor.AQUA + "Opening inventory of: " + clicked.getName());
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        toggleVisiblityUsable.remove(event.getPlayer().getUniqueId());
    }

}
