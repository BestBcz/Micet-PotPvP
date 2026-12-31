package eu.bcz.micetpvp.Micet;

import eu.bcz.micetpvp.setting.Setting;
import eu.bcz.micetpvp.setting.SettingHandler;
import eu.bcz.micetpvp.setting.repository.SettingRepository;
import eu.bcz.micetpvp.testutil.PostMatchFixture;
import eu.revils.revilspvp.kt.menu.Button;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.minecraft.server.v1_8_R3.EntityPlayer;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

import java.util.*;

import static eu.bcz.micetpvp.testutil.MatchFixtures.allocate;
import static eu.bcz.micetpvp.testutil.MatchFixtures.set;
import static org.junit.Assert.*;
import static org.mockito.Matchers.any;
import static org.mockito.Mockito.*;

public class MicetMenuTest {
    private PostMatchFixture f;
    private SettingHandler settings;

    @Before
    public void setup() throws Exception {
        f = new PostMatchFixture();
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
        when(f.ticks.scheduler.runTaskAsynchronously(any(Plugin.class), any(Runnable.class))).thenAnswer(call -> {
            ((Runnable) call.getArguments()[1]).run();
            return mock(BukkitTask.class);
        });
    }

    @After
    public void cleanup() throws Exception {
        if (f != null) {
            f.close();
        }
    }

    private CraftPlayer viewer(String name) throws Exception {
        CraftPlayer player = mock(CraftPlayer.class);
        UUID id = UUID.randomUUID();
        EntityPlayer handle = allocate(EntityPlayer.class);
        handle.ping = 35;
        when(player.getUniqueId()).thenReturn(id);
        when(player.getName()).thenReturn(name);
        when(player.getHandle()).thenReturn(handle);
        when(player.spigot()).thenReturn(mock(Player.Spigot.class));
        settings.loadSettings(id);
        return player;
    }

    @Test
    public void storeButtonLivesInBottomLeftWithGoldIngotAndLocalizedWebsiteLore() throws Exception {
        CraftPlayer chinese = viewer("Chinese");
        CraftPlayer english = viewer("English");
        settings.updateSetting(english, Setting.MENU_LANGUAGE_ENGLISH, true);

        MicetMenu menu = new MicetMenu();
        Map<Integer, Button> zhButtons = menu.getButtons(chinese);
        Map<Integer, Button> enButtons = menu.getButtons(english);

        assertEquals(54, menu.size(zhButtons));
        assertTrue(zhButtons.keySet().containsAll(Arrays.asList(0, 20, 22, 24, 29, 31, 45, 48, 49, 50, 53)));
        assertFalse(zhButtons.containsKey(11));
        assertFalse(zhButtons.containsKey(13));
        assertFalse(zhButtons.containsKey(15));

        String staffVersion = ChatColor.translateAlternateColorCodes('&', "&3» &bMicet &7- &bREv3");
        assertTrue(zhButtons.get(53).getDescription(chinese).contains(staffVersion));
        assertTrue(enButtons.get(53).getDescription(english).contains(staffVersion));

        Button zhHost = zhButtons.get(MicetMenu.HOST_EVENT_SLOT);
        Button enHost = enButtons.get(MicetMenu.HOST_EVENT_SLOT);
        assertEquals(Material.FIREWORK, zhHost.getMaterial(chinese));
        assertEquals(ChatColor.AQUA + "举办活动", zhHost.getName(chinese));
        assertEquals(ChatColor.AQUA + "Host Event", enHost.getName(english));
        assertTrue(ChatColor.stripColor(zhHost.getDescription(chinese).toString()).contains("需要付费等级或管理员权限"));
        assertTrue(ChatColor.stripColor(enHost.getDescription(english).toString()).contains("Requires a paid rank"));
        when(english.hasPermission("micetpvp.event.host.sumo")).thenReturn(true);
        assertTrue(ChatColor.stripColor(enHost.getDescription(english).toString()).contains("Click to open"));

        Button zhStore = zhButtons.get(MicetMenu.STORE_SLOT);
        Button enStore = enButtons.get(MicetMenu.STORE_SLOT);
        assertEquals(Material.GOLD_INGOT, zhStore.getMaterial(chinese));
        assertEquals((byte) 0, zhStore.getDamageValue(chinese));
        assertEquals(Material.GOLD_INGOT, enStore.getMaterial(english));
        assertEquals((byte) 0, enStore.getDamageValue(english));

        assertEquals(ChatColor.AQUA + "商店", zhStore.getName(chinese));
        assertEquals(ChatColor.AQUA + "Store", enStore.getName(english));

        List<String> zhLore = zhStore.getDescription(chinese);
        List<String> enLore = enStore.getDescription(english);
        assertEquals(4, zhLore.size());
        assertEquals(4, enLore.size());
        assertTrue(ChatColor.stripColor(zhLore.get(0)).contains("⇒⇒"));
        assertTrue(ChatColor.stripColor(zhLore.get(3)).contains("⇐⇐"));
        assertTrue(ChatColor.stripColor(zhLore.toString()).contains("micet.cc.cd"));
        assertTrue(ChatColor.stripColor(enLore.toString()).contains("micet.cc.cd"));
        for (String line : enLore) {
            assertFalse("English lore must not contain Chinese characters: " + line,
                    line.matches(".*[\\p{IsHan}].*"));
        }
    }

    @Test
    public void clickingStoreButtonClosesMenuAndSendsClickableStoreUrl() throws Exception {
        CraftPlayer chinese = viewer("Chinese");
        CraftPlayer english = viewer("English");
        settings.updateSetting(english, Setting.MENU_LANGUAGE_ENGLISH, true);

        for (CraftPlayer viewer : Arrays.asList(chinese, english)) {
            MicetMenu menu = new MicetMenu();
            Button store = menu.getButtons(viewer).get(MicetMenu.STORE_SLOT);
            store.clicked(viewer, MicetMenu.STORE_SLOT, ClickType.LEFT, null);

            verify(viewer).closeInventory();
            ArgumentCaptor<BaseComponent> sent = ArgumentCaptor.forClass(BaseComponent.class);
            verify(viewer.spigot()).sendMessage(sent.capture());

            BaseComponent root = sent.getValue();
            assertTrue(root instanceof TextComponent);
            assertTrue(ChatColor.stripColor(root.toPlainText()).contains(MicetMenu.STORE_URL));
            List<BaseComponent> extras = root.getExtra();
            assertNotNull(extras);
            assertFalse(extras.isEmpty());
            for (BaseComponent part : extras) {
                ClickEvent click = part.getClickEvent();
                assertNotNull(click);
                assertEquals(ClickEvent.Action.OPEN_URL, click.getAction());
                assertEquals(MicetMenu.STORE_URL, click.getValue());
                HoverEvent hover = part.getHoverEvent();
                assertNotNull(hover);
                assertEquals(HoverEvent.Action.SHOW_TEXT, hover.getAction());
                assertTrue(hover.getValue().length > 0);
            }
        }
    }

    @Test
    public void profileButtonReusesOnlinePlayerTexturesProfileWhenAvailable() throws Exception {
        CraftPlayer player = viewer("Xu_Chun");
        com.mojang.authlib.GameProfile texturedProfile =
                new com.mojang.authlib.GameProfile(player.getUniqueId(), "Xu_Chun");
        texturedProfile.getProperties().put("textures",
                new com.mojang.authlib.properties.Property("textures", "dummyValue", "dummySig"));
        when(player.getProfile()).thenReturn(texturedProfile);

        MicetMenu menu = new MicetMenu();
        Button profileButton = menu.getButtons(player).get(0);
        org.bukkit.inventory.ItemStack item = profileButton.getButtonItem(player);

        assertEquals(Material.SKULL_ITEM, item.getType());
        org.bukkit.inventory.meta.SkullMeta meta = (org.bukkit.inventory.meta.SkullMeta) item.getItemMeta();
        java.lang.reflect.Field profileField = meta.getClass().getDeclaredField("profile");
        profileField.setAccessible(true);
        com.mojang.authlib.GameProfile applied =
                (com.mojang.authlib.GameProfile) profileField.get(meta);
        assertNotNull(applied);
        assertEquals("Xu_Chun", applied.getName());
        assertTrue(applied.getProperties().containsKey("textures"));
    }
}
