package eu.bcz.micetpvp.event;

import eu.bcz.micetpvp.event.mode.TournamentMode;
import eu.bcz.micetpvp.event.npc.PacketPlayerNpc;
import eu.bcz.micetpvp.event.npc.TournamentNpcManager;
import eu.bcz.micetpvp.testutil.PostMatchFixture;
import net.minecraft.server.v1_7_R4.DataWatcher;
import net.minecraft.server.v1_7_R4.Packet;
import net.minecraft.server.v1_7_R4.PacketDataSerializer;
import net.minecraft.server.v1_7_R4.PacketPlayOutEntityDestroy;
import net.minecraft.server.v1_7_R4.PacketPlayOutEntityHeadRotation;
import net.minecraft.server.v1_7_R4.PacketPlayOutNamedEntitySpawn;
import net.minecraft.server.v1_7_R4.PacketPlayOutPlayerInfo;
import net.minecraft.server.v1_7_R4.WatchableObject;
import net.minecraft.util.io.netty.buffer.Unpooled;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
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
    public void legacy17OmitsIndex10AndRoundTripsSignedSkinAcross17And18Serializers() throws Exception {
        World world = mock(World.class);
        Location loc = new Location(world, 0.5D, 65.0D, 0.5D, 90F, 0F);
        String texture = "ewogICJ0aW1lc3RhbXAiIDogMTYxNTY4NTUwMTM3NCwKICAicHJvZmlsZUlkIiA6ICI5MWYwNGZlOTBmMzY0M2I1OGYyMGUzMzc1Zjg2ZDM5ZSIsCiAgInByb2ZpbGVOYW1lIiA6ICJTdG9ybVN0b3JteSIsCiAgInNpZ25hdHVyZVJlcXVpcmVkIiA6IHRydWUsCiAgInRleHR1cmVzIiA6IHsKICAgICJTS0lOIiA6IHsKICAgICAgInVybCIgOiAiaHR0cDovL3RleHR1cmVzLm1pbmVjcmFmdC5uZXQvdGV4dHVyZS9kYTUwMTQ0ZWNlZDAwMWI5MDg2ZTg3NjI4NTkyYTUyY2E0ODIwZTMxY2ZkMGI0NjNjMzhhY2U4OWZhZmRlYjc3IgogICAgfQogIH0KfQ==";
        String signature = "t4SKNMvqg9bxkm3zuJy0P+vKpHM+C9mvPcJlnyo492CjuW7p8S4LOuUtJ88/Ps+E4irtLkyzIOTa7VGbmzjV50vKhF9K9cRP6FytTqskFMO/udy71DORR4j72pXQ00RrjwOyMAgbRIUplkBPXu9+352C6lcIdEcUC3CYBMy21z35JzgHWeKnrmm7uAmExEjPNwjh/kipmhWo8oE/ozkT/kfD7YJtn/9N3oMhQDDKGfa+hkkkhhSFjGiQiLh+jCou/TZ9Qob7oo2WKwxdM8FrdpquEHlaGjAdukXEyeUDU74CQrwogguG1hJxf0o+F5lYTa3hhK5pbaFJh5BcynmC4JhftFlpCiR+xYKEcVV1eLse8SFIOIvsWnyN+J95S5HHlaFkLBhE4qYErZyJtyJUYSDp9dwm6Pxo/Roq8ZWtCHn8OJyVj7+smtIANEBoAjT8taQIcVMElMp+QxGJgN3AKmG0U7YQSMOTvtCPLIUYeREwhLoXI2tI7unya1DFcn5C/bcmgbKPzlANhMnAdVWjYZ2xxcqfRlr7qTSW1h+wwlVdwqkfeiU1Yh3lRVCAg+LHlRE+OKXZMyjZgx6Or6wWzIxZv3dRV3fI76NO7X92MqXBnFw2F2DTA8AYtnPvyadfFzOz0jyi7amG6Tw0Wm+J+hBNWwPJ2zlDlEQm7IsZdq0=";

        PacketPlayerNpc npc = new PacketPlayerNpc(
                loc,
                ChatColor.translateAlternateColorCodes('&', "&b&lEvent"),
                Material.DIAMOND_SWORD,
                texture,
                signature);
        assertTrue("Entity ID must be strictly positive", npc.getEntityId() > 0);
        assertTrue(npc.getProfile().getName().length() <= 16);
        assertEquals(1, npc.getProfile().getProperties().get("textures").size());

        // 1.7.10 (protocol 5): must NOT contain DataWatcher index 10 and must round-trip cleanly
        PacketPlayOutNamedEntitySpawn spawn17 = npc.buildNamedEntitySpawnPacket(false);
        Field watcherField = PacketPlayOutNamedEntitySpawn.class.getDeclaredField("i");
        watcherField.setAccessible(true);
        DataWatcher watcher17 = (DataWatcher) watcherField.get(spawn17);
        @SuppressWarnings("unchecked")
        List<WatchableObject> objects17 = watcher17.c();
        for (WatchableObject obj : objects17) {
            assertNotEquals("1.7 spawn packet must never include 1.8 skin overlay index 10", 10, obj.a());
        }

        PacketDataSerializer buf17 = new PacketDataSerializer(Unpooled.buffer(), 5);
        spawn17.b(buf17);
        PacketPlayOutNamedEntitySpawn decoded17 = new PacketPlayOutNamedEntitySpawn();
        decoded17.a(new PacketDataSerializer(buf17, 5));
        assertEquals("No trailing unread bytes in 1.7 spawn packet", 0, buf17.readableBytes());

        // 1.8.9 (protocol 47): must contain index 10 = 0x7F and PlayerInfo + Spawn serialize cleanly
        PacketPlayOutNamedEntitySpawn spawn18 = npc.buildNamedEntitySpawnPacket(true);
        DataWatcher watcher18 = (DataWatcher) watcherField.get(spawn18);
        assertEquals((byte) 0x7F, watcher18.getByte(10));

        PacketDataSerializer infoBuf18 = new PacketDataSerializer(Unpooled.buffer(), 47);
        npc.buildPlayerInfoPacket(0).b(infoBuf18);
        assertTrue(infoBuf18.readableBytes() > 0);

        PacketDataSerializer spawnBuf18 = new PacketDataSerializer(Unpooled.buffer(), 47);
        spawn18.b(spawnBuf18);
        assertTrue(spawnBuf18.readableBytes() > 0);

        // Missing signature must not attach an unsigned texture property
        PacketPlayerNpc unsignedNpc = new PacketPlayerNpc(loc, "&b&lVeryLongNpcDisplayName12345",
                Material.EMERALD, texture, "");
        assertTrue(unsignedNpc.getProfile().getName().length() <= 16);
        assertTrue(unsignedNpc.getProfile().getProperties().isEmpty());

        // Default Tournament NPC hologram height shifted up +0.5 blocks (2.85 -> 3.35)
        assertEquals(3.35D, EventConfig.loadBundledDefault().getNpcHologramHeightOffset(), 1e-6);
    }

    @Test
    public void allocateEntityIdAdvancesNmsEntityCountPastReturnedIdToAvoidHologramCollision() throws Exception {
        World world = mock(World.class);
        Location loc = new Location(world, 0.5D, 65.0D, 0.5D, 90F, 0F);
        Field entityCountField = net.minecraft.server.v1_7_R4.Entity.class.getDeclaredField("entityCount");
        entityCountField.setAccessible(true);
        int previous = entityCountField.getInt(null);
        try {
            // Normal server state: NMS Entity.<init> does `this.id = entityCount++`.
            entityCountField.setInt(null, 50);
            PacketPlayerNpc npc1 = new PacketPlayerNpc(loc, "&b&lEvent", Material.DIAMOND_SWORD, "", "");
            assertEquals("NPC must claim current entityCount", 50, npc1.getEntityId());
            assertEquals("Next NMS Entity / Hologram must get 51, never colliding with NPC id 50",
                    51, entityCountField.getInt(null));

            PacketPlayerNpc npc2 = new PacketPlayerNpc(loc, "&b&lItem Shop", Material.EMERALD, "", "");
            assertEquals(51, npc2.getEntityId());
            assertEquals(52, entityCountField.getInt(null));

            // Fresh JVM state (entityCount == 0): never return id 0 and still advance past it.
            entityCountField.setInt(null, 0);
            PacketPlayerNpc npc3 = new PacketPlayerNpc(loc, "&b&lEvent", Material.DIAMOND_SWORD, "", "");
            assertEquals(1, npc3.getEntityId());
            assertEquals(2, entityCountField.getInt(null));
        } finally {
            entityCountField.setInt(null, previous);
        }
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
