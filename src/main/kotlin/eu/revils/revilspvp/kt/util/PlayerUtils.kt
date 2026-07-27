package eu.revils.revilspvp.kt.util

import eu.bcz.micetpvp.MicetPvP
import eu.revils.revilspvp.kt.protocol.InventoryAdapter
import eu.revils.revilspvp.kt.protocol.PingAdapter
import net.minecraft.server.v1_7_R4.*
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.scheduler.BukkitRunnable
import org.bukkit.util.Vector
import java.lang.reflect.Field
import java.util.HashSet
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max

object PlayerUtils {

    private const val DEATH_ANIMATION_TICKS = 18
    private const val GRAVITY = 0.08
    private const val AIR_HORIZONTAL_DRAG = 0.91
    private const val GROUND_HORIZONTAL_DRAG = 0.6
    private const val VERTICAL_DRAG = 0.98
    private const val MIN_MOTION = 0.003
    private const val FALLBACK_HORIZONTAL_MOTION = 0.35
    private const val FALLBACK_VERTICAL_MOTION = 0.18
    private const val MAX_PACKET_VELOCITY = 3.9
    private const val ENTITY_FLAG_ON_FIRE = 0x01

    private val CURRENT_TICK_FIELD: Field
    private var STATUS_PACKET_ID_FIELD: Field = PacketPlayOutEntityStatus::class.java.getDeclaredField("a")
    private var STATUS_PACKET_STATUS_FIELD: Field = PacketPlayOutEntityStatus::class.java.getDeclaredField("b")
    private var SPAWN_PACKET_ID_FIELD: Field = PacketPlayOutNamedEntitySpawn::class.java.getDeclaredField("a")

    init {
        val minecraftServerClass = Reflections.getNMSClass("MinecraftServer")!!
        CURRENT_TICK_FIELD = Reflections.getField(minecraftServerClass, "currentTick")!!

        STATUS_PACKET_ID_FIELD.setAccessible(true)
        STATUS_PACKET_STATUS_FIELD.setAccessible(true)
        SPAWN_PACKET_ID_FIELD.setAccessible(true)
    }

    @JvmOverloads
    @JvmStatic
    fun resetInventory(player: Player, gameMode: GameMode? = null) {
        player.health = player.maxHealth
        player.fallDistance = 0.0f
        player.foodLevel = 20
        player.saturation = 10.0f
        player.level = 0
        player.exp = 0.0f

        if (!player.hasMetadata("modmode")) {
            player.inventory.clear()
            player.inventory.armorContents = null
        }

        player.fireTicks = 0

        for (potionEffect in player.activePotionEffects) {
            player.removePotionEffect(potionEffect.type)
        }

        if (gameMode != null && player.gameMode != gameMode) {
            player.gameMode = gameMode
        }
    }

    @JvmStatic
    fun getDamageSource(damager: Entity): Player? {
        var playerDamager: Player? = null
        if (damager is Player) {
            playerDamager = damager
        } else if (damager is Projectile) {
            val projectile = damager
            if (projectile.shooter is Player) {
                playerDamager = projectile.shooter as Player
            }
        }
        return playerDamager
    }

    @JvmStatic
    fun hasOpenInventory(player: Player): Boolean {
        return hasOwnInventoryOpen(player) || hasOtherInventoryOpen(player)
    }

    @JvmStatic
    fun hasOwnInventoryOpen(player: Player): Boolean {
        return InventoryAdapter.currentlyOpen.contains(player.uniqueId)
    }

    @JvmStatic
    fun hasOtherInventoryOpen(player: Player): Boolean {
        return Reflections.getFieldValue(Reflections.getFieldValue(Reflections.getHandle(player)!!, "activeContainer")!!, "windowId") as Int != 0
    }

    @JvmStatic
    fun getPing(player: Player): Int {
        return Reflections.getFieldValue(Reflections.getHandle(player)!!, "ping") as Int
    }

    @JvmStatic
    fun isLagging(player: Player): Boolean {
        return !PingAdapter.lastReply.containsKey(player.uniqueId) || (CURRENT_TICK_FIELD.get(null) as Int) - PingAdapter.lastReply[player.uniqueId]!! > 40
    }

    @JvmStatic
    fun animateDeath(player: Player, hideAfter: Boolean) {
        animateDeath(player, hideAfter, player.lastDamageCause)
    }

    @JvmStatic
    fun animateDeath(player: Player, hideAfter: Boolean, damageEvent: EntityDamageEvent?) {
        animateDeath(player, hideAfter, damageEvent, null)
    }

    @JvmStatic
    fun animateDeath(player: Player, hideAfter: Boolean, damageEvent: EntityDamageEvent?,
                     lethalVelocity: Vector?) {
        val entityId = EntityUtils.fakeEntityId()
        val handle = (player as CraftPlayer).handle
        val spawnPacket = PacketPlayOutNamedEntitySpawn(handle as EntityHuman)
        val velocity = lethalVelocity?.clone()?.let { clampPacketVelocity(it) }
                ?: deathAnimationVelocity(player, handle, damageEvent)
        val metadataPacket = deathAnimationMetadata(player, handle, entityId)
        val statusPacket = PacketPlayOutEntityStatus()

        try {
            SPAWN_PACKET_ID_FIELD.set(spawnPacket, entityId)
            STATUS_PACKET_ID_FIELD.set(statusPacket, entityId)
            STATUS_PACKET_STATUS_FIELD.set(statusPacket, 3.toByte())

            val radius = MinecraftServer.getServer().playerList.d()
            val sentTo = HashSet<Player>()

            for (entity in player.getNearbyEntities(radius.toDouble(), radius.toDouble(), radius.toDouble())) {
                if (entity !is Player) {
                    continue
                }

                if (entity.uniqueId == player.getUniqueId()) {
                    continue
                }

                (entity as CraftPlayer).handle.playerConnection.sendPacket(spawnPacket)
                if (metadataPacket != null) {
                    entity.handle.playerConnection.sendPacket(metadataPacket)
                }
                entity.handle.playerConnection.sendPacket(PacketPlayOutEntityVelocity(entityId, velocity.x, velocity.y, velocity.z))
                entity.handle.playerConnection.sendPacket(statusPacket)
                sentTo.add(entity)
            }

            animateFakeDeathEntity(player.location.clone(), entityId, velocity, sentTo)

            if (hideAfter) {
                Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), {
                    for (target in sentTo) {
                        val playerConnection = (target as CraftPlayer).handle.playerConnection
                        val packet = PacketPlayOutEntityDestroy(entityId)
                        playerConnection.sendPacket(packet)
                    }
                }, 40L)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

    }

    private fun deathAnimationMetadata(player: Player, handle: EntityPlayer,
                                       entityId: Int): PacketPlayOutEntityMetadata? {
        if (player.fireTicks <= 0 && !handle.isBurning) {
            return null
        }

        val dataWatcher = DataWatcher(handle.dataWatcher)
        val entityFlags = dataWatcher.getByte(0).toInt() or ENTITY_FLAG_ON_FIRE
        dataWatcher.watch(0, entityFlags.toByte())
        return PacketPlayOutEntityMetadata(entityId, dataWatcher, true)
    }

    private fun deathAnimationVelocity(player: Player, handle: EntityPlayer, damageEvent: EntityDamageEvent?): Vector {
        val velocity = Vector(handle.motX, handle.motY, handle.motZ)

        if (isMoving(velocity)) {
            return clampPacketVelocity(velocity)
        }

        val bukkitVelocity = player.velocity
        if (isMoving(bukkitVelocity)) {
            return clampPacketVelocity(bukkitVelocity.clone())
        }

        if (damageEvent !is EntityDamageByEntityEvent) {
            return velocity
        }

        val damager = damageEvent.damager
        val direction = when (damager) {
            is Projectile -> damager.velocity.clone()
            else -> player.location.toVector().subtract(damager.location.toVector())
        }

        direction.y = 0.0

        if (direction.lengthSquared() < MIN_MOTION * MIN_MOTION) {
            return velocity
        }

        return clampPacketVelocity(direction.normalize()
                .multiply(FALLBACK_HORIZONTAL_MOTION)
                .setY(FALLBACK_VERTICAL_MOTION))
    }

    private fun animateFakeDeathEntity(start: Location, entityId: Int, initialVelocity: Vector, viewers: Set<Player>) {
        if (viewers.isEmpty() || !isMoving(initialVelocity)) {
            return
        }

        val world = start.world ?: return
        val yaw = angleToByte(start.yaw)
        val pitch = angleToByte(start.pitch)

        object : BukkitRunnable() {
            private var ticks = 0
            private var x = start.x
            private var y = start.y
            private var z = start.z
            private var motX = initialVelocity.x
            private var motY = initialVelocity.y
            private var motZ = initialVelocity.z
            private var packetX = packetPosition(x)
            private var packetY = packetPosition(y)
            private var packetZ = packetPosition(z)

            override fun run() {
                if (ticks++ >= DEATH_ANIMATION_TICKS || viewers.none { it.isOnline }) {
                    cancel()
                    return
                }

                val wasOnGround = isOnGround(world, x, y, z)
                if (!wasOnGround) {
                    motY -= GRAVITY
                }

                var nextX = x + motX
                var nextY = y + motY
                var nextZ = z + motZ
                var onGround = false

                val groundY = collisionGroundY(world, nextX, nextY, nextZ)
                if (groundY != null && motY <= 0.0) {
                    nextY = max(nextY, groundY)
                    motY = 0.0
                    onGround = true
                }

                sendMove(entityId, viewers, nextX, nextY, nextZ, yaw, pitch, onGround)

                x = nextX
                y = nextY
                z = nextZ
                packetX = packetPosition(x)
                packetY = packetPosition(y)
                packetZ = packetPosition(z)

                val horizontalDrag = if (onGround) GROUND_HORIZONTAL_DRAG else AIR_HORIZONTAL_DRAG
                motX *= horizontalDrag
                motY *= VERTICAL_DRAG
                motZ *= horizontalDrag

                if (onGround && abs(motX) < MIN_MOTION && abs(motY) < MIN_MOTION && abs(motZ) < MIN_MOTION) {
                    cancel()
                }
            }

            private fun sendMove(entityId: Int, viewers: Set<Player>, nextX: Double, nextY: Double, nextZ: Double,
                                 yaw: Byte, pitch: Byte, onGround: Boolean) {
                val nextPacketX = packetPosition(nextX)
                val nextPacketY = packetPosition(nextY)
                val nextPacketZ = packetPosition(nextZ)
                val deltaX = nextPacketX - packetX
                val deltaY = nextPacketY - packetY
                val deltaZ = nextPacketZ - packetZ

                val packet = if (fitsRelativeMove(deltaX) && fitsRelativeMove(deltaY) && fitsRelativeMove(deltaZ)) {
                    PacketPlayOutRelEntityMoveLook(entityId, deltaX.toByte(), deltaY.toByte(), deltaZ.toByte(), yaw, pitch, onGround)
                } else {
                    PacketPlayOutEntityTeleport(entityId, nextPacketX, nextPacketY, nextPacketZ, yaw, pitch, onGround)
                }

                for (viewer in viewers) {
                    if (!viewer.isOnline) {
                        continue
                    }

                    (viewer as CraftPlayer).handle.playerConnection.sendPacket(packet)
                }
            }
        }.runTaskTimer(MicetPvP.getInstance(), 1L, 1L)
    }

    private fun collisionGroundY(world: World, x: Double, y: Double, z: Double): Double? {
        val block = world.getBlockAt(floor(x).toInt(), floor(y - 0.01).toInt(), floor(z).toInt())
        if (!block.type.isSolid) {
            return null
        }

        return block.y + 1.0
    }

    private fun isOnGround(world: World, x: Double, y: Double, z: Double): Boolean {
        return collisionGroundY(world, x, y, z) != null
    }

    private fun packetPosition(value: Double): Int {
        return floor(value * 32.0).toInt()
    }

    private fun angleToByte(angle: Float): Byte {
        return floor(angle * 256.0f / 360.0f).toInt().toByte()
    }

    private fun fitsRelativeMove(delta: Int): Boolean {
        return delta >= Byte.MIN_VALUE && delta <= Byte.MAX_VALUE
    }

    private fun isMoving(velocity: Vector): Boolean {
        return abs(velocity.x) > MIN_MOTION || abs(velocity.y) > MIN_MOTION || abs(velocity.z) > MIN_MOTION
    }

    private fun clampPacketVelocity(velocity: Vector): Vector {
        velocity.x = velocity.x.coerceIn(-MAX_PACKET_VELOCITY, MAX_PACKET_VELOCITY)
        velocity.y = velocity.y.coerceIn(-MAX_PACKET_VELOCITY, MAX_PACKET_VELOCITY)
        velocity.z = velocity.z.coerceIn(-MAX_PACKET_VELOCITY, MAX_PACKET_VELOCITY)
        return velocity
    }

}
