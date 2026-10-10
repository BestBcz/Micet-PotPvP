package eu.bcz.micetpvp.Micet.botduel;

/** Compatibility facade; all historical naming rules live in the shared contract. */
public final class BotUsernameRules {
    private BotUsernameRules() { }
    public static boolean matchesCurrent(String name) { return gg.mineral.bot.identity.BotUsernameRules.matchesCurrent(name); }
    public static boolean matchesLegacy(String name, String kit) { return gg.mineral.bot.identity.BotUsernameRules.matchesLegacy(name, kit); }
}
