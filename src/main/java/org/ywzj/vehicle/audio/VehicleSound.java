package org.ywzj.vehicle.audio;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;

@OnlyIn(Dist.CLIENT)
public class VehicleSound extends SimpleSoundInstance implements TickableSoundInstance {

    private final int fadeTicks;
    private final int entityId;
    private Entity entity;
    private final Vec3 offset;
    private final double scale;
    private final boolean fadeOut;
    private boolean isPlaying = true;
    private boolean fadingOut;
    private float baseVolume;
    private int fadeTick;

    public VehicleSound(SoundEvent event, Vec3 offset, float volume, float distance, float pitch, boolean loop, int fadeTicks, boolean fadeIn, boolean fadeOut, int entityId) {
        super(event, SoundSource.PLAYERS, volume, pitch, SoundInstance.createUnseededRandom(), 0, 0, 0);
        this.entityId = entityId;
        this.offset = offset;
        this.fadeTicks = Math.max(0, fadeTicks);
        this.fadeTick = fadeIn ? 0 : this.fadeTicks;
        this.fadeOut = fadeOut && this.fadeTicks > 0;
        this.baseVolume = volume;
        this.volume = fadeTick < this.fadeTicks ? Math.min(volume, 0.0001f) : volume;
        this.scale = 1 / distance;
        this.looping = loop;
        updateRelativePos();
    }

    public VehicleSound(SoundEvent event, float volume, float distance, float pitch, boolean loop, int fadeTicks, boolean fadeIn, boolean fadeOut, int entityId) {
        this(event, Vec3.ZERO, volume, distance, pitch, loop, fadeTicks, fadeIn, fadeOut, entityId);
    }

    public void play() {
        Minecraft.getInstance().execute(() -> Minecraft.getInstance().getSoundManager().play(this));
    }

    public void stop() {
        if (!isPlaying || fadingOut) {
            return;
        }
        SoundManager.remove(entityId, this);
        if (!fadeOut) {
            isPlaying = false;
            return;
        }
        fadingOut = true;
        baseVolume = volume;
        fadeTick = 0;
    }

    public void setVolume(float volume) {
        this.baseVolume = volume;
        this.volume = volume;
    }

    public void setPitch(float pitch) {
        this.pitch = pitch;
    }

    @Override
    public boolean isStopped() {
        return !isPlaying;
    }

    @Override
    public void tick() {
        updateRelativePos();
        if (!isPlaying || fadeTick >= fadeTicks) {
            return;
        }
        fadeTick++;
        if (fadingOut) {
            volume = baseVolume * (float) Math.pow(0.001, (double) fadeTick / fadeTicks);
            if (fadeTick == fadeTicks) {
                volume = 0;
                isPlaying = false;
            }
        } else {
            volume = baseVolume * (float) (Math.log1p(fadeTick) / Math.log1p(fadeTicks));
        }
    }

    private void updateRelativePos() {
        Entity cameraEntity = Minecraft.getInstance().cameraEntity;
        if (cameraEntity == null) {
            return;
        }
        if (entity == null) {
            entity = cameraEntity.level().getEntity(entityId);
            if (entity == null) {
                return;
            }
        }
        if (entity.isRemoved()) {
            stop();
            return;
        }
        Vec3 simulatedPos;
        Vec3 cameraPos = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Vec3 soundPos = entity.position().add(offset);
        if (entity instanceof AbstractVehicle vehicle) {
            soundPos = vehicle.relativeRotPos(soundPos, false);
        }
        simulatedPos = calRelativePos(soundPos, cameraPos, entity.equals(cameraEntity.getVehicle()));
        this.x = simulatedPos.x;
        this.y = simulatedPos.y;
        this.z = simulatedPos.z;
    }

    public Vec3 calRelativePos(Vec3 soundPos, Vec3 targetPos, boolean cameraEntityOnVehicle) {
        if (cameraEntityOnVehicle) {
            soundPos = targetPos.add(soundPos.subtract(targetPos).normalize().scale(1 / scale * 8));
        }
        return targetPos.add(soundPos.subtract(targetPos).scale(scale));
    }

}
