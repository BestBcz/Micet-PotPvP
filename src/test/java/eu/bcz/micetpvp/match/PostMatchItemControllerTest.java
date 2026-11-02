package eu.bcz.micetpvp.match;

import eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy;
import eu.bcz.micetpvp.match.event.MatchCountdownStartEvent;
import eu.bcz.micetpvp.match.event.MatchTerminateEvent;
import eu.bcz.micetpvp.queue.QueueItems;
import eu.bcz.micetpvp.queue.SoloMatchQueueEntry;
import eu.bcz.micetpvp.rematch.RematchItems;
import eu.bcz.micetpvp.setting.Setting;
import eu.bcz.micetpvp.testutil.PostMatchFixture;
import eu.bcz.micetpvp.util.InventoryUtils;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.junit.*;

import static eu.bcz.micetpvp.testutil.MatchFixtures.*;
import static org.junit.Assert.*;

public class PostMatchItemControllerTest {
    private PostMatchFixture f;
    @Before public void setup() throws Exception { f = new PostMatchFixture(); }
    @After public void cleanup() throws Exception { if (f != null) f.close(); }

    @Test public void winnersAndLosersRecoverTheirOriginalButtonsWithoutClearingCombatItems() throws Exception {
        for (boolean inHeldSlot : new boolean[]{true, false})
        for (boolean ranked : new boolean[]{false, true}) for (int slot : new int[]{0, 2, 8}) {
            for (boolean winner : new boolean[]{false, true}) {
                Player a = f.player("A", slot), b = f.player("B", slot);
                Match match = f.ending(a, b, ranked);
                Player player = winner ? a : b;
                f.plugin.getSettingHandler().updateSetting(player, Setting.REQUEUE_IN_HELD_SLOT, inHeldSlot);
                int actionSlot = inHeldSlot ? slot : 2;
                PostMatchFixture.Inventory inv = f.inventories.get(player.getUniqueId());
                for (int i = 0; i < inv.contents.length; i++) inv.contents[i] = new ItemStack(Material.APPLE, i + 1);
                inv.armor[0] = new ItemStack(Material.DIAMOND_BOOTS);
                ItemStack[] before = inv.contents.clone(), armor = inv.armor.clone();
                assertTrue(f.buttons.begin(player, match));
                InventoryUtils.resetInventoryNow(player);
                f.ticks.advance(9);
                assertArrayEquals(before, inv.contents);
                f.ticks.advance(1);
                assertEquals(slot, inv.held);
                for (int repeat = 0; repeat < 2; repeat++) {
                    assertTrue(inv.contents[actionSlot].isSimilar(QueueItems.REQUEUE_ITEM));
                    inv.held = 5; // A refresh must not move the original action slot.
                    assertTrue(f.queues.joinQueueFromPostMatchRequeueItem(player, f.kit, ranked, actionSlot));
                    f.ticks.advance(9);
                    f.buttons.refresh(player);
                    assertEquals(0, count(inv, QueueItems.REQUEUE_ITEM));
                    assertEquals(0, count(inv, QueueItems.LEAVE_SOLO_UNRANKED_QUEUE_ITEM));
                    assertEquals(0, count(inv, QueueItems.LEAVE_SOLO_RANKED_QUEUE_ITEM));
                    f.ticks.advance(1);
                    int leaveSlot = actionSlot == 8 ? 4 : actionSlot;
                    assertTrue(inv.contents[leaveSlot].isSimilar(ranked
                            ? QueueItems.LEAVE_SOLO_RANKED_QUEUE_ITEM : QueueItems.LEAVE_SOLO_UNRANKED_QUEUE_ITEM));
                    assertTrue(f.queues.leaveQueue(player, false));
                    InventoryUtils.resetInventoryNow(player);
                    assertTrue(inv.contents[actionSlot].isSimilar(QueueItems.REQUEUE_ITEM));
                    assertEquals(1, count(inv, QueueItems.REQUEUE_ITEM));
                    assertEquals(0, count(inv, QueueItems.QUEUE_INVITE_ITEM));
                    assertEquals(0, count(inv, QueueItems.LEAVE_SOLO_UNRANKED_QUEUE_ITEM));
                    assertEquals(0, count(inv, QueueItems.LEAVE_SOLO_RANKED_QUEUE_ITEM));
                    assertEquals(ranked ? 0 : 1, count(inv, RematchItems.REQUEST_REMATCH_ITEM));
                    assertEquals(1, count(inv, PostMatchItems.RETURN_TO_LOBBY_ITEM));
                }
                for (int i : new int[]{1, 5, 6}) assertEquals(before[i], inv.contents[i]);
                for (int i = 9; i < 36; i++) assertEquals(before[i], inv.contents[i]);
                assertArrayEquals(armor, inv.armor);
                assertEquals(0, inv.clears); assertEquals(0, inv.armorChanges);
            }
        }
    }

    @Test public void legacyAndBotButtonsRespectThePreferenceWithoutChangingTheHeldSlot() throws Exception {
        for (boolean inHeldSlot : new boolean[]{true, false})
        for (boolean rematch : new boolean[]{true, false}) for (int held : new int[]{0, 2, 8}) {
            Player player = f.player("Human", held);
            f.plugin.getSettingHandler().updateSetting(player, Setting.REQUEUE_IN_HELD_SLOT, inHeldSlot);
            PostMatchFixture.Inventory inv = f.inventories.get(player.getUniqueId());
            for (int i = 0; i < 36; i++) inv.contents[i] = new ItemStack(Material.APPLE, i + 1);
            inv.armor[0] = new ItemStack(Material.DIAMOND_BOOTS);
            ItemStack[] before = inv.contents.clone(), armor = inv.armor.clone();
            PostMatchItems.applyInitialRequeueItems(player, rematch);
            int action = inHeldSlot ? held : 2;
            int rematchSlot = action == 2 ? 3 : 2;
            assertTrue(inv.contents[action].isSimilar(QueueItems.REQUEUE_ITEM));
            if (rematch) assertTrue(inv.contents[rematchSlot].isSimilar(RematchItems.REQUEST_REMATCH_ITEM));
            assertEquals(1, count(inv, QueueItems.REQUEUE_ITEM));
            assertEquals(rematch ? 1 : 0, count(inv, RematchItems.REQUEST_REMATCH_ITEM));
            assertEquals(1, count(inv, PostMatchItems.RETURN_TO_LOBBY_ITEM));
            int lobby = action == 8 ? 7 : 8;
            for (int i = 0; i < 36; i++) {
                if (i != action && (!rematch || i != rematchSlot) && i != lobby) assertEquals(before[i], inv.contents[i]);
            }
            assertEquals(held, inv.held);
            assertArrayEquals(armor, inv.armor);
            assertEquals(0, inv.clears);
        }
    }

    @Test public void changingTheHeldSlotDuringTheRespawnDelayAffectsOnlyTheFirstRender() throws Exception {
        Player a = f.player("A", 0), b = f.player("B", 0);
        f.buttons.begin(a, f.ending(a, b, false));
        PostMatchFixture.Inventory inv = f.inventories.get(a.getUniqueId());
        f.ticks.advance(9); inv.held = 6;
        f.ticks.advance(1);
        assertTrue(inv.contents[6].isSimilar(QueueItems.REQUEUE_ITEM));
        inv.held = 1;
        f.plugin.getSettingHandler().updateSetting(a, Setting.REQUEUE_IN_HELD_SLOT, false);
        f.buttons.refresh(a);
        assertTrue(inv.contents[6].isSimilar(QueueItems.REQUEUE_ITEM));
        assertEquals(1, count(inv, QueueItems.REQUEUE_ITEM));
    }

    @Test public void anOldQueueCallbackCannotShortenTheNextQueueDelay() throws Exception {
        Player a = f.player("A", 0), b = f.player("B", 0);
        Match match = f.ending(a, b, false);
        f.buttons.begin(a, match); f.ticks.advance(10);
        f.buttons.queueJoined(a, f.enqueue(a, false), true);
        f.ticks.advance(5);
        assertTrue(f.queues.leaveQueue(a, true));
        f.buttons.queueJoined(a, f.enqueue(a, false), true);
        f.ticks.advance(5); // The first queue's callback is due now.
        PostMatchFixture.Inventory inv = f.inventories.get(a.getUniqueId());
        assertEquals(0, count(inv, QueueItems.LEAVE_SOLO_UNRANKED_QUEUE_ITEM));
        f.ticks.advance(4);
        assertEquals(0, count(inv, QueueItems.LEAVE_SOLO_UNRANKED_QUEUE_ITEM));
        f.ticks.advance(1);
        assertEquals(1, count(inv, QueueItems.LEAVE_SOLO_UNRANKED_QUEUE_ITEM));
    }

    @Test public void pendingCallbacksCannotWriteIntoTheLobbyOrANewerMatch() throws Exception {
        Player a = f.player("A", 0), b = f.player("B", 0);
        Match old = f.ending(a, b, false);
        f.buttons.begin(a, old);
        f.ticks.advance(3);
        f.buttons.forget(a); f.playing.remove(a.getUniqueId());
        PostMatchFixture.Inventory inv = f.inventories.get(a.getUniqueId());
        inv.contents[0] = new ItemStack(Material.COMPASS);
        f.ticks.advance(10);
        assertEquals(Material.COMPASS, inv.contents[0].getType());
        assertEquals(0, count(inv, QueueItems.REQUEUE_ITEM));

        Match newer = f.ending(a, b, false);
        f.buttons.begin(a, newer);
        f.buttons.onTerminate(new MatchTerminateEvent(old));
        f.buttons.onCountdown(new MatchCountdownStartEvent(old));
        f.ticks.advance(10);
        assertEquals(1, count(inv, QueueItems.REQUEUE_ITEM));
        f.buttons.queueJoined(a, f.enqueue(a, false), true);
        Match active = allocate(Match.class); set(active, "state", MatchState.COUNTDOWN);
        set(active, "teams", newer.getTeams());
        f.playing.put(a.getUniqueId(), active);
        f.buttons.onCountdown(new MatchCountdownStartEvent(active));
        inv.contents[0] = new ItemStack(Material.BOOK);
        f.ticks.advance(10);
        assertEquals(Material.BOOK, inv.contents[0].getType());
        assertFalse(f.buttons.refresh(a));
    }

    @Test public void ordinaryControllerDoesNotTakeOverPartyBotOrSpectatorInventories() throws Exception {
        Player a = f.player("A", 0), b = f.player("B", 0), spectator = f.player("Spec", 0);
        Match match = f.ending(a, b, false);
        assertFalse(f.buttons.begin(spectator, match));
        set(match, "context", new MatchContext(MatchKind.PARTY_FFA));
        assertFalse(f.buttons.begin(a, match));
        set(match, "context", MatchContext.GENERIC);
        BotStoragePolicy.quarantine(b.getUniqueId());
        assertFalse(f.buttons.begin(a, match));
        assertEquals(0, f.inventories.get(a.getUniqueId()).clears);
    }

    @Test public void anInvitationRefreshCannotClearAnEventInventory() throws Exception {
        Player a = f.player("A", 0);
        f.buttons.refreshLater(a.getUniqueId());
        f.event(a); // Joined after the refresh was scheduled.
        PostMatchFixture.Inventory inv = f.inventories.get(a.getUniqueId());
        inv.contents[0] = new ItemStack(Material.DIAMOND_SWORD);
        f.ticks.advance(2);
        assertEquals(Material.DIAMOND_SWORD, inv.contents[0].getType());
        assertEquals(0, inv.clears);

        Player c = f.player("C", 0), d = f.player("D", 0);
        f.buttons.begin(c, f.ending(c, d, false));
        f.event(c);
        PostMatchFixture.Inventory pending = f.inventories.get(c.getUniqueId());
        pending.contents[0] = new ItemStack(Material.BOW);
        f.ticks.advance(10);
        assertEquals(Material.BOW, pending.contents[0].getType());
        assertEquals(0, pending.clears);
    }

    @Test public void refreshRemovesActionButtonsMovedIntoTheMainInventory() throws Exception {
        Player a = f.player("A", 0), b = f.player("B", 0);
        f.buttons.begin(a, f.ending(a, b, false)); f.ticks.advance(10);
        PostMatchFixture.Inventory inv = f.inventories.get(a.getUniqueId());
        inv.contents[20] = inv.contents[0]; inv.contents[0] = null;
        inv.contents[21] = RematchItems.SENT_REMATCH_ITEM.clone();
        inv.contents[22] = QueueItems.LEAVE_SOLO_UNRANKED_QUEUE_ITEM.clone();
        inv.contents[23] = QueueItems.QUEUE_INVITE_ITEM.clone();
        inv.contents[24] = new ItemStack(Material.APPLE, 12);
        InventoryUtils.resetInventoryNow(a);
        for (int slot = 20; slot <= 23; slot++) assertNull(inv.contents[slot]);
        assertTrue(inv.contents[0].isSimilar(QueueItems.REQUEUE_ITEM));
        assertEquals(12, inv.contents[24].getAmount());
        assertEquals(0, inv.clears);
    }

    private static int count(PostMatchFixture.Inventory inventory, ItemStack button) {
        int count = 0;
        for (int i = 0; i < 9; i++) if (inventory.contents[i] != null && inventory.contents[i].isSimilar(button)) count++;
        return count;
    }
}
