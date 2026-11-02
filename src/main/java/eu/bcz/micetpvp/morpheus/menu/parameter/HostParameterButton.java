package eu.bcz.micetpvp.morpheus.menu.parameter;

import eu.bcz.micetpvp.locale.MenuText;

import eu.bcz.micetpvp.locale.EventMenuText;

import com.qrakn.morpheus.game.parameter.GameParameter;
import com.qrakn.morpheus.game.parameter.GameParameterOption;
import lombok.Getter;
import eu.revils.revilspvp.kt.menu.Button;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;

import java.util.ArrayList;
import java.util.List;

public class HostParameterButton extends Button {

    private final GameParameter parameter;
    @Getter private GameParameterOption selectedOption;

    HostParameterButton(GameParameter parameter) {
        this.parameter = parameter;
        this.selectedOption = parameter.getOptions().get(0);
    }

    @Override
    public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
        int index = parameter.getOptions().indexOf(selectedOption);

        if (index + 1 == parameter.getOptions().size()) {
            index = 0;
        } else {
            index++;
        }

        selectedOption = parameter.getOptions().get(index);
    }

    @Override
    public String getName(Player player) {
        return ChatColor.DARK_PURPLE + EventMenuText.parameterName(player, parameter);
    }

    @Override
    public List<String> getDescription(Player player) {
        List<String> toReturn = new ArrayList<>();

        for (GameParameterOption option : parameter.getOptions()) {
            if (option.equals(selectedOption)) {
                toReturn.add(ChatColor.GREEN + "» " + ChatColor.GRAY + EventMenuText.optionName(player, parameter, option));
            } else {
                toReturn.add(ChatColor.GRAY + EventMenuText.optionName(player, parameter, option));
            }
        }

        return toReturn;
    }

    @Override
    public Material getMaterial(Player player) {
        return selectedOption.getIcon().getType();
    }

    @Override
    public int getAmount(Player player) {
        return selectedOption.getIcon().getAmount();
    }

    @Override
    public byte getDamageValue(Player player) {
        return (byte) selectedOption.getIcon().getDurability();
    }
}
