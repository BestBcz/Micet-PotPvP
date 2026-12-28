import com.github.fppt.jedismock.RedisServer;
import de.bwaldvogel.mongo.MongoServer;
import de.bwaldvogel.mongo.backend.memory.MemoryBackend;
import java.net.InetAddress;
import java.net.InetSocketAddress;

/** In-memory stores for one backend test only. Parent closes stdin to dispose of them. */
public final class TestStores {
    public static void main(String[] args) throws Exception {
        var loopback = InetAddress.getByName("127.0.0.1");
        var mongo = new MongoServer(new MemoryBackend());
        var local = RedisServer.newRedisServer(0, loopback);
        var backbone = RedisServer.newRedisServer(0, loopback);
        var aqua = RedisServer.newRedisServer(0, loopback);
        try {
            mongo.bind(new InetSocketAddress(loopback, 0));
            local.start();
            backbone.start();
            aqua.start();
            System.out.printf("PORTS %d %d %d %d%n", mongo.getLocalAddress().getPort(),
                    local.getBindPort(), backbone.getBindPort(), aqua.getBindPort());
            System.out.flush();
            System.in.read();
        } finally {
            if (aqua.isRunning()) aqua.stop();
            if (backbone.isRunning()) backbone.stop();
            if (local.isRunning()) local.stop();
            mongo.shutdownNow();
        }
    }
}
