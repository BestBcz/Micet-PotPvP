package eu.bcz.micetpvp.rematch;

import eu.bcz.micetpvp.builduhc.BuildUhcMode;
import eu.bcz.micetpvp.duel.DuelInvite;
import eu.bcz.micetpvp.duel.PlayerDuelInvite;
import eu.bcz.micetpvp.duel.command.AcceptCommand;
import eu.bcz.micetpvp.duel.listener.DuelListener;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.lobby.LobbyUtils;
import eu.bcz.micetpvp.match.*;
import eu.bcz.micetpvp.match.event.MatchCountdownStartEvent;
import eu.bcz.micetpvp.match.event.MatchSpectatorJoinEvent;
import eu.bcz.micetpvp.nomisplace.KbSelection;
import eu.bcz.micetpvp.queue.QueueItems;
import eu.bcz.micetpvp.rematch.listener.RematchUnloadListener;
import eu.bcz.micetpvp.testutil.PostMatchFixture;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.*;
import java.time.Instant;
import java.util.*;

import static eu.bcz.micetpvp.testutil.MatchFixtures.*;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;
import static org.mockito.Matchers.contains;

public class RematchStateTest {
    private PostMatchFixture f;
    private Player a, b;
    private Match match;

    @Before public void setup() throws Exception {
        f = new PostMatchFixture(); a = f.player("A", 0); b = f.player("B", 0);
        match = f.ending(a, b, false);
        f.buttons.begin(a, match); f.buttons.begin(b, match); f.ticks.advance(10);
    }
    @After public void cleanup() throws Exception { if (f != null) f.close(); }

    @Test public void buttonsFollowCreationCancellationAndSpectatorCleanupForBothPlayers() {
        assertState(RematchButtonState.REQUEST, RematchButtonState.REQUEST);
        PlayerDuelInvite invite = new PlayerDuelInvite(a, b, f.kit);
        f.duels.insertInvite(invite);
        assertState(RematchButtonState.SENT, RematchButtonState.ACCEPT);
        f.ticks.advance(2);
        assertButton(a, RematchItems.SENT_REMATCH_ITEM); assertButton(b, RematchItems.ACCEPT_REMATCH_ITEM);
        f.duels.removeInvite(invite); f.ticks.advance(2);
        assertState(RematchButtonState.REQUEST, RematchButtonState.REQUEST);
        assertButton(a, RematchItems.REQUEST_REMATCH_ITEM); assertButton(b, RematchItems.REQUEST_REMATCH_ITEM);
        f.duels.insertInvite(new PlayerDuelInvite(a, b, f.kit)); f.ticks.advance(2);
        new DuelListener().onMatchSpectatorJoin(new MatchSpectatorJoinEvent(a, match));
        assertState(RematchButtonState.REQUEST, RematchButtonState.REQUEST);
        f.ticks.advance(2);
        assertButton(a, RematchItems.REQUEST_REMATCH_ITEM); assertButton(b, RematchItems.REQUEST_REMATCH_ITEM);
    }

    @Test public void expiredInvitesAreIgnoredImmediatelyAndCleanedOnTheServerTick() throws Exception {
        PlayerDuelInvite invite = new PlayerDuelInvite(a, b, f.kit);
        f.duels.insertInvite(invite); f.ticks.advance(2);
        PostMatchFixture.field(DuelInvite.class, "timeSent").set(invite, Instant.now().minusSeconds(120));
        assertNull(f.duels.findInvite(a, b));
        assertState(RematchButtonState.REQUEST, RematchButtonState.REQUEST);
        f.ticks.advance(10); // Includes the 20-tick expiry pass and its UI refresh.
        assertButton(a, RematchItems.REQUEST_REMATCH_ITEM); assertButton(b, RematchItems.REQUEST_REMATCH_ITEM);
        Set<?> active = (Set<?>) PostMatchFixture.field(f.duels.getClass(), "activeInvites").get(f.duels);
        assertTrue(active.isEmpty());
    }

    @Test public void rematchExpiryAndLogoutRemoveButtonsWithoutClearingOtherPostMatchActions() throws Exception {
        RematchData data = f.rematches.getRematchData(a);
        set(data, "expiresAt", Instant.now().minusSeconds(1));
        assertEquals(RematchButtonState.NONE, f.rematches.getButtonState(a));
        f.ticks.advance(12);
        assertNull(f.inventories.get(a.getUniqueId()).contents[2]);
        assertTrue(f.inventories.get(a.getUniqueId()).contents[0].isSimilar(QueueItems.REQUEUE_ITEM));
        f.rematches.registerRematches(match);
        f.duels.insertInvite(new PlayerDuelInvite(a, b, f.kit)); f.ticks.advance(2);
        when(b.isOnline()).thenReturn(false);
        PlayerQuitEvent quit = new PlayerQuitEvent(b, null);
        new DuelListener().onPlayerQuit(quit);
        new RematchUnloadListener().onPlayerQuit(quit);
        f.buttons.onQuit(quit); f.ticks.advance(2);
        assertNull(f.duels.findInvite(a, b));
        assertEquals(RematchButtonState.NONE, f.rematches.getButtonState(a));
        assertNull(f.inventories.get(a.getUniqueId()).contents[2]);
        assertEquals(0, f.inventories.get(a.getUniqueId()).clears);
    }

    @Test public void differentKitMapKbOrModeNeverBecomesARematchOrGetsOverwritten() throws Exception {
        KitType otherKit = kit(); set(otherKit, "id", "SUMO");
        List<PlayerDuelInvite> conflicts = Arrays.asList(
                new PlayerDuelInvite(b, a, otherKit),
                new PlayerDuelInvite(b, a, f.kit, Collections.singleton("different-map")),
                new PlayerDuelInvite(b, a, f.kit, null, KbSelection.preset(KbSelection.MMC)),
                new PlayerDuelInvite(b, a, f.kit, null, null, BuildUhcMode.BOWBOOST));
        for (PlayerDuelInvite conflict : conflicts) {
            f.duels.insertInvite(conflict);
            assertFalse(RematchHandler.matches(f.rematches.getRematchData(a), conflict));
            assertEquals(RematchButtonState.REQUEST, f.rematches.getButtonState(a));
            f.rematches.handleAction(a);
            assertSame(conflict, f.duels.findInvite(b, a));
            assertNull(f.duels.findInvite(a, b));
            f.duels.removeInvite(conflict);
        }
        PlayerDuelInvite outgoing = new PlayerDuelInvite(a, b, f.kit, Collections.singleton("different-map"));
        f.duels.insertInvite(outgoing); f.rematches.handleAction(a);
        assertSame(outgoing, f.duels.findInvite(a, b));
        verify(a, atLeastOnce()).sendMessage(contains("不同配置"));
    }

    @Test public void staleSentItemCanSendANewRequestAndFailedStartKeepsTheExactInvitation() {
        PlayerDuelInvite removed = new PlayerDuelInvite(a, b, f.kit);
        f.duels.insertInvite(removed); f.duels.removeInvite(removed);
        // All visible variants use this same action, so an old emerald cannot trap the sender.
        f.rematches.handleAction(a);
        PlayerDuelInvite current = f.duels.findInvite(a, b);
        assertNotNull(current); assertNotSame(removed, current);
        f.rematches.handleAction(b); // Match creation is disabled: the real startMatch path returns null.
        assertSame(current, f.duels.findInvite(a, b));
        assertState(RematchButtonState.SENT, RematchButtonState.ACCEPT);
        f.ticks.advance(2);
        assertButton(a, RematchItems.SENT_REMATCH_ITEM); assertButton(b, RematchItems.ACCEPT_REMATCH_ITEM);
    }

    @Test public void acceptingARemovedInvitationCannotAcceptItsReplacementOrWriteIntoANewMatch() throws Exception {
        PlayerDuelInvite old = new PlayerDuelInvite(b, a, f.kit);
        f.duels.insertInvite(old); f.duels.removeInvite(old);
        PlayerDuelInvite replacement = new PlayerDuelInvite(b, a, f.kit, Collections.singleton("other"));
        f.duels.insertInvite(replacement);
        AcceptCommand.acceptInvite(a, b, old);
        assertSame(replacement, f.duels.findInvite(b, a));
        Match next = allocate(Match.class); set(next, "state", MatchState.COUNTDOWN);
        set(next, "teams", match.getTeams());
        f.playing.put(a.getUniqueId(), next);
        new DuelListener().onMatchCountdownStart(new MatchCountdownStartEvent(next));
        new RematchUnloadListener().onMatchCountdownStart(new MatchCountdownStartEvent(next));
        f.buttons.onCountdown(new MatchCountdownStartEvent(next));
        f.inventories.get(a.getUniqueId()).contents[2] = new ItemStack(org.bukkit.Material.BOOK);
        f.ticks.advance(2);
        assertNull(f.duels.findInvite(b, a));
        assertNull(f.rematches.getRematchData(a));
        assertNull(f.rematches.getRematchData(b));
        assertEquals(org.bukkit.Material.BOOK, f.inventories.get(a.getUniqueId()).contents[2].getType());
    }

    @Test public void exactSnapshotsMatchInEitherDirectionAndDoNotTreatAnUnlimitedRangeAsASelection() {
        Set<String> maps = new LinkedHashSet<>(Arrays.asList("a", "b"));
        RematchData data = new RematchData(a.getUniqueId(), b.getUniqueId(), f.kit, 30, "a", maps,
                KbSelection.preset(KbSelection.MMC), BuildUhcMode.BOWBOOST);
        assertTrue(RematchHandler.matches(data, new PlayerDuelInvite(b, a, f.kit,
                new LinkedHashSet<>(Arrays.asList("b", "a")), KbSelection.preset(KbSelection.MMC), BuildUhcMode.BOWBOOST)));
        assertFalse(RematchHandler.matches(data, new PlayerDuelInvite(b, a, f.kit,
                null, KbSelection.preset(KbSelection.MMC), BuildUhcMode.BOWBOOST)));
    }

    @Test public void lobbyAndPostMatchViewsUseTheSameLiveInvitationState() {
        f.buttons.forget(a); f.playing.remove(a.getUniqueId());
        LobbyUtils.resetInventory(a);
        assertTrue(f.inventories.get(a.getUniqueId()).contents[3].isSimilar(RematchItems.REQUEST_REMATCH_ITEM));
        PlayerDuelInvite invite = new PlayerDuelInvite(a, b, f.kit);
        f.duels.insertInvite(invite); f.ticks.advance(2);
        assertTrue(f.inventories.get(a.getUniqueId()).contents[3].isSimilar(RematchItems.SENT_REMATCH_ITEM));
        assertButton(b, RematchItems.ACCEPT_REMATCH_ITEM);
        f.duels.removeInvite(invite); f.ticks.advance(2);
        assertTrue(f.inventories.get(a.getUniqueId()).contents[3].isSimilar(RematchItems.REQUEST_REMATCH_ITEM));
        assertButton(b, RematchItems.REQUEST_REMATCH_ITEM);
    }

    private void assertState(RematchButtonState aState, RematchButtonState bState) {
        assertEquals(aState, f.rematches.getButtonState(a)); assertEquals(bState, f.rematches.getButtonState(b));
    }
    private void assertButton(Player player, ItemStack item) {
        assertNotNull(f.inventories.get(player.getUniqueId()).contents[2]);
        assertTrue(f.inventories.get(player.getUniqueId()).contents[2].isSimilar(item));
    }
}
