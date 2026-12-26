package eu.revils.revilspvp.kt.util.serialization;

import com.mongodb.BasicDBObject;
import eu.bcz.micetpvp.MicetPvP;
import org.bukkit.Location;

public final class LocationSerializer {
    private LocationSerializer() {}

    public static BasicDBObject serialize(Location location) {
        if (location == null) return new BasicDBObject();
        return new BasicDBObject("world", location.getWorld().getName())
                .append("x", location.getX()).append("y", location.getY()).append("z", location.getZ())
                .append("yaw", location.getYaw()).append("pitch", location.getPitch());
    }

    public static Location deserialize(BasicDBObject json) {
        if (json == null || json.isEmpty()) return null;
        return new Location(MicetPvP.getInstance().getServer().getWorld(json.getString("world")),
                json.getDouble("x"), json.getDouble("y"), json.getDouble("z"), json.getInt("yaw"), json.getInt("pitch"));
    }
}
