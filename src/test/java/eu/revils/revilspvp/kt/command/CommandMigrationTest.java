package eu.revils.revilspvp.kt.command;

import eu.bcz.micetpvp.party.command.PartyCreateCommand;
import eu.bcz.micetpvp.party.command.PartyInviteCommand;
import eu.bcz.micetpvp.testutil.PostMatchFixture;
import eu.revils.revilspvp.kt.command.bukkit.ExtendedCommand;
import eu.revils.revilspvp.kt.command.bukkit.ExtendedCommandMap;
import eu.revils.revilspvp.kt.command.data.argument.ArgumentProcessor;
import eu.revils.revilspvp.kt.command.data.argument.Arguments;
import eu.revils.revilspvp.kt.command.data.flag.Flag;
import eu.revils.revilspvp.kt.command.data.method.MethodProcessor;
import eu.revils.revilspvp.kt.command.data.parameter.Param;
import eu.revils.revilspvp.kt.command.data.parameter.impl.DoubleParameterType;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.SimpleCommandMap;
import org.bukkit.craftbukkit.v1_7_R4.CraftServer;
import org.bukkit.entity.Player;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Method;
import java.util.*;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class CommandMigrationTest {
    private PostMatchFixture fixture;
    private Map<String, CommandNode> previous;
    private Player sender;
    private static List<Object> received;

    @Before
    public void setup() throws Exception {
        fixture = new PostMatchFixture();
        sender = fixture.player("Alice", 0);
        Map<String, CommandNode> children = CommandHandler.getRootNode().getChildren();
        previous = new HashMap<>(children);
        children.clear();
        CraftServer server = (CraftServer) Bukkit.getServer();
        SimpleCommandMap original = new SimpleCommandMap(server);
        PostMatchFixture.field(CraftServer.class, "commandMap").set(server, original);
        fixture.plugin.commandHandler = new CommandHandler();
        fixture.plugin.commandHandler.load();
        assertTrue(server.getCommandMap() instanceof ExtendedCommandMap);
        assertNotNull(original.getCommand("version"));
        assertSame(original.getCommand("version"), server.getCommandMap().getCommand("version"));
    }

    @After
    public void cleanup() throws Exception {
        if (previous != null) {
            CommandHandler.getRootNode().getChildren().clear();
            CommandHandler.getRootNode().getChildren().putAll(previous);
        }
        received = null;
        if (fixture != null) fixture.close();
    }

    @Command(names = {"port send", "pt send"}, permission = "micet.test", logToConsole = false)
    public static void send(CommandSender sender, @Param(name = "count") int count,
                            @Flag(value = {"q", "quiet"}) boolean quiet,
                            @Param(name = "text", defaultValue = "default", wildcard = true) String text) {
        received = Arrays.asList(sender, count, quiet, text);
    }

    private void process(Class<?> type) {
        MethodProcessor processor = new MethodProcessor();
        for (Method method : type.getDeclaredMethods()) processor.process(method);
    }

    private ExtendedCommand command(String name) {
        return new ExtendedCommand(CommandHandler.getRootNode().getCommand(name), fixture.plugin);
    }

    @Test
    public void aliasPermissionFlagPositionAndWildcardArePreserved() {
        process(getClass());
        ExtendedCommand alias = command("pt");
        assertTrue(alias.tabComplete(sender, "/pt ").isEmpty());
        alias.execute(sender, "pt", new String[]{"send", "2"});
        verify(sender).sendMessage(ChatColor.RED + "No permission.");
        assertNull(received);
        when(sender.hasPermission("micet.test")).thenReturn(true);
        assertEquals(Collections.singletonList("send"), alias.tabComplete(sender, "pt s"));
        alias.execute(sender, "pt", new String[]{"SeNd", "-QuIeT", "-3", "hello", "world"});
        assertEquals(Arrays.asList(sender, -3, true, "hello world"), received);
        command("port").execute(sender, "micetpvp-test:port", new String[]{"send", "42"});
        assertEquals(Arrays.asList(sender, 42, false, "default"), received);
    }

    @Test
    public void trailingSpaceAndPartialTabInputReachPartySubcommands() {
        process(PartyCreateCommand.class);
        process(PartyInviteCommand.class);
        assertTrue(command("party").tabComplete(sender, "/party ").containsAll(Arrays.asList("create", "invite")));
        assertEquals(Collections.singletonList("create"), command("p").tabComplete(sender, "p   Cr"));
        assertFalse(command("party").tabComplete(sender, "party invite ").contains("**"));
        when(sender.isOp()).thenReturn(true);
        assertTrue(command("party").tabComplete(sender, "party invite ").contains("**"));
        Arguments args = new ArgumentProcessor().process(new String[]{"party", "invite", "Bob"});
        CommandNode leaf = command("party").getNode().findCommand(args);
        assertEquals("party invite", leaf.getFullLabel());
        assertEquals(Collections.singletonList("Bob"), args.getArguments());
    }

    @Test
    public void missingArgumentRequestsUsageAndInvalidNumbersDoNotInvokeCommand() throws Exception {
        process(getClass());
        CommandNode leaf = command("port").getNode().getCommand("port").getCommand("send");
        assertFalse(leaf.invoke(sender, new ArgumentProcessor().process(new String[0])));
        assertTrue(leaf.invoke(sender, new ArgumentProcessor().process(new String[]{"invalid"})));
        assertNull(received);
        DoubleParameterType decimal = new DoubleParameterType();
        assertNull(decimal.transform(sender, "NaN"));
        assertNull(decimal.transform(sender, "Infinity"));
        assertNull(decimal.transform(sender, "1e10"));
        assertEquals(-2.5, decimal.transform(sender, "-2.5"), 0.0);
    }
}
