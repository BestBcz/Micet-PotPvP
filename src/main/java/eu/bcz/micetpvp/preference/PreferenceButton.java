package eu.bcz.micetpvp.preference;
import eu.revils.revilspvp.kt.menu.Button;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;
import java.util.*;
import java.util.function.Consumer;
public final class PreferenceButton extends Button {
    private final String name;
    private final Material material;
    private final List<String> lore;
    private final Consumer<Player> action;
    public PreferenceButton(String name, Material material, Consumer<Player> action, String... lore) {
        this.name = name; this.material = material; this.action = action; this.lore = Arrays.asList(lore);
    }
    public String getName(Player player) { return ChatColor.AQUA + name; }
    public Material getMaterial(Player player) { return material; }
    public List<String> getDescription(Player player) {
        List<String> description = new ArrayList<>();
        for (String line : lore) description.add(ChatColor.GRAY + line);
        return description;
    }
    public void clicked(Player player, int slot, ClickType type, InventoryView view) { action.accept(player); }
}
