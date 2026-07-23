package eu.bcz.micetpvp.util;

import eu.bcz.micetpvp.MicetPvP;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.stream.Collectors;

public class MessageConfig {

    private File file;
    private FileConfiguration config;

    public MessageConfig() {
        this.file = new File(MicetPvP.getInstance().getDataFolder(), "messages.yml");
        if (!file.exists()) {
            MicetPvP.getInstance().saveResource("messages.yml", false);
        }
        loadConfig();
    }

    public void reload() {
        loadConfig();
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

    private void loadConfig() {
        this.config = YamlConfiguration.loadConfiguration(file);

        try (InputStream defaultsStream = MicetPvP.getInstance().getResource("messages.yml")) {
            if (defaultsStream != null) {
                this.config.setDefaults(YamlConfiguration.loadConfiguration(defaultsStream));
            }
        } catch (IOException ex) {
            throw new RuntimeException("Failed to load default messages.yml", ex);
        }
    }
}
