package org.ywzj.vehicle.audio;

import com.google.common.collect.MapMaker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.network.NetworkEvent;
import org.ywzj.vehicle.network.message.ServerSoundEvent;

import java.util.Map;
import java.util.function.Supplier;

public class SoundManager {

    private static final Map<SoundKey, VehicleSound> SOUND_INSTANCE = new MapMaker().weakValues().makeMap();

    private record SoundKey(int entityId, ResourceLocation sound) {}

    public static void onServerMessageReceived(ServerSoundEvent message, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context context = ctxSupplier.get();
        context.enqueueWork(() -> handle(message));
        context.setPacketHandled(true);
    }

    @OnlyIn(Dist.CLIENT)
    public static void handle(ServerSoundEvent message) {
        ResourceLocation soundLocation = ResourceLocation.tryParse(message.soundName);
        if (soundLocation == null) {
            return;
        }
        SoundKey key = new SoundKey(message.entityId, soundLocation);
        VehicleSound previous = SOUND_INSTANCE.get(key);
        if (!message.on) {
            if (previous != null) {
                previous.stop();
            }
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer localPlayer = minecraft.player;
        if (localPlayer == null || (message.loop && localPlayer.level().getEntity(message.entityId) == null)) {
            return;
        }
        if (previous != null && previous.isLooping() && !previous.isStopped()) {
            if (message.loop && minecraft.getSoundManager().isActive(previous)) {
                return;
            }
            previous.stop();
        }
        SoundEvent event = SoundEvent.createVariableRangeEvent(soundLocation);
        VehicleSound instance = new VehicleSound(event,
                message.offset,
                message.volume,
                message.distance,
                message.pitch,
                message.loop,
                message.fadeTicks,
                message.fadeIn,
                message.fadeOut,
                message.entityId);
        instance.play();
        SOUND_INSTANCE.put(key, instance);
    }

    @OnlyIn(Dist.CLIENT)
    static void remove(int entityId, VehicleSound instance) {
        SOUND_INSTANCE.remove(new SoundKey(entityId, instance.getLocation()), instance);
    }

    @OnlyIn(Dist.CLIENT)
    public static void play(SoundEvent soundEvent) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(soundEvent, 1.0F, 1.0F));
    }

}
