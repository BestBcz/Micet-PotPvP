package eu.bcz.micetpvp.duel;

import java.util.UUID;

import eu.bcz.micetpvp.kittype.KitType;
import org.bukkit.entity.Player;

public final class PlayerDuelInvite extends DuelInvite<UUID> {

    public PlayerDuelInvite(Player sender, Player target, KitType kitType) {
        this(sender, target, kitType, null);
    }
    public PlayerDuelInvite(Player sender, Player target, KitType kitType, java.util.Set<String> range) {
        super(sender.getUniqueId(), target.getUniqueId(), kitType, range);
    }

}