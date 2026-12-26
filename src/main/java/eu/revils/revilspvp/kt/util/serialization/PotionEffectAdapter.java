package eu.revils.revilspvp.kt.util.serialization;

import java.lang.reflect.Type;
import org.bukkit.craftbukkit.libs.com.google.gson.*;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public final class PotionEffectAdapter implements JsonDeserializer<PotionEffect>, JsonSerializer<PotionEffect> {
    @Override
    public JsonElement serialize(PotionEffect value, Type type, JsonSerializationContext context) {
        return toJson(value);
    }

    @Override
    public PotionEffect deserialize(JsonElement value, Type type, JsonDeserializationContext context) {
        return fromJson(value);
    }

    public static JsonObject toJson(PotionEffect value) {
        if (value == null) return null;
        JsonObject json = new JsonObject();
        json.addProperty("id", value.getType().getId());
        json.addProperty("duration", value.getDuration());
        json.addProperty("amplifier", value.getAmplifier());
        json.addProperty("ambient", value.isAmbient());
        return json;
    }

    public static PotionEffect fromJson(JsonElement value) {
        if (value == null || !value.isJsonObject()) return null;
        JsonObject json = value.getAsJsonObject();
        return new PotionEffect(PotionEffectType.getById(json.get("id").getAsInt()), json.get("duration").getAsInt(),
                json.get("amplifier").getAsInt(), json.get("ambient").getAsBoolean());
    }
}
