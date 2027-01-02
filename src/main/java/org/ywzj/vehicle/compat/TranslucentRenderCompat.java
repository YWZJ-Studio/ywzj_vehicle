package org.ywzj.vehicle.compat;

import net.irisshaders.iris.api.v0.IrisApi;
import net.minecraftforge.client.event.RenderLevelStageEvent.Stage;
import net.minecraftforge.fml.ModList;

public final class TranslucentRenderCompat {

    private static final boolean OCULUS = ModList.get().isLoaded("oculus");

    public static boolean isShaderPackInUse() {
        return OCULUS && IrisApi.getInstance().isShaderPackInUse();
    }

    public static Stage drawStage() {
        return isShaderPackInUse() ? Stage.AFTER_LEVEL : Stage.AFTER_PARTICLES;
    }

}
