package eu.revils.revilspvp.Micet.Menu;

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

        buttons.put(20, new MicetButton(Material.APPLE, (byte) 0,
                "&bUHC MEETUP",
                Arrays.asList(
                        "&3&m⇒⇒&8&m-------------&3&m⇐⇐",
                        " &f未完成.",
                        "&3&m⇒⇒&8&m-------------&3&m⇐⇐"),
                Collections.singletonList("[close]")));

        buttons.put(21, new MicetButton(Material.GOLDEN_APPLE, (byte) 1,
                "&bUHC &f- &b极限生存",
                Arrays.asList(
                        "&3&m⇒⇒&8&m-------------&3&m⇐⇐",
                        " &f这是一种真正的极限玩法",
                        " &f不推荐新手玩家游玩!",
                        "",
                        "&7➢ &f游戏人数&7: &b0", // Placeholder
                        "&3&m⇒⇒&8&m-------------&3&m⇐⇐"),
                Collections.singletonList("[connect] UHC")));

        buttons.put(22, new MicetButton(Material.LAVA_BUCKET, (byte) 0,
                "&bArenaPVP &f- &b竞技场",
                Arrays.asList(
                        "&3&m⇒⇒&8&m------------------&3&m⇐⇐",
                        " &f适合练习我的世界",
                        " &fPVP的竞技场服务器!",
                        "",
                        "&7➢ &f在线&7: &b0",
                        "&3&m⇒⇒&8&m------------------&3&m⇐⇐"),
                Collections.singletonList("[connect] ArenaPVP")));

        buttons.put(23, new MicetButton(Material.DIAMOND_SWORD, (byte) 0,
                "&bFFA &f- &b混战",
                Arrays.asList(
                        "&3&m⇒⇒&8&m-------------&3&m⇐⇐",
                        " &f未完成.",
                        "&3&m⇒⇒&8&m-------------&3&m⇐⇐"),
                Collections.singletonList("[close]")));

        buttons.put(24, new MicetButton(Material.BED, (byte) 0,
                "&bBedwars &f- &b起床战争",
                Arrays.asList(
                        "&3&m⇒⇒&8&m-------------&3&m⇐⇐",
                        " &f类似于德国起床战争",
                        " &f不是氪金起床!",
                        "",
                        "&7➢ &f在线&7: &b0",
                        "&3&m⇒⇒&8&m-------------&3&m⇐⇐"),
                Collections.singletonList("[connect] Bedwars")));

        buttons.put(29, new MicetButton(Material.POTION, (byte) 16421,
                "&bHCF &f- &b派系战争",
                Arrays.asList(
                        "&3&m⇒⇒&8&m-------------&3&m⇐⇐",
                        " &f通过创建自己的派系",
                        " &f与别的派系对决!",
                        "",
                        "&7➢ &c即将内测",
                        "&3&m⇒⇒&8&m-------------&3&m⇐⇐"),
                Collections.singletonList("[close]")));

        buttons.put(30, new MicetButton(Material.BLAZE_POWDER, (byte) 0,
                "&bTeamDeathMatch &f- &b团队死斗",
                Arrays.asList(
                        "&3&m⇒⇒&8&m-------------&3&m⇐⇐",
                        " &f玩家分成两个队伍",
                        " &f然后进行团队死斗!",
                        "",
                        "&7➢ &c即将内测",
                        "&3&m⇒⇒&8&m-------------&3&m⇐⇐"),
                Collections.singletonList("[close]")));

        buttons.put(48, new MicetButton(Material.NETHER_STAR, (byte) 0,
                "&bMicet &f- &b玩家交流&联系方式",
                Arrays.asList(
                        "&3&m⇒⇒&8&m-------------------&3&m⇐⇐",
                        "",
                        "&8» &fQQ群&7: &b1076097032",
                        "&8» &fDiscord&7: &b",
                        "",
                        "&3&m⇒⇒&8&m-------------------&3&m⇐⇐",
                        "&7Tips: 最好加入QQ群!"),
                Collections.singletonList("[close]")));

        buttons.put(49, new MicetButton(Material.DIODE, (byte) 0,
                "&bRank &f- &b称号",
                Arrays.asList("&7点击打开"),
                Collections.singletonList("rank"))); //

        buttons.put(50, new MicetButton(Material.PAPER, (byte) 0,
                "&bMicet &f- &b友情服务器",
                Arrays.asList(
                        "&3&m⇒⇒&8&m-------------------&3&m⇐⇐",
                        "",
                        "&8➤ &3Ar&7i&fes &6Elite &7- &fPas.Pub",
                        "&8➤ &cCiel &7- &fMc.CharaPVP.Cn",
                        "",
                        "&3&m⇒⇒&8&m-------------------&3&m⇐⇐",
                        "&7Tips: 申请请找服务器管理员。"),
                Collections.singletonList("[close]")));

        buttons.put(53, new MicetButton(Material.BOOK, (byte) 0,
                "&bMicet &f- &bStaff名单",
                Arrays.asList(
                        "&3&m⇒⇒&8&m-------------------&3&m⇐⇐",
                        "",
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
