package org.ywzj.vehicle.client.screen;

import com.sighs.apricityui.element.AbstractText;
import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import com.sighs.apricityui.screen.ApricityScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/** 将 AUI 的文档焦点接入 26.3 的 SDL 文本输入生命周期。 */
public abstract class VehicleAuiScreen extends ApricityScreen {

    private final Set<Element> boundTextInputs = Collections.newSetFromMap(new IdentityHashMap<>());
    private Document boundDocument;

    protected VehicleAuiScreen(String template) {
        super(template);
    }

    @Override
    protected void init() {
        super.init();
        bindTextInputs();
        syncTextInput();
    }

    private void bindTextInputs() {
        Document document = getLinkedDocument();
        if (document != boundDocument) {
            boundTextInputs.clear();
            boundDocument = document;
        }
        if (document == null) return;
        for (Element element : document.getElements()) {
            if (element instanceof AbstractText && boundTextInputs.add(element)) {
                element.addEventListener("focus", event -> syncTextInput());
                // AUI 在派发 blur 后才更新 focusedElement，不能在这里读取旧焦点。
                element.addEventListener("blur", event -> stopTextInput());
            }
        }
    }

    private void syncTextInput() {
        Minecraft minecraft = Minecraft.getInstance();
        Document document = getLinkedDocument();
        Element focused = document == null || !document.isActive() ? null : document.getFocusedElement();
        if (minecraft.gui.screen() != this || !(focused instanceof AbstractText text) || !text.canEditText()) {
            stopTextInput();
            return;
        }

        var input = minecraft.textInputManager();
        Element.DOMRect bounds = focused.getBoundingClientRect();
        double scale = document.getViewport().renderScale();
        if (bounds.width > 0 && bounds.height > 0) {
            input.setTextInputArea((int) Math.floor(bounds.x * scale), (int) Math.floor(bounds.y * scale),
                    (int) Math.ceil((bounds.x + bounds.width) * scale), (int) Math.ceil((bounds.y + bounds.height) * scale));
        }
        input.startTextInput(this);
    }

    private void stopTextInput() {
        Minecraft.getInstance().textInputManager().stopTextInput(this);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // 资源重载、布局重建或脚本禁用输入框后，也要同步新的焦点与输入区域。
        syncTextInput();
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void removed() {
        stopTextInput();
        boundTextInputs.clear();
        boundDocument = null;
        super.removed();
    }
}
