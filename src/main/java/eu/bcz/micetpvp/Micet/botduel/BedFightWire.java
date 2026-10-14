package eu.bcz.micetpvp.Micet.botduel;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.*;

/** Independent version 1 full snapshots, big-endian like NavigationWire. */
public final class BedFightWire {
    public static final String CHANNEL = "BotNavigationBedFightState";
    public static final int VERSION = 1;
    public static final int ALIVE = 0, RESPAWNING = 1, ELIMINATED = 2;
    private BedFightWire() {}

    public static final class Bed {
        public final int team;
        public final boolean alive;
        public final Set<NavigationWire.Position> blocks;
        public Bed(int team, boolean alive, Set<NavigationWire.Position> blocks) {
            this.team = team; this.alive = alive; this.blocks = blocks;
        }
    }
    public static final class Opponent {
        public final UUID uuid;
        public final int life, respawnTicks;
        public Opponent(UUID uuid, int life, int respawnTicks) {
            this.uuid = uuid; this.life = life; this.respawnTicks = respawnTicks;
        }
    }
    public static byte[] snapshot(String token, UUID match, UUID world, long sequence, boolean active,
                                  boolean selfRespawning, List<Bed> beds, List<Opponent> opponents) throws IOException {
        if (sequence < 1 || beds.size() > 16 || opponents.size() > 128) throw new IOException("invalid bedfight state");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeUTF(CHANNEL); out.writeInt(VERSION); out.writeUTF(token);
        uuid(out, match); uuid(out, world); out.writeLong(sequence);
        out.writeBoolean(active); out.writeBoolean(selfRespawning);
        List<Bed> orderedBeds = new ArrayList<>(beds);
        orderedBeds.sort(Comparator.comparingInt(b -> b.team));
        out.writeInt(orderedBeds.size());
        for (Bed bed : orderedBeds) {
            if (bed.team < 0 || bed.blocks.size() > 2 || bed.alive && bed.blocks.isEmpty()) throw new IOException("invalid bed");
            out.writeInt(bed.team); out.writeBoolean(bed.alive);
            List<NavigationWire.Position> positions = new ArrayList<>(bed.blocks);
            positions.sort(Comparator.comparingInt((NavigationWire.Position p) -> p.x).thenComparingInt(p -> p.y).thenComparingInt(p -> p.z));
            out.writeInt(positions.size());
            for (NavigationWire.Position p : positions) {
                if (p.y < 0 || p.y > 255) throw new IOException("invalid bed coordinate");
                out.writeInt(p.x); out.writeInt(p.y); out.writeInt(p.z);
            }
        }
        List<Opponent> orderedOpponents = new ArrayList<>(opponents);
        orderedOpponents.sort(Comparator.comparing(o -> o.uuid.toString()));
        out.writeInt(orderedOpponents.size());
        for (Opponent opponent : orderedOpponents) {
            if (opponent.life < ALIVE || opponent.life > ELIMINATED || opponent.respawnTicks < 0
                    || opponent.respawnTicks > 60 || opponent.life != RESPAWNING && opponent.respawnTicks != 0) throw new IOException("invalid opponent");
            uuid(out, opponent.uuid); out.writeByte(opponent.life); out.writeInt(opponent.respawnTicks);
        }
        if (bytes.size() > 32767) throw new IOException("bedfight snapshot too large");
        return bytes.toByteArray();
    }
    private static void uuid(DataOutputStream out, UUID uuid) throws IOException {
        out.writeLong(uuid.getMostSignificantBits()); out.writeLong(uuid.getLeastSignificantBits());
    }
}
