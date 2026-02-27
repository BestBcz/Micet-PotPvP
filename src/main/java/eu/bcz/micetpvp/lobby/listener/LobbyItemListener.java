package eu.bcz.micetpvp.lobby.listener;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.command.ManageCommand;
import eu.bcz.micetpvp.follow.command.UnfollowCommand;
import eu.bcz.micetpvp.lobby.LobbyHandler;
import eu.bcz.micetpvp.lobby.LobbyItems;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.party.command.PartyCreateCommand;
import eu.bcz.micetpvp.setting.command.SettingsCommand;
import eu.bcz.micetpvp.setting.menu.SettingsMenu;
import eu.bcz.micetpvp.util.ItemListener;
import eu.bcz.micetpvp.validation.MicetPvPValidation;
import eu.bcz.micetpvp.lobby.menu.SpectateMenu;
import eu.bcz.micetpvp.lobby.menu.StatisticsMenu;

import org.bukkit.ChatColor;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class LobbyItemListener extends ItemListener {

    private final Map<UUID, Long> canUseRandomSpecItem = new HashMap<>();

    public LobbyItemListener(LobbyHandler lobbyHandler) {
        addHandler(LobbyItems.MANAGE_ITEM, p -> {
            PartyCreateCommand.partyCreate(p);
        });

        addHandler(LobbyItems.PLAYER_SETTINGS, p -> {
            SettingsCommand.settings(p);
        });

        addHandler(LobbyItems.DISABLE_SPEC_MODE_ITEM, player -> {
            if (lobbyHandler.isInLobby(player)) {
                lobbyHandler.setSpectatorMode(player, false);
            }
        });

        addHandler(LobbyItems.ENABLE_SPEC_MODE_ITEM, player -> {
            if (lobbyHandler.isInLobby(player) && MicetPvPValidation.canUseSpectateItem(player)) {
                lobbyHandler.setSpectatorMode(player, true);
            }
        });

        addHandler(LobbyItems.SPECTATE_MENU_ITEM, player -> {
            if (MicetPvPValidation.canUseSpectateItemIgnoreMatchSpectating(player)) {
                new SpectateMenu().openMenu(player);
            }
        });

        addHandler(LobbyItems.SPECTATE_RANDOM_ITEM, player -> {
            MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();

            if (!MicetPvPValidation.canUseSpectateItemIgnoreMatchSpectating(player)) {
                return;
            }

            if (canUseRandomSpecItem.getOrDefault(player.getUniqueId(), 0L) > System.currentTimeMillis()) {
                player.sendMessage(ChatColor.RED + "Please wait before doing this again!");
                return;
            }

            List<Match> matches = new ArrayList<>(matchHandler.getHostedMatches());
            matches.removeIf(m -> m.isSpectator(player.getUniqueId()) || m.getState() == MatchState.ENDING);

            if (matches.isEmpty()) {
                player.sendMessage(ChatColor.RED + "There are no matches available to spectate.");
            } else {
                Match currentlySpectating = matchHandler.getMatchSpectating(player);
                Match newSpectating = matches.get(ThreadLocalRandom.current().nextInt(matches.size()));

                if (currentlySpectating != null) {
                    currentlySpectating.removeSpectator(player, false);
                }

                newSpectating.addSpectator(player, null);
                canUseRandomSpecItem.put(player.getUniqueId(), System.currentTimeMillis() + 3_000L);
            }
        });
        addHandler(LobbyItems.PLAYER_STATISTICS, player -> {
            new StatisticsMenu().openMenu(player);
        });

        addHandler(LobbyItems.PLAYER_SETTINGS, player -> {
            new SettingsMenu().openMenu(player);
        });

        addHandler(LobbyItems.UNFOLLOW_ITEM, UnfollowCommand::unfollow);

        addHandler(LobbyItems.MICET_MENU, player -> {
            new eu.bcz.micetpvp.Micet.MicetMenu().openMenu(player);
        });

        addHandler(LobbyItems.MICET_SETTINGS, player -> {
            new eu.bcz.micetpvp.Micet.SettingsMenu().openMenu(player);
        });
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        canUseRandomSpecItem.remove(event.getPlayer().getUniqueId());
    }

}