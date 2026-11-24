package org.ywzj.vehicle.client.render.animation.util;

import net.minecraft.resources.Identifier;

@FunctionalInterface
public interface SoundResolver {
    void playSound(Identifier soundLocation, float volume, float pitch);
}
