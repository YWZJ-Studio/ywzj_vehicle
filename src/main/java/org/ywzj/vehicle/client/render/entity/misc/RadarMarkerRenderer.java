package org.ywzj.vehicle.client.render.entity.misc;

import com.github.mcmodderanchor.simplebedrockmodel.v2.client.renderer.GeometryBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import org.ywzj.vehicle.client.render.entity.ModelEntityRenderer;
import org.ywzj.vehicle.entity.misc.RadarMarkerEntity;

public class RadarMarkerRenderer extends ModelEntityRenderer<RadarMarkerEntity> {

    public RadarMarkerRenderer(EntityRendererProvider.Context pContext) {
        super(pContext);
    }

    @Override
    public boolean shouldRender(RadarMarkerEntity pLivingEntity, Frustum pCamera, double pCamX, double pCamY, double pCamZ, float partialTick) {
        return false;
    }

    @Override
    public void render(RadarMarkerEntity rope, float pEntityYaw, float pPartialTick, PoseStack pPoseStack, GeometryBufferSource bufferSource, int pPackedLight) {}

    @Override
    public Identifier getTextureLocation(RadarMarkerEntity pEntity) {
        return null;
    }

}
