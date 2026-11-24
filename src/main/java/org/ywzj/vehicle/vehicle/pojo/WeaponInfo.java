package org.ywzj.vehicle.vehicle.pojo;

import com.google.gson.annotations.SerializedName;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class WeaponInfo {

    /**
     * 武器id
     */
    @Nullable
    @SerializedName("id")
    public Identifier id;

    /**
     * 多弹种武器id列表，存在时优先于id，构造为VehicleMultiWeapons
     */
    @Nullable
    @SerializedName("ids")
    public List<Identifier> ids;

    /**
     * 子武器站的载具部件ID
     */
    @Nullable
    @SerializedName("part_unit_id")
    public String partUnitId;

    /**
     * 弹仓的载具部件ID
     */
    @Nullable
    @SerializedName("weapon_bay_unit_id")
    public String weaponBayUnitId;

    @SerializedName("secondary")
    public boolean secondary;

    @SerializedName("full_salvo")
    public boolean fullSalvo;

    @SerializedName("save_id")
    public String saveId;

    public WeaponInfo(@Nullable Identifier id, @Nullable List<Identifier> ids,
                      @Nullable String partUnitId, @Nullable String weaponBayUnitId,
                      boolean secondary, boolean fullSalvo, String saveId) {
        this.id = id;
        this.ids = ids;
        this.partUnitId = partUnitId;
        this.weaponBayUnitId = weaponBayUnitId;
        this.secondary = secondary;
        this.fullSalvo = fullSalvo;
        this.saveId = saveId;
    }

}
