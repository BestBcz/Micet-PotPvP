package eu.bcz.micetpvp.Micet.botduel;

import org.junit.Test;
import java.io.*;
import java.util.*;
import static org.junit.Assert.*;

public class NavigationWireTest {
    private static final String CHECK="0012426f744e617669676174696f6e436865636b00000001000174000000000000000100000000000000020000000000000003000000000000000400000000000000010000000000000063010000000100000040000000030000002300000005";
    private static final String SNAPSHOT="0015426f744e617669676174696f6e536e617073686f74000000010001740000000000000001000000000000000200000000000000030000000000000004000000000000000100000000000000010100fffffff600000000fffffff60000000a000000ff0000000a000000320000000000000002000000010000004000000003000000020000004000000003";
    private byte[] bytes(String hex) {
        byte[] result=new byte[hex.length()/2];
        for(int i=0;i<result.length;i++)result[i]=(byte)Integer.parseInt(hex.substring(i*2,i*2+2),16);
        return result;
    }
    @Test public void kotlinClientCheckDecodesUsingTheSharedGoldenBytes() throws Exception {
        NavigationWire.Check check=NavigationWire.readCheck(bytes(CHECK));
        assertNotNull(check); assertEquals("t",check.token); assertEquals(new UUID(1,2),check.session);
        assertEquals(99,check.actionId); assertEquals(1,check.kind); assertEquals(35,check.blockId); assertEquals(5,check.metadata);
        assertEquals(new NavigationWire.Position(1,64,3),check.position);
    }
    @Test public void serverSnapshotMatchesTheKotlinDecoderGoldenBytes() throws Exception {
        Set<NavigationWire.Position> positions=new HashSet<>(Arrays.asList(new NavigationWire.Position(1,64,3),new NavigationWire.Position(2,64,3)));
        byte[] encoded=NavigationWire.snapshot("t",new UUID(1,2),new UUID(3,4),1,true,false,new int[]{-10,0,-10,10,255,10},50,Collections.emptySet(),positions).get(0);
        assertArrayEquals(bytes(SNAPSHOT),encoded);
    }
    @Test public void largeSnapshotsStayUnderTheMinecraftPayloadLimit() throws Exception {
        Set<NavigationWire.Position> positions=new HashSet<>();
        for(int i=0;i<3500;i++)positions.add(new NavigationWire.Position(i,64,1));
        List<byte[]> parts=NavigationWire.snapshot("t",new UUID(1,2),new UUID(3,4),5,true,false,new int[]{-4000,0,-10,4000,255,10},255,Collections.emptySet(),positions);
        assertEquals(3,parts.size());
        for(byte[] part:parts)assertTrue(part.length<32767);
    }
    @Test public void malformedOrUnknownVersionChecksCannotAuthorizeAnAction() throws Exception {
        byte[] packet=bytes(CHECK); packet[23]=2;
        assertNull(NavigationWire.readCheck(packet));
        byte[] extra=Arrays.copyOf(bytes(CHECK),bytes(CHECK).length+1);
        assertNull(NavigationWire.readCheck(extra));
    }
    @Test public void resultAndCancelRetainTheOriginalActionIdentity() throws Exception {
        NavigationWire.Check check=NavigationWire.readCheck(bytes(CHECK));
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(NavigationWire.result(check,2)));
        assertEquals("BotNavigationResult",in.readUTF()); assertEquals(1,in.readInt()); assertEquals("t",in.readUTF());
        for(long expected:new long[]{1,2,3,4,1,99})assertEquals(expected,in.readLong());
        assertEquals(2,in.readUnsignedByte()); assertEquals(0,in.available());
        ByteArrayOutputStream out=new ByteArrayOutputStream(); DataOutputStream data=new DataOutputStream(out);
        data.writeUTF("BotNavigationCancel"); data.write(bytes(CHECK),20,bytes(CHECK).length-20);
        assertTrue(NavigationWire.readCheck(out.toByteArray()).cancel);
    }
}
