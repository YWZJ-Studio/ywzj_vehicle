package org.ywzj.vehicle.api.scripts;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;
import org.ywzj.vehicle.particle.DustSmokeOption;
import org.ywzj.vehicle.particle.SmokeCloudOption;
import org.ywzj.vehicle.particle.TrackDustOption;

public enum ParticleUtil {

    INSTANCE;

    public record ParticleOptionsWrapper(ParticleOptions options) {}

    public ParticleOptionsWrapper buildParticleOptions(String particleName) {
        return buildParticleOptions(particleName, "");
    }

    /**
     * 按注册名和 /particle 的粒子参数构造，可在脚本初始化时保存并重复发送。
     * 例如 buildParticleOptions("minecraft:dust", "1 0.5 0 2")。未知粒子或参数错误时返回 null。
     */
    public ParticleOptionsWrapper buildParticleOptions(String particleName, String params) {
        ResourceLocation location = particleName == null ? null : ResourceLocation.tryParse(particleName);
        if (location == null || !ForgeRegistries.PARTICLE_TYPES.containsKey(location)) {
            return null;
        }
        var type = ForgeRegistries.PARTICLE_TYPES.getValue(location);
        if (type == null) {
            return null;
        }
        // 命令解析器从粒子名后的分隔空格开始读。
        StringReader reader = new StringReader(params == null || params.isBlank() ? "" : " " + params.strip());
        try {
            ParticleOptions options = readParticle(reader, type);
            return !reader.canRead() && isValid(options) ? new ParticleOptionsWrapper(options) : null;
        } catch (CommandSyntaxException | RuntimeException e) {
            // 第三方粒子也可能直接抛出运行时异常，避免因此停用整份载具脚本。
            return null;
        }
    }

    @SuppressWarnings("deprecation")
    private static <T extends ParticleOptions> T readParticle(StringReader reader, ParticleType<T> type) throws CommandSyntaxException {
        return type.getDeserializer().fromCommand(type, reader);
    }

    private static boolean isValid(ParticleOptions options) {
        if (options instanceof DustSmokeOption dust) {
            return Float.isFinite(dust.scale()) && dust.scale() > 0;
        }
        if (options instanceof TrackDustOption track) {
            return Float.isFinite(track.scale()) && track.scale() > 0 && Float.isFinite(track.gravity());
        }
        if (options instanceof SmokeCloudOption cloud) {
            return cloud.life() > 0 && Float.isFinite(cloud.gravity())
                    && Float.isFinite(cloud.size()) && cloud.size() >= 0
                    && Float.isFinite(cloud.endSize()) && cloud.endSize() >= 0
                    && cloud.alpha() >= 0 && cloud.alpha() <= 1
                    && cloud.endAlpha() >= 0 && cloud.endAlpha() <= 1;
        }
        return options != null;
    }

}
