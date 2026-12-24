package org.ywzj.vehicle.client.resource.vehicle;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.ywzj.vehicle.YwzjVehicle;

import java.util.Locale;

public record VehicleKeyHint(@Nullable KeyMapping mapping, InputConstants.Key defaultKey,
                             @Nullable ResourceLocation texture, Component description) {

    @Nullable
    static VehicleKeyHint resolve(@Nullable VehicleDisplayPojo.KeyHint hint) {
        if (hint == null || hint.key == null || hint.key.isBlank()
                || hint.description == null || hint.description.isBlank()) {
            return null;
        }
        String key = hint.key.trim();
        Component description = Component.translatable(hint.description);

        // 保留按键映射，改键后提示同步更新
        String name = key.startsWith("key.") ? key : "key.ywzj_vehicle." + key.toLowerCase(Locale.ROOT) + ".desc";
        for (KeyMapping mapping : Minecraft.getInstance().options.keyMappings) {
            if (mapping.getName().equals(name)) {
                return new VehicleKeyHint(mapping, mapping.getDefaultKey(), hint.texture, description);
            }
        }

        if (key.startsWith("key.keyboard.") || key.startsWith("key.mouse.")) {
            try {
                return new VehicleKeyHint(null, InputConstants.getKey(key), hint.texture, description);
            } catch (IllegalArgumentException ignored) {
                // 无效键位只跳过当前提示
            }
        }
        YwzjVehicle.LOGGER.warn("Unknown vehicle HUD key: {}", key);
        return null;
    }

    public InputConstants.Key key() {
        return mapping == null ? defaultKey : mapping.getKey();
    }

}
