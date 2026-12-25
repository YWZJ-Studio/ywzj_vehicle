package org.ywzj.vehicle.vehicle.part;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import org.ywzj.vehicle.api.custom.sync.SyncDataSerializers;
import org.ywzj.vehicle.custom.part.data.SwitchableUnitData;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.vehicle.structure.SwitchAnimation;
import org.ywzj.vehicle.vehicle.structure.VehicleCubeGroup;

import java.util.Map;

public class SwitchableUnit<T extends SwitchableUnitData> extends PartUnit<T> {

    protected boolean on;
    private SwitchAnimation switchAnimation;
    private float switchTicks;
    private float switchTicksO;

    public SwitchableUnit(int index, AbstractVehicle vehicle, T data) {
        super(index, vehicle, data);
        this.on = defaultOpen();
        this.getSyncData().define(SyncDataSerializers.BOOLEAN, this::setOn, this::isOn, this.on);
    }

    @Override
    public void buildStructure(Map<VehicleCubeGroup, VehicleCubeGroup> vehicleCubeGroupCopy) {
        super.buildStructure(vehicleCubeGroupCopy);
        if (data.getSwitchAnimation() != null) {
            switchAnimation = data.getSwitchAnimation().copy(vehicleCubeGroupCopy);
            setSwitchTicks(on ? switchAnimation.getDurationTicks() : 0);
        }
    }

    @Override
    protected boolean ownsGroup(VehicleCubeGroup group) {
        return switchAnimation == null ? super.ownsGroup(group) : switchAnimation.ownsGroup(group);
    }

    private void setSwitchTicks(float ticks) {
        switchTicks = Mth.clamp(ticks, 0, switchAnimation.getDurationTicks());
        switchTicksO = switchTicks;
        switchAnimation.apply(switchTicks);
        switchAnimation.savePreviousPose();
    }

    @Override
    public void tick() {
        super.tick();
        if (switchAnimation == null) {
            return;
        }
        switchTicksO = switchTicks;
        switchAnimation.savePreviousPose();
        // 同一条动画正放和倒放，切换方向时保留当前进度
        switchTicks = Mth.clamp(switchTicks + (on ? 1 : -1), 0, switchAnimation.getDurationTicks());
        if (switchTicks != switchTicksO) {
            switchAnimation.apply(switchTicks);
        }
    }

    public float getSwitchProgress(float partialTick) {
        if (switchAnimation == null || switchAnimation.getDurationTicks() <= 0) {
            return on ? 1 : 0;
        }
        return Mth.lerp(partialTick, switchTicksO, switchTicks) / switchAnimation.getDurationTicks();
    }

    public boolean onInteract(Player player, InteractionHand hand) {
        if (!vehicle.level().isClientSide() && hand == InteractionHand.MAIN_HAND) {
            if (!on) {
                this.on = true;
                return false;
            } else {
                this.on = false;
                return !player.isShiftKeyDown();
            }
        }
        return true;
    }

    public boolean isOn() {
        return on;
    }

    public void setOn(boolean on) {
        this.on = on;
    }

    public boolean isFullyOn() {
        return on && (switchAnimation == null || switchTicks >= switchAnimation.getDurationTicks());
    }

    public boolean isFullyOff() {
        return !on && switchTicks == 0;
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag tag = super.serializeNBT();
        tag.putBoolean("on", this.on);
        if (switchAnimation != null) {
            tag.putFloat("switchTicks", switchTicks);
        }
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag nbt) {
        super.deserializeNBT(nbt);
        if (nbt.contains("on")) {
            this.on = nbt.getBoolean("on");
        }
        if (switchAnimation != null) {
            float ticks = on ? switchAnimation.getDurationTicks() : 0;
            setSwitchTicks(nbt.contains("switchTicks") ? nbt.getFloat("switchTicks") : ticks);
        }
    }

    public boolean defaultOpen() {
        return false;
    }

}
