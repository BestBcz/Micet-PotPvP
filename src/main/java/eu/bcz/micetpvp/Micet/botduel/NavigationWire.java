package eu.bcz.micetpvp.Micet.botduel;

import java.io.*;
import java.util.*;

/** Version 1, big-endian DataInput/DataOutput format; no Bukkit dependency. */
public final class NavigationWire {
    public static final int VERSION = 1, POSITIONS_PER_PART = 1500;
    private NavigationWire() {}
    public static final class Position {
        public final int x, y, z;
        public Position(int x, int y, int z) { this.x=x; this.y=y; this.z=z; }
        @Override public boolean equals(Object value) {
            if (!(value instanceof Position)) return false;
            Position p=(Position)value; return x==p.x && y==p.y && z==p.z;
        }
        @Override public int hashCode() { return Objects.hash(x,y,z); }
    }
    public static final class Check {
        public String token;
        public UUID session, world;
        public long revision, actionId;
        public int kind, blockId, metadata; public boolean cancel;
        public Position position;
    }
    private static void uuid(DataOutput out, UUID id) throws IOException {
        out.writeLong(id.getMostSignificantBits()); out.writeLong(id.getLeastSignificantBits());
    }
    private static UUID uuid(DataInput in) throws IOException { return new UUID(in.readLong(),in.readLong()); }
    private static void header(DataOutput out,String kind,String token,UUID session,UUID world,long revision) throws IOException {
        out.writeUTF(kind); out.writeInt(VERSION); out.writeUTF(token); uuid(out,session); uuid(out,world); out.writeLong(revision);
    }
    private static void positions(DataOutput out, Collection<Position> positions) throws IOException {
        out.writeInt(positions.size());
        for(Position p:positions) { out.writeInt(p.x); out.writeInt(p.y); out.writeInt(p.z); }
    }
    public static List<byte[]> snapshot(String token,UUID session,UUID world,long revision,boolean building,boolean all,
            int[] bounds,int maxY,Set<Integer> materials,Set<Position> positions) throws IOException {
        List<Position> ordered=new ArrayList<>(positions);
        ordered.sort(Comparator.comparingInt((Position p)->p.x).thenComparingInt(p->p.y).thenComparingInt(p->p.z));
        int count=Math.max(1,(ordered.size()+POSITIONS_PER_PART-1)/POSITIONS_PER_PART);
        if(count>4096) throw new IOException("navigation snapshot is too large");
        List<byte[]> messages=new ArrayList<>();
        for(int part=0;part<count;part++) {
            ByteArrayOutputStream bytes=new ByteArrayOutputStream(); DataOutputStream out=new DataOutputStream(bytes);
            header(out,"BotNavigationSnapshot",token,session,world,revision);
            out.writeInt(part); out.writeInt(count); out.writeBoolean(building); out.writeBoolean(all);
            for(int value:bounds) out.writeInt(value);
            out.writeInt(maxY); out.writeInt(materials.size()); for(int id:new TreeSet<>(materials)) out.writeInt(id);
            positions(out,ordered.subList(part*POSITIONS_PER_PART,Math.min(ordered.size(),(part+1)*POSITIONS_PER_PART)));
            messages.add(bytes.toByteArray());
        }
        return messages;
    }
    public static byte[] delta(String token,UUID session,UUID world,long revision,long previous,Set<Position> added,Set<Position> removed) throws IOException {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream(); DataOutputStream out=new DataOutputStream(bytes);
        header(out,"BotNavigationDelta",token,session,world,revision); out.writeLong(previous);
        positions(out,added); positions(out,removed);
        if(bytes.size()>32767) throw new IOException("navigation delta is too large");
        return bytes.toByteArray();
    }
    public static byte[] result(Check check,int status) throws IOException {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream(); DataOutputStream out=new DataOutputStream(bytes);
        header(out,"BotNavigationResult",check.token,check.session,check.world,check.revision);
        out.writeLong(check.actionId); out.writeByte(status); return bytes.toByteArray();
    }
    public static Check readCheck(byte[] payload) throws IOException {
        if(payload.length>32767) return null;
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(payload));
        String kind=in.readUTF(); if((!"BotNavigationCheck".equals(kind) && !"BotNavigationCancel".equals(kind)) || in.readInt()!=VERSION) return null;
        Check check=new Check(); check.cancel="BotNavigationCancel".equals(kind); check.token=in.readUTF(); check.session=uuid(in); check.world=uuid(in);
        check.revision=in.readLong(); check.actionId=in.readLong(); check.kind=in.readUnsignedByte();
        check.position=new Position(in.readInt(),in.readInt(),in.readInt()); check.blockId=in.readInt(); check.metadata=in.readInt();
        if(in.available()!=0 || check.kind>1 || check.position.y<0 || check.position.y>255 || check.metadata<0 || check.metadata>15 || check.blockId<0 || check.blockId>4095) return null;
        return check;
    }
}

