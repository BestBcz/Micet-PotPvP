package eu.bcz.micetpvp.locale;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.*;

public class MenuCatalogTest {
    @Test public void catalogsHaveIdenticalKeysAndPlaceholdersAndEveryValueRenders() throws Exception {
        YamlConfiguration chinese = load("zh_CN"), english = load("en_US");
        assertEquals(chinese.getKeys(true), english.getKeys(true));
        for (String key : english.getKeys(true)) {
            if (!english.isString(key)) continue;
            String en = english.getString(key), zh = chinese.getString(key);
            assertNotNull(key, zh);
            assertEquals(key, placeholders(en), placeholders(zh));
            assertNotNull(key, MenuText.text(null, key));
        }
    }

    private static YamlConfiguration load(String language) throws Exception {
        try (InputStreamReader reader = new InputStreamReader(MenuCatalogTest.class.getResourceAsStream(
                "/lang/" + language + ".yml"), StandardCharsets.UTF_8)) {
            YamlConfiguration config = new YamlConfiguration();
            config.load(reader);
            return config;
        }
    }

    private static Set<String> placeholders(String value) {
        Set<String> result = new HashSet<>();
        Matcher matcher = Pattern.compile("\\{\\d+}").matcher(value);
        while (matcher.find()) result.add(matcher.group());
        return result;
    }
}
