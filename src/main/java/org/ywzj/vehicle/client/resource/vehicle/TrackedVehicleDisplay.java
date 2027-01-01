package org.ywzj.vehicle.client.resource.vehicle;

import com.github.mcmodderanchor.simplebedrockmodel.v1.common.animation.BedrockAnimation;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakerOptions;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BakedModelInstance;
import net.minecraft.resources.ResourceLocation;
import org.ywzj.vehicle.client.render.animation.context.ClientTrackedVehicleContext;
import org.ywzj.vehicle.client.resource.ModelBakery;
import org.ywzj.vehicle.entity.vehicle.TrackedVehicle;

import javax.annotation.Nullable;

public class TrackedVehicleDisplay extends VehicleDisplay<TrackedVehicle, ClientTrackedVehicleContext> {

    private final TrackConfig trackConfig;
    private BakedModelInstance trackModel;
    private final ResourceLocation trackTexture;
    private BedrockAnimation leftTrackAnimation;
    private BedrockAnimation rightTrackAnimation;

    public TrackedVehicleDisplay(TrackedVehicleDisplayPojo pojo) {
        super(pojo);
        this.trackConfig = pojo.trackConfig;
        this.trackTexture = trackConfig == null ? null : trackConfig.texture;
    }

    @Override
    public Runnable prepareModels(ModelBakery bakery) {
        Runnable body = super.prepareModels(bakery);
        if (trackConfig == null) {
            return body;
        }
        var pendingTrackModel = bakery.bake(trackConfig.model, BakerOptions.defaults());
        return () -> {
            body.run();
            var baked = pendingTrackModel.join();
            trackModel = baked == null ? null : baked.createInstance();
            if (trackConfig.isValid()) {
                leftTrackAnimation = animations.get(trackConfig.leftTrack);
                rightTrackAnimation = animations.get(trackConfig.rightTrack);
            }
        };
    }

    @Override
    protected ClientTrackedVehicleContext createContext(TrackedVehicle entity) {
        return new ClientTrackedVehicleContext(entity);
    }

    @Nullable
    public TrackConfig getTrackConfig() {
        return trackConfig;
    }

    @Nullable
    public BakedModelInstance getTrackModel() {
        return trackModel;
    }

    @Nullable
    public ResourceLocation getTrackTexture() {
        return trackTexture;
    }

    @Nullable
    public BedrockAnimation getLeftTrackAnimation() {
        return leftTrackAnimation;
    }

    @Nullable
    public BedrockAnimation getRightTrackAnimation() {
        return rightTrackAnimation;
    }

    public boolean hasTrackConfig() {
        return trackConfig != null && trackConfig.isValid();
    }

}
