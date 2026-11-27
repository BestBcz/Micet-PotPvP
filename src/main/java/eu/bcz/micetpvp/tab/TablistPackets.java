package eu.bcz.micetpvp.tab;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.events.PacketEvent;
import net.minecraft.server.v1_7_R4.Packet;
import net.minecraft.server.v1_7_R4.PacketPlayOutLogin;
import net.minecraft.server.v1_7_R4.PacketPlayOutPlayerInfo;
import net.minecraft.server.v1_7_R4.PacketPlayOutScoreboardTeam;
import net.minecraft.server.v1_7_R4.Scoreboard;
import net.minecraft.server.v1_7_R4.ScoreboardTeam;
import net.minecraft.util.com.mojang.authlib.GameProfile;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.spigotmc.ProtocolInjector;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/** Owns the 1.7 grid and 1.8 header/footer. Native 1.8 profiles belong to the server. */
final class TablistPackets extends PacketAdapter {
    private static final Field ACTION = field("action");
    private static final Field PROFILE = field("player");
    private static final Field NAME = field("username");
    private static final Field PING = field("ping");
    private static final Field LOGIN_CAPACITY = field(PacketPlayOutLogin.class, "f");
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();
    private final BiConsumer<Player, Packet> sender;

    TablistPackets(Plugin plugin) {
        this(plugin, TablistPackets::send);
        ProtocolLibrary.getProtocolManager().addPacketListener(this);
    }

    TablistPackets(Plugin plugin, BiConsumer<Player, Packet> sender) {
        super(plugin, ListenerPriority.HIGHEST, PacketType.Play.Server.LOGIN, PacketType.Play.Server.PLAYER_INFO);
        this.sender = sender;
    }

    void update(Player viewer, TabFrame frame) {
        Session session = sessions.get(viewer.getUniqueId());
        if (session == null) {
            session = new Session(viewer, frame.modern);
            sessions.put(viewer.getUniqueId(), session);
            // 1.7 carries profiles in entity spawns; only its display list can be filtered.
            if (!frame.modern) {
                for (Player target : Bukkit.getOnlinePlayers()) {
                    sender.accept(viewer, PacketPlayOutPlayerInfo.removePlayer(((CraftPlayer) target).getHandle()));
                }
            }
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

    @Override public void onPacketSending(PacketEvent event) {
        if (event.isCancelled()) return;
        Player viewer = event.getPlayer();
        if (viewer == null) return;
        Object handle = event.getPacket().getHandle();
        if (handle instanceof PacketPlayOutLogin) {
            // Netty may still expose a TemporaryPlayer here. Its connection has a
            // protocol version, but it is neither a CraftPlayer nor UUID-addressable.
            int version = viewer instanceof CraftPlayer
                    ? ((CraftPlayer) viewer).getHandle().playerConnection.networkManager.getVersion()
                    : ProtocolLibrary.getProtocolManager().getProtocolVersion(viewer);
            // Only known 1.7 protocols need a display capacity; leave 1.8 and unknowns intact.
            if (version != 4 && version != 5) return;
            try { LOGIN_CAPACITY.setInt(handle, TabFrame.LEGACY_WIDTH * TabFrame.HEIGHT); }
            catch (IllegalAccessException e) { throw new IllegalStateException("Cannot set tab display capacity", e); }
            return;
        }
        if (!(viewer instanceof CraftPlayer)) {
            // TemporaryPlayer#getPlayer is supported before authentication; getUniqueId is not.
            viewer = viewer.getPlayer();
            if (!(viewer instanceof CraftPlayer)) return;
        }
        Session session = sessions.get(viewer.getUniqueId());
        if (session == null) return;
        try {
            if (!(handle instanceof PacketPlayOutPlayerInfo)) return;
            GameProfile profile = (GameProfile) PROFILE.get(handle);
            if (profile == null) return;
            int action = ACTION.getInt(handle); // Read the named field, not qLib's incorrect integer index.
            if (session.modern) {
                UUID id = profile.getId();
                if (id != null) {
                    if (action == 0 || action == 4) {
                        session.modernDisplays.remove(id);
                    } else if (action == 3) {
                        TabFrame.ModernDisplay cached = session.modernDisplays.get(id);
                        String incoming = (String) NAME.get(handle);
                        if (cached != null && !Objects.equals(cached.displayName, incoming)) {
                            session.modernDisplays.remove(id);
                        }
                    }
                }
                return;
            }
            if (session.owns(profile.getId())) return;
            if (action != 4) event.setCancelled(true);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot read native tab packet", e);
        }
    }

    void forget(Player viewer) {
        sessions.remove(viewer.getUniqueId());
    }

    void clear(Player viewer) {
        Session session = sessions.remove(viewer.getUniqueId());
        if (session == null) return;
        for (Entry entry : session.entries) {
            if (entry.text == null) continue;
            sender.accept(viewer, info(entry.profile, entry.profile.getName(), 0, 4));
            if (!session.modern) sender.accept(viewer, new PacketPlayOutScoreboardTeam(entry.team, 1));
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
        ProtocolLibrary.getProtocolManager().removePacketListener(this);
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            Session session = sessions.get(viewer.getUniqueId());
            if (session == null) continue;
            clear(viewer);
            if (session.modern) continue;
            for (Player target : Bukkit.getOnlinePlayers()) {
                if (((CraftPlayer) viewer).canSeeInPlayerList(target)) {
                    sender.accept(viewer, PacketPlayOutPlayerInfo.addPlayer(((CraftPlayer) target).getHandle()));
                }
            }
        }
        sessions.clear();
    }

    private void team(Player viewer, Entry entry, String text, int mode) {
        String[] parts = TabText.split(text);
        entry.team.setPrefix(parts[0]);
        entry.team.setSuffix(parts[1]);
        sender.accept(viewer, new PacketPlayOutScoreboardTeam(entry.team, mode));
    }

    static PacketPlayOutPlayerInfo info(GameProfile profile, String name, int ping, int action) {
        PacketPlayOutPlayerInfo packet = new PacketPlayOutPlayerInfo();
        try {
            PROFILE.set(packet, profile);
            NAME.set(packet, name);
            PING.setInt(packet, ping);
            ACTION.setInt(packet, action);
        } catch (IllegalAccessException e) { throw new IllegalStateException("Cannot create tab packet", e); }
        return packet;
    }

    private static Field field(String name) {
        return field(PacketPlayOutPlayerInfo.class, name);
    }

    private static Field field(Class<?> type, String name) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException e) { throw new ExceptionInInitializerError(e); }
    }

    private static ProtocolInjector.PacketTabHeader header(String header, String footer) {
        return new ProtocolInjector.PacketTabHeader(
                org.bukkit.craftbukkit.v1_7_R4.util.CraftChatMessage.fromString(ChatColor.translateAlternateColorCodes('&', header))[0],
                org.bukkit.craftbukkit.v1_7_R4.util.CraftChatMessage.fromString(ChatColor.translateAlternateColorCodes('&', footer))[0]);
    }

    static void send(Player player, Packet packet) {
        if (packet instanceof ProtocolInjector.PacketTabHeader) {
            ((CraftPlayer) player).getHandle().playerConnection.sendPacket(packet);
            return;
        }
        PacketType type = packet instanceof PacketPlayOutPlayerInfo
                ? PacketType.Play.Server.PLAYER_INFO : PacketType.Play.Server.SCOREBOARD_TEAM;
        try {
            // These packets already describe our client list. Other plugins' legacy
            // TabAdapters must not cancel them or mutate a '$' marker twice.
            ProtocolLibrary.getProtocolManager().sendServerPacket(player, new PacketContainer(type, packet), false);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw new IllegalStateException("Cannot send tab packet", e);
        }
    }

    private static final class Session {
        final boolean modern;
        final Entry[] entries;
        final Map<UUID, TabFrame.ModernDisplay> modernDisplays = new ConcurrentHashMap<>();
        String header, footer;

        Session(Player viewer, boolean modern) {
            this.modern = modern;
            entries = new Entry[modern ? 0 : TabFrame.LEGACY_WIDTH * TabFrame.HEIGHT];
            if (modern) return;
            Scoreboard scoreboard = new Scoreboard();
            for (int i = 0; i < entries.length; i++) {
                String name = "\u00a70\u00a70\u00a70\u00a70\u00a70\u00a7" + Character.forDigit(i / 16, 16)
                        + "\u00a7" + Character.forDigit(i % 16, 16) + "\u00a7r";
                UUID id = UUID.nameUUIDFromBytes(("micet-tab:" + viewer.getUniqueId() + ":" + i).getBytes(StandardCharsets.UTF_8));
                GameProfile profile = new GameProfile(id, name);
                ScoreboardTeam team = new ScoreboardTeam(scoreboard, String.format(Locale.ROOT, "mpvptab%03d", i));
                team.getPlayerNameSet().add(name);
                entries[i] = new Entry(profile, team);
            }
        }

        boolean owns(UUID id) {
            for (Entry entry : entries) if (entry.profile.getId().equals(id)) return true;
            return false;
        }
    }

    private static final class Entry {
        final GameProfile profile;
        final ScoreboardTeam team;
        String text;
        int ping;
        Entry(GameProfile profile, ScoreboardTeam team) { this.profile = profile; this.team = team; }
    }
}
