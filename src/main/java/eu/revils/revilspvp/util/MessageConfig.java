package eu.revils.revilspvp.util;

import eu.revils.revilspvp.RevilsPvP;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;

public class MessageConfig {

    private File file;
    private FileConfiguration config;

    public MessageConfig() {
        this.file = new File(RevilsPvP.getInstance().getDataFolder(), "messages.yml");
        if (!file.exists()) {
            RevilsPvP.getInstance().saveResource("messages.yml", false);
        }
        this.config = YamlConfiguration.loadConfiguration(file);
    }

    public void reload() {
        this.config = YamlConfiguration.loadConfiguration(file);
    }

    public void save() {
        try {
            this.config.save(file);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public String get(String path) {
        if (config.contains(path)) {
            return ChatColor.translateAlternateColorCodes('&', config.getString(path));
        }
        return "Missing message: " + path;
    }

    public List<String> getList(String path) {
        if (config.contains(path)) {
            return config.getStringList(path).stream()
                    .map(line -> ChatColor.translateAlternateColorCodes('&', line))
                    .collect(Collectors.toList());
        }
        return null;
    }
}
