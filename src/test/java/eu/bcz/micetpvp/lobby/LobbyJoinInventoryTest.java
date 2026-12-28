package eu.bcz.micetpvp.lobby;

import eu.bcz.micetpvp.testutil.PostMatchFixture;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class LobbyJoinInventoryTest {
    private PostMatchFixture fixture;
    private Player player;
    private PostMatchFixture.Inventory inventory;

    @Before public void join() throws Exception {
        fixture = new PostMatchFixture();
        player = fixture.player("NewPlayer", 0);
        inventory = fixture.inventories.get(player.getUniqueId());
        when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        InventoryView view = mock(InventoryView.class);
        when(view.getType()).thenReturn(InventoryType.CRAFTING);
        when(player.getOpenInventory()).thenReturn(view);
        LobbyUtils.initializeHotbar(player);
    }

    @After public void cleanup() throws Exception {
        if (fixture != null) fixture.close();
    }

    private void assertLobbyItems() {
        assertEquals(Material.IRON_SWORD, inventory.contents[0].getType());
        assertEquals(Material.DIAMOND_SWORD, inventory.contents[1].getType());
        assertEquals(Material.COMPASS, inventory.contents[7].getType());
        assertEquals(Material.BOOK, inventory.contents[8].getType());
    }

    @Test public void firstSnapshotAlreadyHasItemsAndLaterClearIsRepairedOnce() {
        assertLobbyItems();
        fixture.ticks.advance(5);
        player.getInventory().clear();
        fixture.ticks.advance(15);
        assertLobbyItems();
        player.getInventory().clear();
        fixture.ticks.advance(40);
        assertNull(inventory.contents[0]);
    }

    @Test public void laterInventoryIsOnlyResent() {
        ItemStack replacement = new ItemStack(Material.APPLE);
        inventory.contents[0] = replacement;
        int clears = inventory.clears;
        fixture.ticks.advance(20);
        assertSame(replacement, inventory.contents[0]);
        assertEquals(clears, inventory.clears);
        verify(player, times(2)).updateInventory();
    }

    @Test public void doesNotRefillAfterEnteringMatch() throws Exception {
        fixture.ending(player, fixture.player("Opponent", 0), false);
        player.getInventory().clear();
        fixture.ticks.advance(20);
        assertNull(inventory.contents[0]);
    }

    @Test public void leavesBuildModeAlone() {
        player.getInventory().clear();
        when(player.hasMetadata("Build")).thenReturn(true);
        fixture.ticks.advance(20);
        assertNull(inventory.contents[0]);
    }

    @Test public void doesNotRefillAnOpenMenuOrAClosedConnection() throws Exception {
        when(player.getOpenInventory().getType()).thenReturn(InventoryType.CHEST);
        Player gone = fixture.player("Gone", 0);
        when(gone.getGameMode()).thenReturn(GameMode.SURVIVAL);
        LobbyUtils.initializeHotbar(gone);
        when(gone.isOnline()).thenReturn(false);
        gone.getInventory().clear();
        player.getInventory().clear();
        fixture.ticks.advance(20);
        assertNull(inventory.contents[0]);
        assertNull(fixture.inventories.get(gone.getUniqueId()).contents[0]);
    }
}
