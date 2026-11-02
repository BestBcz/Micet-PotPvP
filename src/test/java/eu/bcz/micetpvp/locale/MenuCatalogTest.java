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
    @Test public void booleanLikeKeysRemainDistinctStringsInBothLanguages() throws Exception {
        String[] keys = {"on", "off", "yes", "no"};
        String[][] translations = {{"开启", "关闭", "是", "否"}, {"On", "Off", "Yes", "No"}};
        String[] languages = {"zh_CN", "en_US"};
        for (int language = 0; language < languages.length; language++) {
            YamlConfiguration catalog = load(languages[language]);
            for (int key = 0; key < keys.length; key++) {
                String path = "ui." + keys[key];
                assertEquals(languages[language] + ": " + path,
                        translations[language][key], catalog.getString(path));
            }
            assertFalse(languages[language], catalog.contains("ui.true"));
            assertFalse(languages[language], catalog.contains("ui.false"));
        }
    }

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
