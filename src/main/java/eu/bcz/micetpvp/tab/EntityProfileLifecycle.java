package eu.bcz.micetpvp.tab;

import net.minecraft.server.v1_7_R4.*;
import net.minecraft.util.com.google.common.collect.BiMap;
import net.minecraft.util.com.mojang.authlib.GameProfile;
import net.minecraft.util.io.netty.buffer.ByteBuf;
import net.minecraft.util.io.netty.channel.*;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer;
import org.bukkit.entity.Player;

import java.lang.reflect.Field;
import java.util.*;
import java.util.function.*;

/** Orders profiles at the final native write, including packets delayed by NetworkManager. */
final class EntityProfileLifecycle extends ChannelOutboundHandlerAdapter {
    private static final String HANDLER = "micet_entity_profiles";
    private static final Field CHANNEL = field(NetworkManager.class, "m");
    private static final Field SPAWN_PROFILE = field(PacketPlayOutNamedEntitySpawn.class, "b");
    private static final Field SPAWN_ID = field(PacketPlayOutNamedEntitySpawn.class, "a");
    private static final Field DESTROY_IDS = field(PacketPlayOutEntityDestroy.class, "a");
    private static final Field INFO_PROFILE = field(PacketPlayOutPlayerInfo.class, "player");
    private static final Field INFO_ACTION = field(PacketPlayOutPlayerInfo.class, "action");
    private final Player viewer;
    private final BiConsumer<Player, Packet> sender;
    private final Consumer<Runnable> later;
    private final Predicate<UUID> owns;
    private final BooleanSupplier active;
    private final Consumer<String> logger;
    private final Map<UUID, Generation> current = new HashMap<>();
    private final Map<Integer, UUID> entities = new HashMap<>();
    private final Map<Packet, Generation> packets = new IdentityHashMap<>();
    private final Map<Packet, Generation> cleanups = new IdentityHashMap<>();
    // A ProtocolLib listener may run before the native queue reaches this handler.
    private final Map<Packet, Boolean> callbacks = new WeakHashMap<>();
    private final Map<Packet, Runnable> postCallbacks = new WeakHashMap<>();
    private long sequence;
    private Channel channel;

    EntityProfileLifecycle(Player viewer, BiConsumer<Player, Packet> sender, Consumer<Runnable> later,
                           Predicate<UUID> owns, BooleanSupplier active, Consumer<String> logger) {
        this.viewer = viewer;
        this.sender = sender;
        this.later = later;
        this.owns = owns;
        this.active = active;
        this.logger = logger;
    }

    void install() {
        try {
            PlayerConnection connection = ((CraftPlayer) viewer).getHandle().playerConnection;
            if (connection == null) return;
            channel = (Channel) CHANNEL.get(connection.networkManager);
            if (channel == null) return; // Disconnected player (also used by frame-only tests).
            channel.eventLoop().execute(() -> {
                if (active.getAsBoolean() && channel.pipeline().get(HANDLER) == null) {
                    // Outbound traversal runs in reverse: intercept before either packet encoder.
                    channel.pipeline().addLast(HANDLER, this);
                }
            });
        } catch (IllegalAccessException e) { throw new IllegalStateException("Cannot install entity profile ordering", e); }
    }

    void close() {
        synchronized (this) { clearTracking(); }
        if (channel != null) channel.eventLoop().execute(() -> {
            if (channel.pipeline().get(HANDLER) == this) channel.pipeline().remove(this);
        });
    }

    synchronized void reset() {
        List<GameProfile> profiles = new ArrayList<>();
        for (Generation generation : current.values()) profiles.add(generation.profile);
        clearTracking();
        // World changes invalidate old callbacks. Fresh removal generations also prevent
        // abandoned native list entries when no entity is spawned in the new world.
        for (GameProfile profile : profiles) removeInitial(profile);
    }

    private void clearTracking() {
        current.clear(); entities.clear(); packets.clear(); callbacks.clear(); postCallbacks.clear();
        // Keep queued cleanup identities until they reach write(): they must be discarded.
    }

    synchronized void invalidate(UUID target) {
        Generation old = current.remove(target);
        entities.values().removeIf(target::equals);
        if (old != null) removeInitial(old.profile);
    }

    synchronized void expectPost(Packet packet, Runnable callback) {
        callbacks.putIfAbsent(packet, false);
        postCallbacks.put(packet, callback);
    }

    synchronized void postSent(Packet packet) {
        callbacks.put(packet, true);
        Generation generation = packets.get(packet);
        if (generation != null) {
            trace("protocol-post", generation);
            scheduleIfComplete(packet, generation);
        }
    }

    void removeInitial(GameProfile profile) {
        Generation generation = begin(profile);
        generation.written = true;
        schedule(null, generation);
    }

    @Override public void write(ChannelHandlerContext ctx, Object message, ChannelPromise promise) throws Exception {
        if (!(message instanceof Packet)) { ctx.write(message, promise); return; }
        Packet packet = (Packet) message;
        // mspigot uses a void promise for fire-and-forget sends. It cannot accept
        // completion listeners; replace it before tracking native profiles/spawns.
        if (packet instanceof PacketPlayOutNamedEntitySpawn || packet instanceof PacketPlayOutPlayerInfo
                || packet instanceof PacketPlayOutEntityDestroy) {
            ChannelPromise original = promise;
            promise = ctx.newPromise();
            promise.addListener(future -> {
                if (future.isSuccess()) original.trySuccess(); else original.tryFailure(future.cause());
            });
        }
        Generation cleanup;
        synchronized (this) { cleanup = cleanups.remove(packet); }
        if (cleanup != null) {
            synchronized (this) {
                if (!active.getAsBoolean() || current.get(cleanup.profile.getId()) != cleanup) {
                    trace("stale-remove-dropped", cleanup);
                    promise.trySuccess();
                    return;
                }
                // Recheck at actual write, after all intervening queued spawns.
                current.remove(cleanup.profile.getId());
                trace("remove-write", cleanup);
            }
            ctx.write(message, promise);
            return;
        }
        if (!active.getAsBoolean()) { ctx.write(message, promise); return; }
        if (packet instanceof PacketPlayOutRespawn) reset();
        if (packet instanceof PacketPlayOutEntityDestroy) {
            synchronized (this) {
                for (int id : (int[]) DESTROY_IDS.get(packet)) {
                    UUID target = entities.remove(id);
                    if (target != null) {
                        Generation generation = current.remove(target);
                        if (generation != null) {
                            trace("destroy-invalidate", generation);
                            // Cancel old spawn cleanup, but still clean the profile if the
                            // player stays hidden. A subsequent spawn invalidates this token.
                            Generation hidden = begin(generation.profile);
                            writtenAfter(null, hidden, promise);
                        }
                    }
                }
            }
        }
        if (packet instanceof PacketPlayOutNamedEntitySpawn) {
            GameProfile profile = (GameProfile) SPAWN_PROFILE.get(packet);
            if (profile != null) {
                Generation generation = begin(profile);
                synchronized (this) {
                    entities.put(SPAWN_ID.getInt(packet), profile.getId());
                    packets.put(packet, generation);
                    generation.packet = packet;
                }
                // Write encoded ADD_PLAYER directly in this same outbound traversal.
                // Calling sendServerPacket here would re-enter NetworkManager's ordered queue
                // and can place the profile AFTER the spawn it was intended to precede.
                ByteBuf encoded = encode(ctx, TablistPackets.info(profile, profile.getName(), 0, 0));
                ChannelPromise seeded = ctx.newPromise();
                ChannelPromise spawnPromise = promise;
                seeded.addListener(future -> { if (!future.isSuccess()) spawnPromise.tryFailure(future.cause()); });
                trace("profile-write-before-spawn", generation);
                ChannelHandlerContext encoder = ctx.pipeline().context(PacketEncoder.class);
                if (encoder == null) encoder = ctx.pipeline().context("encoder");
                if (encoder == null) {
                    encoded.release();
                    throw new IllegalStateException("Missing native packet encoder");
                }
                // The legacy encoder's erased type matcher also accepts ByteBuf, so explicitly
                // begin AFTER it. Compression, length framing and encryption still run normally.
                encoder.write(encoded, seeded);
                writtenAfter(packet, generation, promise);
                trace("spawn-write", generation);
                ctx.write(message, promise);
                return;
            }
        }
        if (packet instanceof PacketPlayOutPlayerInfo) {
            GameProfile profile = (GameProfile) INFO_PROFILE.get(packet);
            if (profile != null && !owns.test(profile.getId())) {
                int action = INFO_ACTION.getInt(packet);
                if (action == 4) {
                    synchronized (this) {
                        Generation generation = current.get(profile.getId());
                        if (generation == null) {
                            generation = begin(profile);
                            generation.written = true;
                        }
                        trace("native-remove-deferred", generation);
                        if (generation.written) scheduleIfComplete(generation.packet, generation);
                    }
                    promise.trySuccess();
                    return;
                }
                if (action == 0) {
                    Generation generation = begin(profile);
                    synchronized (this) { packets.put(packet, generation); generation.packet = packet; }
                    trace("profile-write", generation);
                    writtenAfter(packet, generation, promise);
                }
            }
        }
        ctx.write(message, promise);
    }

    private void writtenAfter(Packet packet, Generation generation, ChannelPromise promise) {
        promise.addListener(future -> {
            synchronized (EntityProfileLifecycle.this) {
                if (future.isSuccess()) {
                    generation.written = true;
                    trace("write-complete", generation);
                    // ProtocolLib's legacy SpigotPacketInjector does not dispatch marker post
                    // listeners for vanilla queued packets. Bridge OUR callback from the actual
                    // native promise in that case; normal ProtocolLib dispatch remains idempotent.
                    Runnable callback = postCallbacks.get(packet);
                    if (callback != null && !Boolean.TRUE.equals(callbacks.get(packet))) callback.run();
                    else scheduleIfComplete(packet, generation);
                } else {
                    if (current.get(generation.profile.getId()) == generation) current.remove(generation.profile.getId());
                    packets.remove(packet); callbacks.remove(packet); postCallbacks.remove(packet);
                }
            }
        });
    }

    private synchronized Generation begin(GameProfile profile) {
        Generation generation = new Generation(profile, ++sequence);
        current.put(profile.getId(), generation);
        return generation;
    }

    private void scheduleIfComplete(Packet packet, Generation generation) {
        if (current.get(generation.profile.getId()) != generation) {
            packets.remove(packet); callbacks.remove(packet); postCallbacks.remove(packet);
            return;
        }
        Boolean post = callbacks.get(packet);
        if (generation.written && (post == null || post)) schedule(packet, generation);
    }

    private synchronized void schedule(Packet packet, Generation generation) {
        if (current.get(generation.profile.getId()) != generation || generation.scheduled) return;
        generation.scheduled = true;
        trace("cleanup-scheduled-plus-2-ticks", generation);
        later.accept(() -> {
            synchronized (EntityProfileLifecycle.this) {
                packets.remove(packet); callbacks.remove(packet); postCallbacks.remove(packet);
                if (!active.getAsBoolean() || !viewer.isOnline()
                        || current.get(generation.profile.getId()) != generation) return;
                Packet removal = TablistPackets.info(generation.profile, generation.profile.getName(), 0, 4);
                cleanups.put(removal, generation);
                sender.accept(viewer, removal);
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static ByteBuf encode(ChannelHandlerContext ctx, Packet packet) throws Exception {
        BiMap<Integer, Class<?>> types = (BiMap<Integer, Class<?>>) ctx.channel().attr(NetworkManager.f).get();
        Integer id = types.inverse().get(packet.getClass());
        if (id == null) throw new IllegalStateException("Missing native player-info packet ID");
        ByteBuf buffer = ctx.alloc().buffer();
        try {
            int version = (Integer) ctx.channel().attr(NetworkManager.protocolVersion).get();
            PacketDataSerializer output = new PacketDataSerializer(buffer, version);
            output.b(id);
            packet.b(output);
            return buffer;
        } catch (Exception e) { buffer.release(); throw e; }
    }

    private void trace(String action, Generation generation) {
        logger.accept("[TabEntitySync] viewer=" + viewer.getUniqueId() + " target=" + generation.profile.getId()
                + " generation=" + generation.number + " action=" + action);
    }

    private static Field field(Class<?> type, String name) {
        try { Field field = type.getDeclaredField(name); field.setAccessible(true); return field; }
        catch (ReflectiveOperationException e) { throw new ExceptionInInitializerError(e); }
    }

    private static final class Generation {
        final GameProfile profile;
        final long number;
        boolean written, scheduled;
        Packet packet;
        Generation(GameProfile profile, long number) { this.profile = profile; this.number = number; }
    }
}
