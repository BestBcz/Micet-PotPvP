package eu.revils.revilspvp.kt.command.data.argument;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public final class Arguments {
    private final List<String> arguments;
    private final ArrayList<String> flags;

    public boolean hasFlag(String flag) {
        return flags.contains(flag.toLowerCase(Locale.ROOT));
    }

    public String join(int from, int to, char delimiter) {
        if (to >= arguments.size() || to < 1) to = arguments.size() - 1;
        if (from > to) return "";
        return String.join(String.valueOf(delimiter), arguments.subList(from, to + 1));
    }

    public String join(int from, char delimiter) {
        return join(from, -1, delimiter);
    }

    public String join(int from) {
        return join(from, ' ');
    }

    public String join(char delimiter) {
        return join(0, delimiter);
    }

    public String join() {
        return join(' ');
    }
}
