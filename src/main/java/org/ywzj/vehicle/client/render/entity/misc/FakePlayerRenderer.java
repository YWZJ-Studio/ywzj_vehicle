package org.ywzj.vehicle.client.render.entity.misc;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.ResolvableProfile;
import org.ywzj.vehicle.client.render.model.FakePlayerModel;
import org.ywzj.vehicle.entity.misc.FakePlayer;

public class FakePlayerRenderer extends HumanoidMobRenderer<FakePlayer, AvatarRenderState, FakePlayerModel> {

    public FakePlayerRenderer(EntityRendererProvider.Context context) {
        super(context, new FakePlayerModel(context.bakeLayer(ModelLayers.PLAYER)), 0.5f);
        this.addLayer(new HumanoidArmorLayer<>(this,
                ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.getModelSet(), HumanoidModel::new),
                context.getEquipmentRenderer()));
    }

    @Override
    public AvatarRenderState createRenderState() {
        return new AvatarRenderState();
    }

    @Override
    public void extractRenderState(FakePlayer entity, AvatarRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        GameProfile profile = new GameProfile(entity.getUUID(), entity.getName().getString());
        state.skin = Minecraft.getInstance().playerSkinRenderCache()
                .getOrDefault(ResolvableProfile.createResolved(profile)).playerSkin();
        state.scale *= 0.9375f;
    }

    @Override
    protected boolean shouldShowName(FakePlayer entity, double distance) {
        return true;
    }

    @Override
    public Identifier getTextureLocation(AvatarRenderState state) {
        return state.skin.body().texturePath();
    }

}
