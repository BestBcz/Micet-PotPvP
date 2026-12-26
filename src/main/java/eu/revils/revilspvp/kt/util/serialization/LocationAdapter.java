package eu.revils.revilspvp.kt.util.serialization;

import eu.bcz.micetpvp.MicetPvP;
import java.lang.reflect.Type;
import org.bukkit.Location;
import org.bukkit.craftbukkit.libs.com.google.gson.*;

public final class LocationAdapter implements JsonDeserializer<Location>, JsonSerializer<Location> {
    @Override
    public JsonElement serialize(Location value, Type type, JsonSerializationContext context) {
        return toJson(value);
    }

    @Override
    public Location deserialize(JsonElement value, Type type, JsonDeserializationContext context) {
        return fromJson(value);
    }

    public static JsonObject toJson(Location value) {
        if (value == null) return null;
        JsonObject json = new JsonObject();
        json.addProperty("world", value.getWorld().getName());
        json.addProperty("x", value.getX());
        json.addProperty("y", value.getY());
        json.addProperty("z", value.getZ());
        json.addProperty("yaw", value.getYaw());
        json.addProperty("pitch", value.getPitch());
        return json;
    }

    public static Location fromJson(JsonElement value) {
        if (value == null || !value.isJsonObject()) return null;
        JsonObject json = value.getAsJsonObject();
        return new Location(MicetPvP.getInstance().getServer().getWorld(json.get("world").getAsString()),
                json.get("x").getAsDouble(), json.get("y").getAsDouble(), json.get("z").getAsDouble(),
                json.get("yaw").getAsFloat(), json.get("pitch").getAsFloat());
    }
}
