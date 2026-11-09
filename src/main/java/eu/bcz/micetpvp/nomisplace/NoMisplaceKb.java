package eu.bcz.micetpvp.nomisplace;

import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.MicetPvP;
import eu.revils.revilspvp.kt.util.Callback;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class NoMisplaceKb {
    private NoMisplaceKb() {}

    public static boolean isKit(KitType kit) {
        return kit != null && kit.getId() != null
                && kit.getId().replace("_", "").replace("-", "").equalsIgnoreCase("NoMisPlace");
    }

    public static boolean validate(KitType kit, KbSelection selection, CommandSender sender) {
        if (!isKit(kit)) return true;
        String error = selection == null ? "Please select a NoMisPlace KB before starting."
                : selection.resolve() == null ? "KB profile '" + selection.getDisplayName() + "' is missing. Match not started."
                : null;
        if (error != null && sender != null) sender.sendMessage(ChatColor.RED + error);
        return error == null;
    }

    public static void choose(Player player, KitType kit, Callback<KbSelection> callback) {
        if (isKit(kit)) new SelectKbMenu(callback).openMenu(player);
        else callback.callback(null);
    }

    public static boolean validateQueue(KitType kit, KbSelection selection, CommandSender sender) {
        if (isKit(kit) && selection != null && selection.isCustom()) {
            if (sender != null) sender.sendMessage(ChatColor.RED
                    + "公共匹配不支持自定义 KB，请选择一个预设 KB。");
            return false;
        }
        return validate(kit, selection, sender);
    }

    public static void chooseQueue(Player player, KitType kit, boolean ranked, boolean party,
            Callback<KbSelection> callback) {
        if (isKit(kit)) new SelectKbMenu(callback, selection -> MicetPvP.getInstance().getQueueHandler()
                .getKbPopulation(kit, ranked, party, selection)).openMenu(player);
        else callback.callback(null);
    }

    public static KbSelection parseConsole(String input) {
        String[] parts = input == null ? new String[0] : input.trim().split("\\s+");
        if (parts.length == 1) return KbSelection.preset(parts[0]);
        if (parts.length == 4 && "custom".equalsIgnoreCase(parts[0])) {
            return KbSelection.parseCustomInput(parts[1] + " " + parts[2] + " " + parts[3]);
        }
        throw new IllegalArgumentException("Use MineHQ2018, MMC2017, MMC, SYUU or custom <horizontal> <vertical> <verticalLimit>.");
    }
}
