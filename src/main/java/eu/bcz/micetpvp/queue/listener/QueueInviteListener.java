package eu.bcz.micetpvp.queue.listener;

import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.nomisplace.KbSelection;
import eu.bcz.micetpvp.nomisplace.NoMisplaceKb;
import eu.bcz.micetpvp.queue.QueueHandler;
import eu.bcz.micetpvp.queue.QueueItems;
import eu.bcz.micetpvp.queue.SoloMatchQueueEntry;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class QueueInviteListener implements Listener {

    private static final long INVITE_COOLDOWN_MILLIS = 60_000L;

    private final QueueHandler queueHandler;
    private final Map<UUID, Long> inviteCooldowns = new ConcurrentHashMap<>();

    public QueueInviteListener(QueueHandler queueHandler) {
        this.queueHandler = queueHandler;
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (!event.hasItem() || !event.getAction().name().contains("RIGHT_")) {
            return;
        }

        if (!event.getItem().isSimilar(QueueItems.QUEUE_INVITE_ITEM)) {
            return;
        }

        event.setCancelled(true);

        Player player = event.getPlayer();
        SoloMatchQueueEntry entry = queueHandler.getQueueEntry(player.getUniqueId());

        if (entry == null) {
            return;
        }

        long remaining = inviteCooldowns.getOrDefault(player.getUniqueId(), 0L) - System.currentTimeMillis();

        if (remaining > 0L) {
            long seconds = (remaining + 999L) / 1_000L;
            player.sendMessage(ChatColor.RED + "Please wait " + seconds + " seconds before sending another queue invite.");
            return;
        }

        KitType kitType = entry.getQueue().getKitType();
        String kitDisplayName = QueueHandler.getCleanKitDisplayName(kitType);
        String joinCommand = "/_queuejoin " + kitType.getId() + " "
                + (entry.getQueue().isRanked() ? "ranked" : "unranked");

        if (NoMisplaceKb.isKit(kitType)) {
            KbSelection kbSelection = entry.getKbSelection();
            if (!NoMisplaceKb.validateQueue(kitType, kbSelection, player)) {
                return;
            }
            kitDisplayName += "(" + kbSelection.getDisplayName() + ")";
            joinCommand += " " + kbSelection.getDisplayName();
        }

        if (eu.bcz.micetpvp.builduhc.BuildUhcRules.isKit(kitType)) {
            kitDisplayName += "(" + entry.getBuildUhcMode().getDisplayName() + ")";
            joinCommand += " " + entry.getBuildUhcMode().getCommandName();
        }

        inviteCooldowns.put(player.getUniqueId(), System.currentTimeMillis() + INVITE_COOLDOWN_MILLIS);

        TextComponent inviteMessage = new TextComponent("");
        inviteMessage.addExtra(new TextComponent(ChatColor.translateAlternateColorCodes('&',
                "&f\u6a21\u5f0f\uff1a&b" + kitDisplayName
                        + " &f\u5f53\u524d\u6709\u4eba\u6b63\u5728\u5339\u914d\uff0c&f\u70b9\u51fb ")));

        TextComponent joinButton = new TextComponent(ChatColor.translateAlternateColorCodes('&', "&b&l[\u7acb\u5373\u52a0\u5165]"));
        joinButton.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, joinCommand));
        joinButton.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                new BaseComponent[] {
                        new TextComponent(ChatColor.GRAY + "\u70b9\u51fb\u52a0\u5165" + ChatColor.AQUA + "\u8fd9\u4e2a\u961f\u5217")
                }));
        inviteMessage.addExtra(joinButton);

        for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
            onlinePlayer.spigot().sendMessage(inviteMessage);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        inviteCooldowns.remove(event.getPlayer().getUniqueId());
    }
}
