package de.carve;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class MenuScreen extends Screen {
    public MenuScreen() { super(Component.literal("Carve Visuals")); }

    @Override
    protected void init() {
        int top = height / 2 - 80;
        for (int i = 0; i < Settings.ALL.length; i++) {
            String key = Settings.ALL[i];
            addRenderableWidget(Button.builder(label(key), b -> {
                Settings.toggle(key);
                b.setMessage(label(key));
            }).bounds(width / 2 - 155 + (i % 2) * 160, top + (i / 2) * 24, 150, 20).build());
        }
        addRenderableWidget(Button.builder(Component.literal("Farbe wechseln"), b -> Settings.nextColor())
                .bounds(width / 2 - 75, top + 130, 150, 20).build());
    }

    private static Component label(String key) {
        return Component.literal(key + ": " + (Settings.on(key) ? "§aAN" : "§cAUS"));
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
