package org.ywzj.vehicle.item;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.apache.commons.lang3.StringUtils;
import org.joml.Vector3f;
import org.ywzj.vehicle.client.resource.ClientAssetsManager;
import org.ywzj.vehicle.client.resource.vehicle.VehicleDisplay;
import org.ywzj.vehicle.client.screen.DecorationSelectScreen;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.network.message.ClientDecorationAction;
import org.ywzj.vehicle.util.VectorUtil;
import org.ywzj.vehicle.vehicle.LocalVehiclePlayer;

import java.util.Optional;
import java.util.UUID;

public class DecorationItem extends VehicleItem {

    public static final String TAG_DECORATION_DISPLAY_ID = "YwzjVehicleDecorationDisplayId";

    public DecorationItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack itemStack = player.getItemInHand(hand);
        if (player.level().isClientSide() && hand == InteractionHand.MAIN_HAND) {
            openScreen();
        }
        return InteractionResult.PASS;
    }

    @Override
    public InteractionResult interactEntity(ItemStack itemStack, Player player, Entity target, InteractionHand hand) {
        if (player.level().isClientSide() && hand == InteractionHand.MAIN_HAND && target instanceof AbstractVehicle vehicle) {
            decorate(vehicle, player.getItemInHand(hand));
        }
        return InteractionResult.SUCCESS;
    }

    // 仅客户端使用。
    public void openScreen() {
        if (!(Minecraft.getInstance().hitResult instanceof EntityHitResult)) {
            Minecraft.getInstance().gui.setScreen(new DecorationSelectScreen());
        }
    }

    // 仅客户端使用。
    private void decorate(AbstractVehicle vehicle, ItemStack itemStack) {
        Vec3 start = Minecraft.getInstance().gameRenderer.mainCamera().position();
        Vec3 end = new Vec3(Minecraft.getInstance().gameRenderer.mainCamera().forwardVector()).scale(8).add(start);
        Optional<VehicleDisplay<?, ?>> displayOptional = ClientAssetsManager.INSTANCE.getVehicleDisplay(vehicle.getDisplayId());
        if (displayOptional.isEmpty()) {
            return;
        }
        VehicleDisplay<?, ?> display = displayOptional.get();
        if (display.getModel() == null) {
            return;
        }
        if (!display.getModel().hasBakedModel()) {
            return;
        }
        VectorUtil.HitBone hitBone = VectorUtil.hitBone(vehicle, start, end, new Vec3(0, 0, 1));
        if (hitBone != null) {
            Vec3 hitPos = hitBone.position();
            vehicle.level().addParticle(new DustParticleOptions(0xFFFFFF, 2.0F), true, false, hitPos.x, hitPos.y, hitPos.z, 0, 0, 0);
            vehicle.level().playSound(LocalVehiclePlayer.instance.getPlayer(), hitPos.x, hitPos.y, hitPos.z,
                    SoundEvents.WOOL_PLACE, SoundSource.PLAYERS,
                    1f, 1f);
            ClientDecorationAction clientDecorationAction = new ClientDecorationAction();
            clientDecorationAction.action = ClientDecorationAction.Action.SET;
            clientDecorationAction.displayId = itemStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getStringOr(TAG_DECORATION_DISPLAY_ID, "");
            if (StringUtils.isEmpty(clientDecorationAction.displayId)) {
                return;
            }
            clientDecorationAction.vehicleId = vehicle.getId();
            clientDecorationAction.decorationUnitId = UUID.randomUUID().toString();
            clientDecorationAction.baseBoneName = hitBone.boneName();
            clientDecorationAction.scale = 1;
            Vector3f rot = new Vector3f();
            hitBone.rotation().getEulerAnglesYXZ(rot);
            clientDecorationAction.selfXRot = (float) Math.toDegrees(rot.x);
            clientDecorationAction.selfYRot = (float) Math.toDegrees(-rot.y);
            clientDecorationAction.selfZRot = (float) Math.toDegrees(rot.z);
            clientDecorationAction.offsetFromBone = hitBone.offset();
            ClientPacketDistributor.sendToServer(clientDecorationAction);
        }
    }

}
