package org.ywzj.vehicle.client.gui.custom;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sighs.apricityui.canvas.DOMMatrix;
import com.sighs.apricityui.element.Canvas;
import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.render.Base;
import com.sighs.apricityui.render.Rect;
import com.sighs.apricityui.spi.AuiServices;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

final class VehicleCanvas extends Canvas {

    final List<Label> labels = new ArrayList<>();

    record Label(String text, float x, float y, float height, int color, DOMMatrix transform) {}

    VehicleCanvas(Document document, String tagName) {
        super(document);
        this.tagName = tagName;
    }

    boolean hasTexture() {
        return textureLocation != null;
    }

    @Override
    protected void drawCanvas(PoseStack poseStack, Rect rect) {
        super.drawCanvas(poseStack, rect);
        if (labels.isEmpty()) {
            return;
        }
        Base.commitLocalDraws();
        var origin = rect.getContentPosition();
        poseStack.pushPose();
        try {
            poseStack.translate(origin.x, origin.y, 0);
            Base.offsetPaintDepth(poseStack, 0.25f);
            for (Label label : labels) {
                DOMMatrix t = label.transform;
                Matrix4f pose = new Matrix4f(poseStack.last().pose()).mul(new Matrix4f()
                        .m00((float) t.a).m01((float) t.b).m10((float) t.c).m11((float) t.d)
                        .m30((float) t.e).m31((float) t.f))
                        .translate(label.x, label.y, 0);
                VehicleReadout.drawCentered(pose, label.text, label.height, label.color);
            }
            Minecraft.getInstance().renderBuffers().bufferSource().endBatch();
        } finally {
            poseStack.popPose();
        }
    }

    @Override
    public void onDisconnectedFromDocument() {
        if (textureLocation != null) {
            AuiServices.render().releaseTexture(AuiServices.resources().textureLocation(textureLocation));
        }
        super.onDisconnectedFromDocument();
    }

}
