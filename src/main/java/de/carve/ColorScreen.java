package de.carve;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.awt.Color;

public class ColorScreen extends Screen {
    private static final int[] PRESETS = {0xFF5FA8, 0xFFFFFF, 0xFF4D6D, 0xFF99C8, 0xD9B3FF, 0xFF8A00, 0xFACC15, 0x4ADE80, 0xFF0000, 0x9A9A9A};
    private int slot;
    private final float[] hsb = new float[3];

    public ColorScreen() { super(Component.literal("Colors")); read(); }

    private void read() {
        int c = Settings.rgb(slot);
        Color.RGBtoHSB(c >> 16 & 255, c >> 8 & 255, c & 255, hsb);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        super.extractRenderState(g, mx, my, delta);
        int x = width / 2 - 100, y = height / 2 - 90;
        g.fill(0, 0, width, height, 0x70000000);
        CarveVisuals.panel(g, x - 10, y - 10, 220, 195, 0xF0121212, 0.2);
        for (int i = 0; i < 2; i++) {
            CarveVisuals.panel(g, x + i * 102, y, 98, 18, slot == i ? 0xFF303030 : 0xFF1B1B1B, i * 0.9);
            g.fill(x + i * 102 + 4, y + 4, x + i * 102 + 14, y + 14, 0xFF000000 | Settings.rgb(i));
            g.text(font, i == 0 ? "Primary" : "Secondary", x + i * 102 + 20, y + 5, 0xFFFFFFFF, false);
        }
        for (int i = 0; i < 50; i++) {
            for (int j = 0; j < 20; j++) {
                g.fill(x + i * 4, y + 26 + j * 4, x + i * 4 + 4, y + 30 + j * 4, Color.HSBtoRGB(hsb[0], i / 49f, 1 - j / 19f));
            }
            g.fill(x + i * 4, y + 112, x + i * 4 + 4, y + 124, Color.HSBtoRGB(i / 50f, 1, 1));
        }
        int px = x + (int) (hsb[1] * 198), py = y + 26 + (int) ((1 - hsb[2]) * 78);
        g.fill(px - 2, py - 2, px + 3, py + 3, 0xFF000000);
        g.fill(px - 1, py - 1, px + 2, py + 2, 0xFFFFFFFF);
        int hx = x + (int) (hsb[0] * 198);
        g.fill(hx, y + 110, hx + 2, y + 126, 0xFFFFFFFF);
        for (int i = 0; i < PRESETS.length; i++) g.fill(x + i * 20, y + 134, x + i * 20 + 18, y + 152, 0xFF000000 | PRESETS[i]);
        CarveVisuals.panel(g, x + 60, y + 160, 80, 16, 0xFF252525, 1.0);
        g.text(font, "Back", width / 2 - font.width("Back") / 2, y + 164, 0xFFFFFFFF, false);
    }

    private boolean pick(double mx, double my) {
        double x = mx - (width / 2 - 100), y = my - (height / 2 - 90);
        if (x < 0 || x >= 200) return false;
        if (y >= 26 && y < 106) {
            hsb[1] = (float) (x / 199);
            hsb[2] = (float) Math.max(0, 1 - (y - 26) / 79);
        } else if (y >= 110 && y < 126) hsb[0] = (float) (x / 200);
        else return false;
        Settings.setRgb(slot, Color.HSBtoRGB(hsb[0], Math.min(1, hsb[1]), hsb[2]));
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x() - (width / 2 - 100), y = event.y() - (height / 2 - 90);
        if (pick(event.x(), event.y())) return true;
        if (x >= 0 && x < 200 && y >= 0 && y < 18) { slot = x < 100 ? 0 : 1; read(); return true; }
        if (x >= 0 && x < 200 && y >= 134 && y < 152) { Settings.setRgb(slot, PRESETS[(int) (x / 20)]); read(); return true; }
        if (x >= 60 && x < 140 && y >= 160 && y < 176) { onClose(); return true; }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return pick(event.x(), event.y()) || super.mouseDragged(event, dx, dy);
    }

    @Override
    public void onClose() { Settings.save(); minecraft.gui.setScreen(new MenuScreen()); }

    @Override
    public boolean isPauseScreen() { return false; }
}
