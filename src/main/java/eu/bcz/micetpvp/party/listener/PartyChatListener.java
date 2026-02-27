package eu.bcz.micetpvp.party.listener;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.party.Party;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PartyChatListener implements Listener {

    private final Map<UUID, Long> canUsePartyChat = new ConcurrentHashMap<>();

    @EventHandler(ignoreCancelled = true)
    public void onAsyncPlayerChat(AsyncPlayerChatEvent event) {
        if (!event.getMessage().startsWith("@")) {
            return;
        }

        event.setCancelled(true);

        Player player = event.getPlayer();
        String message = event.getMessage().substring(1).trim();
        Party party = MicetPvP.getInstance().getPartyHandler().getParty(player);

        if (party == null) {
            player.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.chat.not-in-party"));
            return;
        }

        if (canUsePartyChat.getOrDefault(player.getUniqueId(), 0L) > System.currentTimeMillis()) {
            player.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.chat.cooldown"));
            return;
        }

        String prefix = party.isLeader(player.getUniqueId())
                ? MicetPvP.getInstance().getMessageConfig().get("party.chat.prefix-leader")
                : MicetPvP.getInstance().getMessageConfig().get("party.chat.prefix-member");

        String format = MicetPvP.getInstance().getMessageConfig().get("party.chat.format")
                .replace("<prefix>", prefix)
                .replace("<player>", player.getName())
                .replace("<message>", message);

        party.message(format);

        canUsePartyChat.put(player.getUniqueId(), System.currentTimeMillis() + 2_000);
        MicetPvP.getInstance().getLogger().info("[Party Chat] " + player.getName() + ": " + message);
    }

}