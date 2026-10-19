package eu.bcz.micetpvp.rematch;

import org.bukkit.inventory.ItemStack;

/** A projection of the current invitation, never a second stored request state. */
public enum RematchButtonState {
    NONE, REQUEST, SENT, ACCEPT;

    public ItemStack createItem() {
        switch (this) {
            case REQUEST: return RematchItems.REQUEST_REMATCH_ITEM.clone();
            case SENT: return RematchItems.SENT_REMATCH_ITEM.clone();
            case ACCEPT: return RematchItems.ACCEPT_REMATCH_ITEM.clone();
            default: return null;
        }
    }
}
