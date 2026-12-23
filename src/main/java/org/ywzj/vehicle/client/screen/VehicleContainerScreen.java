package org.ywzj.vehicle.client.screen;

import com.sighs.apricityui.element.AUISlot;
import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import com.sighs.apricityui.screen.ApricityContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;
import org.ywzj.vehicle.menu.VehicleContainerMenu;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class VehicleContainerScreen extends ApricityContainerScreen<VehicleContainerMenu> {

    private final List<CargoSlot> cargoSlots = new ArrayList<>();
    private Element viewport;
    private Element search;
    private Element count;
    private Element empty;
    private String query = "";

    public VehicleContainerScreen(VehicleContainerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void init() {
        super.init();
        Document document = getLinkedDocument();
        if (document == null || viewport == document.getElementById("cargo-viewport")) {
            return;
        }
        viewport = document.getElementById("cargo-viewport");
        search = document.getElementById("cargo-search");
        count = document.getElementById("cargo-count");
        empty = document.getElementById("cargo-empty");
        document.getElementById("vehicle-name").setTextContent(title.getString());
        document.getElementById("close-button").addEventListener("click", event -> onClose());
        search.setAttribute("placeholder", Component.translatable("screen.vehicle_container.search").getString());

        Element cargo = document.getElementById(VehicleContainerMenu.CARGO);
        int size = menu.getLayout().findContainer(VehicleContainerMenu.CARGO).capacity();
        int rows = Math.min(6, (size + 8) / 9);
        viewport.setInlineStyleProperty("height", (rows * 44 - 2) + "px");
        cargoSlots.clear();
        for (int i = 0; i < size; i++) {
            CargoSlot slot = new CargoSlot(document, i);
            cargoSlots.add(slot);
            cargo.appendChild(slot);
        }
        updateFilter();
        document.applyViewport(true);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (search != null) {
            Document document = getLinkedDocument();
            if (Math.abs(document.body.getBoundingClientRect().width - document.getViewport().layoutWidth()) > 1) {
                document.applyViewport(true);
            }
            updateFilter();
        }
    }

    private void updateFilter() {
        String text = search.getValue().strip().toLowerCase(Locale.ROOT);
        if (!text.equals(query)) {
            query = text;
            viewport.setScrollTop(0);
        }

        int used = 0;
        int visible = 0;
        for (int i = 0; i < cargoSlots.size(); i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            if (!stack.isEmpty()) {
                used++;
            }
            boolean show = query.isEmpty() || matches(stack);
            cargoSlots.get(i).setShown(show);
            if (show) {
                visible++;
            }
        }
        String label = query.isEmpty() ? used + " / " + cargoSlots.size()
                : Component.translatable("screen.vehicle_container.matches", visible).getString();
        if (!label.equals(count.getTextContent())) {
            count.setTextContent(label);
            empty.setClassName(visible == 0 ? "empty-state" : "empty-state hidden");
        }
    }

    private boolean matches(ItemStack stack) {
        return !stack.isEmpty() && (stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains(query)
                || BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().contains(query));
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (search != null && getLinkedDocument().getFocusedElement() == search && keyCode != GLFW.GLFW_KEY_ESCAPE) {
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private class CargoSlot extends AUISlot {
        private boolean shown = true;

        CargoSlot(Document document, int index) {
            super(document);
            setAttribute("slot-index", Integer.toString(index));
            appendChild(document.createElement("item"));
        }

        void setShown(boolean show) {
            if (shown != show) {
                shown = show;
                setClassName(show ? "" : "hidden");
            }
        }

        @Override
        public boolean containsSlotPoint(double x, double y) {
            if (!shown || !super.containsSlotPoint(x, y)) {
                return false;
            }
            Element.DOMRect bounds = viewport.getBoundingClientRect();
            return x >= bounds.x && x < bounds.x + bounds.width && y >= bounds.y && y < bounds.y + bounds.height;
        }
    }

}
