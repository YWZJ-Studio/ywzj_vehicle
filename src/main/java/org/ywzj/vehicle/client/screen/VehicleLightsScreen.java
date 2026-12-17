package org.ywzj.vehicle.client.screen;

import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import com.sighs.apricityui.screen.ApricityScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.network.Channel;
import org.ywzj.vehicle.network.message.ClientVehicleAction;
import org.ywzj.vehicle.vehicle.part.LightUnit;
import org.ywzj.vehicle.vehicle.part.PartUnit;

import java.util.LinkedHashMap;
import java.util.Map;

public class VehicleLightsScreen extends ApricityScreen {

    private static final String TEMPLATE = "screens/vehicle_lights.html";
    private final AbstractVehicle vehicle;
    private final Map<LightUnit, Element> switches = new LinkedHashMap<>();
    private final Map<String, Element> groupButtons = new LinkedHashMap<>();
    private Document document;

    public VehicleLightsScreen(AbstractVehicle vehicle) {
        super(TEMPLATE);
        this.vehicle = vehicle;
        setPauseGame(false);
        setShowDefaultBackground(false);
    }

    @Override
    protected void init() {
        super.init();
        if (getLinkedDocument() == null || document == getLinkedDocument()) {
            return;
        }
        document = getLinkedDocument();
        Element groups = document.getElementById("light-groups");
        document.getElementById("close-button").addEventListener("click", event -> onClose());

        switches.clear();
        groupButtons.clear();
        Map<String, Element> rows = new LinkedHashMap<>();
        for (PartUnit<?> partUnit : vehicle.getPartUnits()) {
            if (!(partUnit instanceof LightUnit light) || !light.getData().isManuallyControlled()) {
                continue;
            }
            String group = light.getData().getGroup();
            Element row = rows.computeIfAbsent(group, key -> {
                Element entry = append(groups, "div", "light-row");
                String title = key.isEmpty() ? "screen.vehicle_lights.ungrouped" : key;
                append(entry, "span", "group-name").setTextContent(Component.translatable(title).getString());
                Element controls = append(entry, "div", "light-switches");
                Element toggle = append(entry, "button", "button toggle-group");
                toggle.setAttribute("type", "button");
                toggle.addEventListener("click", event -> toggleLights(light, true));
                groupButtons.put(key, toggle);
                return controls;
            });
            Element button = append(row, "div", "switch switch-icons");
            button.setAttribute("role", "switch");
            button.setAttribute("tabindex", "0");
            append(button, "span", "light-name").setTextContent(light.getName().getString());
            Element control = append(button, "span", "switch-control");
            append(control, "span", "switch-status");
            append(control, "span", "switch-button");
            button.addEventListener("click", event -> toggleLights(light, false));
            switches.put(light, button);
        }
        refreshSwitches();
    }

    private Element append(Element parent, String tag, String className) {
        Element element = document.createElement(tag);
        element.setClassName(className);
        return parent.appendChild(element);
    }

    private void toggleLights(LightUnit light, boolean group) {
        ClientVehicleAction action = new ClientVehicleAction();
        action.vehicleEntityId = vehicle.getId();
        if (group) {
            action.lightGroup = light.getData().getGroup();
        } else {
            action.togglePartUnitState = true;
            action.partUnitIndex = light.getIndex();
        }
        Channel.CHANNEL.sendToServer(action);
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    @Override
    public void tick() {
        super.tick();
        if (!vehicle.canControlLights(minecraft.player)) {
            onClose();
        } else if (document != null) {
            refreshSwitches();
        }
    }

    private void refreshSwitches() {
        switches.forEach((light, button) -> button.setAttribute("aria-checked", Boolean.toString(light.isOn())));
        groupButtons.forEach((group, button) -> {
            String key = vehicle.areAllLightsOn(group) ? "screen.vehicle_lights.all_off" : "screen.vehicle_lights.all_on";
            String label = Component.translatable(key).getString();
            if (!label.equals(button.getTextContent())) {
                button.setTextContent(label);
            }
        });
    }

}
