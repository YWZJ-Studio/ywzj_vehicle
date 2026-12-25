package org.ywzj.vehicle.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.client.render.util.Color;
import org.ywzj.vehicle.client.resource.vehicle.VehicleKeyHint;
import org.ywzj.vehicle.util.RenderHelper;
import org.ywzj.vehicle.util.VehicleHudText;

import java.util.ArrayList;
import java.util.List;

final class VehicleKeyHints {

    private static final ResourceLocation MOUSE = YwzjVehicle.modLocation("textures/ui/mouse_buttons.png");
    private static final int WHITE = 0xFFF2F2F2;
    private static final int KEY_PRESSED = 0xFF202020;
    private static final int KEY_WIDTH = 54;
    private static final int KEY_HEIGHT = 15;
    private static final int KEY_PADDING = 6;
    private static final int MOUSE_SIZE = 12;
    private static final int ICON_HEIGHT = KEY_WIDTH - KEY_HEIGHT;
    private static final int ICON_SIZE = ICON_HEIGHT - 8;
    private static final int ITEM_GAP = 16;
    private static final int ROW_GAP = 10;
    private static final int BOTTOM_MARGIN = 12;

    private record Item(String label, float keyScale, int button, ResourceLocation texture, String description,
                        float descriptionScale, int slotWidth, boolean down) {}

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
                bottom = Math.min(bottom, VehicleHudLayout.HEIGHT * (1 - 56f / graphics.guiHeight()));
            }

            float pixelScale = mc.getWindow().getHeight() / VehicleHudLayout.HEIGHT;
            float scale = Math.max(0.7f, 1 / pixelScale);
            graphics.pose().scale(scale, scale, 1);
            float stroke = 1 / (pixelScale * scale);
            List<Row> rows = buildRows(hints, (int) (maxWidth / scale), pixelScale * scale);
            int y = Math.round(bottom / scale) + ROW_GAP;
            for (Row row : rows) {
                y -= row.height() + ROW_GAP;
            }
            for (Row row : rows) {
                int x = Math.round((width / scale - row.width) / 2);
                for (Item item : row.items) {
                    renderItem(graphics, item, x + (item.slotWidth - KEY_WIDTH) / 2, y, row, stroke);
                    x += item.slotWidth + ITEM_GAP;
                }
                y += row.height() + ROW_GAP;
            }
        }
    }

    private static List<Row> buildRows(List<VehicleKeyHint> hints, int maxWidth, float pixelScale) {
        List<Row> rows = new ArrayList<>();
        Font font = Minecraft.getInstance().font;
        int available = KEY_WIDTH - KEY_PADDING * 2;
        // 像素字体按整倍绘制
        float textScale = Math.round(pixelScale) / pixelScale;
        Row row = null;
        for (VehicleKeyHint hint : hints) {
            InputConstants.Key key = hint.key();
            if (key.equals(InputConstants.UNKNOWN)) {
                continue;
            }

            // 组合键显示完整键名
            boolean modified = hint.mapping() != null && hint.mapping().getKeyModifier() != KeyModifier.NONE;
            int button = !modified && key.getType() == InputConstants.Type.MOUSE ? key.getValue() : -1;
            boolean mouse = button >= 0 && button <= GLFW.GLFW_MOUSE_BUTTON_MIDDLE;
            boolean down = hint.mapping() != null && hint.mapping().isDown();
            String name = modified ? hint.mapping().getTranslatedKeyMessage().getString() : getKeyLabel(key);
            String label = mouse ? "" : VehicleHudText.truncate(name, (int) (available * pixelScale));
            float keyScale = Math.min(textScale, (float) available / Math.max(1, font.width(label)));
            String description = hint.description().getString().replace('\n', ' ');
            // 避免小窗口下汉字缺笔
            float descriptionScale = pixelScale < 1.5f && description.codePoints().anyMatch(Character::isIdeographic)
                    ? 2 / pixelScale : textScale;
            description = VehicleHudText.truncate(description, (int) (maxWidth / descriptionScale));
            // 说明只影响排版间距，按键框保持等宽
            int width = Math.max(KEY_WIDTH, (int) Math.ceil(font.width(description) * descriptionScale));

            if (row == null || row.width + ITEM_GAP + width > maxWidth) {
                row = new Row();
                rows.add(row);
            } else {
                row.width += ITEM_GAP;
            }
            if (hint.texture() != null) {
                row.iconHeight = ICON_HEIGHT;
            }
            int descriptionHeight = (int) Math.ceil(font.lineHeight * descriptionScale) + 7;
            row.descriptionHeight = Math.max(row.descriptionHeight, descriptionHeight);
            row.items.add(new Item(label, keyScale, mouse ? button : -1, hint.texture(), description, descriptionScale, width, down));
            row.width += width;
        }
        return rows;
    }

    private static String getKeyLabel(InputConstants.Key key) {
        if (key.getType() != InputConstants.Type.KEYSYM) {
            return key.getDisplayName().getString();
        }
        return switch (key.getValue()) {
            case GLFW.GLFW_KEY_UP -> "↑";
            case GLFW.GLFW_KEY_DOWN -> "↓";
            case GLFW.GLFW_KEY_LEFT -> "←";
            case GLFW.GLFW_KEY_RIGHT -> "→";
            case GLFW.GLFW_KEY_LEFT_SHIFT -> "L Shift";
            case GLFW.GLFW_KEY_RIGHT_SHIFT -> "R Shift";
            case GLFW.GLFW_KEY_LEFT_CONTROL -> "L Ctrl";
            case GLFW.GLFW_KEY_RIGHT_CONTROL -> "R Ctrl";
            case GLFW.GLFW_KEY_LEFT_ALT -> "L Alt";
            case GLFW.GLFW_KEY_RIGHT_ALT -> "R Alt";
            default -> key.getDisplayName().getString();
        };
    }

    private static void renderKey(GuiGraphics graphics, Item item, int x, int y, float stroke) {
        Font font = Minecraft.getInstance().font;
        float centerX = x + KEY_WIDTH / 2f;
        // 先写入字形深度，让键位底色留出镂空部分
        graphics.flush();
        graphics.pose().pushPose();
        try {
            graphics.pose().translate(0, 0, 1);
            if (item.button >= 0) {
                RenderSystem.enableBlend();
                if (!item.down) {
                    graphics.setColor(0.18f, 0.18f, 0.18f, 0.8f);
                }
                try {
                    graphics.blit(MOUSE, (int) centerX - MOUSE_SIZE / 2, y + (KEY_HEIGHT - MOUSE_SIZE) / 2,
                            MOUSE_SIZE, MOUSE_SIZE, item.button * 16f, 0, 16, 16, 48, 16);
                } finally {
                    graphics.setColor(1, 1, 1, 1);
                    RenderSystem.disableBlend();
                }
            } else {
                graphics.pose().translate(centerX, y + KEY_HEIGHT / 2f, 0);
                graphics.pose().scale(item.keyScale, item.keyScale, 1);
                int color = item.down ? WHITE : 0x88000000;
                font.drawInBatch(item.label, -font.width(item.label) / 2f, -font.lineHeight / 2, color, false,
                        graphics.pose().last().pose(), graphics.bufferSource(), Font.DisplayMode.NORMAL, 0,
                        LightTexture.FULL_BRIGHT, font.isBidirectional());
                graphics.bufferSource().endBatch();
            }
        } finally {
            graphics.pose().popPose();
        }
        RenderHelper.fill(graphics, RenderType.gui(), x, y, x + KEY_WIDTH, y + KEY_HEIGHT, 0, WHITE);
        if (item.down) {
            RenderHelper.fill(graphics, RenderType.gui(), x + stroke, y + stroke,
                    x + KEY_WIDTH - stroke, y + KEY_HEIGHT - stroke, 0, KEY_PRESSED);
        }
        graphics.bufferSource().endBatch();
    }

    private static void renderItem(GuiGraphics graphics, Item item, int x, int y, Row row, float stroke) {
        int centerX = x + KEY_WIDTH / 2;
        int top = y + KEY_HEIGHT;
        int right = x + KEY_WIDTH;
        int bottom = top + row.iconHeight;
        renderKey(graphics, item, x, y, stroke);
        if (row.iconHeight > 0) {
            graphics.fill(x, top, right, bottom, Color.BG_HUD_PANEL);
            RenderHelper.fill(graphics, RenderType.gui(), x, top, x + stroke, bottom, 0, WHITE);
            RenderHelper.fill(graphics, RenderType.gui(), right - stroke, top, right, bottom, 0, WHITE);
            RenderHelper.fill(graphics, RenderType.gui(), x, bottom - stroke, right, bottom, 0, WHITE);
        }
        if (item.texture != null) {
            graphics.flush();
            RenderSystem.enableBlend();
            graphics.blit(item.texture, centerX - ICON_SIZE / 2, top + (ICON_HEIGHT - ICON_SIZE) / 2,
                    0, 0, ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE);
            RenderSystem.disableBlend();
        }
        graphics.pose().pushPose();
        try {
            graphics.pose().translate(centerX, bottom + row.descriptionHeight / 2f, 0);
            graphics.pose().scale(item.descriptionScale, item.descriptionScale, 1);
            VehicleHudText.drawCenteredString(graphics, item.description, 0, -Minecraft.getInstance().font.lineHeight / 2, WHITE);
        } finally {
            graphics.pose().popPose();
        }
    }

    private static final class Row {

        final List<Item> items = new ArrayList<>();
        int width;
        int iconHeight;
        int descriptionHeight;

        int height() {
            return KEY_HEIGHT + iconHeight + descriptionHeight;
        }

    }

}
