package org.ywzj.vehicle.recipe;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStackTemplate;
import org.jetbrains.annotations.NotNull;

import java.util.stream.Stream;

public class VehiclePrintingSerializer {

    private static final MapCodec<VehiclePrintingRecipe> RECIPE_CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(
                    // 配方注册时物品组件尚未绑定，实际使用配方时再创建物品堆。
                    ItemStackTemplate.CODEC.fieldOf("result").forGetter(VehiclePrintingRecipe::getResultTemplate),
                    VehiclePrintingIngredient.CODEC.listOf().fieldOf("materials").forGetter(VehiclePrintingRecipe::getInputs),
                    Codec.INT.fieldOf("printingTime").forGetter(VehiclePrintingRecipe::getPrintingTime)
            ).apply(instance, VehiclePrintingRecipe::new)
    );

    public static final MapCodec<VehiclePrintingRecipe> CODEC = new MapCodec<>() {
        @Override
        public <T> DataResult<VehiclePrintingRecipe> decode(DynamicOps<T> ops, MapLike<T> input) {
            // 只转换载具打印配方的旧字段，仍由原版 Codec 校验物品、标签和组件。
            Dynamic<T> recipe = VehiclePrintingRecipeData.normalize(new Dynamic<>(ops, ops.createMap(input.entries())));
            return ops.getMap(recipe.getValue()).flatMap(map -> RECIPE_CODEC.decode(ops, map));
        }

        @Override
        public <T> RecordBuilder<T> encode(VehiclePrintingRecipe input, DynamicOps<T> ops, RecordBuilder<T> prefix) {
            return RECIPE_CODEC.encode(input, ops, prefix);
        }

        @Override
        public <T> Stream<T> keys(DynamicOps<T> ops) {
            return RECIPE_CODEC.keys(ops);
        }
    };

    public static final StreamCodec<RegistryFriendlyByteBuf, VehiclePrintingRecipe> STREAM_CODEC = StreamCodec.composite(
            ItemStackTemplate.STREAM_CODEC, VehiclePrintingRecipe::getResultTemplate,
            VehiclePrintingIngredient.STREAM_CODEC.apply(ByteBufCodecs.list()), VehiclePrintingRecipe::getInputs,
            ByteBufCodecs.VAR_INT, VehiclePrintingRecipe::getPrintingTime,
            VehiclePrintingRecipe::new
    );

    public @NotNull MapCodec<VehiclePrintingRecipe> codec() {
        return CODEC;
    }

    public @NotNull StreamCodec<RegistryFriendlyByteBuf, VehiclePrintingRecipe> streamCodec() {
        return STREAM_CODEC;
    }

}
