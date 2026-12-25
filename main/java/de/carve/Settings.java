package de.carve;

import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class Settings {
    public static final String[] CATEGORIES = {"Player", "Combat", "World", "HUD"};
    public static final String[][] MODULES = {
            {"China Hat", "Halo", "Wings", "Orbit Orbs", "Trail", "Foot Aura"},
            {"Target ESP", "Target HUD", "Hit Particles", "Hit Sound", "Hit Marker", "Kill Effect"},
            {"Jump Circles", "Landing Ripple", "Ambient Sparkles"},
            {"Watermark", "Coordinates", "Speed", "Direction", "Clock", "Keystrokes", "CPS", "Crosshair", "Module List"}};

    private static final Properties DATA = new Properties();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("carvevisuals.properties");

    public static void load() {
        if (!Files.exists(FILE)) return;
        try (var in = Files.newInputStream(FILE)) { DATA.load(in); }
        catch (IOException e) { System.err.println("Carve Visuals: " + e.getMessage()); }
    }

    public static void save() {
        try (var out = Files.newOutputStream(FILE)) { DATA.store(out, "Carve Visuals"); }
        catch (IOException e) { System.err.println("Carve Visuals: " + e.getMessage()); }
    }

    public static boolean on(String key) { return Boolean.parseBoolean(DATA.getProperty(key, "true")); }

    public static void toggle(String key) { DATA.setProperty(key, String.valueOf(!on(key))); save(); }

    public static int rgb(int slot) {
        try { return Integer.parseInt(DATA.getProperty("color" + slot, slot == 0 ? "a855f7" : "22d3ee"), 16); }
        catch (NumberFormatException e) { return 0xA855F7; }
    }

    public static void setRgb(int slot, int rgb) { DATA.setProperty("color" + slot, Integer.toHexString(rgb & 0xFFFFFF)); }

    public static int color(int alpha) { return (alpha << 24) | rgb(0); }

    /** Animated blend between primary and secondary color. */
    public static int wave(double offset, int alpha) {
        double t = (Math.sin(System.currentTimeMillis() / 600.0 + offset) + 1) / 2;
        int a = rgb(0), b = rgb(1), out = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            int x = (a >> shift) & 255, y = (b >> shift) & 255;
            out |= (int) (x + (y - x) * t) << shift;
        }
        return (alpha << 24) | out;
    }
}
