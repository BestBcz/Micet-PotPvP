package eu.bcz.micetpvp.lobby.menu;

import eu.bcz.micetpvp.locale.MenuText;

import com.google.common.base.Preconditions;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.validation.MicetPvPValidation;
import eu.revils.revilspvp.kt.menu.Button;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class SpectateButton extends Button {

    private final Match match;

    SpectateButton(Match match) {
        this.match = Preconditions.checkNotNull(match, "match");
    }

    @Override
    public String getName(Player player) {
        return ChatColor.YELLOW.toString() + ChatColor.BOLD + match.getSimpleDescription(false);
    }

    @Override
    public List<String> getDescription(Player player) {
        List<String> description = new ArrayList<>();
        MatchTeam teamA = match.getTeams().get(0);
        MatchTeam teamB = match.getTeams().get(1);

        if (match.isRanked()) {
            description.add(ChatColor.GRAY + " ▪ " + ChatColor.WHITE + MenuText.text(player, "ui.mode") + ChatColor.GRAY + ": " + ChatColor.GREEN + MenuText.text(player, "ui.ranked"));
        } else {
            description.add(ChatColor.GRAY + " ▪ " + ChatColor.WHITE + MenuText.text(player, "ui.mode") + ChatColor.GRAY + ": " + ChatColor.GREEN + MenuText.text(player, "ui.unranked"));
        }

        description.add("");
        description.add(ChatColor.GRAY + " ▪ " + ChatColor.WHITE + MenuText.text(player, "ui.kit") + ChatColor.GRAY + ": " + ChatColor.GREEN + match.getKitType().getMenuDisplayName());
        description.add(ChatColor.GRAY + " ▪ " + ChatColor.WHITE + MenuText.text(player, "ui.arena") + ChatColor.GRAY + ": " + ChatColor.GREEN + match.getArena().getSchematic());

        List<UUID> spectators = new ArrayList<>(match.getSpectators());
        // don't count actual players and players in silent mode.
        spectators.removeIf(uuid -> Bukkit.getPlayer(uuid) != null && Bukkit.getPlayer(uuid).hasMetadata("ModMode") || match.getPreviousTeam(uuid) != null);

        description.add(ChatColor.GRAY + " ▪ " + ChatColor.WHITE + MenuText.text(player, "ui.spectators") + ChatColor.GRAY + ": " + ChatColor.GREEN + spectators.size());

        if (match.getContext().isPartyFfa()) {
            description.add(ChatColor.AQUA + MenuText.text(player, "ui.party-ffa"));
            for (MatchTeam team : match.getTeams())
                for (UUID member : team.getAliveMembers())
                    description.add(ChatColor.AQUA + MicetPvP.getInstance().getUuidCache().name(member));
        } else if (teamA.getAliveMembers().size() != 1 || teamB.getAliveMembers().size() != 1) {
            description.add("");

            for (UUID member : teamA.getAliveMembers()) {
                description.add(ChatColor.AQUA + MicetPvP.getInstance().getUuidCache().name(member));
            }

            description.add(ChatColor.YELLOW + MenuText.text(player, "ui.vs"));

            for (UUID member : teamB.getAliveMembers()) {
                description.add(ChatColor.AQUA + MicetPvP.getInstance().getUuidCache().name(member));
            }
        }

        description.add("");
        description.add(ChatColor.YELLOW.toString() + ChatColor.UNDERLINE + MenuText.text(player, "ui.left-click-2") + ChatColor.YELLOW + MenuText.text(player, "ui.to-spectate-the-match"));

        return description;
    }

    @Override
    public Material getMaterial(Player player) {
        return Material.PAPER;
    }

    @Override
    public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
        if (!MicetPvPValidation.canUseSpectateItemIgnoreMatchSpectating(player)) {
            return;
        }

        Match currentlySpectating = MicetPvP.getInstance().getMatchHandler().getMatchSpectating(player);

        if (currentlySpectating != null) {
            currentlySpectating.removeSpectator(player, false);
        }

        match.addSpectator(player, null);
    }

}