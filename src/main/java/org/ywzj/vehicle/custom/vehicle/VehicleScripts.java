package org.ywzj.vehicle.custom.vehicle;

import net.minecraft.resources.ResourceLocation;
import org.mozillaa.javascript.Context;
import org.mozillaa.javascript.Function;
import org.mozillaa.javascript.Scriptable;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.api.scripts.ScriptContextFactory;
import org.ywzj.vehicle.custom.ScriptManager;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.vehicle.context.VehicleContext;

import java.util.ArrayList;
import java.util.List;

public class VehicleScripts {

    private static final ScriptContextFactory CONTEXT_FACTORY = new ScriptContextFactory();
    private final BaseVehicleData<?> data;
    private final List<Entry> scripts = new ArrayList<>();

    private record Entry(ResourceLocation id, Scriptable scope, Function tick) {}

    public VehicleScripts(AbstractVehicle vehicle, BaseVehicleData<?> data, ScriptManager scriptManager) {
        this.data = data;
        VehicleContext<?> context = vehicle.createScriptContext();
        try (Context cx = CONTEXT_FACTORY.enterContext()) {
            for (ResourceLocation id : data.getScripts()) {
                var script = scriptManager.getScript(id, data.getScriptLibraries());
                if (script.isEmpty()) {
                    YwzjVehicle.LOGGER.warn("Script {} not found for vehicle {}", id, data.getVehicleId());
                    continue;
                }
                try {
                    Scriptable scope = CONTEXT_FACTORY.createScope(cx);
                    scope.put("context", scope, ScriptContextFactory.wrapContext(context, scope));
                    script.get().exec(cx, scope);
                    if (scope.get("tick", scope) instanceof Function tick) {
                        scripts.add(new Entry(id, scope, tick));
                    } else {
                        YwzjVehicle.LOGGER.warn("Missing tick function in script {} for vehicle {}", id, data.getVehicleId());
                    }
                } catch (RuntimeException e) {
                    YwzjVehicle.LOGGER.error("Failed to initialize script {} for vehicle {}", id, data.getVehicleId(), e);
                }
            }
        }
    }

    public BaseVehicleData<?> getData() {
        return data;
    }

    public void tick() {
        if (scripts.isEmpty()) {
            return;
        }
        try (Context cx = CONTEXT_FACTORY.enterContext()) {
            var iterator = scripts.iterator();
            while (iterator.hasNext()) {
                Entry script = iterator.next();
                try {
                    script.tick().call(cx, script.scope(), script.scope(), Context.emptyArgs);
                } catch (RuntimeException e) {
                    iterator.remove();
                    YwzjVehicle.LOGGER.error("Failed to tick script {} for vehicle {}", script.id(), data.getVehicleId(), e);
                }
            }
        }
    }

}
