package eu.bcz.micetpvp.lobby.menu;

import eu.bcz.micetpvp.locale.MenuText;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.setting.Setting;
import eu.bcz.micetpvp.setting.SettingHandler;
import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.pagination.PaginatedMenu;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class SpectateMenu extends PaginatedMenu {
    
    public SpectateMenu() {
        setAutoUpdate(true);
    }
    
    @Override
    public String getPrePaginatedTitle(Player player) {
        return MenuText.text(player, "ui.spectate-a-match");
    }
    
    @Override
    public Map<Integer, Button> getAllPagesButtons(Player player) {
        SettingHandler settingHandler = MicetPvP.getInstance().getSettingHandler();
        Map<Integer, Button> buttons = new HashMap<>();
        int i = 0;
        
        for (Match match : MicetPvP.getInstance().getMatchHandler().getHostedMatches()) {
            // players can view this menu while spectating
            if (match.isSpectator(player.getUniqueId())) {
                continue;
            }
            
            if (match.getState() == MatchState.ENDING || match.getState() == MatchState.TERMINATED) {
                continue;
            }
            
            if (!MicetPvP.getInstance().getTournamentHandler().isInTournament(match)) {
                int numTotalPlayers = 0;
                int numSpecDisabled = 0;
                
                for (MatchTeam team : match.getTeams()) {
                    for (UUID member : team.getAliveMembers()) {
                        Player memberPlayer = Bukkit.getPlayer(member);
                        if (memberPlayer == null) {
                            continue;
                        }
                        numTotalPlayers++;
                        
                        if (!settingHandler.getSetting(memberPlayer, Setting.ALLOW_SPECTATORS)) {
                            numSpecDisabled++;
                        }
                    }
                }
                
                // if >= 50% of participants have spectators disabled
                // we won't render this match in the menu
                if (numTotalPlayers == 0 || (float) numSpecDisabled / (float) numTotalPlayers >= 0.5) {
                    continue;
                }
            }
            
            buttons.put(i++, new SpectateButton(match));
        }
        
        return buttons;
    }

    // we lock the size of this inventory at full, otherwise we'll have
    // issues if it 'grows' into the next line while it's open (say we open
    // the menu with 8 entries, then it grows to 11 [and onto the second row]
    // - this breaks things)
    @Override
    public int size(@NotNull Map<Integer, ? extends Button> buttons) {
        return 9 * 6;
    }
    
}