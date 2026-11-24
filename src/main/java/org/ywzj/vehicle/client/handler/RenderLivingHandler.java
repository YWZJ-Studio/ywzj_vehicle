package org.ywzj.vehicle.client.handler;

import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextKey;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

@EventBusSubscriber(value = Dist.CLIENT)
public class RenderLivingHandler {

    public static final ContextKey<Boolean> HIDDEN_PASSENGER = new ContextKey<>(Identifier.fromNamespaceAndPath("ywzj_vehicle", "hidden_passenger"));

    @SubscribeEvent
    public static void onRenderLiving(RenderLivingEvent.Pre event) {
        if (Boolean.TRUE.equals(event.getRenderState().getRenderData(HIDDEN_PASSENGER))) {
            event.setCanceled(true);
        }
    }

}
