package eu.bcz.micetpvp.event;

import eu.bcz.micetpvp.event.mode.SumoMode;
import eu.bcz.micetpvp.event.mode.TournamentMode;
import eu.bcz.micetpvp.setting.Setting;
import eu.bcz.micetpvp.setting.SettingHandler;
import eu.bcz.micetpvp.setting.repository.SettingRepository;
import eu.bcz.micetpvp.testutil.PostMatchFixture;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.craftbukkit.v1_7_R4.CraftServer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

import java.lang.reflect.Proxy;
import java.util.*;

import static eu.bcz.micetpvp.testutil.MatchFixtures.set;
import static org.junit.Assert.*;
import static org.mockito.Matchers.any;
import static org.mockito.Mockito.*;

public class EventNotificationsAndConfigTest {

    private PostMatchFixture f;
    private SettingHandler settings;
    private final List<String> consoleMessages = new ArrayList<>();

    @Before
    public void setup() throws Exception {
        f = new PostMatchFixture();
        settings = f.plugin.getSettingHandler();
        set(settings, "settingRepository", new SettingRepository() {
            @Override public Map<Setting, Boolean> loadSettings(UUID uuid) { return Collections.emptyMap(); }
            @Override public void saveSettings(UUID uuid, Map<Setting, Boolean> values) { }
        });
        when(f.ticks.scheduler.runTaskAsynchronously(any(Plugin.class), any(Runnable.class))).thenAnswer(call -> {
            ((Runnable) call.getArguments()[1]).run();
            return mock(BukkitTask.class);
        });

        ConsoleCommandSender console = (ConsoleCommandSender) Proxy.newProxyInstance(
                ConsoleCommandSender.class.getClassLoader(), new Class<?>[] { ConsoleCommandSender.class },
                (proxy, method, args) -> {
                    if ("sendMessage".equals(method.getName()) && args != null && args.length > 0) {
                        consoleMessages.add(String.valueOf(args[0]));
                    }
                    return null;
                });
        CraftServer server = (CraftServer) Bukkit.getServer();
        Object mcServer = PostMatchFixture.field(CraftServer.class, "console").get(server);
        PostMatchFixture.field(net.minecraft.server.v1_7_R4.MinecraftServer.class, "console").set(mcServer, console);
    }

    @After
    public void cleanup() throws Exception {
        if (f != null) f.close();
    }

    @Test
    public void publicEventInviteSendsSingleConciseClickableJoinLineInPlayerLanguage() throws Exception {
        Player zh = f.player("XiaoMing", 0);
        Player en = f.player("Steve", 0);
        settings.loadSettings(zh.getUniqueId());
        settings.loadSettings(en.getUniqueId());
        settings.updateSetting(en, Setting.MENU_LANGUAGE_ENGLISH, true);

        EventSession session = new EventSession(7, f.events, EventType.SUMO, EventScope.PUBLIC,
                zh.getUniqueId(), "XiaoMing", null, EventOptions.builder().teamSize(1).build(), new SumoMode());
        session.setState(EventState.RECRUITING);

        EventNotifier.broadcastPublicEventInvite(session);

        ArgumentCaptor<BaseComponent> zhCap = ArgumentCaptor.forClass(BaseComponent.class);
        ArgumentCaptor<BaseComponent> enCap = ArgumentCaptor.forClass(BaseComponent.class);
        verify(zh.spigot()).sendMessage(zhCap.capture());
        verify(en.spigot()).sendMessage(enCap.capture());

        assertTrue(zhCap.getValue().toPlainText().contains("点击加入"));
        assertTrue(enCap.getValue().toPlainText().contains("Click to Join"));
        assertTrue(hasRunCommand(zhCap.getValue(), "/event join 7"));
        assertTrue(hasRunCommand(enCap.getValue(), "/event join 7"));
    }

    @Test
    public void tournamentNotificationsRespectDefaultOffSettingsAndAlwaysDeliverToParticipants() throws Exception {
        assertFalse("Tournament join setting defaults off", Setting.SEE_TOURNAMENT_JOIN_MESSAGE.getDefaultValue());
        assertFalse("Tournament elimination setting defaults off", Setting.SEE_TOURNAMENT_ELIMINATION_MESSAGES.getDefaultValue());

        Player bystander = f.player("Bystander", 0);
        Player participant = f.player("Participant", 0);
        settings.loadSettings(bystander.getUniqueId());
        settings.loadSettings(participant.getUniqueId());

        EventSession tournament = new EventSession(3, f.events, EventType.TOURNAMENT, EventScope.PUBLIC,
                participant.getUniqueId(), "Participant", null,
                EventOptions.builder().kit(f.kit).teamSize(1).requiredTeams(4).build(), new TournamentMode());
        Set<UUID> involved = new HashSet<>(Collections.singleton(participant.getUniqueId()));

        // Default off: bystander receives nothing; participant & console receive announcement.
        EventNotifier.broadcastTournamentAnnouncement(tournament, involved, "event.tournament-winner", "Participant");
        verify(bystander, never()).sendMessage(anyString());
        verify(participant, times(1)).sendMessage(anyString());
        assertFalse(consoleMessages.isEmpty());

        // Opting in allows bystander to receive announcements.
        settings.updateSetting(bystander, Setting.SEE_TOURNAMENT_JOIN_MESSAGE, true);
        EventNotifier.broadcastTournamentAnnouncement(tournament, involved, "event.tournament-winner", "Participant");
        verify(bystander, times(1)).sendMessage(anyString());
    }

    @Test
    public void standaloneEventConfigParsesDefaultsAndSkipsMissingKitsSafely() {
        YamlConfiguration custom = new YamlConfiguration();
        custom.set("Public.HostCooldownSeconds", 120);
        custom.set("Brackets.Kits", Arrays.asList("NON_EXISTENT_KIT", f.kit.getId()));
        EventConfig config = new EventConfig(custom);

        assertEquals(120, config.getPublicHostCooldownSeconds());
        assertEquals(Arrays.asList("NON_EXISTENT_KIT", f.kit.getId()), config.getBracketsKitIds());
        // Missing kit does not crash resolveValidKits.
        assertNotNull(config.resolveValidKits(EventType.BRACKETS));

        EventConfig bundled = EventConfig.loadBundledDefault();
        assertEquals(300, bundled.getPublicHostCooldownSeconds());
        assertNotNull(bundled.getSkywarsType("Classic"));
        assertNotNull(bundled.getSkywarsType("MicetPvP"));
    }

    private static boolean hasRunCommand(BaseComponent root, String command) {
        if (root.getClickEvent() != null
                && root.getClickEvent().getAction() == ClickEvent.Action.RUN_COMMAND
                && command.equals(root.getClickEvent().getValue())) {
            return true;
        }
        if (root.getExtra() != null) {
            for (BaseComponent extra : root.getExtra()) {
                if (hasRunCommand(extra, command)) {
                    return true;
                }
            }
        }
        return false;
    }
}
