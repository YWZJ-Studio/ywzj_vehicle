package org.ywzj.vehicle.client.shader;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.all.AllConfigs;
import org.ywzj.vehicle.client.render.util.PostPassesGetter;
import org.ywzj.vehicle.vehicle.LocalVehiclePlayer;

@Mod.EventBusSubscriber(value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class OverloadHandler implements ResourceManagerReloadListener {

    public static final ResourceLocation CRT_EFFECT_PATH = YwzjVehicle.resourceLocation("ywzj_vehicle:shaders/post/overload.json");
    private static PostChain postChain;
    private static int lastWidth = 0;
    private static int lastHeight = 0;
    private static boolean active = false;

    public static void setActive(boolean active) {
        if (OverloadHandler.active != active) {
            OverloadHandler.active = active;
            if (!active) {
                cleanup();
            }
        }
    }

    private static void cleanup() {
        if (postChain != null) {
            postChain.close();
            postChain = null;
        }
    }

    @Override
    public void onResourceManagerReload(ResourceManager resourceManager) {
        cleanup();
    }

    private static boolean ensureChain(Minecraft mc) {
        if (postChain == null) {
            try {
                postChain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), mc.getMainRenderTarget(), CRT_EFFECT_PATH);
                postChain.resize(mc.getWindow().getWidth(), mc.getWindow().getHeight());
                lastWidth = mc.getWindow().getWidth();
                lastHeight = mc.getWindow().getHeight();
            } catch (Exception e) {
                e.printStackTrace();
                active = false;
                return false;
            }
        }
        if (lastWidth != mc.getWindow().getWidth() || lastHeight != mc.getWindow().getHeight()) {
            lastWidth = mc.getWindow().getWidth();
            lastHeight = mc.getWindow().getHeight();
            postChain.resize(lastWidth, lastHeight);
        }
        return true;
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (!active || event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            return;
        }
        float stamina = LocalVehiclePlayer.instance.stamina;
        float capacity = AllConfigs.common.overloadCapacityMultiplier.get().floatValue();
        float positiveStart = 100 - 30 * capacity;
        float negativeStart = 100 + 10 * capacity;
        int type;
        float progress;
        if (stamina < positiveStart) {
            type = 2;
            progress = (positiveStart - stamina) / (70 * capacity);
        } else if (stamina > negativeStart) {
            type = 1;
            progress = (stamina - negativeStart) / (50 * capacity);
        } else {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (!ensureChain(mc) || !(postChain instanceof PostPassesGetter getter)) {
            return;
        }
        for (PostPass pass : getter.getPasses()) {
            pass.getEffect().safeGetUniform("Progress").set(progress);
            pass.getEffect().safeGetUniform("Type").set(type);
        }
        try {
            postChain.process(event.getPartialTick());
        } finally {
            mc.getMainRenderTarget().bindWrite(true);
        }
    }

    public static boolean isActive() {
        return active;
    }

}
