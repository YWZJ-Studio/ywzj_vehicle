package org.ywzj.vehicle.client.render.animation.context;

import com.github.mcmodderanchor.simplebedrockmodel.v1.common.animation.BedrockAnimation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import org.mozillaa.javascript.Scriptable;
import org.ywzj.vehicle.api.scripts.ScriptContextFactory;
import org.ywzj.vehicle.client.render.animation.runner.AnimationRunnerHolder;
import org.ywzj.vehicle.client.render.animation.runner.LoopAnimationRunner;
import org.ywzj.vehicle.client.render.animation.runner.SwitchableRunner;
import org.ywzj.vehicle.vehicle.context.BaseScriptContext;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 基本动画上下文<br/>
 * 由于在状态机之间共享，如果实现ITickable会导致被重复调用，故需要在AnimationInstance中手动调用tick方法<br/>
 */
public abstract class BaseAnimationContext {

    // 动画播放管理器
    private final AnimationRunnerHolder animationRunnerHolder = new AnimationRunnerHolder(this::getAnimation);
    // 切换动画播放器
    private final Map<String, SwitchableRunner> switchableRunners = new ConcurrentHashMap<>();
    // 循环动画播放器
    private final Map<String, LoopAnimationRunner> loopRunners = new ConcurrentHashMap<>();
    // 可用动画
    private Map<String, BedrockAnimation> animations;
    protected final Set<String> events = new HashSet<>();
    protected RenderContext renderContext;

    public record RenderContext(PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {}

    @FunctionalInterface
    public interface RenderScope extends AutoCloseable {
        @Override
        void close();
    }

    public RenderScope pushRenderContext(RenderContext renderContext, float partialTick) {
        BaseScriptContext scriptContext = getScriptContext();
        RenderContext previousRenderContext = this.renderContext;
        float previousPartialTick = scriptContext.getPartialTick();
        scriptContext.setPartialTick(partialTick);
        this.renderContext = renderContext;
        return () -> {
            this.renderContext = previousRenderContext;
            scriptContext.setPartialTick(previousPartialTick);
        };
    }

    public abstract BaseScriptContext getScriptContext();

    public Scriptable toScriptObject(Scriptable scope) {
        // 载具字段和方法属于脚本上下文，动画方法通过原型提供。
        Scriptable context = ScriptContextFactory.wrapContext(getScriptContext(), scope);
        context.setPrototype(ScriptContextFactory.wrapContext(this, scope));
        return context;
    }

    public void tick() {
        animationRunnerHolder.tick();
        for (SwitchableRunner runner : switchableRunners.values()) {
            runner.tick(getScriptContext().getPartialTick());
        }
        for (LoopAnimationRunner runner : loopRunners.values()) {
            runner.tick();
        }
    }

    public void offerEvent(String event) {
        events.add(event);
    }

    public boolean hasEvent(String event) {
        return events.contains(event);
    }

    public void clearEvents() {
        events.clear();
    }

    public void setAnimations(Map<String, BedrockAnimation> animations) {
        this.animations = animations;
    }

    public SwitchableRunner getSwitchableRunner(String key) {
        return switchableRunners.get(key);
    }

    public void addSwitchableRunner(String key, SwitchableRunner runner) {
        switchableRunners.put(key, runner);
    }

    public void addLoopRunner(String key, LoopAnimationRunner loopAnimationRunner) {
        loopRunners.put(key, loopAnimationRunner);
    }

    public LoopAnimationRunner getLoopRunner(String key) {
        return loopRunners.get(key);
    }

    public AnimationRunnerHolder getAnimationRunners() {
        return animationRunnerHolder;
    }

    public BedrockAnimation getAnimation(String name) {
        return animations.get(name);
    }

    public Map<String, BedrockAnimation> getAnimations() {
        return animations;
    }

    /**
     * Get value from a data source for special bindings.
     * Override this method in subclasses to provide custom data sources.
     *
     * @param source The data source name
     * @param param Optional parameter for the data source
     * @return The value from the data source, or 0 if not supported
     */
    public float getBindingValue(String source, Float param) {
        return 0f;
    }

}
