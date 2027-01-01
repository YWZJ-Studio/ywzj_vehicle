package org.ywzj.vehicle.util;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import org.ywzj.vehicle.YwzjVehicle;

public final class SoundUtil {

    public static SoundEvent resolveSound(String soundId) {
        return resolveSound(soundId, null);
    }

    public static SoundEvent resolveSound(String soundId, SoundEvent defaultSound) {
        if (soundId == null) {
            return defaultSound;
        }
        if (soundId.isEmpty()) {
            return null;
        }
        ResourceLocation location = ResourceLocation.tryParse(soundId);
        if (location == null || location.getPath().isEmpty()) {
            if (defaultSound != null) {
                YwzjVehicle.LOGGER.warn("Invalid sound ID '{}', using '{}'", soundId, defaultSound.getLocation());
            }
            return defaultSound;
        }
        return SoundEvent.createVariableRangeEvent(location);
    }

}
