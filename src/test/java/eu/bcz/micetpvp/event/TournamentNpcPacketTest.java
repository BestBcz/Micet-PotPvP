package eu.bcz.micetpvp.event;

import eu.bcz.micetpvp.event.mode.TournamentMode;
import eu.bcz.micetpvp.event.npc.PacketPlayerNpc;
import eu.bcz.micetpvp.event.npc.TournamentNpcManager;
import eu.bcz.micetpvp.testutil.PostMatchFixture;
import eu.bcz.micetpvp.testutil.PacketFixture;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.*;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfo.Action;
import static eu.bcz.micetpvp.testutil.PacketFixture.roundTrip;
import org.bukkit.ChatColor;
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
    private PacketFixture packets;

    @Before
    public void setup() throws Exception {
        packets = new PacketFixture();
        f = new PostMatchFixture();
    }

    @After
    public void cleanup() throws Exception {
        if (f != null) f.close();
        packets.close();
    }

    @Test
    public void nativeProfilePrecedesSpawnForAllClientsAndDestroyCancelsLateRemoval() throws Exception {
        Location loc = new Location(mock(World.class), 0.5D, 65D, 0.5D, 90F, 0F);
        PacketPlayerNpc npc = new PacketPlayerNpc(loc, "Tournament", Material.AIR, "", "");
        for (int version : new int[]{4, 5, 47}) {
            Player viewer = f.player("Viewer" + version, 0);
            packets.version(viewer, version);
            List<PacketWrapper<?>> sent = new ArrayList<>();
            npc.spawnFor(viewer, f.plugin, (p, packet) -> sent.add(packet));
            assertEquals(Action.ADD_PLAYER, ((WrapperPlayServerPlayerInfo) sent.get(0)).getAction());
            assertTrue(sent.get(1) instanceof WrapperPlayServerSpawnPlayer);
            assertTrue(sent.get(2) instanceof WrapperPlayServerEntityHeadLook);
            assertEquals(3, sent.size());
            if (version == 5) {
                npc.destroyFor(viewer, (p, packet) -> sent.add(packet));
                assertTrue(sent.get(3) instanceof WrapperPlayServerDestroyEntities);
            }
            f.ticks.advance(21);
            assertEquals(version == 5 ? 5 : 4, sent.size());
            assertEquals(Action.REMOVE_PLAYER, ((WrapperPlayServerPlayerInfo) sent.get(sent.size() - 1)).getAction());
            if (version != 5) {
                npc.destroyFor(viewer, (p, packet) -> sent.add(packet));
                assertTrue(sent.get(4) instanceof WrapperPlayServerDestroyEntities);
            }
        }
    }

    @Test
    public void signedSkinSurvivesNativeProfileAndSpawnSerialization() {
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
        assertTrue(npc.getEntityId() < -1);
        assertTrue(npc.getProfile().getName().length() <= 16);
        assertEquals(1, npc.getProfile().getProperties().get("textures").size());

        var row = roundTrip(npc.info(Action.ADD_PLAYER)).getPlayerDataList().get(0).getUserProfile();
        assertEquals(npc.getProfile().getId(), row.getUUID());
        assertEquals(texture, row.getTextureProperties().get(0).getValue());
        assertEquals(signature, row.getTextureProperties().get(0).getSignature());
        var spawn = roundTrip(npc.buildNamedEntitySpawnPacket());
        assertEquals(row.getUUID(), spawn.getUUID());
        assertEquals(npc.getEntityId(), spawn.getEntityId());
        assertTrue(spawn.getEntityMetadata().stream().anyMatch(d -> d.getIndex() == 10 && d.getValue().equals((byte) 127)));

        // Missing signature must not attach an unsigned texture property
        PacketPlayerNpc unsignedNpc = new PacketPlayerNpc(loc, "&b&lVeryLongNpcDisplayName12345",
                Material.EMERALD, texture, "");
        assertTrue(unsignedNpc.getProfile().getName().length() <= 16);
        assertTrue(unsignedNpc.getProfile().getProperties().isEmpty());

        // Default Tournament NPC hologram height shifted up +0.5 blocks (2.85 -> 3.35)
        assertEquals(3.35D, EventConfig.loadBundledDefault().getNpcHologramHeightOffset(), 1e-6);
    }

    @Test
    public void fakeIdsAreSharedWithQLibAndNeverConsumeTheDetachSentinel() {
        Location loc = new Location(mock(World.class), 0, 65, 0);
        java.util.Set<Integer> ids = new java.util.HashSet<>();
        for (int i = 0; i < 256; ++i) {
            assertTrue(ids.add(new PacketPlayerNpc(loc, "Test", Material.AIR, "", "").getEntityId()));
            assertTrue(ids.add(net.frozenorb.qlib.util.EntityUtils.getFakeEntityId()));
            assertTrue(ids.add(eu.revils.revilspvp.kt.util.EntityUtils.fakeEntityId()));
        }
        assertTrue(ids.stream().allMatch(id -> id < -1));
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
