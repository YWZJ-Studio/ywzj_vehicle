package org.ywzj.vehicle.client.resource.vehicle;

import net.minecraft.server.packs.resources.ResourceManager;
import org.ywzj.vehicle.client.resource.vehicle.SightDisplayPojo.ReticleScale;
import org.ywzj.vehicle.client.resource.vehicle.VehicleUiPojo.Target;
import org.ywzj.vehicle.custom.ScriptManager;

import java.util.HashSet;
import java.util.List;

public class SightDisplay extends BaseDisplay {

    private final List<ReticleScale> reticleScales;
    private final List<VehicleUiPojo> uiDefinitions;
    private VehicleUi ui;

    public SightDisplay(SightDisplayPojo pojo) {
        this.uiDefinitions = pojo.ui;
        this.reticleScales = List.copyOf(pojo.reticleScales);
        var ids = new HashSet<String>();
        for (ReticleScale scale : reticleScales) {
            if (scale.id() == null || scale.id().isBlank() || !ids.add(scale.id()) || scale.maxStep() < 1) {
                throw new IllegalArgumentException("Invalid or duplicate reticle scale: " + scale);
            }
        }
    }

    public List<ReticleScale> getReticleScales() {
        return reticleScales;
    }

    public VehicleUi getUi() {
        return ui;
    }

    public void initializeUi(ResourceManager resources, ScriptManager scripts) {
        List<VehicleUi> pages = VehicleUi.load(uiDefinitions, displayId, resources, scripts);
        if (pages.size() != 1 || pages.get(0).target != Target.SCREEN) {
            throw new IllegalArgumentException("Expected one screen UI for the sight");
        }
        if (!reticleScales.isEmpty() && pages.get(0).script == null) {
            throw new IllegalArgumentException("Adjustable sights require a UI script");
        }
        ui = pages.get(0);
    }

}
