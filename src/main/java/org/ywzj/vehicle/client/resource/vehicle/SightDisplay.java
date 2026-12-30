package org.ywzj.vehicle.client.resource.vehicle;

import org.ywzj.vehicle.client.resource.vehicle.SightDisplayPojo.ReticleScale;

import java.util.HashSet;
import java.util.List;

public class SightDisplay extends BaseDisplay {

    private final List<ReticleScale> reticleScales;
    private VehicleUi ui;

    public SightDisplay(SightDisplayPojo pojo) {
        reticleScales = List.copyOf(pojo.reticleScales);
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

    public void setUi(List<VehicleUi> pages) {
        if (pages.size() != 1 || pages.get(0).target != VehicleUi.Target.SCREEN) {
            throw new IllegalArgumentException("Expected one screen UI for the sight");
        }
        ui = pages.get(0);
        if (!reticleScales.isEmpty() && ui.script == null) {
            throw new IllegalArgumentException("Adjustable sights require a UI script");
        }
    }

}
