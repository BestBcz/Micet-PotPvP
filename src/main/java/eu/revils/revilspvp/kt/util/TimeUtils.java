package eu.revils.revilspvp.kt.util;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TimeUtils {
    private static final ThreadLocal<SimpleDateFormat> DATE_FORMAT =
            ThreadLocal.withInitial(() -> new SimpleDateFormat("MM/dd/yyyy HH:mm"));
    private static final Pattern DURATION = Pattern.compile("([0-9]+)([ywdhms])");
    private static final int[] SECONDS = {31_536_000, 604800, 86400, 3600, 60, 1};

    private TimeUtils() {}

    public static String formatIntoHHMMSS(int secs) { return formatIntoMMSS(secs); }
    public static String formatLongIntoHHMMSS(long secs) { return formatIntoMMSS((int) secs); }
    public static String formatLongIntoMMSS(long secs) { return formatIntoMMSS((int) secs); }

    public static String formatIntoMMSS(int secs) {
        int hours = secs / 3600;
        StringBuilder result = new StringBuilder(8);
        if (hours > 0) appendPadded(result, hours).append(':');
        appendPadded(result, secs / 60 % 60).append(':');
        return appendPadded(result, secs % 60).toString();
    }

    private static StringBuilder appendPadded(StringBuilder result, int value) {
        if (value < 10) result.append('0');
        return result.append(value);
    }

    private static String unit(int count, String name) {
        return count > 0 ? " " + count + " " + name + (count == 1 ? "" : "s") : "";
    }

    public static String formatIntoDetailedString(int secs) {
        if (secs == 0) return "0 seconds";
        return (unit(secs / 86400, "day") + unit(secs / 3600 % 24, "hour")
                + unit(secs / 60 % 60, "minute") + unit(secs % 60, "second")).trim();
    }

    public static String formatIntoShortString(int secs) {
        if (secs == 0) return "0 seconds";
        if (secs >= 86400) return (unit(secs / 86400, "day") + unit(secs / 3600 % 24, "hour")).trim();
        if (secs >= 3600) return (unit(secs / 3600, "hour") + unit(secs / 60 % 60, "minute")).trim();
        if (secs >= 60) return (unit(secs / 60, "minute") + unit(secs % 60, "second")).trim();
        return "";
    }

    public static String formatLongIntoDetailedString(long secs) {
        return formatIntoDetailedString((int) secs);
    }

    public static String formatIntoCalendarString(Date date) {
        return DATE_FORMAT.get().format(date);
    }

    public static int parseTime(String time) {
        if (time.isEmpty() || time.equals("0")) return 0;
        Matcher matcher = DURATION.matcher(time);
        if (!matcher.find()) throw new IllegalArgumentException("Invalid time provided.");
        int seconds = 0;
        do {
            seconds += Integer.parseInt(matcher.group(1)) * SECONDS["ywdhms".indexOf(matcher.group(2))];
        } while (matcher.find());
        return seconds;
    }

    public static long parseTimeToLong(String time) { return parseTime(time); }
    public static int getSecondsBetween(Date a, Date b) { return (int) getSecondsBetweenLong(a, b); }

    public static long getSecondsBetweenLong(Date a, Date b) {
        return Math.abs(a.getTime() - b.getTime()) / 1000L;
    }
}
