package eu.bcz.micetpvp.duel;

import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.party.Party;

public final class PartyDuelInvite extends DuelInvite<Party> {
    @lombok.Getter private final java.util.UUID senderLeader;

    public PartyDuelInvite(Party sender, Party target, KitType kitTypes) {
        this(sender, target, kitTypes, null);
    }
    public PartyDuelInvite(Party sender, Party target, KitType kit, java.util.Set<String> range) {
        super(sender, target, kit, range);
        senderLeader = sender.getLeader();
    }

}
