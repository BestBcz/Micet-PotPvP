package eu.revils.revilspvp.kt.util

import eu.bcz.micetpvp.MicetPvP
import eu.revils.revilspvp.kt.protocol.InventoryAdapter
import eu.revils.revilspvp.kt.protocol.PingAdapter
import net.minecraft.server.v1_7_R4.*
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.craftbukkit.v1_7_R4.CraftWorld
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

object PlayerUtils {

    private const val DEATH_ANIMATION_TICKS = 18
    private const val MIN_MOTION = 0.003
    private const val FALLBACK_HORIZONTAL_MOTION = 0.35
    private const val FALLBACK_VERTICAL_MOTION = 0.18
    private const val MAX_PACKET_VELOCITY = 3.9
    private const val CORPSE_VELOCITY_SCALE = 0.5
    private const val FIRE_Y_OFFSET = 1.5
    private const val ENTITY_FLAG_ON_FIRE = 0x01
    private const val ENTITY_FLAG_INVISIBLE = 0x20

    private val CURRENT_TICK_FIELD: Field
    private val STATUS_PACKET_ID_FIELD = PacketPlayOutEntityStatus::class.java.getDeclaredField("a")
    private val STATUS_PACKET_STATUS_FIELD = PacketPlayOutEntityStatus::class.java.getDeclaredField("b")
    private val SPAWN_PACKET_ID_FIELD = PacketPlayOutNamedEntitySpawn::class.java.getDeclaredField("a")
    private val SPAWN_PACKET_HELD_ITEM_FIELD = PacketPlayOutNamedEntitySpawn::class.java.getDeclaredField("h")
    private val SPAWN_PACKET_METADATA_FIELD = PacketPlayOutNamedEntitySpawn::class.java.getDeclaredField("i")

    init {
        val minecraftServerClass = Reflections.getNMSClass("MinecraftServer")!!
        CURRENT_TICK_FIELD = Reflections.getField(minecraftServerClass, "currentTick")!!

        STATUS_PACKET_ID_FIELD.isAccessible = true
        STATUS_PACKET_STATUS_FIELD.isAccessible = true
        SPAWN_PACKET_ID_FIELD.isAccessible = true
        SPAWN_PACKET_HELD_ITEM_FIELD.isAccessible = true
        SPAWN_PACKET_METADATA_FIELD.isAccessible = true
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
        val velocity = (lethalVelocity?.clone()?.let { clampPacketVelocity(it) }
                ?: deathAnimationVelocity(player, handle, damageEvent))
                .multiply(CORPSE_VELOCITY_SCALE)
        val statusPacket = PacketPlayOutEntityStatus()
        val start = player.location.clone()
        val fireCarrier = if (player.fireTicks > 0 || handle.isBurning) {
            createFireCarrier(start)
        } else {
            null
        }

        try {
            SPAWN_PACKET_ID_FIELD.setInt(spawnPacket, entityId)
            prepareDeathSpawnPacket(spawnPacket)
            STATUS_PACKET_ID_FIELD.setInt(statusPacket, entityId)
            STATUS_PACKET_STATUS_FIELD.setByte(statusPacket, 3.toByte())

            val radius = MinecraftServer.getServer().playerList.d()
            val sentTo = HashSet<Player>()

            for (nearby in player.getNearbyEntities(radius.toDouble(), radius.toDouble(), radius.toDouble())) {
                if (nearby !is Player || nearby.uniqueId == player.uniqueId) {
                    continue
                }

                val connection = (nearby as CraftPlayer).handle.playerConnection
                connection.sendPacket(spawnPacket)
                if (fireCarrier != null) {
                    connection.sendPacket(fireCarrier.spawnPacket)
                }
                connection.sendPacket(statusPacket)
                sentTo.add(nearby)
            }

            // The fake remote player does not run full local vanilla physics.
            // Drive it from one server-side NMS physics entity. Deliberately do
            // not also send PacketPlayOutEntityVelocity: doing both makes the
            // client interpolate one motion while these packets apply another.
            animateFakeDeathEntity(start, entityId, fireCarrier?.entityId,
                    velocity, handle.onGround, sentTo)

            if (hideAfter) {
                Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), {
                    val corpseDestroyPacket = PacketPlayOutEntityDestroy(entityId)
                    val fireDestroyPacket = fireCarrier?.let { PacketPlayOutEntityDestroy(it.entityId) }
                    for (target in sentTo) {
                        if (target.isOnline) {
                            val connection = (target as CraftPlayer).handle.playerConnection
                            connection.sendPacket(corpseDestroyPacket)
                            if (fireDestroyPacket != null) {
                                connection.sendPacket(fireDestroyPacket)
                            }
                        }
                    }
                }, 40L)
            }
        } catch (exception: Exception) {
            exception.printStackTrace()
        }
    }

    private fun prepareDeathSpawnPacket(spawnPacket: PacketPlayOutNamedEntitySpawn) {
        // The corpse is visual-only and must never render or materialise the
        // BedFight wooden sword. The real inventory is deleted by the respawn
        // flow; this removes the same item at its packet source.
        SPAWN_PACKET_HELD_ITEM_FIELD.setInt(spawnPacket, 0)

        // Fire is rendered by a separate invisible carrier so it can be raised
        // independently without moving the corpse model itself.
        val dataWatcher = SPAWN_PACKET_METADATA_FIELD.get(spawnPacket) as DataWatcher
        val entityFlags = dataWatcher.getByte(0).toInt() and ENTITY_FLAG_ON_FIRE.inv()
        dataWatcher.watch(0, entityFlags.toByte())
    }

    private fun createFireCarrier(start: Location): FireCarrier? {
        val world = start.world as? CraftWorld ?: return null
        val carrier = CorpsePhysicsEntity(world.handle)
        val entityId = EntityUtils.fakeEntityId()

        carrier.d(entityId)
        carrier.setLocation(start.x, start.y + FIRE_Y_OFFSET, start.z, start.yaw, start.pitch)
        carrier.setInvisible(true)
        carrier.setOnFire(3)

        // setOnFire stores the timer server-side; the explicit flag makes the
        // packet-only carrier burn immediately without ever ticking in a world.
        val dataWatcher = carrier.dataWatcher
        val flags = dataWatcher.getByte(0).toInt() or ENTITY_FLAG_ON_FIRE or ENTITY_FLAG_INVISIBLE
        dataWatcher.watch(0, flags.toByte())
        return FireCarrier(entityId, PacketPlayOutSpawnEntityLiving(carrier))
    }

    private fun deathAnimationVelocity(player: Player, handle: EntityPlayer,
                                       damageEvent: EntityDamageEvent?): Vector {
        val nmsVelocity = Vector(handle.motX, handle.motY, handle.motZ)
        if (isMoving(nmsVelocity)) {
            return clampPacketVelocity(nmsVelocity)
        }

        val bukkitVelocity = player.velocity
        if (isMoving(bukkitVelocity)) {
            return clampPacketVelocity(bukkitVelocity.clone())
        }

        if (damageEvent !is EntityDamageByEntityEvent) {
            return nmsVelocity
        }

        val damager = damageEvent.damager
        val direction = when (damager) {
            is Projectile -> damager.velocity.clone()
            else -> player.location.toVector().subtract(damager.location.toVector())
        }
        direction.y = 0.0

        if (direction.lengthSquared() < MIN_MOTION * MIN_MOTION) {
            return nmsVelocity
        }

        return clampPacketVelocity(direction.normalize()
                .multiply(FALLBACK_HORIZONTAL_MOTION)
                .setY(FALLBACK_VERTICAL_MOTION))
    }

    private fun animateFakeDeathEntity(start: Location, entityId: Int, fireEntityId: Int?, initialVelocity: Vector,
                                       initiallyOnGround: Boolean, viewers: Set<Player>) {
        if (viewers.isEmpty()) {
            return
        }

        val world = start.world as? CraftWorld ?: return
        val yaw = angleToByte(start.yaw)
        val pitch = angleToByte(start.pitch)
        val physics = CorpsePhysicsEntity(world.handle)
        physics.setLocation(start.x, start.y, start.z, start.yaw, start.pitch)
        physics.motX = initialVelocity.x
        physics.motY = initialVelocity.y
        physics.motZ = initialVelocity.z
        physics.onGround = initiallyOnGround

        object : BukkitRunnable() {
            private var ticks = 0
            private var packetX = packetPosition(start.x)
            private var packetY = packetPosition(start.y)
            private var packetZ = packetPosition(start.z)

            override fun run() {
                if (ticks++ >= DEATH_ANIMATION_TICKS || viewers.none { it.isOnline }) {
                    cancel()
                    return
                }

                // EntityLiving movement supplies vanilla gravity, water/lava,
                // ladders, collision, steps and block friction for the corpse.
                physics.e(0.0F, 0.0F)
                sendMove(physics.locX, physics.locY, physics.locZ, physics.onGround)
            }

            private fun sendMove(nextX: Double, nextY: Double, nextZ: Double, onGround: Boolean) {
                val nextPacketX = packetPosition(nextX)
                val nextPacketY = packetPosition(nextY)
                val nextPacketZ = packetPosition(nextZ)
                val deltaX = nextPacketX - packetX
                val deltaY = nextPacketY - packetY
                val deltaZ = nextPacketZ - packetZ

                val relativeMove = fitsRelativeMove(deltaX)
                        && fitsRelativeMove(deltaY) && fitsRelativeMove(deltaZ)
                val corpsePacket: Packet
                val firePacket: Packet?

                if (relativeMove) {
                    corpsePacket = PacketPlayOutRelEntityMoveLook(entityId,
                            deltaX.toByte(), deltaY.toByte(), deltaZ.toByte(),
                            yaw, pitch, onGround)
                    firePacket = fireEntityId?.let {
                        PacketPlayOutRelEntityMoveLook(it,
                                deltaX.toByte(), deltaY.toByte(), deltaZ.toByte(),
                                yaw, pitch, onGround)
                    }
                } else {
                    corpsePacket = PacketPlayOutEntityTeleport(entityId,
                            nextPacketX, nextPacketY, nextPacketZ,
                            yaw, pitch, onGround)
                    firePacket = fireEntityId?.let {
                        PacketPlayOutEntityTeleport(it,
                                nextPacketX, packetPosition(nextY + FIRE_Y_OFFSET), nextPacketZ,
                                yaw, pitch, onGround)
                    }
                }

                packetX = nextPacketX
                packetY = nextPacketY
                packetZ = nextPacketZ

                for (viewer in viewers) {
                    if (viewer.isOnline) {
                        val connection = (viewer as CraftPlayer).handle.playerConnection
                        connection.sendPacket(corpsePacket)
                        if (firePacket != null) {
                            connection.sendPacket(firePacket)
                        }
                    }
                }
            }
        }.runTaskTimer(MicetPvP.getInstance(), 1L, 1L)
    }

    /** Physics-only entity; it is never added to the world or exposed to plugins. */
    private class CorpsePhysicsEntity(world: net.minecraft.server.v1_7_R4.World) : EntityZombie(world) {
        override fun makeSound(sound: String, volume: Float, pitch: Float) {
        }

        override fun damageEntity(source: DamageSource, amount: Float): Boolean {
            return false
        }
    }

    private data class FireCarrier(val entityId: Int, val spawnPacket: PacketPlayOutSpawnEntityLiving)

    private fun packetPosition(value: Double): Int {
        return floor(value * 32.0).toInt()
    }

    private fun angleToByte(angle: Float): Byte {
        return floor(angle * 256.0f / 360.0f).toInt().toByte()
    }

    private fun fitsRelativeMove(delta: Int): Boolean {
        return delta in Byte.MIN_VALUE..Byte.MAX_VALUE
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
