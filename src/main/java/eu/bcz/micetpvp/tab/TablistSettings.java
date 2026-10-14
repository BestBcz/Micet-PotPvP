package eu.bcz.micetpvp.tab;

import org.bukkit.configuration.ConfigurationSection;

final class TablistSettings {
    final boolean enabled;
    final boolean debugEntitySync;
    final long refreshTicks;
    final long pageMillis;
    final String address;
    final String qqGroup;

    TablistSettings(ConfigurationSection config) {
        enabled = config.getBoolean("Tablist.Enabled", true);
        debugEntitySync = config.getBoolean("Tablist.DebugEntitySync", false);
        refreshTicks = Math.max(1, config.getLong("Tablist.RefreshTicks", 5));
        pageMillis = Math.max(1, Math.min(Integer.MAX_VALUE, config.getLong("Tablist.PageSeconds", 5))) * 1000L;
        address = config.getString("Tablist.ServerAddress", "Micet.cc");
        qqGroup = config.getString("Tablist.QQGroup", "1076097032");
    }
}
