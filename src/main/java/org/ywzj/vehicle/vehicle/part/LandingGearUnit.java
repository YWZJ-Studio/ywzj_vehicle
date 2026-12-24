package org.ywzj.vehicle.vehicle.part;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.UnmodifiableView;
import org.joml.Vector3f;
import org.ywzj.vehicle.custom.part.data.LandingGearUnitData;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.vehicle.structure.VehicleCubeOBB;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class LandingGearUnit extends SwitchableUnit<LandingGearUnitData> {

    private boolean changing;
    private boolean supporting;
    private int retractionTicks;
    private double retractionHeight;
    private final List<GearCube> gearCubes = new ArrayList<>();

    private record GearCube(VehicleCubeOBB.CubePoint point, float downY) {}

    public LandingGearUnit(int index, AbstractVehicle vehicle, LandingGearUnitData data) {
        super(index, vehicle, data);
    }

    @Override
    public void combineAndInit(@UnmodifiableView Map<String, PartUnit<?>> partUnitsView, AbstractVehicle vehicle) {
        super.combineAndInit(partUnitsView, vehicle);
        VehicleCubeOBB body = vehicle.getMainCubeOBB();
        if (body == null) {
            return;
        }
        double top = Double.NEGATIVE_INFINITY;
        double bottom = Double.POSITIVE_INFINITY;
        for (VehicleCubeOBB cube : partCubeOBBs) {
            Vec3 offset = cube.offset().subtract(body.offset());
            float downY = (float) (offset.y - cube.height / 2 - 0.1);
            Vector3f point = new Vector3f((float) offset.x, downY, (float) offset.z);
            gearCubes.add(new GearCube(new VehicleCubeOBB.CubePoint(body, point, VehicleCubeOBB.CubeFace.BOTTOM), downY));
            top = Math.max(top, cube.offset().y + cube.height / 2);
            bottom = Math.min(bottom, cube.offset().y - cube.height / 2 - 0.1);
        }
        // 收起时连同下垂的轮子一起抬升
        for (PartUnit<?> part : attPartUnits) {
            if (part instanceof SuspensionUnit<?> suspension) {
                double droop = Math.min(suspension.getData().getMaxDroop(),
                        suspension.getData().getRestLength() + suspension.getData().getMaxExtension());
                for (VehicleCubeOBB wheel : suspension.getPartCubeOBBs()) {
                    bottom = Math.min(bottom, wheel.offset().y - wheel.height / 2 - droop);
                }
            }
        }
        retractionHeight = Math.max(0, top - bottom);
        updateRetraction();
    }

    @Override
    public boolean onInteract(Player player, InteractionHand hand) {
        return true;
    }

    @Override
    public void setOn(boolean on) {
        if (update(on)) {
            if (vehicle.getDriver() instanceof ServerPlayer player) {
                player.displayClientMessage(Component.translatable(on ? "tips.gear_up" : "tips.gear_down"), true);
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (changing) {
            retractionTicks += on ? 1 : -1;
            changing = retractionTicks != (on ? data.getDeploymentTicks() : 0);
            updateRetraction();
        } else if (supporting != isDeployed()) {
            updateRetraction();
        }
    }

    @Override
    public void deserializeNBT(CompoundTag nbt) {
        super.deserializeNBT(nbt);
        retractionTicks = on ? data.getDeploymentTicks() : 0;
        changing = false;
        updateRetraction();
        if (structureGroup != null) {
            structureGroup.offsetO = structureGroup.offset;
        }
    }

    private void updateRetraction() {
        double lift = retractionHeight * (1 - level());
        if (structureGroup != null) {
            structureGroup.offsetO = structureGroup.offset;
            setOffset(new Vec3(0, lift, 0));
        }
        // 机腹尺寸由结构模型决定，只有刚性支点随起落架移动
        VehicleCubeOBB body = vehicle.getMainCubeOBB();
        if (body == null) {
            return;
        }
        boolean active = retractionTicks < data.getDeploymentTicks() && !isDestroyed() && !isDetached();
        for (GearCube gear : gearCubes) {
            gear.point.obbLocalPos().y = (float) (gear.downY + lift);
            if (active && !supporting) {
                body.cubePoints().add(gear.point);
                body.cubePointsByFace.get(VehicleCubeOBB.CubeFace.BOTTOM).add(gear.point);
            } else if (!active && supporting) {
                body.cubePoints().remove(gear.point);
                body.cubePointsByFace.get(VehicleCubeOBB.CubeFace.BOTTOM).remove(gear.point);
            }
        }
        supporting = active;
        body.initBottomPoint();
    }

    public boolean isDeployed() {
        return !on && !changing && !isDestroyed() && !isDetached();
    }

    public boolean update(boolean newState) {
        if (changing) {
            return false;
        }
        if (newState != this.on) {
            changing = true;
        }
        this.on = newState;
        return true;
    }

    public double level() {
        return 1 - (double) retractionTicks / data.getDeploymentTicks();
    }

    public float getDragK() {
        return data.getDragK();
    }

}
