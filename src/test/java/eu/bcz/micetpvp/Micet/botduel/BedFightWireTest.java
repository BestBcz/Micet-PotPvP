package eu.bcz.micetpvp.Micet.botduel;

import java.io.IOException;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class BedFightWireTest {
    private static final String GOLDEN = "001a426f744e617669676174696f6e4265644669676874537461746500000001000174000000000000000100000000000000020000000000000003000000000000000400000000000000010100000000010000000101000000020000000100000040000000030000000200000040000000030000000200000000000000050000000000000006010000003c000000000000000700000000000000080000000000";
    private static byte[] bytes(String hex) {
        byte[] bytes = new byte[hex.length()/2];
        for (int i=0;i<bytes.length;i++) bytes[i]=(byte)Integer.parseInt(hex.substring(i*2,i*2+2),16);
        return bytes;
    }
    @Test public void javaEncoderMatchesKotlinGoldenBytes() throws Exception {
        Set<NavigationWire.Position> blocks = new HashSet<>(Arrays.asList(new NavigationWire.Position(2,64,3),new NavigationWire.Position(1,64,3)));
        List<BedFightWire.Opponent> opponents = Arrays.asList(new BedFightWire.Opponent(new UUID(7,8),0,0),new BedFightWire.Opponent(new UUID(5,6),1,60));
        assertArrayEquals(bytes(GOLDEN),BedFightWire.snapshot("t",new UUID(1,2),new UUID(3,4),1,true,false,
                Collections.singletonList(new BedFightWire.Bed(1,true,blocks)),opponents));
    }
    @Test public void bedAliveAndRespawnTransitionsChangeSnapshots() throws Exception {
        Set<NavigationWire.Position> blocks = Collections.singleton(new NavigationWire.Position(1,64,3));
        byte[] alive = BedFightWire.snapshot("t",new UUID(1,2),new UUID(3,4),1,true,false,
                Collections.singletonList(new BedFightWire.Bed(1,true,blocks)),Collections.singletonList(new BedFightWire.Opponent(new UUID(5,6),0,0)));
        byte[] dead = BedFightWire.snapshot("t",new UUID(1,2),new UUID(3,4),1,true,false,
                Collections.singletonList(new BedFightWire.Bed(1,false,blocks)),Collections.singletonList(new BedFightWire.Opponent(new UUID(5,6),1,60)));
        assertFalse(Arrays.equals(alive,dead));
    }
    @Test(expected=IOException.class) public void invalidRespawnCountdownIsRejected() throws Exception {
        BedFightWire.snapshot("t",new UUID(1,2),new UUID(3,4),1,true,false,Collections.emptyList(),
                Collections.singletonList(new BedFightWire.Opponent(new UUID(5,6),1,61)));
    }
}
