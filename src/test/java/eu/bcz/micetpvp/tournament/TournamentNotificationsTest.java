package eu.bcz.micetpvp.tournament;

import com.mongodb.client.FindIterable;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoCursor;
import com.mongodb.client.MongoDatabase;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.setting.Setting;
import eu.bcz.micetpvp.setting.SettingHandler;
import net.minecraft.server.v1_7_R4.DedicatedServer;
import net.minecraft.server.v1_7_R4.MinecraftServer;
import org.bukkit.Bukkit;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.craftbukkit.v1_7_R4.CraftServer;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.*;

import static org.junit.Assert.*;

public class TournamentNotificationsTest {
    private Object previousServer;
    private Object previousPlugin;
    private final UUID playerId = UUID.randomUUID();
    private final List<String> received = new ArrayList<>();
    private final List<String> consoleMessages = new ArrayList<>();
    private final Map<Setting, Boolean> preferences = new HashMap<>();
    private Tournament tournament;

    @Before public void setup() throws Exception {
        previousServer = field(Bukkit.class, "server").get(null);
        previousPlugin = field(MicetPvP.class, "instance").get(null);
        TestPlayer player = allocate(TestPlayer.class);
        player.playerId = playerId;
        player.received = received;
        ConsoleCommandSender console = (ConsoleCommandSender) Proxy.newProxyInstance(
                ConsoleCommandSender.class.getClassLoader(), new Class<?>[] { ConsoleCommandSender.class },
                (proxy, method, args) -> {
                    if (method.getName().equals("sendMessage")) {
                        consoleMessages.add((String) args[0]);
                        return null;
                    }
                    throw new AssertionError("Unexpected console call: " + method);
                });
        CraftServer server = allocate(CraftServer.class);
        field(CraftServer.class, "playerView").set(server, Collections.singletonList(player));
        MinecraftServer minecraftServer = allocate(DedicatedServer.class);
        field(MinecraftServer.class, "console").set(minecraftServer, console);
        field(CraftServer.class, "console").set(server, minecraftServer);
        field(Bukkit.class, "server").set(null, server);
        SettingHandler settings = allocate(SettingHandler.class);
        field(SettingHandler.class, "settingsData").set(settings, Collections.singletonMap(playerId, preferences));
        MicetPvP plugin = allocate(MicetPvP.class);
        field(MicetPvP.class, "settingHandler").set(plugin, settings);
        Object cursor = Proxy.newProxyInstance(MongoCursor.class.getClassLoader(),
                new Class<?>[] { MongoCursor.class }, (proxy, method, args) -> false);
        Object iterable = Proxy.newProxyInstance(FindIterable.class.getClassLoader(),
                new Class<?>[] { FindIterable.class }, (proxy, method, args) -> cursor);
        Object collection = Proxy.newProxyInstance(MongoCollection.class.getClassLoader(),
                new Class<?>[] { MongoCollection.class }, (proxy, method, args) -> iterable);
        Object database = Proxy.newProxyInstance(MongoDatabase.class.getClassLoader(),
                new Class<?>[] { MongoDatabase.class }, (proxy, method, args) -> collection);
        field(MicetPvP.class, "mongoDatabase").set(plugin, database);
        field(MicetPvP.class, "instance").set(null, plugin);
        KitType kit = allocate(KitType.class);
        field(KitType.class, "id").set(kit, "TEST");
        tournament = new Tournament(kit, 1, 4);
    }

    @After public void cleanup() throws Exception {
        field(Bukkit.class, "server").set(null, previousServer);
        field(MicetPvP.class, "instance").set(null, previousPlugin);
    }

    @Test public void defaultAndExplicitlyMutedPlayersDoNotReceiveAnnouncementsOrReminders() {
        tournament.broadcastMessage("Tournament started");
        tournament.broadcastJoinMessage();
        preferences.put(Setting.SEE_TOURNAMENT_JOIN_MESSAGE, false);
        tournament.broadcastMessage("Round begins in 30 seconds");
        tournament.broadcastJoinMessage();
        assertTrue(received.isEmpty());
        assertTrue(consoleMessages.contains("Tournament started"));
        assertTrue(consoleMessages.contains("Round begins in 30 seconds"));
    }

    @Test public void optedInPlayersReceiveAnnouncementsAndRemindersAndCanMuteImmediately() {
        preferences.put(Setting.SEE_TOURNAMENT_JOIN_MESSAGE, true);
        tournament.broadcastMessage("Tournament started");
        tournament.broadcastJoinMessage();
        assertEquals("Tournament started", received.get(0));
        assertTrue(received.stream().anyMatch(message -> message.contains("/join")));
        received.clear();
        preferences.put(Setting.SEE_TOURNAMENT_JOIN_MESSAGE, false);
        tournament.broadcastMessage("Tournament cancelled");
        tournament.broadcastJoinMessage();
        assertTrue(received.isEmpty());
    }

    @Test public void participantsKeepMatchUpdatesAndResultsAfterActiveTeamsAreCleared() throws Exception {
        Party party = allocate(Party.class);
        field(Party.class, "members").set(party, Collections.singleton(playerId));
        tournament.getActiveParties().add(party);
        tournament.broadcastMessage("Round begins in 5 seconds");
        assertEquals(Collections.singletonList("Round begins in 5 seconds"), received);
        Map<UUID, Party> participants = new HashMap<>();
        participants.put(playerId, party);
        field(Tournament.class, "partyMap").set(tournament, participants);
        tournament.getActiveParties().clear();
        tournament.broadcastMessage("Tournament winner");
        assertEquals("Tournament winner", received.get(1));
    }

    private static Field field(Class<?> type, String name) throws Exception {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static <T> T allocate(Class<T> type) throws Exception {
        Unsafe unsafe = (Unsafe) field(Unsafe.class, "theUnsafe").get(null);
        return type.cast(unsafe.allocateInstance(type));
    }

    // The legacy Player API contains return-type bridges that Java dynamic proxies reject.
    private static class TestPlayer extends CraftPlayer {
        private UUID playerId;
        private List<String> received;

        private TestPlayer() { super(null, null); }
        @Override public UUID getUniqueId() { return playerId; }
        @Override public void sendMessage(String message) { received.add(message); }
    }

}
