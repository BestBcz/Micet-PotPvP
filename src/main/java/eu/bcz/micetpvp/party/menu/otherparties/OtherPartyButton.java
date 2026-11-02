package eu.bcz.micetpvp.party.menu.otherparties;

import eu.bcz.micetpvp.locale.MenuText;

import com.google.common.base.Preconditions;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.duel.command.DuelCommand;
import eu.bcz.micetpvp.party.Party;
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

final class OtherPartyButton extends Button {

    private final Party party;

    OtherPartyButton(Party party) {
        this.party = Preconditions.checkNotNull(party, "party");
    }

    @Override
    public String getName(Player player) {
        return ChatColor.AQUA + MicetPvP.getInstance().getUuidCache().name(party.getLeader()) + MenuText.text(player, "ui.s-team");
    }

    @Override
    public List<String> getDescription(Player player) {
        List<String> description = new ArrayList<>();

        description.add("");
        description.add(MenuText.text(player, "ui.members"));

        for (UUID member : party.getMembers()) {
            ChatColor color = party.isLeader(member) ? ChatColor.AQUA : ChatColor.WHITE;
            description.add(ChatColor.GRAY + " - " + color + MicetPvP.getInstance().getUuidCache().name(member));
        }

        description.add("");
        description.add(ChatColor.AQUA.toString() + ChatColor.UNDERLINE + MenuText.text(player, "ui.left-click-2") + ChatColor.GRAY + MenuText.text(player, "ui.to-duel") + ChatColor.WHITE + MicetPvP.getInstance().getUuidCache().name(party.getLeader()) + ChatColor.GRAY + MenuText.text(player, "ui.s-team-2"));

        return description;
    }

    @Override
    public Material getMaterial(Player player) {
        return Material.SKULL_ITEM;
    }

    @Override
    public byte getDamageValue(Player player) {
        return (byte) 3;
    }

    @Override
    public int getAmount(Player player) {
        return party.getMembers().size();
    }

    @Override
    public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
        Party senderParty = MicetPvP.getInstance().getPartyHandler().getParty(player);

        if (senderParty == null) {
            return;
        }

        if (senderParty.isLeader(player.getUniqueId())) {
            DuelCommand.duel(player, Bukkit.getPlayer(party.getLeader()));
        } else {
            player.sendMessage(ChatColor.RED + "Only the leader can duel other parties!");
        }
    }

}
