package org.ywzj.vehicle.custom.serialize;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import net.minecraft.world.phys.Vec3;
import org.ywzj.vehicle.vehicle.pojo.EngineParticleOffset;

import java.lang.reflect.Type;

public class EngineParticleOffsetSerializer implements JsonDeserializer<EngineParticleOffset> {

    @Override
    public EngineParticleOffset deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context) throws JsonParseException {
        if (json.isJsonArray()) {
            return new EngineParticleOffset(null, context.deserialize(json, Vec3.class));
        }
        if (json.isJsonObject() && json.getAsJsonObject().size() == 1) {
            var entry = json.getAsJsonObject().entrySet().iterator().next();
            if (!entry.getKey().isBlank() && entry.getValue().isJsonArray()) {
                return new EngineParticleOffset(entry.getKey(), context.deserialize(entry.getValue(), Vec3.class));
            }
        }
        throw new JsonParseException("Invalid engine particle offset: " + json);
    }

}
