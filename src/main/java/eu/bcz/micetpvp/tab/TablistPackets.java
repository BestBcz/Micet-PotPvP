package eu.bcz.micetpvp.tab;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.event.UserDisconnectEvent;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.GameMode;
import com.github.retrooper.packetevents.protocol.player.TextureProperty;
import com.github.retrooper.packetevents.protocol.player.UserProfile;
import com.github.retrooper.packetevents.protocol.util.LegacyComponent;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerJoinGame;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfo;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfo.Action;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfo.PlayerData;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerListHeaderAndFooter;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import com.mojang.authlib.GameProfile;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/** Owns the 1.7 grid and 1.8 header/footer. Native 1.8 profiles belong to the server. */
final class TablistPackets extends PacketListenerAbstract {
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();
    private final Map<UUID, User> joiningLegacy = new ConcurrentHashMap<>();
    private final BiConsumer<Player, PacketWrapper<?>> sender;

    // This PE fork exposes the client side of Via as preVia in both directions.
    // Only filter the translated 1.7 rows. ViaRewind still needs every native
    // ADD_PLAYER to resolve names and signed properties on future spawns.
    private final PacketListenerAbstract legacyRows = new PacketListenerAbstract(PacketListenerPriority.HIGHEST) {
        @Override public boolean isPreVia() { return true; }

        @Override public void onPacketSend(PacketSendEvent event) {
            if (event.isCancelled() || event.getPacketType() != PacketType.Play.Server.PLAYER_INFO
                    || !legacy(event)) return;
            UUID viewer = event.getUser().getUUID();
            if (viewer == null) return;
            Session session = sessions.get(viewer);
            if (session == null ? joiningLegacy.get(viewer) != event.getUser() : session.modern) return;
            var packet = new WrapperPlayServerPlayerInfo(event);
            if (packet.getAction() == Action.REMOVE_PLAYER) return;
            Component display = packet.getPlayerDataList().get(0).getDisplayName();
            if (display instanceof TextComponent row && !isGridRow(row.content())) event.setCancelled(true);
        }
    };

    TablistPackets(Plugin plugin) {
        this(plugin, TablistPackets::send);
        var api = PacketEvents.getAPI();
        api.getSettings().preViaInjection(true);
        api.getEventManager().registerListener(this);
        api.getEventManager().registerListener(legacyRows);
    }

    TablistPackets(Plugin plugin, BiConsumer<Player, PacketWrapper<?>> sender) {
        super(PacketListenerPriority.HIGHEST);
        this.sender = sender;
    }

    void update(Player viewer, TabFrame frame) {
        Session session = sessions.get(viewer.getUniqueId());
        if (session == null) {
            session = new Session(viewer, frame.modern);
            sessions.put(viewer.getUniqueId(), session);
            joiningLegacy.remove(viewer.getUniqueId());
        }
        if (frame.modern) {
            if (!frame.header.equals(session.header) || !frame.footer.equals(session.footer)) {
                sender.accept(viewer, header(frame.header, frame.footer));
                session.header = frame.header;
                session.footer = frame.footer;
            }
            session.modernDisplays.keySet().retainAll(frame.modernDisplays.keySet());
            for (Map.Entry<UUID, TabFrame.ModernDisplay> item : frame.modernDisplays.entrySet()) {
                TabFrame.ModernDisplay next = item.getValue();
                TabFrame.ModernDisplay previous = session.modernDisplays.get(item.getKey());
                if (previous == null || !previous.displayName.equals(next.displayName)) {
                    session.modernDisplays.put(item.getKey(), next);
                    sender.accept(viewer, info(next.profile, next.displayName, 0, 3));
                }
            }
            return;
        }
        for (int index = 0; index < session.entries.length; index++) {
            int x = index % frame.width;
            int y = index / frame.width;
            Entry entry = session.entries[index];
            String text = frame.text(x, y);
            int ping = frame.ping(x, y);
            if (entry.text == null) {
                team(viewer, entry, text, 0);
                sender.accept(viewer, info(entry.profile, entry.profile.getName(), ping, 0));
            } else {
                if (!entry.text.equals(text)) {
                    team(viewer, entry, text, 2);
                }
                if (entry.ping != ping) sender.accept(viewer, info(entry.profile, entry.profile.getName(), ping, 2));
            }
            entry.text = text;
            entry.ping = ping;
        }
    }

    static boolean legacy(PacketSendEvent event) {
        var version = event.getClientVersion();
        if (version == null) return false;
        int protocol = version.getProtocolVersion();
        return protocol == 4 || protocol == 5;
    }

    static boolean isGridRow(String name) {
        return GRID_NAMES.contains(name);
    }

    @Override public void onPacketSend(PacketSendEvent event) {
        if (event.isCancelled()) return;
        if (event.getPacketType() == PacketType.Play.Server.JOIN_GAME && legacy(event)) {
            // The player object may still be unbound at login.
            var join = new WrapperPlayServerJoinGame(event);
            User user = event.getUser();
            if (user.getUUID() != null) joiningLegacy.put(user.getUUID(), user);
            join.setMaxPlayers(TabFrame.LEGACY_WIDTH * TabFrame.HEIGHT);
            event.markForReEncode(true);
            return;
        }
        if (event.getPacketType() != PacketType.Play.Server.PLAYER_INFO) return;
        UUID viewer = event.getUser().getUUID();
        Session session = viewer == null ? null : sessions.get(viewer);
        if (session == null || !session.modern) return;
        observe(session, new WrapperPlayServerPlayerInfo(event));
    }

    private static void observe(Session session, WrapperPlayServerPlayerInfo info) {
        Action action = info.getAction();
        for (PlayerData row : info.getPlayerDataList()) {
            UserProfile profile = row.getUserProfile();
            if (profile == null || profile.getUUID() == null) continue;
            UUID id = profile.getUUID();
            if (action == Action.ADD_PLAYER || action == Action.REMOVE_PLAYER) {
                session.modernDisplays.remove(id);
            } else if (action == Action.UPDATE_DISPLAY_NAME) {
                TabFrame.ModernDisplay cached = session.modernDisplays.get(id);
                if (cached != null && !Objects.equals(
                        cached.displayName.equals(cached.profile.getName()) ? null : component(cached.displayName),
                        row.getDisplayName())) {
                    session.modernDisplays.remove(id, cached);
                }
            }
        }
    }

    @Override public void onUserDisconnect(UserDisconnectEvent event) {
        User user = event.getUser();
        if (user.getUUID() != null) joiningLegacy.remove(user.getUUID(), user);
    }

    void forget(Player viewer) {
        joiningLegacy.remove(viewer.getUniqueId());
        sessions.remove(viewer.getUniqueId());
    }

    void clear(Player viewer) {
        joiningLegacy.remove(viewer.getUniqueId());
        Session session = sessions.remove(viewer.getUniqueId());
        if (session == null) return;
        for (Entry entry : session.entries) {
            if (entry.text == null) continue;
            sender.accept(viewer, info(entry.profile, entry.profile.getName(), 0, 4));
            if (!session.modern) sender.accept(viewer, new WrapperPlayServerTeams(entry.team, TeamMode.REMOVE, (ScoreBoardTeamInfo) null, List.of()));
        }
        if (session.modern) {
            for (TabFrame.ModernDisplay display : session.modernDisplays.values()) {
                sender.accept(viewer, info(display.profile, null, 0, 3));
            }
            session.modernDisplays.clear();
            sender.accept(viewer, header("", ""));
        }
    }

    void close() {
        var manager = PacketEvents.getAPI().getEventManager();
        manager.unregisterListener(this);
        manager.unregisterListener(legacyRows);
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            Session session = sessions.get(viewer.getUniqueId());
            if (session == null) continue;
            clear(viewer);
            if (session.modern) continue;
            for (Player target : Bukkit.getOnlinePlayers()) {
                if (((CraftPlayer) viewer).canSeeInPlayerList(target)) {
                    CraftPlayer craft = (CraftPlayer) target;
                    sender.accept(viewer, info(craft.getPublicProfile(), craft.getPlayerListName(), craft.getHandle().ping, 0));
                }
            }
        }
        sessions.clear();
        joiningLegacy.clear();
    }

    private void team(Player viewer, Entry entry, String text, int mode) {
        String[] parts = TabText.split(text);
        var info = new ScoreBoardTeamInfo(new LegacyComponent(entry.team), new LegacyComponent(parts[0]),
                new LegacyComponent(parts[1]), NameTagVisibility.ALWAYS, CollisionRule.ALWAYS,
                NamedTextColor.WHITE, OptionData.ALL);
        sender.accept(viewer, new WrapperPlayServerTeams(entry.team, TeamMode.values()[mode], info,
                mode == 0 ? List.of(entry.profile.getName()) : List.of()));
    }

    static WrapperPlayServerPlayerInfo info(GameProfile profile, String name, int ping, int action) {
        List<TextureProperty> textures = profile.getProperties().values().stream()
                .map(p -> new TextureProperty(p.getName(), p.getValue(), p.getSignature())).toList();
        var user = new UserProfile(profile.getId(), profile.getName(), textures);
        Component display = name == null || name.equals(profile.getName()) ? null : component(name);
        return new WrapperPlayServerPlayerInfo(Action.values()[action], new PlayerData(display, user, GameMode.SURVIVAL, ping));
    }

    private static Component component(String text) {
        return new LegacyComponent(text).getComponent();
    }

    private static WrapperPlayServerPlayerListHeaderAndFooter header(String header, String footer) {
        return new WrapperPlayServerPlayerListHeaderAndFooter(component(TabText.color(header)), component(TabText.color(footer)));
    }

    static void send(Player player, PacketWrapper<?> packet) {
        PacketEvents.getAPI().getPlayerManager().sendPacket(player, packet);
    }

    private static final List<String> GRID_NAMES = java.util.stream.IntStream.range(0, TabFrame.LEGACY_WIDTH * TabFrame.HEIGHT)
            .mapToObj(i -> "§0§0§0§0§0§" + Character.forDigit(i / 16, 16) + "§" + Character.forDigit(i % 16, 16) + "§r")
            .toList();

    private static final class Session {
        final boolean modern;
        final Entry[] entries;
        final Map<UUID, TabFrame.ModernDisplay> modernDisplays = new ConcurrentHashMap<>();
        String header, footer;

        Session(Player viewer, boolean modern) {
            this.modern = modern;
            entries = new Entry[modern ? 0 : TabFrame.LEGACY_WIDTH * TabFrame.HEIGHT];
            if (modern) return;
            for (int i = 0; i < entries.length; i++) {
                String name = GRID_NAMES.get(i);
                UUID id = UUID.nameUUIDFromBytes(("micet-tab:" + viewer.getUniqueId() + ":" + i).getBytes(StandardCharsets.UTF_8));
                GameProfile profile = new GameProfile(id, name);
                String team = String.format(Locale.ROOT, "mpvptab%03d", i);
                entries[i] = new Entry(profile, team);
            }
        }

    }

    private static final class Entry {
        final GameProfile profile;
        final String team;
        String text;
        int ping;
        Entry(GameProfile profile, String team) { this.profile = profile; this.team = team; }
    }
}
