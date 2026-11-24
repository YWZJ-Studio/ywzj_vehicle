package org.ywzj.vehicle.api.scripts;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.ywzj.vehicle.YwzjVehicle;

public enum ParticleUtil {

    INSTANCE;
    public record ParticleOptionsWrapper(ParticleOptions options) {}

    public ParticleOptionsWrapper buildParticleOptions(String particleName, String params) {
        Identifier location = YwzjVehicle.resourceLocation(particleName);
        if (!BuiltInRegistries.PARTICLE_TYPE.containsKey(location)) {
            return null;
        }
        var type = BuiltInRegistries.PARTICLE_TYPE.getValue(YwzjVehicle.resourceLocation(particleName));
        if (type == null) {
            return null;
        }
        try {
            return new ParticleOptionsWrapper(readParticle(params, type));
        } catch (CommandSyntaxException e) {
            return null;
        }
    }

    private static <T extends ParticleOptions> T readParticle(String params, ParticleType<T> pType) throws CommandSyntaxException {
        // TODO: getDeserializer() removed in 1.21.1 — migrate to codec system
        return null; // return pType.getDeserializer().fromCommand(pType, new StringReader(params));
    }

}
