package org.ywzj.vehicle.item;

import com.github.mcmodderanchor.simplebedrockmodel.v2.client.renderer.GeoArmorRendererV2;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.tree.TreeBedrockModel;
import com.github.mcmodderanchor.simplebedrockmodel.v2.event.RegisterV2BedrockResourcesEvent;
import com.github.mcmodderanchor.simplebedrockmodel.v2.resource.BedrockModelResources;
import net.minecraft.ChatFormatting;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.all.AllItems;

import java.util.List;
import java.util.function.Consumer;

@Mod.EventBusSubscriber(modid = YwzjVehicle.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class GSuitItem extends ArmorItem {

    private static final ResourceLocation MODEL = YwzjVehicle.modLocation("armor/g_suit");
    private static final ResourceLocation TEXTURE = YwzjVehicle.modLocation("textures/bedrock/armor/g_suit.png");

    public GSuitItem(Type type) {
        super(ArmorMaterials.IRON, type, new Properties());
    }

    public static boolean isWearingFullSuit(LivingEntity entity) {
        return entity.getItemBySlot(EquipmentSlot.HEAD).is(AllItems.G_SUIT_HELMET.get())
                && entity.getItemBySlot(EquipmentSlot.CHEST).is(AllItems.G_SUIT_CHESTPLATE.get())
                && entity.getItemBySlot(EquipmentSlot.LEGS).is(AllItems.G_SUIT_LEGGINGS.get())
                && entity.getItemBySlot(EquipmentSlot.FEET).is(AllItems.G_SUIT_BOOTS.get());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.translatable("tips.g_suit.set_bonus").withStyle(ChatFormatting.GRAY));
    }

    @SubscribeEvent
    public static void registerModel(RegisterV2BedrockResourcesEvent event) {
        event.treeModel(MODEL).register();
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private GeoArmorRendererV2 renderer;

            @Override
            public @NotNull HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack,
                                                                    EquipmentSlot slot, HumanoidModel<?> original) {
                TreeBedrockModel model = BedrockModelResources.getInstance().getTreeModel(MODEL);
                if (model == null) {
                    return original;
                }
                if (renderer == null || renderer.getModel() != model) {
                    renderer = new GeoArmorRendererV2(model, slot, TEXTURE);
                }
                renderer.preparePose(entity, stack, slot, original);
                return renderer;
            }
        });
    }

    @Override
    public String getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, String type) {
        return TEXTURE.toString();
    }

}
