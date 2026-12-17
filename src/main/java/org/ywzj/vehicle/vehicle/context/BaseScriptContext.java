package org.ywzj.vehicle.vehicle.context;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 脚本参数随上下文实例保存，逻辑脚本与动画脚本各自维护状态。
 */
public class BaseScriptContext {

    private final Map<String, Object> parameters = new ConcurrentHashMap<>();
    // 逻辑脚本默认读取当前刻，动画脚本在每帧更新插值进度。
    protected float partialTick = 1f;

    public float getPartialTick() {
        return partialTick;
    }

    public void setPartialTick(float partialTick) {
        this.partialTick = partialTick;
    }

    public long currentTimeMillis() {
        return System.currentTimeMillis();
    }

    public void setParameter(String name, Object value) {
        parameters.put(name, value);
    }

    public void setFloat(String name, float value) {
        parameters.put(name, value);
    }

    public void setBool(String name, boolean value) {
        parameters.put(name, value);
    }

    public void setInt(String name, int value) {
        parameters.put(name, value);
    }

    public Object getParameter(String name) {
        return parameters.get(name);
    }

    public float getFloat(String name, float defaultValue) {
        Object value = parameters.get(name);
        if (value instanceof Number number) {
            return number.floatValue();
        }
        return defaultValue;
    }

    public boolean getBool(String name, boolean defaultValue) {
        Object value = parameters.get(name);
        if (value instanceof Boolean bool) {
            return bool;
        }
        return defaultValue;
    }

    public int getInt(String name, int defaultValue) {
        Object value = parameters.get(name);
        if (value instanceof Number number) {
            return number.intValue();
        }
        return defaultValue;
    }

}
