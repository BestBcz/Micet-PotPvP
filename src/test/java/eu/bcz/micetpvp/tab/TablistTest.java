package eu.bcz.micetpvp.tab;

import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.*;
import eu.bcz.micetpvp.testutil.MatchFixtures;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class TablistTest {
    @Test public void clicksUseRollingSecondAndReleaseExpiredPlayers() {
        ClickTracker tracker = new ClickTracker();
        UUID first = UUID.randomUUID(), second = UUID.randomUUID();
        tracker.record(first, 100);
        tracker.record(first, 500);
        tracker.record(second, 800);
        assertEquals(2, tracker.count(first, 1099));
        assertEquals(1, tracker.count(first, 1100));
        assertEquals(1, tracker.count(second, 1100));
        assertEquals(0, tracker.count(first, 1500));
        tracker.remove(second);
        assertEquals(0, tracker.count(second, 800));
        tracker.record(first, 2000);
        tracker.clear();
        assertEquals(0, tracker.count(first, 2001));
    }

    @Test public void accuracyMatchesPostMatchFractionalIntensityAndClampsInvalidValues() {
        assertEquals("N/A", TablistStats.accuracy(0, 0));
        assertEquals("100%", TablistStats.accuracy(10, 0));
        assertEquals("98%", TablistStats.accuracy(10, .2));
        assertEquals("34%", TablistStats.accuracy(3, 2));
        assertEquals("0%", TablistStats.accuracy(2, 5));
        assertEquals("100%", TablistStats.accuracy(2, -1));
        assertEquals("N/A", TablistStats.accuracy(Double.NaN, 1));
    }

    @Test public void teamAccuracyUsesThrowWeightedTotalsInsteadOfAveragingPercentages() {
        UUID first = UUID.randomUUID(), second = UUID.randomUUID();
        Map<UUID, Double> thrown = new HashMap<>(), missed = new HashMap<>();
        thrown.put(first, 1D); thrown.put(second, 9D);
        missed.put(first, 1D); missed.put(second, 0D);
        List<UUID> members = Arrays.asList(first, second);
        assertEquals("90%", TablistStats.accuracy(TablistStats.sum(thrown, members),
                TablistStats.sum(missed, members)));
    }

    @Test public void everyMatchKindRoutesByContextAndRosterIncludingTwoPlayerFfa() throws Exception {
        KitType kit = MatchFixtures.kit();
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
        for (MatchKind kind : MatchKind.values()) {
            Match match = MatchFixtures.match(kit, new MatchContext(kind), false, -1,
                    Collections.singletonList(a), Collections.singletonList(b));
            assertEquals(kind.name(), kind == MatchKind.PARTY_FFA ? TablistStats.Scene.FFA
                    : TablistStats.Scene.DUEL, TablistStats.scene(match, true));
            match = MatchFixtures.match(kit, new MatchContext(kind), false, -1,
                    Arrays.asList(a, c), Collections.singletonList(b));
            assertEquals(kind.name(), kind == MatchKind.PARTY_FFA ? TablistStats.Scene.FFA
                    : TablistStats.Scene.TEAM, TablistStats.scene(match, false));
        }
        assertEquals(TablistStats.Scene.LOBBY, TablistStats.scene(null, false));
        assertEquals(TablistStats.Scene.EVENT, TablistStats.scene(null, true));
        Match multi = MatchFixtures.match(kit, MatchContext.GENERIC, false, -1,
                Collections.singletonList(a), Collections.singletonList(b), Collections.singletonList(c));
        assertEquals(TablistStats.Scene.FFA, TablistStats.scene(multi, false));
    }

    @Test public void rosterPagesVisitEveryPlayerWithoutOverwritingPanelOrContacts() {
        TablistSettings settings = new TablistSettings(new YamlConfiguration());
        List<TabFrame.Entry> roster = new ArrayList<>();
        for (int i = 0; i < 60; i++) roster.add(new TabFrame.Entry("Player" + i, i));
        Set<String> seen = new HashSet<>();
        List<TabFrame.Entry> matches = new ArrayList<>();
        for (int i = 0; i < 17; i++) matches.add(new TabFrame.Entry("Match" + i, i));
        Set<String> seenMatches = new HashSet<>();
        for (int page = 0; page < 5; page++) {
            TabFrame frame = new TabFrame.Builder(false, settings).set(0, 3, "&fYour Elo: &b1234")
                    .rosters(roster, matches, page * 5000L).build();
            assertEquals("Your Elo: 1234", plain(frame.text(0, 3)));
            assertEquals("Micet REv2", plain(frame.text(1, 0)));
            assertEquals("Micet.cc", plain(frame.text(0, 19)));
            assertEquals("QQ群: 1076097032", plain(frame.text(2, 19)));
            assertEquals("Online: 60", plain(frame.text(0, 8)));
            assertTrue(frame.text(0, 8).startsWith("\u00a7b\u00a7lOnline"));
            assertEquals("", frame.text(1, 8));
            assertEquals("Page: " + (page + 1) + "/5", plain(frame.text(2, 8)));
            assertEquals("In Matches: 17", plain(frame.text(0, 13)));
            assertEquals("Page: " + (page % 2 + 1) + "/2", plain(frame.text(2, 13)));
            for (int y = 9; y <= 12; y++) for (int x = 0; x < 3; x++) {
                String name = plain(frame.text(x, y));
                if (!name.isEmpty()) seen.add(name);
            }
            for (int y = 14; y <= 17; y++) for (int x = 0; x < 3; x++) {
                String name = plain(frame.text(x, y));
                if (!name.isEmpty()) seenMatches.add(name);
            }
            for (int x = 0; x < 3; x++) assertEquals("", frame.text(x, 18));
        }
        assertEquals(60, seen.size());
        assertEquals(17, seenMatches.size());
        assertEquals(0, TabFrame.pageIndex(60, 12, 25000, 5000));
        assertEquals(0, TabFrame.pageIndex(0, 12, 5000, 5000));
        TabFrame empty = new TabFrame.Builder(false, settings).rosters(Collections.emptyList(), Collections.emptyList(), 0).build();
        assertEquals("Online: 0", plain(empty.text(0, 8)));
        assertEquals("In Matches: 0", plain(empty.text(0, 13)));
    }

    @Test public void snapshotsAreImmutableAndModernClientsRetainFixedPanelWithHeaderFooter() {
        TablistSettings settings = new TablistSettings(new YamlConfiguration());
        TabFrame.Builder builder = new TabFrame.Builder(true, settings).set(0, 3, "&fOriginal");
        TabFrame frame = builder.build();
        builder.set(0, 3, "&fChanged");
        assertEquals("Original", plain(frame.text(0, 3)));
        assertEquals("Micet REv2", plain(ChatColor.translateAlternateColorCodes('&', frame.header)));
        assertTrue(frame.header.contains("&b&lMicet &f&lREv2"));
        assertTrue(frame.footer.contains("1076097032"));
        assertEquals("", frame.text(1, 0));
        assertEquals("", frame.text(0, 19));
        assertEquals("", frame.text(2, 17));
    }

    @Test public void modernRostersUseAllFourColumnsAndIndependentSixteenPlayerPages() {
        TablistSettings settings = new TablistSettings(new YamlConfiguration());
        List<TabFrame.Entry> lobby = new ArrayList<>(), matches = new ArrayList<>();
        for (int i = 0; i < 33; i++) lobby.add(new TabFrame.Entry("Lobby" + i, i));
        for (int i = 0; i < 17; i++) matches.add(new TabFrame.Entry("Match" + i, i));
        Set<String> seen = new HashSet<>(), seenMatches = new HashSet<>();
        for (int page = 0; page < 3; page++) {
            TabFrame frame = new TabFrame.Builder(true, settings).set(0, 3, "Your Elo: 1337")
                    .rosters(lobby, matches, page * 5000L).build();
            assertEquals(4, frame.width);
            assertEquals("Your Elo: 1337", plain(frame.text(0, 3)));
            for (int y = 0; y < 8; y++) assertEquals("", frame.text(3, y));
            assertEquals("Page: " + (page + 1) + "/3", plain(frame.text(3, 8)));
            assertEquals("Page: " + (page % 2 + 1) + "/2", plain(frame.text(3, 13)));
            for (int y = 9; y <= 12; y++) for (int x = 0; x < 4; x++) {
                String name = plain(frame.text(x, y));
                if (!name.isEmpty()) seen.add(name);
            }
            for (int y = 14; y <= 17; y++) for (int x = 0; x < 4; x++) {
                String name = plain(frame.text(x, y));
                if (!name.isEmpty()) seenMatches.add(name);
            }
        }
        assertEquals(33, seen.size());
        assertEquals(17, seenMatches.size());
        TabFrame first = new TabFrame.Builder(true, settings).rosters(lobby, matches, 0).build();
        assertEquals("Lobby3", plain(first.text(3, 9)));
        assertEquals("Lobby15", plain(first.text(3, 12)));
    }

    @Test public void longCellsStayWithinLegacyTeamLimitsAndNeverSplitFormattingOrSurrogates() {
        for (String text : Arrays.asList("&b&lABCDEFGHIJKLMNOP's Party", "&fPotion Accuracy: &b100%",
                "&fQQ群: &b1076097032", "&b&l这是一个很长的队伍名称用于检查颜色代码和截断",
                "&b&l" + String.join("", Collections.nCopies(20, "\ud83d\ude00")),
                "&f1234567890123\ud83d\ude00abcdef", "&f1234567890123&b1234567890123456789")) {
            String cell = TabText.cell(text);
            assertTrue(cell, TabText.fits(cell));
            assertFalse(cell.endsWith("\u00a7"));
            for (int i = 0; i < cell.length(); i++) {
                if (Character.isHighSurrogate(cell.charAt(i))) {
                    assertTrue(i + 1 < cell.length() && Character.isLowSurrogate(cell.charAt(++i)));
                }
            }
        }
        assertEquals("Potion Accuracy: 100%", plain(TabText.cell("&fPotion Accuracy: &b100%")));
    }

    private static String plain(String text) { return ChatColor.stripColor(text); }
}
