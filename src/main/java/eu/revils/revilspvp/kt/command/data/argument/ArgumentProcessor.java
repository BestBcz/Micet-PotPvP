package eu.revils.revilspvp.kt.command.data.argument;

import eu.revils.revilspvp.kt.command.data.flag.Flag;
import eu.revils.revilspvp.kt.command.data.processor.Processor;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;

public final class ArgumentProcessor implements Processor<String[], Arguments> {
    @Override
    public Arguments process(String[] type) {
        ArrayList<String> flags = new ArrayList<>();
        List<String> arguments = new ArrayList<>();
        for (String arg : type) {
            if (arg == null || arg.isEmpty()) continue;
            Matcher matcher = Flag.FLAG_PATTERN.matcher(arg);
            if (matcher.matches()) {
                String flag = arg.substring(1);
                flags.add(flag.length() == 1 ? flag : flag.toLowerCase(Locale.ROOT));
            } else {
                arguments.add(arg);
            }
        }
        return new Arguments(arguments, flags);
    }
}
