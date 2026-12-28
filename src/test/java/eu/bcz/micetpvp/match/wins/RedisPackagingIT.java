package eu.bcz.micetpvp.match.wins;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import static java.nio.charset.StandardCharsets.US_ASCII;
import static org.junit.Assert.*;

/** Exercise the actual shaded Jedis and cursor API without an external Redis instance. */
public class RedisPackagingIT {
    @Test public void pluginReadsBothPagesWithItsOwnJedis() throws Exception {
        URL artifact = new File(System.getProperty("packagedPlugin")).toURI().toURL();
        UUID id = UUID.randomUUID();
        try (URLClassLoader jar = new URLClassLoader(new URL[]{artifact}, ClassLoader.getPlatformClassLoader());
             ServerSocket redis = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            redis.setSoTimeout(5000);
            var responses = new FutureTask<Void>(() -> {
                try (var socket = redis.accept()) {
                    socket.setSoTimeout(5000);
                    var input = new BufferedReader(new InputStreamReader(socket.getInputStream(), US_ASCII));
                    for (String cursor : new String[]{"0", "9"}) {
                        assertEquals("*6", input.readLine());
                        String[] args = new String[6];
                        for (int i = 0; i < args.length; ++i) {
                            assertTrue(input.readLine().startsWith("$"));
                            args[i] = input.readLine();
                        }
                        assertEquals("scan", args[0].toLowerCase(java.util.Locale.ROOT));
                        assertEquals(cursor, args[1]);
                        String key = "revilspvp:rankedMatchQualification:" + id;
                        String reply = cursor.equals("0") ? "*2\r\n$1\r\n9\r\n*0\r\n"
                                : "*2\r\n$1\r\n0\r\n*1\r\n$" + key.length() + "\r\n" + key + "\r\n";
                        socket.getOutputStream().write(reply.getBytes(US_ASCII));
                    }
                }
                return null;
            });
            Thread thread = new Thread(responses, "RedisPackagingIT");
            thread.setDaemon(true);
            thread.start();
            Class<?> jedis = jar.loadClass("eu.bcz.libs.micetpvp.redis.jedis.Jedis");
            try (var client = (AutoCloseable) jedis.getConstructor(String.class, int.class)
                    .newInstance("127.0.0.1", redis.getLocalPort())) {
                Class<?> type = jar.loadClass("eu.bcz.micetpvp.match.wins.RedisQualifications");
                var constructor = type.getDeclaredConstructor(jedis);
                constructor.setAccessible(true);
                var players = type.getDeclaredMethod("players");
                players.setAccessible(true);
                assertEquals(Set.of(id), players.invoke(constructor.newInstance(client)));
                responses.get(5, TimeUnit.SECONDS);
            }
        }
    }
}
