package eu.bcz.micetpvp.menu;

import eu.bcz.micetpvp.BukkitTestSupport;
import eu.bcz.micetpvp.Micet.MicetMenu;
import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.ButtonListeners;
import eu.revils.revilspvp.kt.menu.Menu;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.Material;
import org.junit.*;
import java.util.*;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class ReadOnlyMenuTest {
    private final ButtonListeners listener = new ButtonListeners();
    private Player player;
    private InventoryView view;
    private Menu menu;
    private int clicks;

    @BeforeClass public static void setupBukkit() { BukkitTestSupport.initialize(); }
    @Before public void setup() {
        player = mock(Player.class);
        when(player.getName()).thenReturn("Viewer");
        Inventory top = mock(Inventory.class);
        when(top.getSize()).thenReturn(54);
        view = mock(InventoryView.class);
        when(view.getPlayer()).thenReturn(player);
        when(view.getTopInventory()).thenReturn(top);
        menu = new MicetMenu();
        menu.getButtons().put(0, new Button() {
            @Override public void clicked(Player player, int slot, ClickType type, InventoryView view) { clicks++; }
        });
        Menu.getCurrentlyOpenedMenus().put(player.getName(), menu);
    }
    @After public void cleanup() { Menu.getCurrentlyOpenedMenus().clear(); }

    @Test public void everyClickTypeInThePlayersInventoryIsCancelled() {
        for (ClickType click : ClickType.values()) {
            InventoryClickEvent event = new InventoryClickEvent(view, InventoryType.SlotType.CONTAINER,
                    60, click, InventoryAction.NOTHING);
            listener.onButtonPress(event);
            assertTrue(click.name(), event.isCancelled());
        }
        assertEquals(0, clicks);
    }

    @Test public void onlyNormalClicksActivateMenuButtons() {
        for (ClickType click : ClickType.values()) {
            InventoryClickEvent event = new InventoryClickEvent(view, InventoryType.SlotType.CONTAINER,
                    0, click, InventoryAction.NOTHING);
            listener.onButtonPress(event);
            assertTrue(event.isCancelled());
        }
        assertEquals(2, clicks);
    }

    @Test public void draggingIntoEitherInventoryIsCancelled() {
        for (int slot : Arrays.asList(0, 60)) {
            Map<Integer, ItemStack> items = Collections.singletonMap(slot, new ItemStack(Material.PAPER));
            InventoryDragEvent event = new InventoryDragEvent(view, null, new ItemStack(Material.PAPER), false, items);
            listener.onReadOnlyDrag(event);
            assertTrue(event.isCancelled());
        }
    }
}
