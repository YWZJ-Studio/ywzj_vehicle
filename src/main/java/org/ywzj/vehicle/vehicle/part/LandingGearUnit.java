package org.ywzj.vehicle.vehicle.part;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.UnmodifiableView;
import org.joml.Vector3f;
import org.ywzj.vehicle.custom.part.data.LandingGearUnitData;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.vehicle.physics.CollisionQuery;
import org.ywzj.vehicle.vehicle.physics.PhysicsEngine;
import org.ywzj.vehicle.vehicle.structure.VehicleCubeOBB;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class LandingGearUnit extends SwitchableUnit<LandingGearUnitData> {

    private boolean supporting;
    private final List<GearCube> gearCubes = new ArrayList<>();

    private record GearCube(VehicleCubeOBB cube, VehicleCubeOBB.CubePoint point, Vec3 bottom) {}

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
        for (VehicleCubeOBB cube : partCubeOBBs) {
            Vec3 bottom = new Vec3(cube.x + cube.width / 2, cube.y - 0.1, cube.z + cube.depth / 2);
            var point = new VehicleCubeOBB.CubePoint(body, new Vector3f(), VehicleCubeOBB.CubeFace.BOTTOM);
            gearCubes.add(new GearCube(cube, point, bottom));
        }
        updateSupport(false);
    }

    @Override
    public boolean onInteract(Player player, InteractionHand hand) {
        return true;
    }

    @Override
    public void setOn(boolean on) {
        if (this.on == on) {
            return;
        }
        super.setOn(on);
        if (vehicle.getDriver() instanceof ServerPlayer player) {
            player.displayClientMessage(Component.translatable(on ? "tips.gear_up" : "tips.gear_down"), true);
        }
    }

    @Override
    public void tick() {
        double previous = level();
        super.tick();
        double current = level();
        if (previous != current || supporting != canSupport()) {
            updateSupport(current > previous);
        }
    }

    @Override
    public void deserializeNBT(CompoundTag nbt) {
        super.deserializeNBT(nbt);
        updateSupport(false);
    }

    private boolean canSupport() {
        return level() > 0 && !isDestroyed() && !isDetached();
    }

    private void updateSupport(boolean deploying) {
        VehicleCubeOBB body = vehicle.getMainCubeOBB();
        if (body == null) {
            return;
        }
        boolean active = canSupport();
        boolean checkLift = deploying && !vehicle.level().isClientSide() && vehicle.collision && !vehicle.noPhysics;
        double lift = 0;
        for (GearCube gear : gearCubes) {
            if (active) {
                Vec3 bottom = gear.cube.group.globalTransform(gear.bottom, true).offset();
                if (checkLift) {
                    lift = Math.max(lift, deploymentLift(gear, bottom));
                }
                // 支点跟随支架骨骼，转换到机体碰撞箱坐标系
                Vec3 pos = bottom.subtract(body.offset());
                gear.point.obbLocalPos().set((float) pos.x, (float) pos.y, (float) pos.z);
                if (!supporting) {
                    body.cubePoints().add(gear.point);
                    body.cubePointsByFace.get(VehicleCubeOBB.CubeFace.BOTTOM).add(gear.point);
                }
            } else if (supporting) {
                body.cubePoints().remove(gear.point);
                body.cubePointsByFace.get(VehicleCubeOBB.CubeFace.BOTTOM).remove(gear.point);
            }
        }
        supporting = active;
        body.initBottomPoint();
        if (lift > 0) {
            vehicle.physicsEngine.applyPositionCorrection(new Vec3(0, lift, 0));
        }
    }

    private double deploymentLift(GearCube gear, Vec3 bottom) {
        // 用同一机身姿态计算支点下降量，排除飞机自身的运动
        Vec3 previous = gear.cube.group.globalTransform(gear.bottom, true, group -> group.rotationO, group -> group.offsetO).offset();
        double descent = vehicle.relativeRotDirection(previous.subtract(bottom), false).y;
        if (descent <= 0) {
            return 0;
        }
        Vec3 end = vehicle.relativeRotPos(vehicle.position().add(bottom), false);
        Vec3 start = end.add(0, descent + CollisionQuery.BODY_CONTACT_SKIN, 0);
        var physics = vehicle.physicsEngine;
        double surface = end.y;
        for (AABB box : physics.getBlockCollisionBoxes(new AABB(start, end).inflate(PhysicsEngine.BODY_CONTACT_SLOP))) {
            if (box.maxY > surface && box.maxY <= start.y && physics.isOpenSupportSurface(new Vec3(end.x, box.maxY, end.z))) {
                surface = box.maxY;
            }
        }
        var support = physics.findVehicleSupport(start, end);
        if (support.isPresent()) {
            surface = Math.max(surface, support.get().y);
        }
        return Math.min(descent, surface - end.y);
    }

    public boolean isDeployed() {
        return isFullyOff() && !isDestroyed() && !isDetached();
    }

    public double level() {
        return 1 - getSwitchProgress(1);
    }

    public float getDragK() {
        return data.getDragK();
    }

}
