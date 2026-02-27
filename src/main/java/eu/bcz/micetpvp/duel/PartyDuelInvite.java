package eu.bcz.micetpvp.duel;

import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.party.Party;

public final class PartyDuelInvite extends DuelInvite<Party> {

    public PartyDuelInvite(Party sender, Party target, KitType kitTypes) {
        super(sender, target, kitTypes);
    }

}