package eu.revils.revilspvp.kt.menu;

import eu.bcz.micetpvp.testutil.PostMatchFixture;
import eu.revils.revilspvp.kt.menu.menus.ConfirmMenu;
import eu.revils.revilspvp.kt.menu.pagination.PaginatedMenu;
import eu.revils.revilspvp.kt.protocol.event.PlayerCloseInventoryEvent;
import eu.revils.revilspvp.kt.protocol.event.PlayerOpenInventoryEvent;
import eu.revils.revilspvp.kt.protocol.event.ServerLaggedOutEvent;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.junit.Test;

import java.util.*;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class MenuMigrationTest {
    @Test
    public void closeCallbackCanOpenAnotherMenuWithoutLosingItsRefreshTask() throws Exception {
        try (PostMatchFixture fixture = new PostMatchFixture()) {
            Player player = fixture.player("Viewer", 0);
            InventoryView view = mock(InventoryView.class);
            when(view.getPlayer()).thenReturn(player);
            Menu replacement = new ConfirmMenu("Next", choice -> {});
            Menu previous = new Menu("Previous") {
                @Override public Map<Integer, Button> getButtons(Player ignored) { return Collections.emptyMap(); }
                @Override public void onClose(Player viewer, boolean manual) {
                    assertFalse(manual);
                    replacement.update(viewer);
                }
            };
            previous.setManualClose(false);
            previous.update(player);
            try {
                new ButtonListeners().onInventoryClose(new InventoryCloseEvent(view));
                assertTrue(previous.getManualClose());
                assertSame(replacement, Menu.getCurrentlyOpenedMenus().get(player.getName()));
                assertNotNull(Menu.getCheckTasks().get(player.getName()));
            } finally {
                Menu.cancelCheck(player);
                Menu.getCurrentlyOpenedMenus().remove(player.getName());
            }
        }
    }

    @Test
    public void automaticRefreshKeepsActionsPairedWithTheVisibleInventory() throws Exception {
        try (PostMatchFixture fixture = new PostMatchFixture()) {
            Player player = fixture.player("Viewer", 0);
            Inventory top = mock(Inventory.class);
            when(top.getSize()).thenReturn(9);
            InventoryView view = mock(InventoryView.class);
            when(view.getTopInventory()).thenReturn(top);
            when(player.getOpenInventory()).thenReturn(view);
            Map<Integer, Button> layout = new HashMap<>();
            Button old = Button.fromItem(null);
            Button replacement = new Button() {
                @Override public ItemStack getButtonItem(Player ignored) { return null; }
            };
            Menu menu = new Menu("Changing") {
                @Override public Map<Integer, Button> getButtons(Player ignored) { return layout; }
            };
            menu.setPlaceholder(false);
            menu.getButtons().put(2, old);
            menu.update(player);
            try {
                layout.put(2, replacement);
                layout.put(9, replacement);
                fixture.ticks.advance(6);
                verify(top, never()).setContents(any(ItemStack[].class));
                assertSame(old, menu.getButtons().get(2));
                assertFalse(menu.getButtons().containsKey(9));

                layout.remove(9);
                fixture.ticks.advance(6);
                verify(top).setContents(any(ItemStack[].class));
                assertSame(replacement, menu.getButtons().get(2));
            } finally {
                Menu.cancelCheck(player);
                Menu.getCurrentlyOpenedMenus().remove(player.getName());
            }
        }
    }

    @Test
    public void readOnlyMenuCancelsTransfersAndOnlyHandlesNormalTopClicks() throws Exception {
        try (PostMatchFixture fixture = new PostMatchFixture()) {
            Player player = fixture.player("Viewer", 0);
            List<Boolean> choices = new ArrayList<>();
            Menu menu = new ConfirmMenu("Confirm", choices::add);
            menu.setReadOnly(true);
            menu.getButtons().putAll(menu.getButtons(player));
            Menu.getCurrentlyOpenedMenus().put(player.getName(), menu);
            try {
                ButtonListeners listeners = new ButtonListeners();
                Inventory top = mock(Inventory.class);
                when(top.getSize()).thenReturn(9);
                InventoryView view = mock(InventoryView.class);
                when(view.getTopInventory()).thenReturn(top);
                click(listeners, player, view, ClickType.SHIFT_LEFT, 3);
                click(listeners, player, view, ClickType.NUMBER_KEY, 5);
                click(listeners, player, view, ClickType.LEFT, 12);
                assertTrue(choices.isEmpty());
                InventoryDragEvent drag = mock(InventoryDragEvent.class);
                when(drag.getWhoClicked()).thenReturn(player);
                listeners.onReadOnlyDrag(drag);
                verify(drag).setCancelled(true);
                click(listeners, player, view, ClickType.LEFT, 3);
                click(listeners, player, view, ClickType.RIGHT, 5);
                assertEquals(Arrays.asList(true, false), choices);
                verify(player, times(2)).closeInventory();
            } finally {
                Menu.getCurrentlyOpenedMenus().remove(player.getName());
            }
        }
    }

    private void click(ButtonListeners listeners, Player player, InventoryView view, ClickType type, int slot) {
        InventoryClickEvent event = mock(InventoryClickEvent.class);
        when(event.getWhoClicked()).thenReturn(player);
        when(event.getView()).thenReturn(view);
        when(event.getRawSlot()).thenReturn(slot);
        when(event.getClick()).thenReturn(type);
        listeners.onButtonPress(event);
        verify(event).setCancelled(true);
    }

    @Test
    public void paginationReservesNavigationAndOverlaysGlobalButtons() {
        Map<Integer, Button> entries = new HashMap<>();
        Button overlay = Button.placeholder(Material.STONE);
        PaginatedMenu menu = new PaginatedMenu() {
            @Override public String getPrePaginatedTitle(Player player) { return "Page"; }
            @Override public Map<Integer, Button> getAllPagesButtons(Player player) { return entries; }
            @Override public Map<Integer, Button> getGlobalButtons(Player player) { return Collections.singletonMap(4, overlay); }
        };
        assertEquals(1, menu.getPages(null));
        for (int i = 0; i < 19; i++) entries.put(i, Button.placeholder(Material.BOOK));
        assertSame(entries.get(17), menu.getButtons(null).get(26));
        menu.setPage(2);
        assertEquals("Page - 2/2", menu.getTitle(null));
        Map<Integer, Button> page = menu.getButtons(null);
        assertNotNull(page.get(0));
        assertNotNull(page.get(8));
        assertSame(overlay, page.get(4));
        assertSame(entries.get(18), page.get(9));
        assertEquals(4, page.size());
    }

    @Test
    public void inventoryEventsDoNotShareHandlersWithLagEvents() throws Exception {
        try (PostMatchFixture fixture = new PostMatchFixture()) {
            Player player = fixture.player("Viewer", 0);
            assertSame(PlayerOpenInventoryEvent.getHandlerList(), new PlayerOpenInventoryEvent(player).getHandlers());
            assertSame(PlayerCloseInventoryEvent.getHandlerList(), new PlayerCloseInventoryEvent(player).getHandlers());
            assertSame(ServerLaggedOutEvent.getHandlerList(), new ServerLaggedOutEvent(50).getHandlers());
            assertNotSame(PlayerOpenInventoryEvent.getHandlerList(), PlayerCloseInventoryEvent.getHandlerList());
            assertNotSame(PlayerOpenInventoryEvent.getHandlerList(), ServerLaggedOutEvent.getHandlerList());
            assertNotSame(PlayerCloseInventoryEvent.getHandlerList(), ServerLaggedOutEvent.getHandlerList());
        }
    }
}
