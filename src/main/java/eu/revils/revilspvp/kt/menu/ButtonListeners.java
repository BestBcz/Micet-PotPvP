package eu.revils.revilspvp.kt.menu;

import eu.bcz.micetpvp.MicetPvP;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

public final class ButtonListeners implements Listener {
    @EventHandler(priority = EventPriority.MONITOR)
    public void onButtonPress(InventoryClickEvent event) {
        Player player = (Player) event.getWhoClicked();
        Menu menu = Menu.getCurrentlyOpenedMenus().get(player.getName());
        if (menu == null) return;
        int raw = event.getRawSlot();
        ClickType click = event.getClick();
        if (menu.getReadOnly()) {
            event.setCancelled(true);
            if (raw >= 0 && raw < event.getView().getTopInventory().getSize()
                    && (click == ClickType.LEFT || click == ClickType.RIGHT)) {
                Button button = menu.getButtons().get(raw);
                if (button != null) button.clicked(player, raw, click, event.getView());
            }
            return;
        }

        boolean shift = click == ClickType.SHIFT_LEFT || click == ClickType.SHIFT_RIGHT;
        int slot = event.getSlot();
        Button button = menu.getButtons().get(slot);
        if (slot != raw || button == null) {
            if (shift) {
                event.setCancelled(true);
                if (event.getCurrentItem() != null && (slot != raw
                        ? menu.acceptsShiftClickedItem(player, event.getCurrentItem()) : menu.getNoncancellingInventory())) {
                    player.getOpenInventory().getTopInventory().addItem(event.getCurrentItem());
                    event.setCurrentItem(null);
                }
            }
            return;
        }

        boolean cancel = button.shouldCancel(player, slot, click);
        event.setCancelled(cancel || shift);
        if (!cancel && shift && event.getCurrentItem() != null) player.getInventory().addItem(event.getCurrentItem());
        button.clicked(player, slot, click, event.getView());
        if (Menu.getCurrentlyOpenedMenus().get(player.getName()) == menu && menu.getUpdateAfterClick()) {
            menu.openMenu(player);
        }
        if (event.isCancelled()) {
            Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), player::updateInventory, 1L);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onReadOnlyDrag(InventoryDragEvent event) {
        Menu menu = Menu.getCurrentlyOpenedMenus().get(event.getWhoClicked().getName());
        if (menu != null && menu.getReadOnly()) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInventoryClose(InventoryCloseEvent event) {
        Player player = (Player) event.getPlayer();
        Menu menu = Menu.getCurrentlyOpenedMenus().get(player.getName());
        if (menu == null) return;
        if (event.getView().getCursor() != null) {
            player.getInventory().addItem(event.getView().getCursor());
            event.getView().setCursor(null);
        }
        boolean manual = menu.getManualClose();
        menu.setManualClose(true);
        // onClose may open another menu, which must keep its own refresh task.
        Menu.cancelCheck(player);
        Menu.getCurrentlyOpenedMenus().remove(player.getName());
        menu.onClose(player, manual);
    }
}
