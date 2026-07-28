package eu.revils.revilspvp.kt.util

import eu.bcz.micetpvp.MicetPvP
import eu.revils.revilspvp.kt.protocol.InventoryAdapter
import eu.revils.revilspvp.kt.protocol.PingAdapter
import net.minecraft.server.v1_7_R4.*
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.util.Vector
import java.lang.reflect.Field
import java.util.HashSet

object PlayerUtils {

    private const val ENTITY_FLAG_ON_FIRE = 0x01

    private val CURRENT_TICK_FIELD: Field
    private var STATUS_PACKET_ID_FIELD: Field = PacketPlayOutEntityStatus::class.java.getDeclaredField("a")
    private var STATUS_PACKET_STATUS_FIELD: Field = PacketPlayOutEntityStatus::class.java.getDeclaredField("b")
    private var SPAWN_PACKET_ID_FIELD: Field = PacketPlayOutNamedEntitySpawn::class.java.getDeclaredField("a")
    private var SPAWN_PACKET_HELD_ITEM_FIELD: Field = PacketPlayOutNamedEntitySpawn::class.java.getDeclaredField("h")
    private var SPAWN_PACKET_METADATA_FIELD: Field = PacketPlayOutNamedEntitySpawn::class.java.getDeclaredField("i")

    init {
        val minecraftServerClass = Reflections.getNMSClass("MinecraftServer")!!
        CURRENT_TICK_FIELD = Reflections.getField(minecraftServerClass, "currentTick")!!

        STATUS_PACKET_ID_FIELD.setAccessible(true)
        STATUS_PACKET_STATUS_FIELD.setAccessible(true)
        SPAWN_PACKET_ID_FIELD.setAccessible(true)
        SPAWN_PACKET_HELD_ITEM_FIELD.setAccessible(true)
        SPAWN_PACKET_METADATA_FIELD.setAccessible(true)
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
        val velocity = deathAnimationVelocity(player, handle, damageEvent, lethalVelocity)
        val statusPacket = PacketPlayOutEntityStatus()

        try {
            SPAWN_PACKET_ID_FIELD.set(spawnPacket, entityId)
            prepareDeathSpawnPacket(player, handle, spawnPacket)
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
                entity.handle.playerConnection.sendPacket(
                        PacketPlayOutEntityVelocity(entityId, velocity.x, velocity.y, velocity.z))
                entity.handle.playerConnection.sendPacket(statusPacket)
                sentTo.add(entity)
            }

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

    private fun deathAnimationVelocity(player: Player, handle: EntityPlayer,
                                       damageEvent: EntityDamageEvent?, lethalVelocity: Vector?): Vector {
        // For a real death NMS has already applied the lethal hit and handle.mot*
        // is the exact velocity used by vanilla. BedFight supplies the velocity
        // captured from PlayerVelocityEvent after the same NMS calculation.
        val velocity = lethalVelocity?.clone()
                ?: Vector(handle.motX, handle.motY, handle.motZ)

        // Some environmental deaths do not update handle.mot* during the damage
        // call. Bukkit still exposes the player's falling/liquid motion here.
        if (velocity.lengthSquared() == 0.0 && damageEvent != null) {
            val bukkitVelocity = player.velocity
            if (bukkitVelocity.lengthSquared() > 0.0) {
                return clampPacketVelocity(bukkitVelocity.clone())
            }
        }

        return clampPacketVelocity(velocity)
    }

    private fun prepareDeathSpawnPacket(player: Player, handle: EntityPlayer,
                                        spawnPacket: PacketPlayOutNamedEntitySpawn) {
        // A BedFight inventory is cleared rather than dropped. Hiding the held
        // item from the packet also prevents the corpse itself from looking like
        // it produced a wooden sword on death.
        SPAWN_PACKET_HELD_ITEM_FIELD.setInt(spawnPacket, 0)

        if (player.fireTicks > 0 || handle.isBurning) {
            // Write the fire bit into the DataWatcher cloned by the spawn packet
            // itself. This guarantees the fake player is burning from its very
            // first client tick, with no separate metadata timing race.
            val dataWatcher = SPAWN_PACKET_METADATA_FIELD.get(spawnPacket) as DataWatcher
            val entityFlags = dataWatcher.getByte(0).toInt() or ENTITY_FLAG_ON_FIRE
            dataWatcher.watch(0, entityFlags.toByte())
        }
    }

    private fun clampPacketVelocity(velocity: Vector): Vector {
        // PacketPlayOutEntityVelocity uses signed shorts at 8000 units/block.
        // Vanilla clamps each component to this exact packet-safe range.
        velocity.x = velocity.x.coerceIn(-3.9, 3.9)
        velocity.y = velocity.y.coerceIn(-3.9, 3.9)
        velocity.z = velocity.z.coerceIn(-3.9, 3.9)
        return velocity
    }

}
