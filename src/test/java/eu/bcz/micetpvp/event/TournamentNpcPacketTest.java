package eu.bcz.micetpvp.event;

import eu.bcz.micetpvp.event.mode.TournamentMode;
import eu.bcz.micetpvp.event.npc.PacketPlayerNpc;
import eu.bcz.micetpvp.event.npc.TournamentNpcManager;
import eu.bcz.micetpvp.testutil.PostMatchFixture;
import net.minecraft.server.v1_7_R4.Packet;
import net.minecraft.server.v1_7_R4.PacketPlayOutEntityDestroy;
import net.minecraft.server.v1_7_R4.PacketPlayOutEntityHeadRotation;
import net.minecraft.server.v1_7_R4.PacketPlayOutNamedEntitySpawn;
import net.minecraft.server.v1_7_R4.PacketPlayOutPlayerInfo;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class TournamentNpcPacketTest {

    private PostMatchFixture f;

    @Before
    public void setup() throws Exception {
        f = new PostMatchFixture();
    }

    @After
    public void cleanup() throws Exception {
        if (f != null) f.close();
    }

    @Test
    public void legacy17OmitsPlayerInfoWhileModern18AddsAndRemovesPlayerInfo() throws Exception {
        World world = mock(World.class);
        Location loc = new Location(world, 0.5D, 65.0D, 0.5D, 90F, 0F);
        PacketPlayerNpc npc = new PacketPlayerNpc(loc, "&b&lTournament", Material.DIAMOND_SWORD, "", "");

        Player legacyViewer = f.player("Legacy17", 0);
        List<Packet> legacyPackets = new ArrayList<>();
        npc.spawnFor(legacyViewer, false, null, (p, pkt) -> legacyPackets.add(pkt));

        assertFalse("1.7 must not send PlayerInfo packets",
                legacyPackets.stream().anyMatch(p -> p instanceof PacketPlayOutPlayerInfo));
        assertTrue(legacyPackets.stream().anyMatch(p -> p instanceof PacketPlayOutNamedEntitySpawn));
        assertTrue(legacyPackets.stream().anyMatch(p -> p instanceof PacketPlayOutEntityHeadRotation));

        Player modernViewer = f.player("Modern18", 0);
        List<Packet> modernPackets = new ArrayList<>();
        npc.spawnFor(modernViewer, true, null, (p, pkt) -> modernPackets.add(pkt));

        long infoCount = modernPackets.stream().filter(p -> p instanceof PacketPlayOutPlayerInfo).count();
        assertEquals("1.8 must send ADD and REMOVE PlayerInfo packets", 2L, infoCount);
        assertTrue(modernPackets.get(0) instanceof PacketPlayOutPlayerInfo);
        assertTrue(modernPackets.get(1) instanceof PacketPlayOutNamedEntitySpawn);
        assertTrue(modernPackets.get(modernPackets.size() - 1) instanceof PacketPlayOutPlayerInfo);

        List<Packet> destroyPackets = new ArrayList<>();
        npc.destroyFor(modernViewer, (p, pkt) -> destroyPackets.add(pkt));
        assertEquals(1, destroyPackets.size());
        assertTrue(destroyPackets.get(0) instanceof PacketPlayOutEntityDestroy);
    }

    @Test
    public void npcHologramReflectsIdleRecruitingCountdownAndCancellingStates() throws Exception {
        Player admin = f.player("Admin", 0);
        when(admin.hasPermission(EventType.ADMIN_PERMISSION)).thenReturn(true);

        TournamentNpcManager npcManager = new TournamentNpcManager(f.plugin, f.events, (p, pkt) -> { });

        // Idle state
        List<String> idle = npcManager.buildHologramLines();
        assertEquals(3, idle.size());
        assertTrue(idle.get(1).contains("暂无"));

        // Recruiting state
        EventSession session = f.events.hostPublic(admin, EventType.TOURNAMENT,
                EventOptions.builder().kit(f.kit).teamSize(1).requiredTeams(4).build());
        assertNotNull(session);
        List<String> recruiting = npcManager.buildHologramLines();
        assertEquals(4, recruiting.size());
        assertTrue(recruiting.get(2).contains("0/4"));

        // Countdown state
        Player p1 = f.player("P1", 0);
        Player p2 = f.player("P2", 0);
        f.events.joinPublic(p1, session);
        f.events.joinPublic(p2, session);
        ((TournamentMode) session.getMode()).forceStart(session);
        List<String> countdown = npcManager.buildHologramLines();
        assertEquals(4, countdown.size());
        assertTrue(countdown.get(2).contains("s"));
    }
}
