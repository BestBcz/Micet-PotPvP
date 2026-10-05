package eu.bcz.micetpvp.builduhc;

public enum BuildUhcMode {
    NORMAL("Normal", "normal"),
    BOWBOOST("BowBoost", "bowboost");

    private final String displayName;
    private final String commandName;

    BuildUhcMode(String displayName, String commandName) {
        this.displayName = displayName;
        this.commandName = commandName;
    }

    public String getDisplayName() { return displayName; }
    public String getCommandName() { return commandName; }

    public static BuildUhcMode parse(String input) {
        for (BuildUhcMode mode : values()) {
            if (mode.commandName.equalsIgnoreCase(input)) return mode;
        }
        throw new IllegalArgumentException("Unknown BuildUHC mode. Use normal or bowboost.");
    }
}
