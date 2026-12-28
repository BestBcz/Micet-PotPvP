package eu.bcz.micetpvp.tab;

import net.minecraft.server.v1_8_R3.AxisAlignedBB;
import net.minecraft.server.v1_8_R3.Entity;
import net.minecraft.server.v1_8_R3.EntityPlayer;
import net.minecraft.server.v1_8_R3.MovingObjectPosition.EnumMovingObjectType;
import net.minecraft.server.v1_8_R3.MovingObjectPosition;
import net.minecraft.server.v1_8_R3.Vec3D;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** Resolves blocks and intervening entities on Bukkit's main thread. */
final class SwingTarget {
    private SwingTarget() { }

    static boolean isBlock(Player player) {
        EntityPlayer handle = ((CraftPlayer) player).getHandle();
        Location eye = player.getEyeLocation();
        Vector direction = eye.getDirection();
        boolean creative = player.getGameMode() == GameMode.CREATIVE;
        double reach = creative ? 5.0D : 4.5D;
        Vec3D start = new Vec3D(eye.getX(), eye.getY(), eye.getZ());
        Vec3D end = start.add(direction.getX() * reach, direction.getY() * reach, direction.getZ() * reach);
        MovingObjectPosition block = handle.world.rayTrace(start, end, false);
        if (block == null || block.type != EnumMovingObjectType.BLOCK) return false;

        // Holding attack while targeting a block sends automatic swings every tick.
        // A nearer entity still represents a combat click, even with a wall behind it.
        double entityReach = creative ? 6.0D : 3.0D;
        double distance = Math.min(start.distanceSquared(block.pos), entityReach * entityReach);
        AxisAlignedBB search = AxisAlignedBB.a(
                Math.min(start.a, end.a) - 1, Math.min(start.b, end.b) - 1, Math.min(start.c, end.c) - 1,
                Math.max(start.a, end.a) + 1, Math.max(start.b, end.b) + 1, Math.max(start.c, end.c) + 1);
        for (Object candidate : handle.world.getEntities(handle, search)) {
            Entity entity = (Entity) candidate;
            if (!entity.ad()) continue; // Only entities the client can target.
            AxisAlignedBB bounds = entity.getBoundingBox().grow(0.1D, 0.1D, 0.1D);
            if (bounds.a(start)) return false;
            MovingObjectPosition hit = bounds.a(start, end);
            if (hit != null && start.distanceSquared(hit.pos) <= distance) return false;
        }
        return true;
    }
}
