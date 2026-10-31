package eu.bcz.micetpvp.util;

import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.junit.*;

import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Logger;

import static org.mockito.Mockito.*;

public class AutomaticRestartHandlerTest {
    private Object previousServer;
    private Server server;
    private BukkitScheduler scheduler;
    private BukkitTask task;
    private Plugin plugin;
    private Runnable check;
    private final AtomicLong clock = new AtomicLong();
    private final List<Player> online = new ArrayList<>();
    private AutomaticRestartHandler handler;

    @Before public void setup() throws Exception {
        Field field = Bukkit.class.getDeclaredField("server"); field.setAccessible(true);
        previousServer = field.get(null);
        server = mock(Server.class);
        scheduler = mock(BukkitScheduler.class);
        task = mock(BukkitTask.class);
        plugin = mock(Plugin.class);
        when(plugin.getLogger()).thenReturn(Logger.getAnonymousLogger());
        when(server.getScheduler()).thenReturn(scheduler);
        doReturn(online).when(server).getOnlinePlayers();
        when(scheduler.runTaskTimer(eq(plugin), any(Runnable.class), eq(1200L), eq(1200L)))
                .thenAnswer(call -> { check = (Runnable) call.getArguments()[1]; return task; });
        field.set(null, server);
        handler = new AutomaticRestartHandler(plugin, clock::get);
        handler.start();
    }

    @After public void cleanup() throws Exception {
        handler.stop();
        Field field = Bukkit.class.getDeclaredField("server"); field.setAccessible(true);
        field.set(null, previousServer);
    }

    @Test public void emptyServerCannotRestartBeforeTwentyFourHours() {
        clock.set(TimeUnit.HOURS.toNanos(24) - 1);
        check.run();
        verify(server, never()).shutdown();
        clock.incrementAndGet();
        check.run();
        check.run();
        verify(server).shutdown();
        verify(task).cancel();
    }

    @Test public void everyOnlineConnectionPostponesUntilTheLiveListIsEmpty() {
        Player hiddenPlayer = mock(Player.class);
        online.add(hiddenPlayer);
        clock.set(TimeUnit.HOURS.toNanos(24));
        for (int minute = 0; minute < 3; minute++) {
            check.run();
            clock.addAndGet(TimeUnit.MINUTES.toNanos(1));
        }
        verify(server, never()).shutdown();
        verifyZeroInteractions(hiddenPlayer);
        online.clear();
        check.run();
        verify(server).shutdown();
    }

    @Test public void aPlayerJoiningAfterAnEmptyCheckStillPreventsShutdown() {
        check.run();
        online.add(mock(Player.class));
        clock.set(TimeUnit.HOURS.toNanos(24));
        check.run();
        verify(server, never()).shutdown();
    }

    @Test public void startingTwiceDoesNotDuplicateTasksAndStopDisarmsCallbacks() {
        handler.start();
        verify(scheduler).runTaskTimer(eq(plugin), any(Runnable.class), eq(1200L), eq(1200L));
        handler.stop();
        clock.set(TimeUnit.HOURS.toNanos(25));
        check.run();
        verify(server, never()).shutdown();
        verify(task).cancel();
    }
}
