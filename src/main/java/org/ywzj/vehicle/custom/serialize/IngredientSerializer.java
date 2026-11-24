package org.ywzj.vehicle.custom.serialize;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.crafting.Ingredient;

import java.lang.reflect.Type;
import java.util.function.Supplier;

public class IngredientSerializer implements JsonDeserializer<Ingredient> {

    private static final ThreadLocal<HolderLookup.Provider> REGISTRIES = new ThreadLocal<>();

    public static <T> T withRegistries(HolderLookup.Provider registries, Supplier<T> parser) {
        HolderLookup.Provider previous = REGISTRIES.get();
        REGISTRIES.set(registries);
        try {
            return parser.get();
        } finally {
            if (previous == null) REGISTRIES.remove();
            else REGISTRIES.set(previous);
        }
    }

    @Override
    public Ingredient deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext ctx) throws JsonParseException {
        // 保留载具包原有的 item/tag 写法，并使用当前重载中尚未提交的标签。
        if (json.isJsonObject()) {
            JsonObject object = json.getAsJsonObject();
            if (object.has("item")) json = object.get("item");
            else if (object.has("tag")) json = new JsonPrimitive("#" + object.get("tag").getAsString().replace("forge:", "c:"));
        }
        HolderLookup.Provider registries = REGISTRIES.get();
        if (registries == null || registries == RegistryAccess.EMPTY) {
            registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        }
        return Ingredient.CODEC.parse(registries.createSerializationContext(JsonOps.INSTANCE), json).getOrThrow(JsonParseException::new);
    }

}
