package eu.revils.revilspvp.kt.command.data.parameter;

import eu.revils.revilspvp.kt.command.data.Data;
import java.util.Set;
import lombok.Value;

@Value
public class ParameterData implements Data {
    String name;
    String defaultValue;
    Class<?> type;
    boolean wildcard;
    int methodIndex;
    Set<String> tabCompleteFlags;
    Class<?> parameterType;

    public boolean getWildcard() {
        return wildcard;
    }
}
