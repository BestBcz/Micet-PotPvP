package eu.revils.revilspvp.kt.menu;

import lombok.RequiredArgsConstructor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Display an existing stack without rewriting its metadata. */
@RequiredArgsConstructor
public final class ItemButton extends Button {
    private final ItemStack item;

    @Override
    public ItemStack getButtonItem(Player player) {
        return item == null ? new ItemStack(Material.AIR) : item;
    }
}
