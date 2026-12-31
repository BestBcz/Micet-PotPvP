package eu.bcz.micetpvp.match.listener;

import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnLivingEntity;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchContext;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.event.MatchEndEvent;
import eu.bcz.micetpvp.match.event.MatchStartEvent;
import eu.bcz.micetpvp.testutil.PacketFixture;
import eu.bcz.micetpvp.testutil.PostMatchFixture;
import eu.bcz.micetpvp.util.hologram.HologramService;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import static eu.bcz.micetpvp.testutil.MatchFixtures.match;
import static eu.bcz.micetpvp.testutil.MatchFixtures.set;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class CaveUhcSneakListenerTest {
    private final CaveUhcSneakListener listener = new CaveUhcSneakListener();
    private final List<PacketWrapper<?>> received = new ArrayList<>();
    private final List<PacketWrapper<?>> self = new ArrayList<>();
    private PacketFixture packets;
    private PostMatchFixture f;
    private Player target, opponent;
    private Match round;
    private Location position;

    @Before public void setup() throws Exception {
        packets = new PacketFixture();
        f = new PostMatchFixture();
        set(f.plugin, "hologramService", new HologramService(f.plugin));
        set(f.kit, "id", "CaveUHC");
        position = new Location(mock(World.class), 2, 50, 4);
        target = f.player("PrivateName", 0);
        opponent = f.player("Opponent", 0);
        Player outsider = f.player("Nearby", 0);
        for (Player player : List.of(target, opponent, outsider)) {
            when(player.getWorld()).thenReturn(position.getWorld());
            when(player.getLocation()).thenAnswer(call -> position.clone());
            when(player.canSee(target)).thenReturn(true);
            var user = PacketFixture.user(player, player == target ? 5 : 47);
            when(packets.getPlayerManager().getUser(player)).thenReturn(user);
        }
        when(target.getDisguisedName()).thenReturn("PublicName");
        when(target.isSneaking()).thenReturn(true);
        round = match(f.kit, MatchContext.GENERIC, false, -1,
                List.of(target.getUniqueId()), List.of(opponent.getUniqueId()));
        set(round, "state", MatchState.IN_PROGRESS);
        set(round, "spectators", new HashSet<UUID>());
        f.playing.put(target.getUniqueId(), round);
        f.playing.put(opponent.getUniqueId(), round);
        doAnswer(call -> {
            Object viewer = call.getArguments()[0];
            assertTrue("No labels outside the match", viewer == target || viewer == opponent);
            (viewer == target ? self : received).add((PacketWrapper<?>) call.getArguments()[1]);
            return null;
        }).when(packets.getPlayerManager()).sendPacket(any(), any(PacketWrapper.class));
    }

    @After public void cleanup() throws Exception {
        if (f != null) f.close();
        packets.close();
    }

    @Test public void needsOneContinuousSecondAndFollowsUntilRelease() {
        listener.onStart(new MatchStartEvent(round));
        f.ticks.advance(15);
        // Release and press again before the next poll.
        listener.onToggle(new PlayerToggleSneakEvent(target, false));
        listener.onToggle(new PlayerToggleSneakEvent(target, true));
        f.ticks.advance(20);
        assertTrue(received.isEmpty());
        f.ticks.advance(1);
        var spawn = (WrapperPlayServerSpawnLivingEntity) received.get(0);
        assertTrue(spawn.getEntityMetadata().stream()
                .anyMatch(data -> data.getIndex() == 2 && "PublicName".equals(data.getValue())));
        assertTrue(spawn.getPosition().getY() + 0.5 > position.getY() + 1.8);
        position.add(1, -1, 0);
        f.ticks.advance(3);
        assertEquals(2, received.size());
        var move = (WrapperPlayServerEntityTeleport) received.get(1);
        assertEquals(spawn.getEntityId(), move.getEntityId());
        assertEquals(position.getX(), move.getPosition().getX(), 0);
        assertEquals(spawn.getPosition().getY() - 1, move.getPosition().getY(), 1e-6);
        listener.onToggle(new PlayerToggleSneakEvent(target, false));
        var destroy = (WrapperPlayServerDestroyEntities) received.get(2);
        assertArrayEquals(new int[]{spawn.getEntityId()}, destroy.getEntityIds());
    }

    @Test public void legacyPlayerSeesOwnPublicNameWithoutRevealingItToHiddenViewers() {
        when(opponent.canSee(target)).thenReturn(false);
        listener.onStart(new MatchStartEvent(round));
        f.ticks.advance(20);
        assertTrue(self.isEmpty());
        f.ticks.advance(1);
        var spawn = (WrapperPlayServerSpawnLivingEntity) self.get(0);
        assertTrue(spawn.getEntityMetadata().stream()
                .anyMatch(data -> data.getIndex() == 2 && "PublicName".equals(data.getValue())));
        position.add(1, 0, 0);
        f.ticks.advance(1);
        var move = (WrapperPlayServerEntityTeleport) self.get(1);
        assertEquals(spawn.getEntityId(), move.getEntityId());
        listener.onToggle(new PlayerToggleSneakEvent(target, false));
        var destroy = (WrapperPlayServerDestroyEntities) self.get(2);
        assertArrayEquals(new int[]{spawn.getEntityId()}, destroy.getEntityIds());
        assertTrue(received.isEmpty());
    }

    @Test public void endingOrLosingParticipantStatusClearsTheName() {
        listener.onStart(new MatchStartEvent(round));
        f.ticks.advance(21);
        f.playing.remove(target.getUniqueId());
        f.spectating.put(target.getUniqueId(), round);
        f.ticks.advance(1);
        assertTrue(received.get(1) instanceof WrapperPlayServerDestroyEntities);
        f.ticks.advance(25);
        assertEquals(2, received.size());
        assertEquals(2, self.size());
        assertTrue(self.get(1) instanceof WrapperPlayServerDestroyEntities);
    }

    @Test public void matchEndRemovesLabelImmediately() {
        listener.onStart(new MatchStartEvent(round));
        f.ticks.advance(21);
        listener.onEnd(new MatchEndEvent(round));
        assertTrue(received.get(1) instanceof WrapperPlayServerDestroyEntities);
        assertTrue(self.get(1) instanceof WrapperPlayServerDestroyEntities);
    }

    @Test public void otherModesAndHiddenPlayersAreNotRevealed() throws Exception {
        set(f.kit, "id", "BUILDUHC");
        listener.onStart(new MatchStartEvent(round));
        f.ticks.advance(30);
        assertTrue(received.isEmpty());
        assertTrue(self.isEmpty());
        set(f.kit, "id", "CAVEUHC");
        when(opponent.canSee(target)).thenReturn(false);
        listener.onStart(new MatchStartEvent(round));
        f.ticks.advance(25);
        assertTrue(received.isEmpty());
    }
}
