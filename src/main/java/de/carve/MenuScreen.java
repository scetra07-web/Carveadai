package de.carve;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class MenuScreen extends Screen {
    private static int category;
    private final long opened = System.currentTimeMillis();

    public MenuScreen() { super(Component.literal("Snow Visuals")); }

    private int w() { return Math.min(360, width - 16); }
    private int h() { return Math.min(186, height - 16); }
    private int left() { return (width - w()) / 2; }
    private int top() { return (height - h()) / 2; }
    private int cardWidth() { return (w() - 106) / 2; }
    private int cardX(int i) { return left() + 96 + (i % 2) * (cardWidth() + 4); }
    private int cardY(int i) { return top() + 30 + (i / 2) * 25; }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        super.extractRenderState(g, mx, my, delta);
        long now = System.currentTimeMillis();
        g.fill(0, 0, width, height, 0x60000000);
        // falling snow behind the window
        for (int i = 0; i < 70; i++) {
            int x = (int) ((i * 97 % 101) / 101.0 * width + Math.sin(now / 900.0 + i) * 6);
            int y = (int) ((now / (25.0 + i % 5 * 8) + i * 53) % height);
            int s = 1 + i % 3 / 2;
            g.fill(x, y, x + s, y + s, 0xA0FFFFFF);
        }
        int slide = (int) (18 * Math.pow(1 - Math.min(1, (now - opened) / 220.0), 3));
        int x = left(), y = top() + slide;
        CarveVisuals.round(g, x - 1, y - 1, w() + 2, h() + 2, 0x55FFFFFF);
        CarveVisuals.round(g, x, y, w(), h(), 0xF00B0D12);
        CarveVisuals.round(g, x + 4, y + 4, 86, h() - 8, 0xFF14171E);
        g.text(font, "Snow Visuals", x + 14, y + 13, Settings.wave(0, 255), false);
        for (int c = 0; c < Settings.CATEGORIES.length; c++) {
            int by = y + 32 + c * 20;
            boolean hover = inside(mx, my, x + 8, by, 78, 17);
            if (c == category || hover) {
                CarveVisuals.round(g, x + 8, by, 78, 17, c == category ? 0xBFFFFFFF : 0x442FFFFFFF);
                CarveVisuals.round(g, x + 9, by + 1, 76, 15, c == category ? 0xFF292D36 : 0xFF20232A);
            }
            if (c == category) g.fill(x + 10, by + 4, x + 12, by + 13, Settings.wave(0, 255));
            g.text(font, Settings.CATEGORIES[c], x + 17, by + 5, c == category ? 0xFFFFFFFF : 0xFF9A9A9A, false);
        }
        CarveVisuals.round(g, x + 8, y + h() - 25, 78, 17, 0xFF242424);
        g.fill(x + 15, y + h() - 20, x + 22, y + h() - 13, Settings.wave(0, 255));
        g.text(font, "Colors", x + 28, y + h() - 20, 0xFFFFFFFF, false);

        g.text(font, Settings.CATEGORIES[category], x + 96, y + 13, 0xFFFFFFFF, false);
        String[] modules = Settings.MODULES[category];
        for (int i = 0; i < modules.length; i++) {
            int cx = cardX(i), cy = cardY(i) + slide, cw = cardWidth();
            boolean on = Settings.on(modules[i]);
            boolean cardHover = inside(mx, my, cx, cy, cw, 22);
            CarveVisuals.round(g, cx, cy, cw, 22, cardHover ? 0x8FFFFFFF : 0x553A3F4A);
            CarveVisuals.round(g, cx + 1, cy + 1, cw - 2, 20, cardHover ? 0xFF252A33 : 0xFF171A21);
            g.text(font, font.plainSubstrByWidth(modules[i], cw - 34), cx + 7, cy + 7, on ? 0xFFFFFFFF : 0xFF8A8A8A, false);
            int sx = cx + cw - 24, sy = cy + 6;
            CarveVisuals.round(g, sx, sy, 18, 10, on ? Settings.wave(i * 0.4, 255) : 0xFF3A3A3A);
            CarveVisuals.round(g, on ? sx + 9 : sx + 1, sy + 1, 8, 8, on ? 0xFF121212 : 0xFFB0B0B0);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        if (event.button() == 0) {
            int x = left(), y = top();
            if (inside(mx, my, x + 8, y + h() - 25, 78, 17)) {
                minecraft.gui.setScreen(new ColorScreen());
                return true;
            }
            for (int c = 0; c < Settings.CATEGORIES.length; c++) {
                if (inside(mx, my, x + 8, y + 32 + c * 20, 78, 17)) {
                    category = c;
                    return true;
                }
            }
            for (int i = 0; i < Settings.MODULES[category].length; i++) {
                if (inside(mx, my, cardX(i), cardY(i), cardWidth(), 22)) {
                    Settings.toggle(Settings.MODULES[category][i]);
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
