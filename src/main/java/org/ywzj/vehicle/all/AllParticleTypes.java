package org.ywzj.vehicle.all;

import com.mojang.serialization.Codec;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.NotNull;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.particle.*;

public class AllParticleTypes {

    public static final DeferredRegister<ParticleType<?>> PARTICLE_TYPES = DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, YwzjVehicle.MOD_ID);

    public static final RegistryObject<ParticleType<DustSmokeOption>> DUST_SMOKE = PARTICLE_TYPES.register("dust_smoke",
            () -> createOptions(DustSmokeOption.CODEC, DustSmokeOption.DESERIALIZER)
    );

    public static final RegistryObject<SimpleParticleType> DUST_STONE = PARTICLE_TYPES.register("dust_stone",
            () -> new SimpleParticleType(false)
    );

    public static final RegistryObject<SimpleParticleType> EXPLOSION_BURST = PARTICLE_TYPES.register("explosion_burst",
            () -> new SimpleParticleType(false)
    );

    public static final RegistryObject<SimpleParticleType> EXPLOSION_SPLASH = PARTICLE_TYPES.register("explosion_splash",
            () -> new SimpleParticleType(false)
    );

    public static final RegistryObject<SimpleParticleType> EXPLOSION_SMOKE = PARTICLE_TYPES.register("explosion_smoke",
            () -> new SimpleParticleType(false)
    );

    public static final RegistryObject<SimpleParticleType> FIRE_CLOUD = PARTICLE_TYPES.register("fire_cloud",
            () -> new SimpleParticleType(false)
    );

    public static final RegistryObject<SimpleParticleType> MUZZLE_BLAST = PARTICLE_TYPES.register("muzzle_blast",
            () -> new SimpleParticleType(false)
    );

    public static final RegistryObject<SimpleParticleType> TRACK = PARTICLE_TYPES.register("track",
            () -> new SimpleParticleType(false)
    );

    public static final RegistryObject<ParticleType<TrackDustOption>> TRACK_DUST = PARTICLE_TYPES.register("track_dust",
            () -> createOptions(TrackDustOption.CODEC, TrackDustOption.DESERIALIZER)
    );

    public static final RegistryObject<ParticleType<BulletHoleOption>> BULLET_HOLE = PARTICLE_TYPES.register("bullet_hole",
            () -> createOptions(BulletHoleOption.CODEC, BulletHoleOption.DESERIALIZER)
    );

    public static final RegistryObject<ParticleType<SmokeCloudOption>> CHANGING_CLOUD = PARTICLE_TYPES.register("changing_cloud",
            () -> createOptions(SmokeCloudOption.CODEC, SmokeCloudOption.DESERIALIZER)
    );

    public static final RegistryObject<ParticleType<SmokeCloudOption>> FIXED_CLOUD = PARTICLE_TYPES.register("fixed_cloud",
            () -> createOptions(SmokeCloudOption.CODEC, SmokeCloudOption.DESERIALIZER)
    );

    public static final RegistryObject<ParticleType<RocketPropulsionSmokeOption>> ROCKET_PROPULSION_SMOKE = PARTICLE_TYPES.register("rocket_propulsion_smoke",
            () -> createOptions(RocketPropulsionSmokeOption.CODEC, RocketPropulsionSmokeOption.DESERIALIZER)
    );

    public static void register(IEventBus eventBus) {
        PARTICLE_TYPES.register(eventBus);
    }

    @SuppressWarnings("deprecation")
    public static <T extends ParticleOptions> ParticleType<T> createOptions(Codec<T> codec, ParticleOptions.Deserializer<T> deserializer) {
        return new ParticleType<>(false, deserializer) {
            public @NotNull Codec<T> codec() {
                return codec;
            }
        };
    }

}
