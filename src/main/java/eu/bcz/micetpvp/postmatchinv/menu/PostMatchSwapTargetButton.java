package eu.bcz.micetpvp.postmatchinv.menu;

import com.google.common.base.Preconditions;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.history.MatchHistoryRecord;
import eu.bcz.micetpvp.postmatchinv.PostMatchPlayer;
import eu.revils.revilspvp.kt.menu.Button;
import net.minecraft.util.com.google.common.collect.ImmutableList;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;

import java.util.List;
import java.util.UUID;

final class PostMatchSwapTargetButton extends Button {

    private final PostMatchPlayer newTarget;
    private final MatchHistoryRecord record;

    PostMatchSwapTargetButton(MatchHistoryRecord record, UUID target) {
        this.record = record;
        this.newTarget = Preconditions.checkNotNull(record.getPlayers().get(target), "newTarget");
    }

    @Override
    public String getName(Player player) {
        return ChatColor.GREEN + "View " + newTarget.getLastUsername() + "'s inventory";
    }

    @Override
    public List<String> getDescription(Player player) {
        return ImmutableList.of(
            "",
            ChatColor.YELLOW + "Swap your view to " + newTarget.getLastUsername() + "'s inventory"
        );
    }

    @Override
    public Material getMaterial(Player player) {
        return Material.PAPER;
    }

    @Override
    public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
        MicetPvP.getInstance().getMatchHistoryService().openRecord(player, record.getMatchId(), newTarget.getPlayerUuid());
    }

}
