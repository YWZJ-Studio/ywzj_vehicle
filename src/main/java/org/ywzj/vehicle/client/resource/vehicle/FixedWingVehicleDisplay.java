package org.ywzj.vehicle.client.resource.vehicle;

import com.github.mcmodderanchor.simplebedrockmodel.v1.common.animation.BedrockAnimation;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BakedModelInstance;
import net.minecraft.resources.ResourceLocation;
import org.ywzj.vehicle.client.render.animation.context.ClientFixedWingVehicleContext;
import org.ywzj.vehicle.client.resource.ClientAssetsManager;
import org.ywzj.vehicle.client.resource.ModelBakery;
import org.ywzj.vehicle.entity.vehicle.FixedWingVehicle;

import java.util.HashMap;
import java.util.Map;

public class FixedWingVehicleDisplay extends VehicleDisplay<FixedWingVehicle, ClientFixedWingVehicleContext> {

    private final ResourceLocation afterburnerModelPath;
    private BakedModelInstance afterburnerModel;
    private final ResourceLocation afterburnerTexture;
    private final ResourceLocation afterburnerAnimationPath;
    private Map<String, BedrockAnimation> afterburnerAnimations = Map.of();

    public FixedWingVehicleDisplay(FixedWingVehicleDisplayPojo pojo) {
        super(pojo);
        this.afterburnerModelPath = pojo.afterburnerModel;
        this.afterburnerTexture = pojo.afterburnerTexture;
        this.afterburnerAnimationPath = pojo.afterburnerAnimations;
    }

    @Override
    public Runnable prepareModels(ModelBakery bakery) {
        Runnable body = super.prepareModels(bakery);
        var pendingAfterburnerModel = bakery.bake(afterburnerModelPath, ModelBakery.PRESERVE_ALL_BONES);
        return () -> {
            body.run();
            var baked = pendingAfterburnerModel.join();
            if (baked == null) {
                return;
            }
            afterburnerModel = baked.createInstance();
            for (var bone : afterburnerModel.getBoneIndexes()) {
                bone.illuminated = true;
            }
            ClientAssetsManager.INSTANCE.getAnimation(afterburnerAnimationPath).ifPresent(animation -> {
                var map = new HashMap<String, BedrockAnimation>();
                for (var clip : BedrockAnimation.createAnimation(animation, baked)) {
                    map.put(clip.getName(), clip);
                }
                afterburnerAnimations = map;
            });
        };
    }

    @Override
    protected ClientFixedWingVehicleContext createContext(FixedWingVehicle entity) {
        return new ClientFixedWingVehicleContext(entity);
    }

    public BakedModelInstance getAfterburnerModel() {
        return afterburnerModel;
    }

    public ResourceLocation getAfterburnerTexture() {
        return afterburnerTexture;
    }

    public Map<String, BedrockAnimation> getAfterburnerAnimations() {
        return afterburnerAnimations;
    }

}
