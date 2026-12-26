package eu.revils.revilspvp.kt.menu;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.locale.MenuText;
import eu.revils.revilspvp.kt.util.Callback;
import eu.revils.revilspvp.kt.util.Reflections;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.Getter;
import lombok.Setter;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

public abstract class Menu {
    public static final String BAR = Button.BAR;
    @Getter @Setter private static HashMap<String, Menu> currentlyOpenedMenus = new HashMap<>();
    @Getter @Setter private static HashMap<String, BukkitRunnable> checkTasks = new HashMap<>();

    private final String staticTitle;
    @Getter @Setter private ConcurrentHashMap<Integer, Button> buttons = new ConcurrentHashMap<>();
    @Setter private boolean autoUpdate = true;
    @Setter private boolean updateAfterClick;
    @Setter private boolean placeholder = true;
    @Setter private boolean noncancellingInventory;
    @Setter private boolean readOnly;
    @Setter private boolean async;
    @Setter private boolean manualClose = true;

    public Menu() {
        this(" ");
    }

    public Menu(String title) {
        staticTitle = title;
    }

    public boolean getAutoUpdate() { return autoUpdate; }
    public boolean getUpdateAfterClick() { return updateAfterClick; }
    public boolean getPlaceholder() { return placeholder; }
    public boolean getNoncancellingInventory() { return noncancellingInventory; }
    public boolean getReadOnly() { return readOnly; }
    public boolean getAsync() { return async; }
    public boolean getManualClose() { return manualClose; }

    public abstract Map<Integer, Button> getButtons(Player player);

    public String getTitle(Player player) {
        return MenuText.resolve(player, staticTitle);
    }

    public void onOpen(Player player) {}
    public void onClose(Player player, boolean manualClose) {}

    private Inventory render(Player player, Map<Integer, Button> layout, int size) {
        Inventory inv = Bukkit.createInventory(player, size, ChatColor.translateAlternateColorCodes('&', getTitle(player)));
        if (placeholder) {
            Button filler = Button.placeholder(Material.STAINED_GLASS_PANE, (byte) 15, " ");
            for (int i = 0; i < size; i++) layout.putIfAbsent(i, filler);
        }
        layout.forEach((slot, button) -> inv.setItem(slot, button.getButtonItem(player)));
        return inv;
    }

    private void applyButtons(Map<Integer, Button> layout) {
        buttons.clear();
        buttons.putAll(layout);
    }

    public final void openMenu(Player player) {
        if (!async) {
            show(player, true);
            return;
        }
        MicetPvP plugin = MicetPvP.getInstance();
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                asyncLoadResources(loaded -> show(player, loaded));
            } catch (Exception e) {
                e.printStackTrace();
                show(player, false);
            }
        });
    }

    // Only resource loading may run off the server thread.
    private void show(Player player, boolean loaded) {
        if (!Bukkit.isPrimaryThread()) {
            MicetPvP plugin = MicetPvP.getInstance();
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> show(player, loaded), 1L);
            return;
        }
        if (!loaded) {
            player.sendMessage(ChatColor.RED + "Couldn't load menu...");
            return;
        }
        Map<Integer, Button> layout = new HashMap<>(getButtons(player));
        Inventory inv = render(player, layout, size(layout));
        try {
            if (player.getOpenInventory() != null) {
                Menu previous = currentlyOpenedMenus.get(player.getName());
                if (previous != null) previous.manualClose = false;
                player.closeInventory();
            }
            Object handle = Reflections.INSTANCE.getHandle(player);
            if (InventoryMethods.LEGACY != null) {
                InventoryMethods.LEGACY.invoke(player, inv, handle, 0);
            } else {
                String window = "minecraft:generic_9x" + Math.max(1, (inv.getSize() + 8) / 9);
                InventoryMethods.MODERN.invoke(player, inv, handle, window);
            }
            applyButtons(layout);
            update(player);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static final class InventoryMethods {
        private static final Method LEGACY = lookup(int.class);
        private static final Method MODERN = lookup(String.class);

        private static Method lookup(Class<?> windowType) {
            Reflections reflection = Reflections.INSTANCE;
            return reflection.getDeclaredMethod(true, reflection.getCRAFT_HUMAN_ENTITY_CLASS(),
                    "openCustomInventory", Inventory.class, reflection.getENTITY_PLAYER_CLASS(), windowType);
        }
    }

    public final void update(Player player) {
        cancelCheck(player);
        currentlyOpenedMenus.put(player.getName(), this);
        onOpen(player);
        if (currentlyOpenedMenus.get(player.getName()) != this) return;
        BukkitRunnable task = new BukkitRunnable() {
            @Override
            public void run() {
                if (!player.isOnline()) {
                    cancelCheck(player);
                    currentlyOpenedMenus.remove(player.getName());
                } else if (autoUpdate) {
                    refreshContents(player);
                }
            }
        };
        task.runTaskTimer(MicetPvP.getInstance(), 6L, 6L);
        checkTasks.put(player.getName(), task);
    }

    public static void cancelCheck(Player player) {
        BukkitRunnable task = checkTasks.remove(player.getName());
        if (task != null) task.cancel();
    }

    /** Keep the client window and cursor position when the inventory dimensions match. */
    public final void refreshInPlace(Player player) {
        if (!player.isOnline()) return;
        if (refreshContents(player)) player.updateInventory();
        else openMenu(player);
    }

    private boolean refreshContents(Player player) {
        if (currentlyOpenedMenus.get(player.getName()) != this) return false;
        InventoryView view = player.getOpenInventory();
        Inventory top = view == null ? null : view.getTopInventory();
        if (top == null) return false;
        Map<Integer, Button> layout = new HashMap<>(getButtons(player));
        int size = size(layout);
        // A resize needs a new window. Keep the active click targets until its contents change.
        if (top.getSize() != size) return false;
        Inventory fresh = render(player, layout, size);
        top.setContents(fresh.getContents());
        applyButtons(layout);
        return true;
    }

    public int size(Map<Integer, ? extends Button> buttons) {
        int highest = 0;
        for (int slot : buttons.keySet()) highest = Math.max(highest, slot);
        return (highest / 9 + 1) * 9;
    }

    public final int getSlot(int x, int y) {
        return 9 * y + x;
    }

    public void asyncLoadResources(Callback<Boolean> callback) {}

    public boolean acceptsShiftClickedItem(Player player, ItemStack itemStack) {
        return true;
    }
}
