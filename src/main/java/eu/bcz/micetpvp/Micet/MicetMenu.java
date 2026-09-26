package eu.bcz.micetpvp.Micet;

import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.util.PlayerUtils;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.*;

public class MicetMenu extends eu.revils.revilspvp.kt.menu.Menu {

    public MicetMenu() {
        super(ChatColor.translateAlternateColorCodes('&', "&bMicet &7服务器菜单"));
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
                "&f您好: &b" + player.getName(),
                Arrays.asList(
                        "&3&m⇒⇒&8&m-------------&3&m⇐⇐",
                        " &f延迟&7: " + PlayerUtils.getPing(player),
                        "&3&m⇒⇒&8&m-------------&3&m⇐⇐"),
                null));

        buttons.put(11, new MicetButton(Material.BEACON, (byte) 0,
                "&bLeaderboard &f- &b排行榜",
                Arrays.asList(
                        "&3&m⇒⇒&8&m-------------&3&m⇐⇐",
                        " &f查看排位分数",
                        "&3&m⇒⇒&8&m-------------&3&m⇐⇐"),
                Collections.singletonList("leaderboard")));

        buttons.put(13, new MicetButton(Material.ANVIL, (byte) 0,
                "&bMatch History &f- &b比赛记录",
                Arrays.asList(
                        "&3&m⇒⇒&8&m------------------&3&m⇐⇐",
                        " &f查看最近 &b27 &f场比赛",
                        " &f比赛记录最多保存 &b7 &f天",
                        "&7➢ &f点击查看赛后数据",
                        "&3&m⇒⇒&8&m------------------&3&m⇐⇐"),
                Collections.singletonList("mh")));

        buttons.put(15, new MicetButton(Material.GOLD_SWORD, (byte) 0,
                "&bBotDuel &f- &b人机对决",
                Arrays.asList(
                        "&3&m⇒⇒&8&m-------------&3&m⇐⇐",
                        " &fBeta测试版",
                        " &f基于内置mc客户端，提供最真实的对战",
                        "",
                        "&3&m⇒⇒&8&m-------------&3&m⇐⇐"),
                Collections.singletonList("botduel")));

        buttons.put(48, new MicetButton(Material.NETHER_STAR, (byte) 0,
                "&bMicet &f- &b玩家交流&联系方式",
                Arrays.asList(
                        "&3&m⇒⇒&8&m-------------------&3&m⇐⇐",
                        "",
                        "&8» &fQQ群&7: &b1076097032",
                        "&8» &f交流|意见|反馈&7: &b",
                        "",
                        "&3&m⇒⇒&8&m-------------------&3&m⇐⇐",
                        "&7Tips: 最好加入QQ群!"),
                Collections.singletonList("[close]")));

        buttons.put(49, new MicetButton(Material.DIODE, (byte) 0,
                "&bTags &f- &b称号",
                Arrays.asList("&7➤点击打开"),
                Collections.singletonList("tag"))); //

        buttons.put(50, new MicetButton(Material.PAPER, (byte) 0,
                "&bNameColor &f- &b名字颜色",
                Arrays.asList(
                        "&7➤点击打开",
                        "&8此功能为付费功能!"),
                Collections.singletonList("color")));

        buttons.put(29, new MicetButton(Material.INK_SACK, org.bukkit.DyeColor.ORANGE.getDyeData(),
                "&bKill Effects &f- &b击杀特效",
                Arrays.asList("&3&m⇒⇒&8&m-------------&3&m⇐⇐", " &f点击打开击杀特效菜单", " &f所有击杀特效都在此菜单选择", "&3&m⇒⇒&8&m-------------&3&m⇐⇐"),
                Collections.singletonList("killeffect")));

        buttons.put(53, new MicetButton(Material.BOOK, (byte) 0,
                "&bMicet &f- &bStaff名单",
                Arrays.asList(
                        "&3&m⇒⇒&8&m-------------------&3&m⇐⇐",
                        "",
                        "&3» &bMicet &7- &bREv2",
                        "    &8• &fBestBcz",
                        "&3» &bOwner &7- &b服主",
                        "    &8• &fCeydo",
                        "    &8• &fBiliBili_Xiaoka",
                        "    &8• &fYzcen",
                        "    &8• &fEmptyIrony",
                        "&3» &cAdministrator &7- &c管理员",
                        "    &8• &fGANGMEMBERLOWB",
                        "    &8• &fCziSKY",
                        "&3» &dModerator &7- &d监管",
                        "    &8• &fAV4399",
                        "    &8• &fW52",
                        "    &8• &fMztYuan",
                        "    &8• &fL77",
                        "    &8• &fMylr",
                        "&3» &5ChatMod &7- &d聊天监管",
                        "    &8• &fMztEsnIceXiaowei",
                        "",
                        "&3&m⇒⇒&8&m-------------------&3&m⇐⇐"),
                Collections.singletonList("[close]")));

        return buttons;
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
                meta.setOwner(player.getName());
                item.setItemMeta(meta);
            }
            return item;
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
}
