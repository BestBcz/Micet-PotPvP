package eu.revils.revilspvp.kt.menu

import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

/** Display an existing item without changing its metadata, including empty inventory slots. */
class ItemButton(private val item: ItemStack?) : Button() {
    override fun getButtonItem(player: Player): ItemStack {
        return item ?: ItemStack(Material.AIR)
    }
}
