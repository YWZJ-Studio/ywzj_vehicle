package org.ywzj.vehicle.client.resource.animation;

import com.google.gson.annotations.SerializedName;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.mozillaa.javascript.Script;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.custom.ScriptManager;

import java.util.List;
import java.util.Map;

/**
 * 动画控制器定义
 */
public class AnimationControllerDefinition {

    /**
     * Controller name
     */
    @SerializedName("name")
    private String name;

    /**
     * Controller description
     */
    @SerializedName("description")
    private String description;

    /**
     * External script file shared by all state machines in this controller
     */
    @SerializedName("script")
    private ResourceLocation script;

    @SerializedName("script_libraries")
    private List<ResourceLocation> scriptLibraries = List.of();

    /**
     * Parameter definitions (typed parameters)
     */
    @SerializedName("parameters")
    private Map<String, ParameterDefinition> parameters;

    /**
     * State machine definitions (pose sources)
     */
    @SerializedName("state_machines")
    private Map<String, StateMachineDefinition> stateMachines;

    @SerializedName("switchable_animations")
    private Map<String, SwitchableAnimationDefinition> switchableAnimations;

    @SerializedName("loop_animations")
    private Map<String, LoopAnimationDefinition> loopAnimations;

    @Nullable
    @SerializedName("event_animations")
    public Map<String, List<String>> eventAnimations;

    /**
     * Pose graph definition (blending logic)
     */
    @SerializedName("graph")
    private PoseNodeDefinition graph;

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public ResourceLocation getScript() {
        return script;
    }

    @Nullable
    public Script resolveScript(ScriptManager manager) {
        if (script == null) {
            return null;
        }
        return manager.getScript(script, scriptLibraries).orElseGet(() -> {
            YwzjVehicle.LOGGER.warn("Script not found: {}", script);
            return null;
        });
    }

    public Map<String, ParameterDefinition> getParameters() {
        return parameters;
    }

    public Map<String, StateMachineDefinition> getStateMachines() {
        return stateMachines;
    }

    public Map<String, SwitchableAnimationDefinition> getSwitchableAnimations() {
        return switchableAnimations;
    }

    public Map<String, LoopAnimationDefinition> getLoopAnimations() {
        return loopAnimations;
    }

    @Nullable
    public Map<String, List<String>> getEventAnimations() {
        return eventAnimations;
    }

    public PoseNodeDefinition getGraph() {
        return graph;
    }

}
