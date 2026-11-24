package org.ywzj.vehicle.client.resource.vehicle;

import com.google.gson.annotations.SerializedName;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.Map;

/**
 * 基础载具效果配置实例
 */
public class BaseDisplayPojo {

    @SerializedName("display_group")
    public Identifier displayGroup;

    @SerializedName("model")
    public Identifier model;

    @SerializedName("texture")
    public Identifier texture;

    @SerializedName("slot_texture")
    public Identifier slotTexture;

    @SerializedName("animations")
    public Identifier animations;

    @SerializedName("animation_controller")
    public Identifier animationController;

    @SerializedName("special_bone_effects")
    public List<SpecialBoneEffect> specialBoneEffects;

    @SerializedName("sounds")
    public Map<String, Identifier> sounds;

    @SerializedName("description")
    public String description;

    @SerializedName("tab_name")
    public String tabName;

    @SerializedName("tab_index")
    public int tabIndex;

    @SerializedName("tab_icon")
    public Identifier tabIcon;

}
