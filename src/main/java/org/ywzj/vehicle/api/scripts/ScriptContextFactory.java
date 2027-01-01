package org.ywzj.vehicle.api.scripts;

import org.mozillaa.javascript.*;
import org.ywzj.vehicle.vehicle.context.VehicleContext;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class ScriptContextFactory extends ContextFactory {

    private static final ScriptContextFactory INSTANCE = new ScriptContextFactory();
    private final Scriptable globalScope;
    private final WrapFactory wrapFactory;
    private final ClassShutter classShutter;

    public ScriptContextFactory() {
        this(null, new ScriptClassShutter());
    }

    public ScriptContextFactory(WrapFactory wrapFactory, ClassShutter classShutter) {
        this.wrapFactory = wrapFactory;
        this.classShutter = classShutter;
        try (Context ctx = this.enterContext()) {
            Scriptable scope = ctx.initSafeStandardObjects();
            ScriptUtils.inject(scope);
            if (scope instanceof ScriptableObject so) {
                so.sealObject();
            }
            this.globalScope = scope;
        }
    }

    public static ScriptContextFactory get() {
        return INSTANCE;
    }

    public static Scriptable wrapContext(Object context, Scriptable scope) {
        // 仅开放当前工厂实际绑定的上下文和载具类型，不放行附属的整个包
        if (Context.getCurrentContext().getFactory() instanceof ScriptContextFactory factory
                && factory.classShutter instanceof ScriptClassShutter shutter) {
            shutter.contextClasses.add(context.getClass().getName());
            if (context instanceof VehicleContext<?> vehicleContext) {
                shutter.contextClasses.add(vehicleContext.getEntity().getClass().getName());
            }
        }
        return (Scriptable) Context.javaToJS(context, scope);
    }

    public Scriptable createScope(Context ctx) {
        Scriptable scope = ctx.newObject(globalScope);
        scope.setPrototype(globalScope);
        scope.setParentScope(null);
        return scope;
    }

    @Override
    public Context makeContext() {
        Context ctx = super.makeContext();
        ctx.setInterpretedMode(false);
        if (wrapFactory != null) {
            ctx.setWrapFactory(wrapFactory);
        }
        if (classShutter != null) {
            ctx.setClassShutter(classShutter);
        }
        return ctx;
    }

    private static class ScriptClassShutter implements ClassShutter {

        private final Set<String> contextClasses = ConcurrentHashMap.newKeySet();

        @Override
        public boolean visibleToScripts(String className) {
            return className.startsWith("org.ywzj.vehicle.")
                    || className.equals(VehicleContext[].class.getName())
                    || className.startsWith("com.sighs.apricityui.")
                    || className.equals("java.lang.String")
                    || contextClasses.contains(className);
        }

    }

}
