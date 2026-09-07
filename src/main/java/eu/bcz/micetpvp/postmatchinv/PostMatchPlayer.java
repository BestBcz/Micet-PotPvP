package eu.bcz.micetpvp.postmatchinv;

import com.google.common.collect.ImmutableList;

import eu.bcz.micetpvp.kittype.HealingMethod;
import eu.bcz.micetpvp.kittype.KitType;

import eu.revils.revilspvp.kt.util.PlayerUtils;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

import java.util.List;
import java.util.UUID;

import lombok.Getter;

public final class PostMatchPlayer {

    @Getter
    private final UUID playerUuid;
    @Getter
    private final String lastUsername;
    private final ItemStack[] armor;
    private final ItemStack[] inventory;
    @Getter
    private final List<PotionEffect> potionEffects;
    @Getter
    private final int hunger;
    @Getter
    private final double health;
    @Getter
    @org.bukkit.craftbukkit.libs.com.google.gson.annotations.SerializedName("kitType")
    private final String kitId;
    @Getter
    private final HealingMethod healingMethodUsed;
    @Getter
    private final int totalHits;
    @Getter
    private final int blockedHits;
    @Getter
    private final int criticalHits;
    @Getter
    private final int longestCombo;
    @Getter
    private final int missedPots;
    @Getter
    private final double thrownHp;
    @Getter
    private final double missedHp;
    @Getter
    private final double thrownDebuffs;
    @Getter
    private final double missedDebuffs;
    @Getter
    private final int ping;

    public PostMatchPlayer(Player player, KitType kitType, HealingMethod healingMethodUsed, int totalHits,
            int blockedHits, int criticalHits,
            int longestCombo,
            int missedPots, double thrownHp, double missedHp, double thrownDebuffs, double missedDebuffs) {
        this.playerUuid = player.getUniqueId();
        this.lastUsername = player.getName();
        this.armor = copyItems(player.getInventory().getArmorContents());
        this.inventory = copyItems(player.getInventory().getContents());
        this.potionEffects = ImmutableList.copyOf(player.getActivePotionEffects());
        this.hunger = player.getFoodLevel();
        this.health = player.getHealth();
        this.kitId = kitType.getId();
        this.healingMethodUsed = healingMethodUsed;
        this.totalHits = totalHits;
        this.blockedHits = blockedHits;
        this.criticalHits = criticalHits;
        this.longestCombo = longestCombo;
        this.missedPots = missedPots;
        this.thrownHp = thrownHp;
        this.missedHp = missedHp;
        this.thrownDebuffs = thrownDebuffs;
        this.missedDebuffs = missedDebuffs;
        this.ping = PlayerUtils.getPing(player);
    }

    public ItemStack[] getArmor() {
        return copyItems(armor);
    }

    public ItemStack[] getInventory() {
        return copyItems(inventory);
    }

    public static ItemStack[] copyItems(ItemStack[] items) {
        ItemStack[] copy = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) {
            copy[i] = items[i] == null ? null : items[i].clone();
        }
        return copy;
    }

}
