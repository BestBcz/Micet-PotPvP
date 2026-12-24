package eu.bcz.micetpvp.party.listener;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.event.EventScope;
import eu.bcz.micetpvp.event.menu.HostEventMenu;
import eu.bcz.micetpvp.locale.MenuText;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.party.PartyHandler;
import eu.bcz.micetpvp.party.PartyItems;
import eu.bcz.micetpvp.party.command.PartyInfoCommand;
import eu.bcz.micetpvp.party.command.PartyLeaveCommand;
import eu.bcz.micetpvp.party.menu.PartyGamesMenu;
import eu.bcz.micetpvp.party.menu.otherparties.OtherPartiesMenu;
import eu.bcz.micetpvp.util.ItemListener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerInteractEvent;

public final class PartyItemListener extends ItemListener {

    public PartyItemListener(PartyHandler partyHandler) {
        addHandler(PartyItems.LEAVE_PARTY_ITEM, PartyLeaveCommand::partyLeave);
        addHandler(PartyItems.PARTY_MATCHES_ITEM, player -> {
            Party party = partyHandler.getParty(player);
            if (party == null || !party.isLeader(player.getUniqueId())) {
                MenuText.send(player, "event.party-only-leader");
                return;
            }
            new PartyGamesMenu().openMenu(player);
        });
        addHandler(PartyItems.PARTY_EVENTS_ITEM, player -> {
            Party party = partyHandler.getParty(player);
            if (party == null || !party.isLeader(player.getUniqueId())) {
                MenuText.send(player, "event.party-only-leader");
                return;
            }
            new HostEventMenu(EventScope.PARTY).openMenu(player);
        });
        addHandler(PartyItems.OTHER_PARTIES_ITEM, p -> new OtherPartiesMenu().openMenu(p));
    }

    // this item changes based on who your party leader is,
    // so we have to manually implement this one.
    @EventHandler
    public void fastPartyIcon(PlayerInteractEvent event) {
        if (!event.hasItem() || !event.getAction().name().contains("RIGHT_")) {
            return;
        }

        if (event.getItem().getType() != PartyItems.ICON_TYPE) {
            return;
        }

        boolean permitted = canUseButton.getOrDefault(event.getPlayer().getUniqueId(), 0L) < System.currentTimeMillis();

        if (permitted) {
            Player player = event.getPlayer();
            Party party = MicetPvP.getInstance().getPartyHandler().getParty(player);

            if (party != null && PartyItems.icon(party).isSimilar(event.getItem())) {
                event.setCancelled(true);
                PartyInfoCommand.partyInfo(player, player);
            }

            canUseButton.put(player.getUniqueId(), System.currentTimeMillis() + 500);
        }
    }

}
