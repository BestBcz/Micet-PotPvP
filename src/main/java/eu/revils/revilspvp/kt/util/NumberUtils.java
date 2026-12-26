package eu.revils.revilspvp.kt.util;

public final class NumberUtils {
    public static final NumberUtils INSTANCE = new NumberUtils();

    private NumberUtils() {}

    public boolean isInteger(String input) {
        try {
            Integer.parseInt(input);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    public boolean isShort(String input) {
        if (!isInteger(input)) return false;
        int value = Integer.parseInt(input);
        return value > Short.MIN_VALUE && value < Short.MAX_VALUE;
    }
}
