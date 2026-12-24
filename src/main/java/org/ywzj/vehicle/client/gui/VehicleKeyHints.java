package org.ywzj.vehicle.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.client.resource.vehicle.VehicleKeyHint;
import org.ywzj.vehicle.util.VehicleHudText;

import java.util.ArrayList;
import java.util.List;

final class VehicleKeyHints {

    private static final ResourceLocation MOUSE = YwzjVehicle.modLocation("textures/ui/mouse_buttons.png");
    private static final int SIZE = 18;
    private static final float DESCRIPTION_SCALE = 0.9f;
    private static final int LABEL_GAP = 4;
    private static final int ITEM_GAP = 6;
    private static final int ROW_GAP = 3;
    private static final int BOTTOM_MARGIN = 26;

    private record Item(Component label, int button, int keyWidth, String description, int width, boolean down) {}

    private static final class Row {
        final List<Item> items = new ArrayList<>();
        int width;
    }

    static void render(GuiGraphics graphics, List<VehicleKeyHint> hints) {
        if (hints.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        try (VehicleHudLayout layout = VehicleHudLayout.begin(graphics)) {
            float width = layout.width();
            int maxWidth = (int) Math.min(360, Math.max(width * 0.28f, width - 560));
            float bottom = VehicleHudLayout.HEIGHT - BOTTOM_MARGIN;
            // 第三人称下避开快捷栏
            if (!mc.options.getCameraType().isFirstPerson()) {
                bottom = Math.min(bottom, VehicleHudLayout.HEIGHT * (1 - 64f / graphics.guiHeight()));
            }

            List<Row> rows = buildRows(mc.font, hints, maxWidth);
            int rowHeight = SIZE + LABEL_GAP + Math.round(mc.font.lineHeight * DESCRIPTION_SCALE) + ROW_GAP;
            int y = Math.round(bottom) - rows.size() * rowHeight;
            for (Row row : rows) {
                int x = Math.round((width - row.width) / 2);
                for (Item item : row.items) {
                    renderItem(graphics, mc.font, item, x, y);
                    x += item.width + ITEM_GAP;
                }
                y += rowHeight;
            }
        }
    }

    private static List<Row> buildRows(Font font, List<VehicleKeyHint> hints, int maxWidth) {
        List<Row> rows = new ArrayList<>();
        Row row = null;
        for (VehicleKeyHint hint : hints) {
            InputConstants.Key key = hint.key();
            if (key.equals(InputConstants.UNKNOWN)) {
                continue;
            }

            // 组合键保留完整键名
            boolean modified = hint.mapping() != null && hint.mapping().getKeyModifier() != KeyModifier.NONE;
            int button = !modified && key.getType() == InputConstants.Type.MOUSE ? key.getValue() : -1;
            boolean icon = button >= 0 && button <= GLFW.GLFW_MOUSE_BUTTON_MIDDLE;
            Component label = modified ? hint.mapping().getTranslatedKeyMessage() : getKeyLabel(key);
            int keyWidth = icon ? SIZE : Math.max(SIZE, font.width(label) + 6);
            String description = VehicleHudText.truncate(hint.description().getString(), (int) (maxWidth / DESCRIPTION_SCALE));
            int width = Math.max(keyWidth, (int) Math.ceil(font.width(description) * DESCRIPTION_SCALE));
            boolean down = hint.mapping() != null && hint.mapping().isDown();

            if (row == null || row.width + ITEM_GAP + width > maxWidth) {
                row = new Row();
                rows.add(row);
            } else {
                row.width += ITEM_GAP;
            }
            row.items.add(new Item(label, icon ? button : -1, keyWidth, description, width, down));
            row.width += width;
        }
        return rows;
    }

    private static Component getKeyLabel(InputConstants.Key key) {
        if (key.getType() != InputConstants.Type.KEYSYM) {
            return key.getDisplayName();
        }
        return switch (key.getValue()) {
            case GLFW.GLFW_KEY_UP -> Component.literal("↑");
            case GLFW.GLFW_KEY_DOWN -> Component.literal("↓");
            case GLFW.GLFW_KEY_LEFT -> Component.literal("←");
            case GLFW.GLFW_KEY_RIGHT -> Component.literal("→");
            case GLFW.GLFW_KEY_LEFT_SHIFT -> Component.literal("L Shift");
            case GLFW.GLFW_KEY_RIGHT_SHIFT -> Component.literal("R Shift");
            case GLFW.GLFW_KEY_LEFT_CONTROL -> Component.literal("L Ctrl");
            case GLFW.GLFW_KEY_RIGHT_CONTROL -> Component.literal("R Ctrl");
            case GLFW.GLFW_KEY_LEFT_ALT -> Component.literal("L Alt");
            case GLFW.GLFW_KEY_RIGHT_ALT -> Component.literal("R Alt");
            default -> key.getDisplayName();
        };
    }

    private static void renderItem(GuiGraphics graphics, Font font, Item item, int x, int y) {
        int centerX = x + item.width / 2;
        int keyX = centerX - item.keyWidth / 2;
        graphics.fill(keyX, y, keyX + item.keyWidth, y + SIZE, item.down ? 0xFF72ED98 : 0xFFA5ADB4);
        graphics.fill(keyX + 1, y + 1, keyX + item.keyWidth - 1, y + SIZE - 2, item.down ? 0xFF204632 : 0xFF1D2227);
        if (item.button >= 0) {
            RenderSystem.enableBlend();
            graphics.blit(MOUSE, keyX + 1, y + 1, item.button * 16, 0, 16, 16, 48, 16);
            RenderSystem.disableBlend();
        } else {
            int textX = centerX - font.width(item.label) / 2;
            int textY = y + (SIZE - font.lineHeight) / 2 + 1;
            graphics.drawString(font, item.label, textX, textY, 0xFFFFFFFF, false);
        }
        graphics.pose().pushPose();
        try {
            graphics.pose().translate(centerX, y + SIZE + LABEL_GAP, 0);
            graphics.pose().scale(DESCRIPTION_SCALE, DESCRIPTION_SCALE, 1);
            graphics.drawCenteredString(font, item.description, 0, 0, item.down ? 0xFFFFFFFF : 0xFFDCE0E3);
        } finally {
            graphics.pose().popPose();
        }
    }

}
