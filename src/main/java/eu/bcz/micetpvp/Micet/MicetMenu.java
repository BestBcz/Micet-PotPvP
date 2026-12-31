package eu.bcz.micetpvp.Micet;

import eu.bcz.micetpvp.MicetPvPLang;
import eu.bcz.micetpvp.event.EventScope;
import eu.bcz.micetpvp.event.EventType;
import eu.bcz.micetpvp.event.menu.HostEventMenu;
import eu.bcz.micetpvp.locale.MenuText;

import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.util.PlayerUtils;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.*;

public class MicetMenu extends eu.revils.revilspvp.kt.menu.Menu {

    static final int LEADERBOARD_SLOT = 20;
    static final int MATCH_HISTORY_SLOT = 22;
    static final int BOT_DUEL_SLOT = 24;
    static final int HOST_EVENT_SLOT = 31;
    static final int STORE_SLOT = 45;
    static final String STORE_URL = "https://micet.cc.cd/#shop";

    public MicetMenu() {
        super();
        setAutoUpdate(true);
        setReadOnly(true);
    }

    @Command(names = { "menu" }, permission = "")
    public static void open(Player player) {
        new MicetMenu().openMenu(player);
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();

        buttons.put(0, new MicetButton(Material.SKULL_ITEM, (byte) 3,
                MenuText.text(player, "ui.hello") + player.getName(),
                Arrays.asList(
                        "&3&m⇒⇒&8&m-------------&3&m⇐⇐",
                        MenuText.text(player, "ui.ping") + PlayerUtils.getPing(player),
                        "&3&m⇒⇒&8&m-------------&3&m⇐⇐"),
                null));

        buttons.put(LEADERBOARD_SLOT, new MicetButton(Material.BEACON, (byte) 0,
                MenuText.text(player, "ui.leaderboard"),
                Arrays.asList(
                        "&3&m⇒⇒&8&m-------------&3&m⇐⇐",
                        MenuText.text(player, "ui.view-ranked-ratings"),
                        "&3&m⇒⇒&8&m-------------&3&m⇐⇐"),
                Collections.singletonList("leaderboard")));

        buttons.put(MATCH_HISTORY_SLOT, new MicetButton(Material.ANVIL, (byte) 0,
                MenuText.text(player, "ui.match-history-2"),
                Arrays.asList(
                        "&3&m⇒⇒&8&m------------------&3&m⇐⇐",
                        MenuText.text(player, "ui.view-your-latest-27-matches"),
                        MenuText.text(player, "ui.match-history-is-kept-for-up-to-7-days"),
                        MenuText.text(player, "ui.click-to-view-post-match-data"),
                        "&3&m⇒⇒&8&m------------------&3&m⇐⇐"),
                Collections.singletonList("mh")));

        buttons.put(BOT_DUEL_SLOT, new MicetButton(Material.GOLD_SWORD, (byte) 0,
                MenuText.text(player, "ui.bot-duel"),
                Arrays.asList(
                        "&3&m⇒⇒&8&m-------------&3&m⇐⇐",
                        MenuText.text(player, "ui.beta-version"),
                        MenuText.text(player, "ui.a-real-minecraft-client-for-authentic-combat"),
                        "",
                        "&3&m⇒⇒&8&m-------------&3&m⇐⇐"),
                Collections.singletonList("botduel")));

        buttons.put(HOST_EVENT_SLOT, new HostPublicEventButton());

        buttons.put(STORE_SLOT, new MicetButton(Material.GOLD_INGOT, (byte) 0,
                MenuText.text(player, "ui.store"),
                Arrays.asList(
                        "&3&m⇒⇒&8&m------------------&3&m⇐⇐",
                        MenuText.text(player, "ui.store-website"),
                        MenuText.text(player, "ui.store-click-to-open"),
                        "&3&m⇒⇒&8&m------------------&3&m⇐⇐"),
                Collections.singletonList("[url] " + STORE_URL)));

        buttons.put(48, new MicetButton(Material.NETHER_STAR, (byte) 0,
                MenuText.text(player, "ui.micet-community-contact"),
                Arrays.asList(
                        "&3&m⇒⇒&8&m-------------------&3&m⇐⇐",
                        "",
                        MenuText.text(player, "ui.qq-group-1076097032"),
                        MenuText.text(player, "ui.discussion-suggestions-feedback"),
                        "",
                        "&3&m⇒⇒&8&m-------------------&3&m⇐⇐",
                        MenuText.text(player, "ui.tip-join-our-qq-group")),
                Collections.singletonList("[close]")));

        buttons.put(49, new MicetButton(Material.DIODE, (byte) 0,
                MenuText.text(player, "ui.tags"),
                Arrays.asList(MenuText.text(player, "ui.click-to-open")),
                Collections.singletonList("tag"))); //

        buttons.put(50, new MicetButton(Material.PAPER, (byte) 0,
                MenuText.text(player, "ui.name-color"),
                Arrays.asList(
                        MenuText.text(player, "ui.click-to-open"),
                        MenuText.text(player, "ui.this-is-a-paid-feature")),
                Collections.singletonList("color")));

        buttons.put(29, new MicetButton(Material.INK_SACK, org.bukkit.DyeColor.ORANGE.getDyeData(),
                MenuText.text(player, "ui.kill-effects"),
                Arrays.asList("&3&m⇒⇒&8&m-------------&3&m⇐⇐", MenuText.text(player, "ui.click-to-open-kill-effects"), MenuText.text(player, "ui.select-all-kill-effects-here"), "&3&m⇒⇒&8&m-------------&3&m⇐⇐"),
                Collections.singletonList("killeffect")));

        buttons.put(53, new MicetButton(Material.BOOK, (byte) 0,
                MenuText.text(player, "ui.micet-staff"),
                Arrays.asList(
                        "&3&m⇒⇒&8&m-------------------&3&m⇐⇐",
                        "",
                        "&3» &bMicet &7- &b" + MicetPvPLang.REVISION,
                        "    &8• &fBestBcz",
                        MenuText.text(player, "ui.owner"),
                        "    &8• &fCeydo",
                        "    &8• &fBiliBili_Xiaoka",
                        "    &8• &fYzcen",
                        "    &8• &fEmptyIrony",
                        MenuText.text(player, "ui.administrator"),
                        "    &8• &fGANGMEMBERLOWB",
                        "    &8• &fCziSKY",
                        MenuText.text(player, "ui.moderator"),
                        "    &8• &fAV4399",
                        "    &8• &fW52",
                        "    &8• &fMztYuan",
                        "    &8• &fL77",
                        "    &8• &fMylr",
                        MenuText.text(player, "ui.chat-moderator"),
                        "    &8• &fMztEsnIceXiaowei",
                        "",
                        "&3&m⇒⇒&8&m-------------------&3&m⇐⇐"),
                Collections.singletonList("[close]")));

        return buttons;
    }

    private static final class HostPublicEventButton extends Button {
        @Override
        public String getName(Player player) {
            return MenuText.text(player, "ui.host-event-button");
        }

        @Override
        public List<String> getDescription(Player player) {
            boolean permitted = EventType.canHostAnyPublic(player);
            List<String> lore = new ArrayList<>();
            lore.add(ChatColor.translateAlternateColorCodes('&', "&3&m⇒⇒&8&m------------------&3&m⇐⇐"));
            lore.add(MenuText.text(player, "ui.host-event-lore-permitted"));
            lore.add(MenuText.text(player, permitted ? "ui.host-event-click" : "ui.host-event-lore-locked"));
            lore.add(ChatColor.translateAlternateColorCodes('&', "&3&m⇒⇒&8&m------------------&3&m⇐⇐"));
            return lore;
        }

        @Override
        public Material getMaterial(Player player) {
            return Material.FIREWORK;
        }

        @Override
        public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
            if (!EventType.canHostAnyPublic(player)) {
                player.closeInventory();
                MenuText.send(player, "event.host-no-permission");
                return;
            }
            new HostEventMenu(EventScope.PUBLIC).openMenu(player);
        }
    }

    private static class MicetButton extends Button {
        private final Material material;
        private final byte data;
        private final String name;
        private final List<String> lore;
        private final List<String> commands;

        public MicetButton(Material material, byte data, String name, List<String> lore, List<String> commands) {
            this.material = material;
            this.data = data;
            this.name = name;
            this.lore = lore;
            this.commands = commands;
        }

        @Override
        public String getName(Player player) {
            return ChatColor.translateAlternateColorCodes('&', name);
        }

        @Override
        public List<String> getDescription(Player player) {
            List<String> coloredLore = new ArrayList<>();
            if (lore != null) {
                for (String line : lore) {
                    coloredLore.add(ChatColor.translateAlternateColorCodes('&', line));
                }
            }
            return coloredLore;
        }

        @Override
        public Material getMaterial(Player player) {
            return material;
        }

        @Override
        public byte getDamageValue(Player player) {
            return data;
        }

        @Override
        public ItemStack getButtonItem(Player player) {
            ItemStack item = super.getButtonItem(player);
            if (material == Material.SKULL_ITEM && data == 3) {
                SkullMeta meta = (SkullMeta) item.getItemMeta();
                if (!applyOnlinePlayerProfile(meta, player)) {
                    meta.setOwner(player.getName());
                }
                item.setItemMeta(meta);
            }
            return item;
        }

        private boolean applyOnlinePlayerProfile(SkullMeta meta, Player player) {
            if (meta == null || !(player instanceof org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer)) {
                return false;
            }
            try {
                com.mojang.authlib.GameProfile profile =
                        ((org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer) player).getProfile();
                if (profile == null || !profile.getProperties().containsKey("textures")) {
                    return false;
                }
                java.lang.reflect.Field profileField = meta.getClass().getDeclaredField("profile");
                profileField.setAccessible(true);
                profileField.set(meta, profile);
                return true;
            } catch (ReflectiveOperationException ignored) {
                return false;
            }
        }

        @Override
        public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
            if (commands != null) {
                for (String cmd : commands) {
                    if (cmd.equals("killeffect") && org.bukkit.Bukkit.getPluginCommand(cmd) == null) {
                        player.closeInventory();
                        player.sendMessage(ChatColor.RED + "击杀特效插件未安装或未启用。");
                        return;
                    }
                    if (cmd.equals("[close]")) {
                        player.closeInventory();
                    } else if (cmd.startsWith("[url] ")) {
                        String url = cmd.substring(6).trim();
                        player.closeInventory();
                        player.spigot().sendMessage(createUrlComponent(player, url));
                    } else if (cmd.startsWith("[connect] ")) {
                        String server = cmd.substring(10);
                        player.chat("/server " + server); // Fallback if no Bungee util
                    } else if (cmd.startsWith("[player] ")) {
                        player.performCommand(cmd.substring(9));
                    } else {
                        player.performCommand(cmd);
                    }
                }
            }
        }
    }
    static TextComponent createUrlComponent(Player player, String url) {
        BaseComponent[] parts = TextComponent.fromLegacyText(MenuText.text(player, "ui.store-chat-message", url));
        ClickEvent click = new ClickEvent(ClickEvent.Action.OPEN_URL, url);
        HoverEvent hover = new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                TextComponent.fromLegacyText(MenuText.text(player, "ui.store-chat-hover")));
        TextComponent root = new TextComponent("");
        for (BaseComponent part : parts) {
            part.setClickEvent(click);
            part.setHoverEvent(hover);
            root.addExtra(part);
        }
        return root;
    }

    @Override
    public String getTitle(Player player) {
        return ChatColor.translateAlternateColorCodes('&', MenuText.text(player, "ui.micet-server-menu"));
    }

}
