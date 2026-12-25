package eu.bcz.micetpvp.nametag;

import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.queue.QueueHandler;
import net.minecraft.server.v1_7_R4.PacketDataSerializer;
import net.minecraft.server.v1_7_R4.PacketPlayOutScoreboardTeam;
import net.minecraft.util.io.netty.buffer.Unpooled;
import org.bukkit.ChatColor;
import org.junit.Test;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.Collections;

import static org.junit.Assert.*;

public class ScoreboardTeamPacketGuardTest {

    @Test
    public void unsanitizedFireballFightSuffixReproducesExact19Over16AndGuardFixesRoundTrip() throws Exception {
        // Exact production trigger: "§b[Fireball Fight]" is 18 chars (> 16) and 19 UTF-8 bytes
        // ('§' is 2 bytes + 17 ASCII bytes = 19). Vanilla 1.7/1.8 PacketDataSerializer.c(16) checks
        // s.length() > 16 but prints the UTF-8 byte length j -> "(19 > 16)".
        String fireballFightSuffix = "\u00a7b[Fireball Fight]";
        assertEquals(18, fireballFightSuffix.length());

        PacketPlayOutScoreboardTeam rawSuffixPacket = buildTeamPacket("team_fbf", "display", "\u00a7a", fireballFightSuffix, 0);
        try {
            roundTripLegacyWire(rawSuffixPacket);
            fail("Expected legacy client PacketDataSerializer.c(16) to reject Fireball Fight suffix");
        } catch (IOException expected) {
            assertTrue("Expected exact (19 > 16) overflow message, got: " + expected.getMessage(),
                    expected.getMessage() != null && expected.getMessage().contains("(19 > 16)"));
        }

        String summary = ScoreboardTeamPacketGuard.sanitize(rawSuffixPacket);
        assertNotNull(summary);
        assertTrue(summary.contains("suffix(18->16)"));

        PacketPlayOutScoreboardTeam decoded = roundTripLegacyWire(rawSuffixPacket);
        String decodedSuffix = (String) field("d").get(decoded);
        assertTrue(decodedSuffix.length() <= 16);
        assertFalse(decodedSuffix.endsWith("\u00a7"));

        // Also verify oversized AquaCore prefix ("§7[§8Parkour§7]§4§l", 19 chars / 24 UTF-8 bytes).
        PacketPlayOutScoreboardTeam rawPrefixPacket = buildTeamPacket(
                "team_tag", "display", "\u00a77[\u00a78Parkour\u00a77]\u00a74\u00a7l", "", 0);
        try {
            roundTripLegacyWire(rawPrefixPacket);
            fail("Expected legacy client PacketDataSerializer.c(16) to reject 19-char prefix");
        } catch (IOException expected) {
            assertTrue(expected.getMessage() != null && expected.getMessage().contains("> 16)"));
        }
        assertNotNull(ScoreboardTeamPacketGuard.sanitize(rawPrefixPacket));
        PacketPlayOutScoreboardTeam decodedPrefixPacket = roundTripLegacyWire(rawPrefixPacket);
        String decodedPrefix = (String) field("c").get(decodedPrefixPacket);
        assertTrue(decodedPrefix.length() <= 16);
        assertFalse(decodedPrefix.endsWith("\u00a7"));

        // Second pass is an idempotent no-op (e.g. qLib registeredTeams replay on PlayerJoinEvent).
        assertNull(ScoreboardTeamPacketGuard.sanitize(rawSuffixPacket));
        assertNull(ScoreboardTeamPacketGuard.sanitize(rawPrefixPacket));
    }

    @Test
    public void guardClampsOversizedTeamNameAndDisplayNameAndSkipsJoinLeaveModes() throws Exception {
        PacketPlayOutScoreboardTeam oversized = buildTeamPacket(
                "team_name_over_16_chars",
                "display_name_exceeding_thirty_two_characters_long",
                "\u00a7a1234567890123\u00a7b", // char 15 is '§'
                "\u00a7c12345678901234567",
                2);
        String summary = ScoreboardTeamPacketGuard.sanitize(oversized);
        assertNotNull(summary);
        assertEquals("team_name_over_1", field("a").get(oversized));
        assertEquals(32, ((String) field("b").get(oversized)).length());
        assertEquals("\u00a7a1234567890123", field("c").get(oversized));
        assertEquals(16, ((String) field("d").get(oversized)).length());

        // Mode 3 (add players) does not send b/c/d; only team name is checked.
        PacketPlayOutScoreboardTeam joinMode = buildTeamPacket("ok_team", "ignored", "ignored_over_sixteen_chars", "", 3);
        assertNull(ScoreboardTeamPacketGuard.sanitize(joinMode));
    }

    @Test
    public void queueSuffixStaysWithin16CharsForFireballFightAndAllLongKitNames() {
        KitType fireball = new KitType("FireballFight");
        fireball.setDisplayName("Fireball Fight");
        String fbfUnranked = QueueHandler.formatQueueSuffix(fireball, false);
        String fbfRanked = QueueHandler.formatQueueSuffix(fireball, true);
        assertEquals(ChatColor.AQUA + "[Fireball]", fbfUnranked);
        assertEquals(ChatColor.RED + "[Fireball]", fbfRanked);
        assertTrue(fbfUnranked.length() <= 16);
        assertTrue(fbfRanked.length() <= 16);

        KitType emeraldRush = new KitType("EmeraldRush");
        emeraldRush.setDisplayName("Emerald Rush");
        String erSuffix = QueueHandler.formatQueueSuffix(emeraldRush, false);
        assertEquals(ChatColor.AQUA + "[Emerald Rush]", erSuffix);
        assertEquals(16, erSuffix.length());

        KitType noDebuff = new KitType("NODEBUFF");
        noDebuff.setDisplayName("No Debuff");
        assertEquals(ChatColor.AQUA + "[No Debuff]", QueueHandler.formatQueueSuffix(noDebuff, false));

        KitType ultraLong = new KitType("SuperLongCustomMode");
        ultraLong.setDisplayName("&bSuper Long Custom Mode Name");
        String longSuffix = QueueHandler.formatQueueSuffix(ultraLong, false);
        assertTrue(longSuffix.length() <= 16);
        assertTrue(longSuffix.startsWith(ChatColor.AQUA + "["));
        assertTrue(longSuffix.endsWith("]"));
    }

    private static PacketPlayOutScoreboardTeam buildTeamPacket(String name, String displayName,
                                                               String prefix, String suffix, int mode) throws Exception {
        PacketPlayOutScoreboardTeam packet = new PacketPlayOutScoreboardTeam();
        field("a").set(packet, name);
        field("b").set(packet, displayName);
        field("c").set(packet, prefix);
        field("d").set(packet, suffix);
        field("e").set(packet, Collections.singletonList("Player1"));
        field("f").setInt(packet, mode);
        field("g").setInt(packet, 3);
        return packet;
    }

    private static PacketPlayOutScoreboardTeam roundTripLegacyWire(PacketPlayOutScoreboardTeam packet) throws IOException {
        PacketDataSerializer out = new PacketDataSerializer(Unpooled.buffer(), 5);
        packet.b(out);
        PacketDataSerializer in = new PacketDataSerializer(out.duplicate(), 5);
        PacketPlayOutScoreboardTeam decoded = new PacketPlayOutScoreboardTeam();
        decoded.a(in);
        return decoded;
    }

    private static Field field(String name) throws NoSuchFieldException {
        Field f = PacketPlayOutScoreboardTeam.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }
}
