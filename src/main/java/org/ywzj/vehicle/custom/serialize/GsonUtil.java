package org.ywzj.vehicle.custom.serialize;

import com.github.mcmodderanchor.simplebedrockmodel.v1.common.resource.pojo.AnimationKeyframes;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.resource.pojo.CubesItem;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.resource.pojo.SoundEffectKeyframes;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.resource.serialize.AnimationKeyframesSerializer;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.resource.serialize.SoundEffectKeyframesSerializer;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.resource.serialize.Vector3fSerializer;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.ywzj.vehicle.custom.part.PartUnitEntry;
import org.ywzj.vehicle.recipe.VehiclePrintingIngredient;
import org.ywzj.vehicle.vehicle.pojo.AfterburnerOffset;
import org.ywzj.vehicle.vehicle.pojo.EngineParticleOffset;
import org.ywzj.vehicle.vehicle.pojo.WeaponInfo;

public class GsonUtil {

    public static final Gson GSON = new GsonBuilder()
            .registerTypeAdapter(ResourceLocation.class, new ResourceLocation.Serializer())
            .registerTypeAdapter(Vec3.class, new Vec3Serializer())
            .registerTypeAdapter(Ingredient.class, new IngredientSerializer())
            .registerTypeAdapter(WeaponInfo.class, new WeaponInfoSerializer())
            .registerTypeAdapter(PartUnitEntry.class, new PartUnitEntrySerializer())
            .registerTypeAdapter(CubesItem.class, new CubesItem.Deserializer())
            .registerTypeAdapter(Vector3f.class, new Vector3fSerializer())
            .registerTypeAdapter(AnimationKeyframes.class, new AnimationKeyframesSerializer())
            .registerTypeAdapter(SoundEffectKeyframes.class, new SoundEffectKeyframesSerializer())
            .registerTypeAdapter(VehiclePrintingIngredient.class, new VehiclePrintingIngredient.Deserializer())
            .registerTypeAdapter(AfterburnerOffset.class, new AfterburnerOffsetSerializer())
            .registerTypeAdapter(EngineParticleOffset.class, new EngineParticleOffsetSerializer())
            .create();

}
