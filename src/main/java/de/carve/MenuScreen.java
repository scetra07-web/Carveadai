package de.carve;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class MenuScreen extends Screen {
    private final long opened = System.currentTimeMillis();

    public MenuScreen() { super(Component.literal("Carve Visuals")); }

    private int columnWidth() { return Math.min(110, (width - 40) / 4); }
    private int left() { return (width - columnWidth() * 4 - 18) / 2; }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        super.extractRenderState(g, mx, my, delta);
        int w = columnWidth();
        int slide = (int) (30 * Math.pow(1 - Math.min(1, (System.currentTimeMillis() - opened) / 250.0), 3));
        g.fill(0, 0, width, height, 0x70000000);
        g.text(font, "CARVE VISUALS", width / 2 - font.width("CARVE VISUALS") / 2, 14 - slide, Settings.wave(0, 255), true);
        for (int c = 0; c < 4; c++) {
            int x = left() + c * (w + 6), y = 32 + slide;
            g.fill(x, y, x + w, y + 20, 0xF0101018);
            g.fill(x, y + 18, x + w, y + 20, Settings.wave(c, 255));
            g.text(font, Settings.CATEGORIES[c], x + 7, y + 6, 0xFFFFFFFF, true);
            y += 20;
            for (String name : Settings.MODULES[c]) {
                boolean on = Settings.on(name), hover = mx >= x && mx < x + w && my >= y && my < y + 17;
                g.fill(x, y, x + w, y + 17, hover ? 0xF0262636 : 0xE0181822);
                if (on) {
                    g.fill(x, y, x + w, y + 17, Settings.wave(c + y / 60.0, 55));
                    g.fill(x, y, x + 2, y + 17, Settings.wave(c + y / 60.0, 255));
                }
                g.text(font, name, x + 7, y + 5, on ? 0xFFFFFFFF : 0xFF8A8A9A, false);
                y += 17;
            }
        }
        int bx = width / 2 - 50, by = height - 30;
        g.fill(bx, by, bx + 100, by + 20, 0xF0101018);
        g.fill(bx, by + 18, bx + 100, by + 20, Settings.wave(1, 255));
        g.text(font, "Colors", width / 2 - font.width("Colors") / 2, by + 6, 0xFFFFFFFF, true);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        if (event.button() == 0) {
            if (my >= height - 30 && my < height - 10 && Math.abs(mx - width / 2.0) < 50) {
                minecraft.gui.setScreen(new ColorScreen());
                return true;
            }
            int w = columnWidth();
            for (int c = 0; c < 4; c++) {
                int x = left() + c * (w + 6), row = (int) Math.floor((my - 52) / 17);
                if (mx >= x && mx < x + w && my >= 52 && row < Settings.MODULES[c].length) {
                    Settings.toggle(Settings.MODULES[c][row]);
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
