package eu.bcz.micetpvp.util.hologram;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Read the text-only HolographicDisplays 2.x database without converting or saving it. */
final class LegacyHologramText {
    record Board(String world, double x, double y, double z, List<String> lines, double spacing) {}

    static List<Board> load(Path directory, Consumer<String> warning)
            throws IOException, InvalidConfigurationException {
        Path file = directory.resolve("database.yml");
        if (!Files.exists(file)) return List.of();
        YamlConfiguration database = read(file);
        double spacing = HologramService.LINE_HEIGHT;
        Path config = directory.resolve("config.yml");
        if (Files.exists(config)) {
            try {
                double gap = read(config).getDouble("space-between-lines", 0.02D);
                if (Double.isFinite(gap) && gap >= 0) spacing = 0.23D + gap;
            } catch (IOException | InvalidConfigurationException e) {
                warning.accept("Cannot read hologram spacing, using default: " + e.getMessage());
            }
        }
        List<Board> boards = new ArrayList<>();
        for (String key : database.getKeys(false)) {
            var entry = database.getConfigurationSection(key);
            if (entry == null) continue;
            String[] position = entry.getString("location", "").split("\\s*,\\s*", -1);
            List<String> lines = entry.getStringList("lines");
            if (position.length != 4 || position[0].isBlank() || lines.isEmpty()) {
                warning.accept("Skipping hologram '" + key + "': missing location or text.");
                continue;
            }
            try {
                double x = Double.parseDouble(position[1]);
                double y = Double.parseDouble(position[2]);
                double z = Double.parseDouble(position[3]);
                if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
                    throw new NumberFormatException();
                }
                boards.add(new Board(position[0].trim(), x, y, z, List.copyOf(lines), spacing));
            } catch (NumberFormatException e) {
                warning.accept("Skipping hologram '" + key + "': invalid coordinates.");
            }
        }
        return boards;
    }

    private static YamlConfiguration read(Path file) throws IOException, InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            yaml.load(reader);
        }
        return yaml;
    }

    private LegacyHologramText() {}
}
