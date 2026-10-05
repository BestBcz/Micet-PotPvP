package eu.bcz.micetpvp.duel;

import java.util.UUID;

import eu.bcz.micetpvp.kittype.KitType;
import org.bukkit.entity.Player;

public final class PlayerDuelInvite extends DuelInvite<UUID> {

    public PlayerDuelInvite(Player sender, Player target, KitType kitType) {
        this(sender, target, kitType, null);
    }
    public PlayerDuelInvite(Player sender, Player target, KitType kitType, java.util.Set<String> range) {
        this(sender, target, kitType, range, null);
    }
    public PlayerDuelInvite(Player sender, Player target, KitType kitType, java.util.Set<String> range,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection) {
        this(sender, target, kitType, range, kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode.NORMAL);
    }

    public PlayerDuelInvite(Player sender, Player target, KitType kitType, java.util.Set<String> range,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
        super(sender.getUniqueId(), target.getUniqueId(), kitType, range, kbSelection, mode);
    }

}
