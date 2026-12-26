package eu.revils.revilspvp.kt.command.data.method;

import eu.bcz.micetpvp.MicetPvP;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.CommandHandler;
import eu.revils.revilspvp.kt.command.CommandNode;
import eu.revils.revilspvp.kt.command.data.Data;
import eu.revils.revilspvp.kt.command.data.flag.Flag;
import eu.revils.revilspvp.kt.command.data.flag.FlagData;
import eu.revils.revilspvp.kt.command.data.parameter.Param;
import eu.revils.revilspvp.kt.command.data.parameter.ParameterData;
import eu.revils.revilspvp.kt.command.data.parameter.ParameterType;
import eu.revils.revilspvp.kt.command.data.processor.Processor;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.bukkit.command.CommandSender;

public final class MethodProcessor implements Processor<Method, Set<CommandNode>> {
    @Override
    public Set<CommandNode> process(Method method) {
        Command command = method.getAnnotation(Command.class);
        if (command == null || method.getParameterCount() == 0
                || !CommandSender.class.isAssignableFrom(method.getParameterTypes()[0])) {
            return null;
        }

        List<String> flags = new ArrayList<>();
        List<Data> parameters = new ArrayList<>();
        Parameter[] args = method.getParameters();
        for (int i = 1; i < args.length; i++) {
            Parameter arg = args[i];
            Param param = arg.getAnnotation(Param.class);
            if (param != null) {
                ParameterType<?> handler = MicetPvP.getInstance().commandHandler.getParameterType(arg.getType());
                parameters.add(new ParameterData(param.name(), param.defaultValue(), arg.getType(),
                        param.wildcard(), i, new LinkedHashSet<>(Arrays.asList(param.tabCompleteFlags())),
                        handler == null ? null : handler.getClass()));
            } else {
                Flag flag = arg.getAnnotation(Flag.class);
                if (flag == null) {
                    throw new IllegalArgumentException("Every data, other than the sender, must be annotated with Param");
                }
                List<String> names = Arrays.asList(flag.value());
                parameters.add(new FlagData(names, flag.description(), flag.defaultValue(), i));
                flags.addAll(names);
            }
        }

        Set<CommandNode> registered = new HashSet<>();
        for (String name : command.names()) {
            String[] path = name.trim().toLowerCase(Locale.ROOT).split(" ");
            Class<?> owner = method.getDeclaringClass();
            // Bukkit registers the outer node. The inner path also consumes the root label.
            CommandNode root = CommandHandler.getRootNode();
            CommandNode wrapper = root.getCommand(path[0]);
            if (wrapper == null) {
                wrapper = new CommandNode(owner);
                wrapper.setName(path[0]);
                root.registerCommand(wrapper);
            } else {
                wrapper.getAliases().add(path[0]);
            }
            CommandNode current = wrapper;
            for (String label : path) {
                CommandNode child = current.getCommand(label);
                if (child == null) {
                    child = new CommandNode(owner);
                    child.setName(label);
                    if (current == wrapper) child.setPermission("");
                    current.registerCommand(child);
                }
                current = child;
            }
            current.setMethod(method);
            current.setAsync(command.async());
            current.setHidden(command.hidden());
            current.setPermission(command.permission());
            current.setDescription(command.description());
            current.setValidFlags(flags);
            current.setParameters(parameters);
            current.setLogToConsole(command.logToConsole());
            registered.add(wrapper);
        }
        return registered;
    }
}
