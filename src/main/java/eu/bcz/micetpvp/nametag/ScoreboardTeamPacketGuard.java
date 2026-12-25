package eu.bcz.micetpvp.nametag;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketEvent;
import net.minecraft.server.v1_7_R4.PacketPlayOutScoreboardTeam;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Outbound protocol guard for PacketPlayOutScoreboardTeam.
 *
 * mSpigot raises the server-side ScoreboardTeam prefix/suffix constructor limit to 32 chars
 * and qLib's ScoreboardTeamPacketMod populates packet fields directly via reflection without
 * truncation, whereas vanilla 1.7.10 and 1.8.9 clients strictly enforce 16-char limits for
 * team name / prefix / suffix (and 32 chars for display name). Any oversized packet stored in
 * qLib's global registeredTeams disconnects every joining player with DecoderException.
 */
public final class ScoreboardTeamPacketGuard extends PacketAdapter {

    static final int MAX_TEAM_NAME_LENGTH = 16;
    static final int MAX_DISPLAY_NAME_LENGTH = 32;
    static final int MAX_PREFIX_SUFFIX_LENGTH = 16;

    private static final long WARN_INTERVAL_NANOS = 30_000_000_000L;

    private static final Field NAME_FIELD = requireField("a");
    private static final Field DISPLAY_NAME_FIELD = requireField("b");
    private static final Field PREFIX_FIELD = requireField("c");
    private static final Field SUFFIX_FIELD = requireField("d");
    private static final Field MODE_FIELD = requireField("f");

    private final AtomicLong lastWarnNanos = new AtomicLong(0L);
    private volatile boolean registered;

    public ScoreboardTeamPacketGuard(Plugin plugin) {
        super(plugin, ListenerPriority.HIGHEST, PacketType.Play.Server.SCOREBOARD_TEAM);
    }

    public void register() {
        if (registered) {
            return;
        }
        ProtocolLibrary.getProtocolManager().addPacketListener(this);
        registered = true;
    }

    public void unregister() {
        if (!registered) {
            return;
        }
        registered = false;
        try {
            ProtocolLibrary.getProtocolManager().removePacketListener(this);
        } catch (RuntimeException | LinkageError ignored) {
        }
    }

    @Override
    public void onPacketSending(PacketEvent event) {
        if (event == null || event.isCancelled()) {
            return;
        }
        Object handle = event.getPacket().getHandle();
        if (!(handle instanceof PacketPlayOutScoreboardTeam)) {
            return;
        }
        String clampedSummary = sanitize((PacketPlayOutScoreboardTeam) handle);
        if (clampedSummary != null && plugin != null && plugin.getLogger() != null) {
            long now = System.nanoTime();
            long prev = lastWarnNanos.get();
            if (now - prev >= WARN_INTERVAL_NANOS && lastWarnNanos.compareAndSet(prev, now)) {
                plugin.getLogger().warning("Clamped oversized SCOREBOARD_TEAM packet to protect 1.7/1.8 clients: "
                        + clampedSummary);
            }
        }
    }

    static String sanitize(PacketPlayOutScoreboardTeam packet) {
        if (packet == null) {
            return null;
        }
        try {
            StringBuilder summary = null;
            String teamName = (String) NAME_FIELD.get(packet);
            if (teamName != null && teamName.length() > MAX_TEAM_NAME_LENGTH) {
                String clamped = MicetPvPNametagProvider.clampTeamPart(teamName, MAX_TEAM_NAME_LENGTH);
                NAME_FIELD.set(packet, clamped);
                summary = appendClamp(summary, "name", teamName.length(), clamped.length(), clamped);
                teamName = clamped;
            }

            int mode = MODE_FIELD.getInt(packet);
            if (mode == 0 || mode == 2) {
                String displayName = (String) DISPLAY_NAME_FIELD.get(packet);
                if (displayName != null && displayName.length() > MAX_DISPLAY_NAME_LENGTH) {
                    String clamped = MicetPvPNametagProvider.clampTeamPart(displayName, MAX_DISPLAY_NAME_LENGTH);
                    DISPLAY_NAME_FIELD.set(packet, clamped);
                    summary = appendClamp(summary, "displayName", displayName.length(), clamped.length(), teamName);
                }

                String prefix = (String) PREFIX_FIELD.get(packet);
                if (prefix != null && prefix.length() > MAX_PREFIX_SUFFIX_LENGTH) {
                    String clamped = MicetPvPNametagProvider.clampTeamPart(prefix, MAX_PREFIX_SUFFIX_LENGTH);
                    PREFIX_FIELD.set(packet, clamped);
                    summary = appendClamp(summary, "prefix", prefix.length(), clamped.length(), teamName);
                }

                String suffix = (String) SUFFIX_FIELD.get(packet);
                if (suffix != null && suffix.length() > MAX_PREFIX_SUFFIX_LENGTH) {
                    String clamped = MicetPvPNametagProvider.clampTeamPart(suffix, MAX_PREFIX_SUFFIX_LENGTH);
                    SUFFIX_FIELD.set(packet, clamped);
                    summary = appendClamp(summary, "suffix", suffix.length(), clamped.length(), teamName);
                }
            }
            return summary == null ? null : summary.toString();
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException("Cannot inspect PacketPlayOutScoreboardTeam", ex);
        }
    }

    private static StringBuilder appendClamp(StringBuilder summary, String field,
                                             int before, int after, String teamName) {
        if (summary == null) {
            summary = new StringBuilder("team='").append(teamName == null ? "" : teamName).append("' ");
        } else {
            summary.append(", ");
        }
        summary.append(field).append('(').append(before).append("->").append(after).append(')');
        return summary;
    }

    private static Field requireField(String name) {
        try {
            Field field = PacketPlayOutScoreboardTeam.class.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException ex) {
            throw new ExceptionInInitializerError(ex);
        }
    }
}
