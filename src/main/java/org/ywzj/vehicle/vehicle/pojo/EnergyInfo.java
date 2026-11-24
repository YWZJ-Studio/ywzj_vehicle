package org.ywzj.vehicle.vehicle.pojo;

import com.google.gson.annotations.SerializedName;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public class EnergyInfo {

    @SerializedName("energy_type")
    public String energyType = "fuel";

    @SerializedName("energy_density")
    public float energyDensity = 1f;

    @SerializedName("energy_capacity")
    public float energyCapacity = 80f;

    @SerializedName("energy_consumption_per_tick")
    public float energyConsumptionPerTick = 0.001f;

    @SerializedName("gears")
    public List<Gear> gears = new ArrayList<>();

    public static class Gear {

        @SerializedName("gear")
        public int gear;

        @SerializedName("max_speed")
        public float maxSpeed;

    }

    @SerializedName("engine_particle_offsets")
    public List<Vec3> engineParticleOffsets = new ArrayList<>();

}
