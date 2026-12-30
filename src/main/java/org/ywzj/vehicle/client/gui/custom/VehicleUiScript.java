package org.ywzj.vehicle.client.gui.custom;

import com.sighs.apricityui.canvas.CanvasRenderingContext2D;
import com.sighs.apricityui.element.Canvas;
import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.mozillaa.javascript.Context;
import org.mozillaa.javascript.Function;
import org.mozillaa.javascript.Script;
import org.mozillaa.javascript.Scriptable;
import org.ywzj.vehicle.api.scripts.ScriptContextFactory;
import org.ywzj.vehicle.api.scripts.math.ScriptVec3;
import org.ywzj.vehicle.client.render.animation.context.ClientVehicleContext;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.vehicle.context.VehicleContext;
import org.ywzj.vehicle.vehicle.control.SightControl;

/**
 * 载具面板调用 {@code render(context, ui)}，炮镜调用 {@code render(context, ui, sight)}
 */
public final class VehicleUiScript {

    private final Document document;
    private final VehicleContext<?> context;
    private final Scriptable scope;
    private final Function render;
    private final Object[] arguments;
    private double focalLength;
    private WorldProjection projection;
    double zeroingOffset;

    // eye 为视点在窗口局部坐标系中的位置，单位为 CSS 像素
    record WorldProjection(Vec3 camera, Quaternionf inverse, Vector3f eye) {

        ScriptVec3 project(ScriptVec3 position) {
            if (position == null || eye.z <= 0) {
                return null;
            }
            Vector3f direction = inverse.transform(new Vector3f((float) (position.x - camera.x),
                    (float) (position.y - camera.y), (float) (position.z - camera.z)));
            if (direction.z >= -1.0e-5f) {
                return null;
            }
            double scale = eye.z / -direction.z;
            return new ScriptVec3(eye.x + direction.x * scale, -eye.y - direction.y * scale, -direction.z);
        }

    }

    VehicleUiScript(AbstractVehicle vehicle, Document document, Script script, SightControl.Reticle reticle) {
        this.document = document;
        this.context = vehicle.createScriptContext();
        var clientContext = new ClientVehicleContext<>(vehicle, context);
        ScriptContextFactory factory = ScriptContextFactory.get();
        try (Context cx = factory.enterContext()) {
            scope = factory.createScope(cx);
            script.exec(cx, scope);
            if (!(scope.get("render", scope) instanceof Function function)) {
                throw new IllegalArgumentException("Missing render(context, ui)");
            }
            render = function;
            var vehicleContext = clientContext.toScriptObject(scope);
            var ui = Context.javaToJS(this, scope);
            arguments = reticle == null ? new Object[]{vehicleContext, ui}
                    : new Object[]{vehicleContext, ui, Context.javaToJS(reticle, scope)};
        }
    }

    boolean update(float partialTick, double focalLength, WorldProjection projection) {
        context.setPartialTick(partialTick);
        this.focalLength = focalLength;
        this.projection = projection;
        zeroingOffset = Double.NaN;
        for (Element element : document.getElements()) {
            if (element instanceof VehicleCanvas canvas) {
                canvas.labels.clear();
            }
        }
        try (Context cx = ScriptContextFactory.get().enterContext(); var ignored = Document.withContext(document)) {
            return !Boolean.FALSE.equals(render.call(cx, scope, scope, arguments));
        }
    }

    public Document getDocument() {
        return document;
    }

    public int getWidth() {
        return document.getViewport().layoutWidth();
    }

    public int getHeight() {
        return document.getViewport().layoutHeight();
    }

    /**
     * 相机偏航角（度）
     */
    public float getCameraYRot() {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getYRot();
    }

    /**
     * 当前投影焦距（CSS 像素）
     */
    public double getFocalLength() {
        return focalLength;
    }

    /**
     * 炮镜本帧实际显示的归零偏移，向下为正（CSS 像素）
     */
    public void setZeroingOffset(double offset) {
        zeroingOffset = offset;
    }

    /**
     * 将世界坐标投影到当前面板。以面板中心为原点，X 向右、Y 向下（CSS 像素），Z 为前向距离（格）
     * 非世界面板或目标在视点后方时返回 {@code null}
     */
    public ScriptVec3 projectWorld(ScriptVec3 position) {
        return projection == null ? null : projection.project(position);
    }

    /**
     * 沿用画布变换，在图形上方用原版字体居中绘字
     */
    public void drawMinecraftText(String id, String text, float x, float y, float height, int rgb) {
        if (!(element(id) instanceof VehicleCanvas canvas)) {
            throw new IllegalArgumentException("Expected vehicle-canvas: " + id);
        }
        canvas.labels.add(new VehicleCanvas.Label(text, x, y, height, 0xff000000 | rgb,
                canvas.getContext("2d").getTransform()));
    }

    public CanvasRenderingContext2D getContext2D(String id) {
        if (element(id) instanceof Canvas canvas) {
            return canvas.getContext("2d");
        }
        throw new IllegalArgumentException("Not a canvas: " + id);
    }

    public void setText(String id, String text) {
        Element element = element(id);
        if (!element.getTextContent().equals(text)) {
            element.setTextContent(text);
        }
    }

    public void setStyle(String id, String property, String value) {
        element(id).getStyle().setProperty(property, value);
    }

    private Element element(String id) {
        Element element = document.getElementById(id);
        if (element == null) {
            throw new IllegalArgumentException("Unknown UI element: " + id);
        }
        return element;
    }

}
