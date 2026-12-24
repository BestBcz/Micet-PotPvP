package eu.bcz.micetpvp.event.mode;

import eu.bcz.micetpvp.event.EventConfig;
import eu.bcz.micetpvp.event.EventConfig.LootTier;
import eu.bcz.micetpvp.event.EventConfig.SkywarsTypeConfig;
import eu.bcz.micetpvp.event.EventSession;
import eu.bcz.micetpvp.event.EventState;
import eu.bcz.micetpvp.event.EventTeam;
import eu.bcz.micetpvp.event.EventType;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Chest;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerPickupItemEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Skywars event mode: island survival with YAML-driven tiered chest loot, building inside bounds,
 * crafting, and instant-primed TNT.
 */
public final class SkywarsMode extends AbstractSurvivalMode {

    private final Set<Location> openedChests = new HashSet<>();
    private final Random random = new Random();

    @Override
    public EventType getType() {
        return EventType.SKYWARS;
    }

    @Override
    public void onBlockPlace(EventSession session, BlockPlaceEvent event) {
        Player player = event.getPlayer();
        if (!isActiveFighter(session, player)) {
            return;
        }
        if (session.getArena() == null || !session.getArena().getBounds().contains(event.getBlock())) {
            event.setCancelled(true);
            return;
        }
        if (event.getBlock().getType() == Material.CHEST) {
            openedChests.add(event.getBlock().getLocation());
        }
        event.setCancelled(false);
        if (event.getBlock().getType() == Material.TNT) {
            TNTPrimed tnt = event.getBlock().getWorld().spawn(event.getBlock().getLocation(), TNTPrimed.class);
            tnt.setFuseTicks(30);
            event.getBlock().setType(Material.AIR);
        }
    }

    @Override
    public void onBlockBreak(EventSession session, BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (!isActiveFighter(session, player)) {
            return;
        }
        if (session.getArena() == null || !session.getArena().getBounds().contains(event.getBlock())) {
            event.setCancelled(true);
            return;
        }
        if (event.getBlock().getType() == Material.CHEST
                && openedChests.add(event.getBlock().getLocation())) {
            List<ItemStack> loot = generateChestLoot(session, player, event.getBlock().getLocation());
            event.setCancelled(true);
            event.getBlock().setType(Material.AIR);
            for (ItemStack item : loot) {
                event.getBlock().getWorld().dropItemNaturally(event.getBlock().getLocation(), item);
            }
            return;
        }
        event.setCancelled(false);
    }

    @Override
    public void onInventoryOpen(EventSession session, InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player)) {
            return;
        }
        if (!(event.getInventory().getHolder() instanceof Chest)) {
            return;
        }
        Player player = (Player) event.getPlayer();
        if (!isActiveFighter(session, player)) {
            event.setCancelled(true);
            return;
        }
        Chest chest = (Chest) event.getInventory().getHolder();
        if (openedChests.add(chest.getLocation())) {
            List<ItemStack> loot = generateChestLoot(session, player, chest.getLocation());
            Inventory inv = event.getInventory();
            for (ItemStack item : loot) {
                int slot = pickEmptySlot(inv);
                inv.setItem(slot, item);
            }
        }
    }

    @Override
    public void onInventoryClick(EventSession session, InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player && isActiveFighter(session, (Player) event.getWhoClicked())) {
            event.setCancelled(false);
        }
    }

    @Override
    public void onDropItem(EventSession session, PlayerDropItemEvent event) {
        if (isActiveFighter(session, event.getPlayer())) {
            event.setCancelled(false);
        }
    }

    @Override
    public void onPickupItem(EventSession session, PlayerPickupItemEvent event) {
        if (isActiveFighter(session, event.getPlayer())) {
            event.setCancelled(false);
        }
    }

    @Override
    public void onPrepareCraft(EventSession session, PrepareItemCraftEvent event) {
        if (!event.getViewers().isEmpty()
                && event.getViewers().get(0) instanceof Player
                && isActiveFighter(session, (Player) event.getViewers().get(0))
                && event.getRecipe() != null) {
            event.getInventory().setResult(event.getRecipe().getResult());
        }
    }

    @Override
    public void onCraft(EventSession session, CraftItemEvent event) {
        if (event.getWhoClicked() instanceof Player && isActiveFighter(session, (Player) event.getWhoClicked())) {
            event.setCancelled(false);
        }
    }

    @Override
    public void onEnd(EventSession session) {
        openedChests.clear();
        super.onEnd(session);
    }

    private boolean isActiveFighter(EventSession session, Player player) {
        if (session.getState() != EventState.RUNNING || session.isSpectator(player.getUniqueId())) {
            return false;
        }
        EventTeam team = getTeam(player.getUniqueId());
        return team != null && team.isFighting() && !team.isEliminated(player.getUniqueId());
    }

    private List<ItemStack> generateChestLoot(EventSession session, Player opener, Location chestLocation) {
        EventConfig config = session.getManager().getConfig();
        SkywarsTypeConfig typeConfig = config.getSkywarsType(session.getOptions().getSkywarsType());
        LootTier tier = SkywarsLootGenerator.resolveTier(
                chestLocation,
                session.getArena() == null ? null : session.getArena().getEventSpawns(),
                config.getSkywarsBuffedDistance(),
                config.getSkywarsGodlyDistance());
        return SkywarsLootGenerator.generate(opener, typeConfig, tier, random);
    }

    private int pickEmptySlot(Inventory inv) {
        int size = inv.getSize();
        for (int attempt = 0; attempt < 16; attempt++) {
            int slot = random.nextInt(size);
            if (inv.getItem(slot) == null) {
                return slot;
            }
        }
        return random.nextInt(size);
    }
}
