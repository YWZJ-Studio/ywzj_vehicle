package org.ywzj.vehicle.particle;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.Mth;
import net.minecraftforge.registries.ForgeRegistries;
import org.ywzj.vehicle.all.AllParticleTypes;

import java.util.Locale;

public record RocketPropulsionSmokeOption(float size, int lingerTicks, float range, float density) implements ParticleOptions {

    public RocketPropulsionSmokeOption {
        size = Float.isFinite(size) ? Math.max(size, 0.12f) : 0.2f;
        lingerTicks = Mth.clamp(lingerTicks, 0, 600);
        range = Float.isFinite(range) ? Mth.clamp(range, 0.1f, 48) : 4;
        density = Float.isFinite(density) ? Mth.clamp(density, 0.1f, 1f) : 1f;
    }

    public float initialSize() {
        return 0.2f * (float) Math.pow(5, size / 2.25f);
    }

    public double spacing() {
        return Mth.clamp(initialSize() * 0.5, 0.1, 1.5) / density;
    }

    public static final Codec<RocketPropulsionSmokeOption> CODEC = RecordCodecBuilder.create(builder ->
            builder.group(
                    Codec.FLOAT.fieldOf("size").forGetter(RocketPropulsionSmokeOption::size),
                    Codec.INT.optionalFieldOf("linger_ticks", 0).forGetter(RocketPropulsionSmokeOption::lingerTicks),
                    Codec.FLOAT.optionalFieldOf("range", 4f).forGetter(RocketPropulsionSmokeOption::range),
                    Codec.FLOAT.fieldOf("density").forGetter(RocketPropulsionSmokeOption::density))
                    .apply(builder, RocketPropulsionSmokeOption::new));

    @SuppressWarnings("deprecation")
    public static final Deserializer<RocketPropulsionSmokeOption> DESERIALIZER = new Deserializer<>() {
        @Override
        public RocketPropulsionSmokeOption fromCommand(ParticleType<RocketPropulsionSmokeOption> type, StringReader reader)
                throws CommandSyntaxException {
            reader.expect(' ');
            float size = reader.readFloat();
            reader.expect(' ');
            int lingerTicks = reader.readInt();
            reader.expect(' ');
            float range = reader.readFloat();
            reader.expect(' ');
            return new RocketPropulsionSmokeOption(size, lingerTicks, range, reader.readFloat());
        }

        @Override
        public RocketPropulsionSmokeOption fromNetwork(ParticleType<RocketPropulsionSmokeOption> type, FriendlyByteBuf buffer) {
            return new RocketPropulsionSmokeOption(buffer.readFloat(), buffer.readInt(), buffer.readFloat(), buffer.readFloat());
        }
    };

    @Override
    public ParticleType<?> getType() {
        return AllParticleTypes.ROCKET_PROPULSION_SMOKE.get();
    }

    @Override
    public void writeToNetwork(FriendlyByteBuf buffer) {
        buffer.writeFloat(size);
        buffer.writeInt(lingerTicks);
        buffer.writeFloat(range);
        buffer.writeFloat(density);
    }

    @Override
    public String writeToString() {
        return String.format(Locale.ROOT, "%s %.3f %d %.3f %.3f",
                ForgeRegistries.PARTICLE_TYPES.getKey(getType()), size, lingerTicks, range, density);
    }

}
