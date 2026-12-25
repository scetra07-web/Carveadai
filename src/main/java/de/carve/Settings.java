package de.carve;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class Settings {
    public static final String HAT = "China Hat", CIRCLES = "Jump Circles", TRAIL = "Trail",
            PARTICLES = "Hit Partikel", SOUND = "Hit Sound", RING = "Target Ring", TARGET_HUD = "Target HUD",
            INFO = "Info HUD", CROSSHAIR = "Ring Crosshair", BABY = "Baby Player";
    public static final String[] ALL = {HAT, CIRCLES, TRAIL, PARTICLES, SOUND, RING, TARGET_HUD, INFO, CROSSHAIR, BABY};
    public static final int[] COLORS = {0xA855F7, 0xFF4D6D, 0x22D3EE, 0x4ADE80, 0xFACC15, 0xFFFFFF};

    private static final Properties DATA = new Properties();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("carvevisuals.properties");

    public static void load() {
        if (!Files.exists(FILE)) return;
        try (var in = Files.newInputStream(FILE)) { DATA.load(in); }
        catch (IOException e) { System.err.println("Carve Visuals: " + e.getMessage()); }
    }

    private static void save() {
        try (var out = Files.newOutputStream(FILE)) { DATA.store(out, "Carve Visuals"); }
        catch (IOException e) { System.err.println("Carve Visuals: " + e.getMessage()); }
    }

    public static boolean on(String key) {
        return Boolean.parseBoolean(DATA.getProperty(key, key.equals(BABY) ? "false" : "true"));
    }

    public static void toggle(String key) { DATA.setProperty(key, String.valueOf(!on(key))); save(); }

    private static int colorIndex() {
        try { return Math.floorMod(Integer.parseInt(DATA.getProperty("color", "0")), COLORS.length); }
        catch (NumberFormatException e) { return 0; }
    }

    public static void nextColor() { DATA.setProperty("color", String.valueOf(colorIndex() + 1)); save(); }

    /** ARGB mit der gewählten Farbe. */
    public static int color(int alpha) { return (alpha << 24) | COLORS[colorIndex()]; }
}
