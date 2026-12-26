package eu.revils.revilspvp.kt.command.data.flag;

import eu.revils.revilspvp.kt.command.data.Data;
import java.util.List;
import lombok.Value;

@Value
public class FlagData implements Data {
    List<String> names;
    String description;
    boolean defaultValue;
    int methodIndex;

    public boolean getDefaultValue() {
        return defaultValue;
    }
}
