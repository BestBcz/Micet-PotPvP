package eu.bcz.micetpvp.kittype;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.qrakn.morpheus.game.event.impl.brackets.BracketsGameKitParameter;
import com.qrakn.morpheus.game.event.impl.lms.LastManStandingGameKitParameter;
import com.qrakn.morpheus.game.parameter.GameParameter;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.Micet.botduel.BotDifficulty;
import eu.bcz.micetpvp.Micet.botduel.SelectBotDifficultyMenu;
import eu.bcz.micetpvp.Micet.botduel.SelectBotLatencyMenu;
import eu.bcz.micetpvp.elo.EloHandler;
import eu.bcz.micetpvp.elo.repository.EloRepository;
import eu.bcz.micetpvp.kit.menu.kits.KitsMenu;
import eu.bcz.micetpvp.kittype.command.KitTypeBetaCommand;
import eu.bcz.micetpvp.kittype.menu.manage.ManageKitTypeMenu;
import eu.bcz.micetpvp.kittype.menu.select.CustomSelectKitTypeMenu;
import eu.bcz.micetpvp.kittype.menu.select.SelectKitTypeMenu;
import eu.bcz.micetpvp.lobby.menu.SpectateMenu;
import eu.bcz.micetpvp.lobby.menu.statistics.KitButton;
import eu.bcz.micetpvp.lobby.menu.statistics.PlayerButton;
import eu.bcz.micetpvp.locale.EventMenuText;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.history.MatchHistoryMenu;
import eu.bcz.micetpvp.match.history.MatchHistoryRecord;
import eu.bcz.micetpvp.preference.PreferenceHandler;
import eu.bcz.micetpvp.preference.PreferenceRepository;
import eu.bcz.micetpvp.preference.PreferenceStore;
import eu.bcz.micetpvp.queue.QueueHandler;
import eu.bcz.micetpvp.setting.Setting;
import eu.bcz.micetpvp.setting.SettingHandler;
import eu.bcz.micetpvp.setting.repository.SettingRepository;
import eu.bcz.micetpvp.tournament.TournamentHandler;
import eu.bcz.micetpvp.testutil.PostMatchFixture;
import eu.revils.revilspvp.kt.menu.Button;
import org.bson.Document;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.material.MaterialData;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.*;

import static eu.bcz.micetpvp.testutil.MatchFixtures.allocate;
import static eu.bcz.micetpvp.testutil.MatchFixtures.set;
import static org.junit.Assert.*;
import static org.mockito.Matchers.any;
import static org.mockito.Mockito.*;

public class KitTypeBetaMenuTest {

    private static final String EXPECTED_SUFFIX = " " + ChatColor.AQUA + ChatColor.BOLD + "BETA!!";

    private PostMatchFixture f;
    private List<KitType> previousTypes;
    private SettingHandler settings;

    @Before
    public void setUp() throws Exception {
        f = new PostMatchFixture();
        previousTypes = new ArrayList<>(KitType.getAllTypes());
        KitType.getAllTypes().clear();

        f.kit.setDisplayName("NodeBuff");
        f.kit.setDisplayColor(ChatColor.AQUA);
        f.kit.setIcon(new MaterialData(Material.DIAMOND_SWORD));
        f.kit.setSupportsRanked(true);
        f.kit.setBeta(false);
        KitType.getAllTypes().add(f.kit);

        settings = f.plugin.getSettingHandler();
        set(settings, "settingRepository", new SettingRepository() {
            @Override
            public Map<Setting, Boolean> loadSettings(UUID uuid) {
                return Collections.emptyMap();
            }

            @Override
            public void saveSettings(UUID uuid, Map<Setting, Boolean> values) {
            }
        });

        @SuppressWarnings("unchecked")
        MongoCollection<Document> collection = mock(MongoCollection.class);
        MongoDatabase database = mock(MongoDatabase.class);
        when(database.getCollection(any(String.class))).thenReturn(collection);
        set(f.plugin, "mongoDatabase", database);

        when(f.ticks.scheduler.runTaskAsynchronously(any(Plugin.class), any(Runnable.class))).thenAnswer(call -> {
            ((Runnable) call.getArguments()[1]).run();
            return mock(BukkitTask.class);
        });
    }

    @After
    public void tearDown() throws Exception {
        KitType.getAllTypes().clear();
        KitType.getAllTypes().addAll(previousTypes);
        if (f != null) {
            f.close();
        }
    }

    @Test
    public void betaDefaultsFalseSurvivesJsonRoundTripAndNeverPollutesQueueNametag() throws Exception {
        KitType legacy = MicetPvP.plainGson.fromJson("{\"_id\":\"OLD\",\"displayName\":\"OldKit\"}", KitType.class);
        assertFalse(legacy.isBeta());
        assertEquals("OldKit", legacy.getDisplayName());
        assertEquals("OldKit", legacy.getMenuDisplayName());

        f.kit.setBeta(true);
        String json = MicetPvP.plainGson.toJson(f.kit);
        KitType reloaded = MicetPvP.plainGson.fromJson(json, KitType.class);
        assertTrue(reloaded.isBeta());
        assertEquals("NodeBuff", reloaded.getDisplayName());
        assertEquals("NodeBuff" + EXPECTED_SUFFIX, reloaded.getMenuDisplayName());

        Player player = f.player("Alice", 0);
        f.enqueue(player, false);
        assertEquals("NodeBuff", QueueHandler.getCleanKitDisplayName(f.kit));
        assertEquals(ChatColor.AQUA + "[NodeBuff]", f.queues.getQueueSuffix(player));

        f.kit.setDisplayName("&eNodeBuff");
        assertEquals(ChatColor.YELLOW + "NodeBuff" + EXPECTED_SUFFIX, f.kit.getMenuDisplayName());
        assertEquals("NodeBuff" + EXPECTED_SUFFIX, f.kit.getPlainMenuDisplayName());
        assertEquals("NodeBuff", QueueHandler.getCleanKitDisplayName(f.kit));
    }

    @Test
    public void manageKitTypeMenuProvidesBetaToggleWithoutExpandingMenuAndCommandTogglesToo() throws Exception {
        Player zh = f.player("AdminZh", 0);
        Player en = f.player("AdminEn", 0);
        settings.loadSettings(zh.getUniqueId());
        settings.loadSettings(en.getUniqueId());
        settings.updateSetting(en, Setting.MENU_LANGUAGE_ENGLISH, true);

        ManageKitTypeMenu menu = new ManageKitTypeMenu(f.kit);
        Map<Integer, Button> zhButtons = menu.getButtons(zh);
        Map<Integer, Button> enButtons = menu.getButtons(en);

        assertEquals(81, menu.size(zhButtons));
        assertTrue(zhButtons.containsKey(0));
        assertTrue(zhButtons.containsKey(9));
        assertTrue(zhButtons.containsKey(72));
        assertTrue(zhButtons.containsKey(73));

        Button zhBeta = zhButtons.get(0);
        Button enBeta = enButtons.get(0);
        assertEquals(Material.LEVER, zhBeta.getMaterial(zh));
        assertTrue(zhBeta.getName(zh).contains("Beta 标记"));
        assertTrue(enBeta.getName(en).contains("Beta"));

        zhBeta.clicked(zh, 0, ClickType.LEFT, null);
        assertTrue(f.kit.isBeta());
        assertEquals(Material.REDSTONE_TORCH_ON, menu.getButtons(zh).get(0).getMaterial(zh));
        assertTrue(menu.getTitle(zh).contains("NodeBuff" + EXPECTED_SUFFIX));
        assertTrue(menu.getTitle(en).contains("NodeBuff" + EXPECTED_SUFFIX));
        assertTrue(menu.getTitle(zh).length() <= 32);
        assertTrue(menu.getTitle(en).length() <= 32);
        assertTrue(menu.getButtons(en).get(73).getDescription(en).toString()
                .contains("NodeBuff" + EXPECTED_SUFFIX + ChatColor.RED));

        KitTypeBetaCommand.execute(en, f.kit);
        assertFalse(f.kit.isBeta());
        assertEquals(Material.LEVER, menu.getButtons(en).get(0).getMaterial(en));
    }

    @Test
    public void selectAndCustomSelectKitTypeMenusShowCyanBoldBetaBadge() throws Exception {
        Player player = f.player("PlayerA", 0);
        SelectKitTypeMenu selectMenu = new SelectKitTypeMenu(kit -> {}, "menu.select-kit-type");
        CustomSelectKitTypeMenu queueMenu = new CustomSelectKitTypeMenu(
                kit -> {},
                kit -> new CustomSelectKitTypeMenu.CustomKitTypeMeta(1, Collections.singletonList("line")),
                "Join Queue",
                true);

        assertEquals(ChatColor.AQUA + "NodeBuff", selectMenu.getButtons(player).get(0).getName(player));
        assertEquals(ChatColor.AQUA + "NodeBuff", queueMenu.getButtons(player).get(0).getName(player));

        f.kit.setBeta(true);
        String expected = ChatColor.AQUA + "NodeBuff" + EXPECTED_SUFFIX;
        assertEquals(expected, selectMenu.getButtons(player).get(0).getName(player));
        assertEquals(expected, queueMenu.getButtons(player).get(0).getName(player));
    }

    @Test
    public void statisticsSpectateBotHistoryKitsAndEventMenusAllShowBetaBadgeSafely() throws Exception {
        Player zh = f.player("Chinese", 0);
        Player en = f.player("English", 0);
        settings.loadSettings(zh.getUniqueId());
        settings.loadSettings(en.getUniqueId());
        settings.updateSetting(en, Setting.MENU_LANGUAGE_ENGLISH, true);

        EloHandler eloHandler = allocate(EloHandler.class);
        set(eloHandler, "eloData", new HashMap<>());
        EloRepository eloRepository = mock(EloRepository.class);
        when(eloRepository.topElo(f.kit)).thenReturn(Collections.singletonMap("Chinese", 1234));
        set(eloHandler, "eloRepository", eloRepository);
        set(f.plugin, "eloHandler", eloHandler);

        PreferenceHandler prefHandler = allocate(PreferenceHandler.class);
        set(prefHandler, "store", new PreferenceStore(mock(PreferenceRepository.class), (u, ex) -> {}));
        set(f.plugin, "preferenceHandler", prefHandler);

        eu.revils.revilspvp.kt.uuid.UUIDCache uuidCache = mock(eu.revils.revilspvp.kt.uuid.UUIDCache.class);
        when(uuidCache.name(zh.getUniqueId())).thenReturn("Chinese");
        when(uuidCache.name(en.getUniqueId())).thenReturn("English");
        set(f.plugin, "uuidCache", uuidCache);

        f.kit.setBeta(true);

        // 1. StatisticsMenu: KitButton & PlayerButton (qLib Menu, uses § codes directly)
        KitButton kitButton = new KitButton(f.kit);
        assertTrue(kitButton.getName(en).startsWith(ChatColor.AQUA.toString() + ChatColor.BOLD + "NodeBuff" + EXPECTED_SUFFIX + ChatColor.GRAY));
        PlayerButton playerButton = new PlayerButton();
        assertTrue(playerButton.getDescription(en).toString()
                .contains(ChatColor.WHITE + "NodeBuff" + EXPECTED_SUFFIX + ChatColor.GRAY + " - "));

        // 2. SpectateMenu: SpectateButton
        TournamentHandler tournamentHandler = allocate(TournamentHandler.class);
        set(f.plugin, "tournamentHandler", tournamentHandler);
        Player viewer = f.player("Viewer", 0);
        settings.loadSettings(viewer.getUniqueId());
        settings.updateSetting(viewer, Setting.MENU_LANGUAGE_ENGLISH, true);
        Match match = f.ending(zh, en, false);
        set(match, "state", MatchState.IN_PROGRESS);
        set(match, "spectators", new HashSet<>());
        set(match.getTeams().get(1), "aliveMembers", new HashSet<>(Collections.singletonList(en.getUniqueId())));
        set(f.matches, "hostedMatches", new HashSet<>(Collections.singleton(match)));
        SpectateMenu spectateMenu = new SpectateMenu();
        Button spectateButton = spectateMenu.getAllPagesButtons(viewer).get(0);
        assertNotNull(spectateButton);
        assertTrue(spectateButton.getDescription(viewer).toString()
                .contains(ChatColor.GREEN + "NodeBuff" + EXPECTED_SUFFIX));

        // 3. SelectBotDifficultyMenu & SelectBotLatencyMenu
        SelectBotDifficultyMenu difficultyMenu = new SelectBotDifficultyMenu(f.kit, d -> {}, false);
        assertTrue(difficultyMenu.getButtons(en).get(4).getDescription(en).toString()
                .contains(ChatColor.WHITE + "NodeBuff" + EXPECTED_SUFFIX));
        SelectBotLatencyMenu latencyMenu = new SelectBotLatencyMenu(f.kit, BotDifficulty.NORMAL, ms -> {});
        assertTrue(latencyMenu.getButtons(en).get(10).getDescription(en).toString()
                .contains(ChatColor.WHITE + "NodeBuff" + EXPECTED_SUFFIX));

        // 4. MatchHistoryMenu
        set(match, "endedAt", new Date());
        MatchHistoryRecord record = new MatchHistoryRecord(match);
        assertEquals("NodeBuff", record.getKitName());
        MatchHistoryMenu historyMenu = new MatchHistoryMenu(Collections.singletonList(record));
        String historyLore = historyMenu.getButtons(en).get(0).getDescription(en).toString();
        assertTrue(historyLore.contains(ChatColor.WHITE + "NodeBuff" + EXPECTED_SUFFIX + ChatColor.WHITE + " (Unranked)"));

        // 5. KitsMenu title (shows BETA when <= 32 chars, safely falls back when > 32 chars)
        KitsMenu kitsMenu = new KitsMenu(f.kit);
        String zhKitsTitle = kitsMenu.getTitle(zh);
        String enKitsTitle = kitsMenu.getTitle(en);
        assertTrue(zhKitsTitle.contains("NodeBuff" + EXPECTED_SUFFIX));
        assertTrue(zhKitsTitle.length() <= 32);
        assertTrue(enKitsTitle.length() <= 32);

        f.kit.setDisplayName("SuperLongDisplayNameForTest12345");
        assertTrue(kitsMenu.getTitle(zh).length() <= 32);
        assertTrue(kitsMenu.getTitle(en).length() <= 32);
        assertTrue(new ManageKitTypeMenu(f.kit).getTitle(en).length() <= 32);
        f.kit.setDisplayName("NodeBuff");

        // 6. Morpheus HostParametersMenu options via EventMenuText
        GameParameter kitParam = mock(GameParameter.class);
        when(kitParam.getDisplayName()).thenReturn("Kit");
        BracketsGameKitParameter.BracketsGameKitOption bracketsOption =
                new BracketsGameKitParameter.BracketsGameKitOption(f.kit);
        LastManStandingGameKitParameter.LastManStandingGameKitOption lmsOption =
                new LastManStandingGameKitParameter.LastManStandingGameKitOption(f.kit);
        assertEquals("NodeBuff", bracketsOption.getDisplayName());
        assertEquals("NodeBuff", lmsOption.getDisplayName());
        assertEquals("NodeBuff" + EXPECTED_SUFFIX, EventMenuText.optionName(en, kitParam, bracketsOption));
        assertEquals("NodeBuff" + EXPECTED_SUFFIX, EventMenuText.optionName(zh, kitParam, lmsOption));
    }
}
