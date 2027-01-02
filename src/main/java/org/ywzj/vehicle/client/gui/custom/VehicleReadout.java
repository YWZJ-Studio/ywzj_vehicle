package org.ywzj.vehicle.client.gui.custom;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import com.sighs.apricityui.layout.Box;
import com.sighs.apricityui.render.Base;
import com.sighs.apricityui.render.Drawer;
import com.sighs.apricityui.render.Rect;
import com.sighs.apricityui.style.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Matrix4f;

final class VehicleReadout extends Element {

    VehicleReadout(Document document, String tagName) {
        super(document, tagName);
    }

    @Override
    public String getDefaultValue() {
        return hasAttribute("value") ? super.getDefaultValue() : getTextContent().strip();
    }

    @Override
    public void setValue(String value) {
        if (!getValue().equals(value)) {
            this.value = value;
            document.markDirty(this, Drawer.REPAINT);
        }
    }

    @Override
    public void drawPhase(PoseStack poseStack, Base.RenderPhase phase) {
        if (phase == Base.RenderPhase.BODY) {
            drawBackgroundOnly(poseStack);
            drawContentOnly(poseStack);
        } else {
            super.drawPhase(poseStack, phase);
        }
    }

    @Override
    public void drawContentOnly(PoseStack poseStack) {
        String value = getValue();
        if (value.isEmpty()) {
            return;
        }
        var origin = Rect.of(this).getContentPosition();
        var size = Box.of(this).innerSize();
        Text style = Text.of(this);
        Matrix4f pose = new Matrix4f(poseStack.last().pose()).translate(
                (float) (origin.x + size.width() / 2), (float) (origin.y + size.height() / 2), 0);
        Base.commitLocalDraws();
        drawCentered(pose, value, (float) style.fontSize, style.color.getValue());
    }

    static void drawCentered(Matrix4f pose, String value, float height, int color) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        float scale = height / font.lineHeight;
        Font.DisplayMode mode = Base.isDepthTestEnabled() ? Font.DisplayMode.NORMAL : Font.DisplayMode.SEE_THROUGH;
        font.drawInBatch(value, -font.width(value) / 2f, -font.lineHeight / 2f,
                color, false, pose.scale(scale, scale, 1), mc.renderBuffers().bufferSource(), mode, 0, LightTexture.FULL_BRIGHT);
    }

}
