package eu.revils.revilspvp.kt.util.serialization;

import java.lang.reflect.Type;
import org.bukkit.craftbukkit.libs.com.google.gson.*;
import org.bukkit.util.BlockVector;

public final class BlockVectorAdapter implements JsonDeserializer<BlockVector>, JsonSerializer<BlockVector> {
    @Override
    public JsonElement serialize(BlockVector value, Type type, JsonSerializationContext context) {
        return toJson(value);
    }

    @Override
    public BlockVector deserialize(JsonElement value, Type type, JsonDeserializationContext context) {
        return fromJson(value);
    }

    public static JsonObject toJson(BlockVector value) {
        if (value == null) return null;
        JsonObject json = new JsonObject();
        json.addProperty("x", value.getX());
        json.addProperty("y", value.getY());
        json.addProperty("z", value.getZ());
        return json;
    }

    public static BlockVector fromJson(JsonElement value) {
        if (value == null || !value.isJsonObject()) return null;
        JsonObject json = value.getAsJsonObject();
        return new BlockVector(json.get("x").getAsDouble(), json.get("y").getAsDouble(), json.get("z").getAsDouble());
    }
}
