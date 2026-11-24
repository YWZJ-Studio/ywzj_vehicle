package org.ywzj.vehicle.recipe;

import com.mojang.serialization.Dynamic;

final class VehiclePrintingRecipeData {

    private VehiclePrintingRecipeData() {}

    static <T> Dynamic<T> normalize(Dynamic<T> recipe) {
        recipe = recipe.update("materials", VehiclePrintingRecipeData::normalizeMaterials);
        return recipe.update("result", VehiclePrintingRecipeData::normalizeResult);
    }

    private static <T> Dynamic<T> normalizeMaterials(Dynamic<T> materials) {
        return materials.asStreamOpt()
                .map(entries -> materials.createList(entries.map(VehiclePrintingRecipeData::normalizeMaterial)))
                .result().orElse(materials);
    }

    private static <T> Dynamic<T> normalizeMaterial(Dynamic<T> material) {
        Dynamic<T> ingredient = material.get("ingredient").result().orElse(material);
        return material.set("ingredient", normalizeIngredient(ingredient));
    }

    private static <T> Dynamic<T> normalizeIngredient(Dynamic<T> ingredient) {
        // 保留现代自定义原料对象，只转换旧版的物品、标签和候选列表。
        if (ingredient.get("type").result().isPresent() || ingredient.get("neoforge:ingredient_type").result().isPresent()) {
            return ingredient;
        }
        var item = ingredient.get("item").asString().result();
        if (item.isPresent()) {
            return ingredient.createString(item.get());
        }
        var tag = ingredient.get("tag").asString().result();
        if (tag.isPresent()) {
            String name = tag.get();
            if (name.startsWith("forge:")) {
                name = "c:" + name.substring("forge:".length());
            }
            return ingredient.createString("#" + name);
        }
        return ingredient.asStreamOpt()
                .map(entries -> ingredient.createList(entries.map(VehiclePrintingRecipeData::normalizeIngredient)))
                .result().orElse(ingredient);
    }

    private static <T> Dynamic<T> normalizeResult(Dynamic<T> result) {
        var item = result.get("item").result();
        if (result.get("id").result().isEmpty() && item.isPresent()) {
            result = result.set("id", item.get()).remove("item");
        }
        var nbt = result.get("nbt").result();
        if (nbt.isPresent()) {
            // 旧载具物品的自定义 NBT（包括载具 ID）迁移到数据组件。
            Dynamic<T> components = result.get("components").result().orElse(result.emptyMap());
            if (components.get("minecraft:custom_data").result().isEmpty()) {
                result = result.set("components", components.set("minecraft:custom_data", nbt.get())).remove("nbt");
            }
        }
        return result;
    }
}
