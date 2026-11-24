package org.ywzj.vehicle.client;

import com.github.mcmodderanchor.simplebedrockmodel.v2.client.renderer.GeoArmorRendererV2;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.tree.TreeBedrockModel;
import com.github.mcmodderanchor.simplebedrockmodel.v2.resource.BedrockModelResources;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.block.FluidModel.Unbaked;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterFluidModelsEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.fluid.FluidTintSources;
import org.ywzj.vehicle.all.AllFluids;
import org.ywzj.vehicle.all.AllItems;
import org.ywzj.vehicle.resource.ParachuteModels;

@EventBusSubscriber(value = Dist.CLIENT)
public class ClientExtensions {

    @SubscribeEvent
    public static void registerFluids(RegisterFluidModelsEvent event) {
        event.register(new Unbaked(
                new Material(Identifier.withDefaultNamespace("block/water_still")),
                new Material(Identifier.withDefaultNamespace("block/water_flow")),
                null, FluidTintSources.constant(0xFFE3BC2D)),
                AllFluids.FUEL_SOURCE.get(), AllFluids.FUEL_FLOWING.get());
    }

    @SubscribeEvent
    public static void register(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            private TreeBedrockModel cachedModel;
            private GeoArmorRendererV2 renderer;

            @Override
            public Model getHumanoidArmorModel(ItemStack stack, EquipmentClientInfo.LayerType layerType, Model original) {
                TreeBedrockModel model = BedrockModelResources.getInstance().getTreeModel(ParachuteModels.PARACHUTE_PACK);
                if (model == null) return original;
                // 资源重载后重新创建模型实例，避免继续引用旧骨骼。
                if (renderer == null || cachedModel != model) {
                    cachedModel = model;
                    renderer = new GeoArmorRendererV2(model, EquipmentSlot.CHEST, ParachuteModels.PARACHUTE_PACK_TEXTURE);
                }
                return renderer;
            }
        }, AllItems.PARACHUTE_PACK.get());
    }
}
