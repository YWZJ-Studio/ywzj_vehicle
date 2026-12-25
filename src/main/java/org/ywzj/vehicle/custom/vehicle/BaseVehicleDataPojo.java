package org.ywzj.vehicle.custom.vehicle;

import com.google.gson.annotations.SerializedName;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.ywzj.vehicle.custom.part.PartUnitEntry;
import org.ywzj.vehicle.vehicle.pojo.DefenseStats;
import org.ywzj.vehicle.vehicle.pojo.EnergyInfo;
import org.ywzj.vehicle.vehicle.pojo.PhysicsInfo;
import org.ywzj.vehicle.vehicle.pojo.ViewInfo;

import java.util.List;

public class BaseVehicleDataPojo {

    @SerializedName("max_health")
    public float maxHealth = 100f;

    @SerializedName("container_size")
    public int containerSize = 54;

    @SerializedName("view_info")
    public ViewInfo viewInfo = new ViewInfo();

    @SerializedName("energy_info")
    public EnergyInfo energyInfo = new EnergyInfo();

    @SerializedName("physics_info")
    public PhysicsInfo physicsInfo = new PhysicsInfo();

    @SerializedName("defense_stats")
    public DefenseStats defenseStats = new DefenseStats();

    @SerializedName("uav")
    public boolean uav = false;

    @SerializedName("can_wade")
    public boolean canWade = false;

    @SerializedName("with_warning_receiver")
    public boolean withWarningReceiver = false;

    @SerializedName("protect_passenger")
    public boolean protectPassenger = true;

    @SerializedName("experimental")
    public boolean experimental = false;

    @SerializedName("center_offset")
    public Vec3 centerOffset = Vec3.ZERO;

    @SerializedName("structure_model")
    public ResourceLocation structureModel = null;

    @SerializedName("structure_animations")
    public ResourceLocation structureAnimations;

    @SerializedName("parts")
    public List<PartUnitEntry<?, ?>> parts = List.of();

    @SerializedName("scripts")
    public List<ResourceLocation> scripts = List.of();

    @SerializedName("script_libraries")
    public List<ResourceLocation> scriptLibraries = List.of();

}
