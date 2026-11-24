package org.ywzj.vehicle.custom.serialize;

import com.google.gson.*;
import net.minecraft.resources.Identifier;

import java.lang.reflect.Type;

public class IdentifierSerializer implements JsonSerializer<Identifier>, JsonDeserializer<Identifier> {

    @Override
    public Identifier deserialize(JsonElement json, Type type, JsonDeserializationContext context) throws JsonParseException {
        Identifier id = Identifier.tryParse(json.getAsString());
        if (id == null) throw new JsonParseException("无效的资源标识符: " + json);
        return id;
    }

    @Override
    public JsonElement serialize(Identifier id, Type type, JsonSerializationContext context) {
        return new JsonPrimitive(id.toString());
    }

}
