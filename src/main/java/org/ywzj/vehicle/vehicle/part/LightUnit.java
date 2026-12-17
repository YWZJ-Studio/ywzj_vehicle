package org.ywzj.vehicle.vehicle.part;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.ywzj.vehicle.api.custom.sync.SyncDataSerializers;
import org.ywzj.vehicle.custom.part.data.LightUnitData;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.vehicle.structure.VehicleCubeGroup;

import java.util.List;
import java.util.Map;

public class LightUnit extends SwitchableUnit<LightUnitData> {

    private final Quaternionf lightRotation;
    private final float slope;
    private Vec3 color;
    private PartUnit<?> mount;

    public LightUnit(int index, AbstractVehicle vehicle, LightUnitData data) {
        super(index, vehicle, data);
        if (data.isValid()) {
            Vec3 direction = data.getDirection().normalize();
            lightRotation = new Quaternionf().rotationTo(0, 0, 1, (float) direction.x, (float) direction.y, (float) direction.z);
        } else {
            lightRotation = null;
        }
        slope = (float) Math.tan(Math.toRadians(data.getSpread()));
        color = data.getColor() == null ? Vec3.ZERO : data.getColor();
        getSyncData().define(SyncDataSerializers.VEC3, this::setColor, this::getColor, color);
    }

    @Override
    public void combineAndInit(Map<String, PartUnit<?>> partUnitsView, AbstractVehicle vehicle) {
        for (VehicleCubeGroup group = structureGroup; group != null && mount == null; group = group.parent) {
            for (PartUnit<?> part : partUnitsView.values()) {
                if (!(part instanceof LightUnit) && part.getStructureGroup() == group) {
                    mount = part;
                    break;
                }
            }
        }
        // 车灯直接挂在其他部件的骨骼上时，不接管该骨骼的方块和子节点。
        if (mount != null && mount.getStructureGroup() == structureGroup) {
            partCubeOBBs = List.of();
            return;
        }
        super.combineAndInit(partUnitsView, vehicle);
    }

    @Override
    public boolean defaultOpen() {
        return data.isDefaultOn();
    }

    @Override
    public boolean onInteract(Player player, InteractionHand hand) {
        return true;
    }

    public boolean isActive() {
        return isOn() && vehicle.isEngineOn() && lightRotation != null && !isDestroyed() && !isDetached()
                && (mount == null || !mount.isDetached());
    }

    public float getSlope() {
        return slope;
    }

    public Vec3 getColor() {
        return color;
    }

    public void setColor(Vec3 color) {
        this.color = color;
    }

    public Matrix4f getLightTransform(Matrix4fc vehicleTransform, float partialTick) {
        Matrix4f transform = new Matrix4f(vehicleTransform);
        if (structureGroup == null) {
            transform.translate(data.getOffset().toVector3f());
        } else {
            PartUnit<?> source = mount == null ? this : mount;
            VehicleCubeGroup.GlobalTransform group = source.getViewGroupTransform(data.getOffset(), structureGroup, partialTick);
            transform.translate(group.offset().toVector3f()).rotate(group.rotation());
        }
        return transform.rotate(lightRotation);
    }

}
