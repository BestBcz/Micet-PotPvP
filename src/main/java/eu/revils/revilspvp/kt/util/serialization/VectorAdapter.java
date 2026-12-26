package eu.revils.revilspvp.kt.util.serialization;

import java.lang.reflect.Type;
import org.bukkit.craftbukkit.libs.com.google.gson.*;
import org.bukkit.util.Vector;

public final class VectorAdapter implements JsonDeserializer<Vector>, JsonSerializer<Vector> {
    @Override
    public JsonElement serialize(Vector value, Type type, JsonSerializationContext context) {
        return toJson(value);
    }

    @Override
    public Vector deserialize(JsonElement value, Type type, JsonDeserializationContext context) {
        return fromJson(value);
    }

    public static JsonObject toJson(Vector value) {
        if (value == null) return null;
        JsonObject json = new JsonObject();
        json.addProperty("x", value.getX());
        json.addProperty("y", value.getY());
        json.addProperty("z", value.getZ());
        return json;
    }

    public static Vector fromJson(JsonElement value) {
        if (value == null || !value.isJsonObject()) return null;
        JsonObject json = value.getAsJsonObject();
        return new Vector(json.get("x").getAsDouble(), json.get("y").getAsDouble(), json.get("z").getAsDouble());
    }
}
