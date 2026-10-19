package eu.bcz.micetpvp.rematch.listener;

import eu.bcz.micetpvp.rematch.RematchHandler;
import eu.bcz.micetpvp.rematch.RematchItems;
import eu.bcz.micetpvp.util.ItemListener;

public final class RematchItemListener extends ItemListener {
    public RematchItemListener(RematchHandler rematchHandler) {
        addHandler(RematchItems.REQUEST_REMATCH_ITEM, rematchHandler::handleAction);
        addHandler(RematchItems.SENT_REMATCH_ITEM, rematchHandler::handleAction);
        addHandler(RematchItems.ACCEPT_REMATCH_ITEM, rematchHandler::handleAction);
    }
}
