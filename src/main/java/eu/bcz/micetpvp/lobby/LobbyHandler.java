package eu.bcz.micetpvp.lobby;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.follow.FollowHandler;
import eu.bcz.micetpvp.follow.command.UnfollowCommand;
import eu.bcz.micetpvp.lobby.listener.LobbyGeneralListener;
import eu.bcz.micetpvp.lobby.listener.LobbyItemListener;
import eu.bcz.micetpvp.lobby.listener.LobbyParkourListener;
import eu.bcz.micetpvp.lobby.listener.LobbySpecModeListener;
import eu.bcz.micetpvp.util.InventoryUtils;
import eu.bcz.micetpvp.util.PatchedPlayerUtils;
import eu.bcz.micetpvp.util.VisibilityUtils;

import net.frozenorb.qlib.nametag.FrozenNametagHandler;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class LobbyHandler {

    /**
     * Stores players who are in "spectator mode", which gives them fly mode
     * and a different lobby hotbar. This setting is purely cosmetic, it doesn't
     * change what a player can/can't do (with the exception of not giving them
     * certain clickable items - but that's just a UX decision)
     */
    private final Set<UUID> spectatorMode = new HashSet<>();
    private final Map<UUID, Long> returnedToLobby = new HashMap<>();

    public LobbyHandler() {
        Bukkit.getPluginManager().registerEvents(new LobbyGeneralListener(this), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new LobbyItemListener(this), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new LobbySpecModeListener(), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new LobbyParkourListener(), MicetPvP.getInstance());
    }

    /**
     * Returns a player to the main lobby. This includes performing
     * the teleport, clearing their inventory, updating their nametag,
     * etc. etc.
     * 
     * @param player the player who is to be returned
     */
    public void returnToLobby(Player player) {
        returnToLobbySkipItemSlot(player);
        player.getInventory().setHeldItemSlot(0);
    }

    private void returnToLobbySkipItemSlot(Player player) {
        prepareLobby(player);
        // Match teardown can still own the inventory until the next ticks.
        InventoryUtils.resetInventoryDelayed(player);
    }

    public void joinLobby(Player player) {
        prepareLobby(player);
        LobbyUtils.initializeHotbar(player);
        player.getInventory().setHeldItemSlot(0);
    }

    private void prepareLobby(Player player) {
        if (MicetPvP.getInstance().getPostMatchItemController() != null)
            MicetPvP.getInstance().getPostMatchItemController().forget(player);
        player.setMisplaceKit(null);
        player.teleport(getLobbyLocation());

        FrozenNametagHandler.reloadPlayer(player);
        FrozenNametagHandler.reloadOthersFor(player);

        // Delayed nametag refresh to ensure match handler has fully removed the player
        // Fixes: name color from match (e.g. gray for dead) persisting in lobby
        Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> {
            if (player.isOnline()) {
                FrozenNametagHandler.reloadPlayer(player);
                FrozenNametagHandler.reloadOthersFor(player);
            }
        }, 2L);

        VisibilityUtils.updateVisibility(player);
        PatchedPlayerUtils.resetInventory(player, GameMode.SURVIVAL, true);
        player.setGameMode(GameMode.SURVIVAL);
        player.setMaximumNoDamageTicks(20);
        PatchedPlayerUtils.setKnockbackProfile(player, null);

        returnedToLobby.put(player.getUniqueId(), System.currentTimeMillis());
    }

    public long getLastLobbyTime(Player player) {
        return returnedToLobby.getOrDefault(player.getUniqueId(), 0L);
    }

    public boolean isInLobby(Player player) {
        if (player == null) return false;
        MicetPvP plugin = MicetPvP.getInstance();
        if (plugin.getMatchHandler() != null && plugin.getMatchHandler().isPlayingOrSpectatingMatch(player)) return false;
        return plugin.getEventManager() == null || !plugin.getEventManager().isInEventArena(player);
    }

    public boolean isInSpectatorMode(Player player) {
        return spectatorMode.contains(player.getUniqueId());
    }

    public void setSpectatorMode(Player player, boolean mode) {
        boolean changed;

        if (mode) {
            changed = spectatorMode.add(player.getUniqueId());
        } else {
            FollowHandler followHandler = MicetPvP.getInstance().getFollowHandler();
            followHandler.getFollowing(player).ifPresent(i -> UnfollowCommand.unfollow(player));

            changed = spectatorMode.remove(player.getUniqueId());
        }

        if (changed) {
            InventoryUtils.resetInventoryNow(player);

            if (!mode) {
                returnToLobbySkipItemSlot(player);
            }
        }
    }

    public Location getLobbyLocation() {
        Location spawn = Bukkit.getWorlds().get(0).getSpawnLocation();
        spawn.add(0.5, 0, 0.5); // 'prettify' so players spawn in middle of block
        return spawn;
    }

}
