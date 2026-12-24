package eu.bcz.micetpvp.arena.menu.manageschematic;

import eu.bcz.micetpvp.locale.MenuText;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.arena.ArenaSchematic;
import eu.bcz.micetpvp.arena.menu.manageschematics.ManageSchematicsMenu;
import eu.bcz.micetpvp.util.menu.MenuBackButton;
import eu.bcz.micetpvp.util.menu.BooleanTraitButton;
import eu.bcz.micetpvp.util.menu.IntegerTraitButton;
import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.Menu;

import org.bukkit.ChatColor;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public final class ManageSchematicMenu extends Menu {

    private final ArenaSchematic schematic;

    public ManageSchematicMenu(ArenaSchematic schematic) {
        super();
        setAutoUpdate(true);

        this.schematic = schematic;
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();

        buttons.put(0, new SchematicStatusButton(schematic));
        buttons.put(1, new ToggleEnabledButton(schematic));

        buttons.put(3, new TeleportToModelButton(schematic));
        buttons.put(4, new SaveModelButton(schematic));

        if (MicetPvP.getInstance().getArenaHandler().getGrid().isBusy()) {
            Button busyButton = Button.placeholder(Material.WOOL, DyeColor.SILVER.getWoolData(), ChatColor.GRAY.toString() + ChatColor.BOLD + MenuText.text(player, "ui.grid-is-busy"));

            buttons.put(7, busyButton);
            buttons.put(8, busyButton);
        } else {
            buttons.put(7, new CreateCopiesButton(schematic));
            buttons.put(8, new RemoveCopiesButton(schematic));
        }

        buttons.put(9, new MenuBackButton(p -> new ManageSchematicsMenu().openMenu(p)));

        Consumer<ArenaSchematic> save = schematic -> {
            try {
                MicetPvP.getInstance().getArenaHandler().saveSchematics();
            } catch (Exception ex) {
                ex.printStackTrace();
            }
        };

        buttons.put(18, new IntegerTraitButton<>(schematic, MenuText.text(player, "ui.max-player-count"), ArenaSchematic::setMaxPlayerCount, ArenaSchematic::getMaxPlayerCount, save));
        buttons.put(19, new IntegerTraitButton<>(schematic, MenuText.text(player, "ui.min-player-count"), ArenaSchematic::setMinPlayerCount, ArenaSchematic::getMinPlayerCount, save));
        buttons.put(20, new BooleanTraitButton<>(schematic, MenuText.text(player, "ui.supports-ranked"), ArenaSchematic::setSupportsRanked, ArenaSchematic::isSupportsRanked, save));
        buttons.put(21, new BooleanTraitButton<>(schematic, MenuText.text(player, "ui.caveuhc-only"), ArenaSchematic::setCaveUHCOnly, ArenaSchematic::isCaveUHCOnly, save));
        buttons.put(22, new BooleanTraitButton<>(schematic, MenuText.text(player, "ui.sumo-only"), ArenaSchematic::setSumoOnly, ArenaSchematic::isSumoOnly, save));
        buttons.put(23, new BooleanTraitButton<>(schematic, MenuText.text(player, "ui.spleef-only"), ArenaSchematic::setSpleefOnly, ArenaSchematic::isSpleefOnly, save));
        buttons.put(24, new BooleanTraitButton<>(schematic, MenuText.text(player, "ui.builduhc-only"), ArenaSchematic::setBuildUHCOnly, ArenaSchematic::isBuildUHCOnly, save));
        buttons.put(25, new BooleanTraitButton<>(schematic, MenuText.text(player, "ui.hcf-only"), ArenaSchematic::setHCFOnly, ArenaSchematic::isHCFOnly, save));
        buttons.put(26, new BooleanTraitButton<>(schematic, MenuText.text(player, "ui.team-fights-only"), ArenaSchematic::setTeamFightsOnly, ArenaSchematic::isTeamFightsOnly, save));
        buttons.put(28, new BooleanTraitButton<>(schematic, MenuText.text(player, "ui.bedfight-only"), ArenaSchematic::setBedFightOnly, ArenaSchematic::isBedFightOnly, save));
        buttons.put(29, new BooleanTraitButton<>(schematic, MenuText.text(player, "ui.topfight-only"), ArenaSchematic::setTopFightOnly, ArenaSchematic::isTopFightOnly, save));
        buttons.put(30, new BooleanTraitButton<>(schematic, MenuText.text(player, "ui.boxing-only"), ArenaSchematic::setBoxingOnly, ArenaSchematic::isBoxingOnly, save));
        buttons.put(31, new BooleanTraitButton<>(schematic, MenuText.text(player, "ui.fireballfight-only"), ArenaSchematic::setFireballFightOnly, ArenaSchematic::isFireballFightOnly, save));
        buttons.put(32, new BooleanTraitButton<>(schematic, MenuText.text(player, "ui.blockfight-only"), ArenaSchematic::setBlockFightOnly, ArenaSchematic::isBlockFightOnly, save));
        buttons.put(33, new BooleanTraitButton<>(schematic, MenuText.text(player, "ui.emeraldrush-only"), ArenaSchematic::setEmeraldRushOnly, ArenaSchematic::isEmeraldRushOnly, save));
        buttons.put(34, new BooleanTraitButton<>(schematic, MenuText.text(player, "ui.skywars-only"), ArenaSchematic::setSkyWarsOnly, ArenaSchematic::isSkyWarsOnly, save));
        buttons.put(35, new BooleanTraitButton<>(schematic, MenuText.text(player, "ui.finaluhc-only"), ArenaSchematic::setFinalUhcOnly, ArenaSchematic::isFinalUhcOnly, save));
        buttons.put(27, new Button() {
            @Override
            public String getName(Player player) {
                return ChatColor.GREEN + MenuText.text(player, "ui.qrakn-game-events");
            }

            @Override
            public List<String> getDescription(Player player) {
                return Collections.singletonList(ChatColor.GRAY + MenuText.text(player, "ui.manage-which-events-can-utilize-this-arena"));
            }

            @Override
            public Material getMaterial(Player player) {
                return Material.EMERALD;
            }

            @Override
            public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
                new ManageEventsMenu(schematic).openMenu(player);
            }
        });

        return buttons;
    }

    @Override
    public String getTitle(Player player) {
        return MenuText.text(player, "ui.manage") + schematic.getName();
    }

}
