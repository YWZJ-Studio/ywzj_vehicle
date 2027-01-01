package org.ywzj.vehicle.client.screen;

import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import com.sighs.apricityui.screen.ApricityContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import org.ywzj.vehicle.blockentity.GasStationBlockEntity;
import org.ywzj.vehicle.menu.GasStationMenu;

public class GasStationScreen extends ApricityContainerScreen<GasStationMenu> {

    private Element count;
    private Element slider;
    private Element distance;
    private int lastRadius;
    private int lastCount;

    public GasStationScreen(GasStationMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void init() {
        super.init();
        Document document = getLinkedDocument();
        if (document == null || slider == document.getElementById("radius")) {
            return;
        }
        document.getElementById("station-name").setTextContent(title.getString());
        document.getElementById("close-button").addEventListener("click", event -> onClose());
        count = document.getElementById("coal-count");
        distance = document.getElementById("distance");
        slider = document.getElementById("radius");
        slider.setAttribute("max", Integer.toString(GasStationBlockEntity.MAX_RADIUS));
        slider.addEventListener("input", event -> showDistance(sliderValue()));
        slider.addEventListener("change", event -> {
            int value = sliderValue();
            showDistance(value);
            if (minecraft != null && minecraft.gameMode != null && value != menu.getRadius()) {
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, value);
            }
        });
        lastCount = -1;
        lastRadius = -1;
        updateStation();
        document.applyViewport(true);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (slider != null) {
            updateStation();
        }
    }

    private void updateStation() {
        int coal = menu.getCoalCount();
        if (coal != lastCount) {
            lastCount = coal;
            count.setTextContent(Integer.toString(coal));
        }
        int radius = menu.getRadius();
        if (radius != lastRadius) {
            lastRadius = radius;
            slider.setValue(Integer.toString(radius));
            showDistance(radius);
        }
    }

    private int sliderValue() {
        return Mth.clamp(Math.round(Float.parseFloat(slider.getValue())), 1, GasStationBlockEntity.MAX_RADIUS);
    }

    private void showDistance(int value) {
        distance.setTextContent(Component.translatable("screen.gas_station.distance", value).getString());
    }

}
