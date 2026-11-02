package eu.bcz.micetpvp.locale;

import eu.bcz.micetpvp.Micet.SettingsMenu;
import eu.bcz.micetpvp.Micet.botduel.SelectBotDifficultyMenu;
import eu.bcz.micetpvp.kittype.menu.select.SelectKitTypeMenu;
import eu.bcz.micetpvp.kit.Kit;
import eu.bcz.micetpvp.kit.menu.editkit.EditKitMenu;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.history.MatchHistoryMenu;
import eu.bcz.micetpvp.match.history.MatchHistoryRecord;
import eu.bcz.micetpvp.postmatchinv.PostMatchPlayer;
import eu.bcz.micetpvp.postmatchinv.menu.PostMatchMenu;
import eu.bcz.micetpvp.nomisplace.SelectKbMenu;
import eu.bcz.micetpvp.setting.Setting;
import eu.bcz.micetpvp.setting.SettingHandler;
import eu.bcz.micetpvp.setting.repository.SettingRepository;
import eu.bcz.micetpvp.testutil.PostMatchFixture;
import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.Menu;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.enchantments.Enchantment;
import org.junit.*;

import java.util.*;

import static eu.bcz.micetpvp.testutil.MatchFixtures.set;
import static eu.bcz.micetpvp.testutil.MatchFixtures.allocate;
import static org.junit.Assert.*;
import static org.mockito.Matchers.*;
import static org.mockito.Mockito.*;

public class MenuSettingsTest {
    private PostMatchFixture f;
    private SettingHandler settings;
    private final Map<UUID, Map<Setting, Boolean>> saved = new HashMap<>();

    @Before public void setup() throws Exception {
        f = new PostMatchFixture();
        settings = f.plugin.getSettingHandler();
        set(settings, "settingRepository", new SettingRepository() {
            public Map<Setting, Boolean> loadSettings(UUID uuid) {
                return new HashMap<>(saved.getOrDefault(uuid, Collections.emptyMap()));
            }
            public void saveSettings(UUID uuid, Map<Setting, Boolean> values) {
                saved.put(uuid, new HashMap<>(values));
            }
        });
        when(f.ticks.scheduler.runTaskAsynchronously(any(Plugin.class), any(Runnable.class))).thenAnswer(call -> {
            ((Runnable) call.getArguments()[1]).run();
            return mock(BukkitTask.class);
        });
    }

    @After public void cleanup() throws Exception {
        if (f != null) {
            for (Player player : f.players.values()) Menu.getCurrentlyOpenedMenus().remove(player.getName());
            f.close();
        }
    }

    @Test public void oldRecordsUseDefaultsAndBothNewSettingsSurviveReload() throws Exception {
        Player a = f.player("A", 0), b = f.player("B", 0);
        saved.put(a.getUniqueId(), new HashMap<>(Collections.singletonMap(Setting.SHOW_SCOREBOARD, false)));
        settings.loadSettings(a.getUniqueId());
        assertFalse(MenuText.isEnglish(a));
        assertTrue(settings.getSetting(a, Setting.REQUEUE_IN_HELD_SLOT));
        settings.updateSetting(a, Setting.MENU_LANGUAGE_ENGLISH, true);
        settings.updateSetting(a, Setting.REQUEUE_IN_HELD_SLOT, false);
        settings.unloadSettings(a);
        settings.loadSettings(a.getUniqueId());
        assertTrue(MenuText.isEnglish(a));
        assertFalse(settings.getSetting(a, Setting.REQUEUE_IN_HELD_SLOT));
        assertFalse(settings.getSetting(a, Setting.SHOW_SCOREBOARD));
        assertFalse(MenuText.isEnglish(b));
        assertTrue(settings.getSetting(b, Setting.REQUEUE_IN_HELD_SLOT));
    }

    @Test public void settingsHasFourCenteredEntrancesAndLanguageSwitchRefreshesOnTheServerThread() throws Exception {
        Player a = f.player("A", 0), b = f.player("B", 0);
        SettingsMenu menu = new SettingsMenu();
        Map<Integer, Button> buttons = menu.getButtons(a);
        assertEquals(new HashSet<>(Arrays.asList(10, 12, 14, 16)), buttons.keySet());
        assertEquals(27, menu.size(buttons));
        assertTrue(menu.getReadOnly());
        assertEquals(Material.LEASH, buttons.get(10).getMaterial(a));
        assertEquals(Material.BOOK, buttons.get(12).getMaterial(a));
        assertEquals(Material.REDSTONE, buttons.get(14).getMaterial(a));
        Button language = buttons.get(16);
        assertEquals(Material.REDSTONE_TORCH_ON, language.getMaterial(a));
        assertEquals("竞技场设置", plain(menu.getTitle(a)));
        assertTrue(language.getDescription(a).toString().contains("简体中文"));
        List<Runnable> nextTick = new ArrayList<>();
        when(f.ticks.scheduler.runTask(any(Plugin.class), any(Runnable.class))).thenAnswer(call -> {
            nextTick.add((Runnable) call.getArguments()[1]);
            return mock(BukkitTask.class);
        });
        Menu.getCurrentlyOpenedMenus().put(a.getName(), menu);
        language.clicked(a, 16, ClickType.LEFT, null);
        assertEquals(1, nextTick.size());
        assertEquals(Material.LEVER, language.getMaterial(a));
        assertEquals("Arena Settings", plain(menu.getTitle(a)));
        assertEquals("Preferences", plain(menu.getButtons(a).get(10).getName(a)));
        assertEquals(Material.REDSTONE_TORCH_ON, language.getMaterial(b));
        // Navigating away before the callback must not reopen a stale settings page.
        Menu.getCurrentlyOpenedMenus().remove(a.getName());
        nextTick.get(0).run();
        verify(a, never()).closeInventory();
        language.clicked(a, 16, ClickType.RIGHT, null);
        assertFalse(MenuText.isEnglish(a));
        assertEquals(Material.REDSTONE_TORCH_ON, language.getMaterial(a));
    }

    @Test public void optionsHidesTheLanguageFlagAndRendersBothPositionStates() throws Exception {
        Player player = f.player("A", 0);
        eu.bcz.micetpvp.setting.menu.SettingsMenu menu = new eu.bcz.micetpvp.setting.menu.SettingsMenu();
        Map<Integer, Button> buttons = menu.getButtons(player);
        assertEquals(Setting.values().length - 2, buttons.size());
        Button position = buttons.get(Collections.max(buttons.keySet()));
        assertEquals(Material.PAPER, position.getMaterial(player));
        assertTrue(position.getName(player).contains("赛后再玩一把位置"));
        assertTrue(position.getDescription(player).toString().contains("► §a当前选中格"));
        position.clicked(player, 9, ClickType.LEFT, null);
        assertFalse(settings.getSetting(player, Setting.REQUEUE_IN_HELD_SLOT));
        assertTrue(position.getDescription(player).toString().contains("► §a固定第三格"));
        settings.updateSetting(player, Setting.MENU_LANGUAGE_ENGLISH, true);
        for (Button button : menu.getButtons(player).values()) {
            assertFalse(button.getName(player).matches(".*[\\p{IsHan}].*"));
            assertFalse(button.getName(player).contains("menu."));
        }
        assertTrue(position.getDescription(player).toString().contains("Fixed third slot"));
    }

    @Test public void reusableMenusResolveTheViewersLanguageAndPreserveCustomNames() throws Exception {
        Player chinese = f.player("Chinese", 0), english = f.player("English", 0);
        settings.updateSetting(english, Setting.MENU_LANGUAGE_ENGLISH, true);
        SelectKbMenu kb = new SelectKbMenu(value -> {});
        assertEquals("自定义击退", plain(kb.getButtons(chinese).get(7).getName(chinese)));
        assertEquals("Custom KB", plain(kb.getButtons(english).get(7).getName(english)));
        SelectKitTypeMenu kits = new SelectKitTypeMenu(value -> {}, "menu.select-kit-type");
        assertEquals("选择模式...", plain(kits.getTitle(chinese)));
        assertEquals("Select a kit type...", plain(kits.getTitle(english)));
        SelectBotDifficultyMenu bots = new SelectBotDifficultyMenu(f.kit, value -> {}, false);
        assertEquals("高手", plain(bots.getButtons(chinese).get(6).getName(chinese)));
        assertEquals("Pro", plain(bots.getButtons(english).get(6).getName(english)));
        assertTrue(bots.getButtons(english).get(6).getDescription(english).toString().contains("Faster aim"));
        assertEquals("自定义地图", MenuText.resolve(english, "自定义地图"));
        assertEquals("Inventory: 名字{1}", MenuText.text(english, "menu.live-inventory-title", "名字{1}", "wrong"));
    }

    private static String plain(String text) { return ChatColor.stripColor(text); }

    @Test public void kitEditingAndPostMatchViewsKeepEquipmentMetadataInBothLanguages() throws Exception {
        Player zh = f.player("Chinese", 0), en = f.player("English", 0);
        settings.updateSetting(en, Setting.MENU_LANGUAGE_ENGLISH, true);
        ItemStack helmet = new ItemStack(Material.DIAMOND_HELMET);
        Enchantment enchantment = mock(Enchantment.class);
        when(enchantment.getId()).thenReturn(0);
        when(enchantment.getName()).thenReturn("PROTECTION_ENVIRONMENTAL");
        helmet.addUnsafeEnchantment(enchantment, 2);
        ItemMeta metadata = helmet.getItemMeta();
        metadata.setDisplayName("Custom 名称 {0}");
        metadata.setLore(Arrays.asList("Original lore", "玩家自定义说明"));
        helmet.setItemMeta(metadata);
        ItemStack original = helmet.clone();
        set(f.kit, "defaultArmor", new ItemStack[]{helmet});
        Kit kit = new Kit(); kit.setType(f.kit); kit.setName("My Kit 自定义");
        EditKitMenu editor = new EditKitMenu(kit);
        for (Player viewer : Arrays.asList(zh, en)) {
            ItemStack icon = editor.getButtons(viewer).get(18).getButtonItem(viewer);
            assertEquals(original.getEnchantments(), icon.getEnchantments());
            assertEquals(original.getItemMeta().getDisplayName(), icon.getItemMeta().getDisplayName());
            assertEquals(original, helmet);
            assertTrue(editor.getTitle(viewer).contains(kit.getName()));
            assertSame(helmet, Button.fromItem(helmet).getButtonItem(viewer));
        }
        Match match = f.ending(zh, en, false);
        set(match, "endedAt", new Date());
        PostMatchPlayer snapshot = allocate(PostMatchPlayer.class);
        set(snapshot, "playerUuid", zh.getUniqueId()); set(snapshot, "lastUsername", zh.getName());
        ItemStack[] inventory = new ItemStack[36]; inventory[0] = helmet;
        set(snapshot, "inventory", inventory); set(snapshot, "armor", new ItemStack[4]);
        set(snapshot, "potionEffects", Collections.emptyList());
        set(match, "postMatchPlayers", new HashMap<>(Collections.singletonMap(zh.getUniqueId(), snapshot)));
        MatchHistoryRecord record = new MatchHistoryRecord(match);
        MatchHistoryMenu history = new MatchHistoryMenu(Collections.singletonList(record));
        assertTrue(history.getButtons(zh).get(0).getDescription(zh).toString().contains("胜利"));
        assertTrue(history.getButtons(en).get(0).getDescription(en).toString().contains("Defeat"));
        PostMatchMenu postMatch = new PostMatchMenu(record, zh.getUniqueId());
        assertTrue(postMatch.getReadOnly());
        for (Player viewer : Arrays.asList(zh, en)) {
            assertEquals(original, postMatch.getButtons(viewer).get(27).getButtonItem(viewer));
            assertEquals(original, helmet);
            assertTrue(postMatch.getTitle(viewer).contains(zh.getName()));
        }
        assertTrue(postMatch.getButtons(zh).get(48).getDescription(zh).toString().contains("暴击次数"));
        assertTrue(postMatch.getButtons(en).get(48).getDescription(en).toString().contains("Critical Hits"));
    }
}
