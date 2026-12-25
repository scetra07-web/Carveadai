package de.carve;

import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class Settings {
    public static final String[] CATEGORIES = {"Player", "Combat", "World", "HUD"};
    public static final String[][] MODULES = {
            {"China Hat", "Halo", "Double Halo", "Wings", "Orbit Orbs", "Trail", "Foot Aura", "Sparkle Aura", "Bloom"},
            {"Target ESP", "Target HUD", "Hit Slash", "Hit Stars", "Hit Sound", "Hit Marker", "Kill Hearts"},
            {"Jump Circles", "Landing Ripple", "Snow Particles"},
            {"Top Bar", "Potions", "Inventory", "Info Bar", "Keystrokes", "CPS", "Clock", "Crosshair", "Module List"}};

    private static final java.util.Set<String> OFF_BY_DEFAULT = java.util.Set.of(
            "Halo", "Double Halo", "Wings", "Orbit Orbs", "Trail", "Foot Aura", "Sparkle Aura", "Target ESP",
            "Keystrokes", "CPS", "Clock", "Crosshair", "Module List");

    private static final Properties DATA = new Properties();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("snowvisuals.properties");

    public static void load() {
        if (!Files.exists(FILE)) return;
        try (var in = Files.newInputStream(FILE)) { DATA.load(in); }
        catch (IOException e) { System.err.println("Snow Visuals: " + e.getMessage()); }
    }

    public static void save() {
        try (var out = Files.newOutputStream(FILE)) { DATA.store(out, "Snow Visuals"); }
        catch (IOException e) { System.err.println("Snow Visuals: " + e.getMessage()); }
    }

    public static boolean on(String key) { return Boolean.parseBoolean(DATA.getProperty(key, String.valueOf(!OFF_BY_DEFAULT.contains(key)))); }

    public static void toggle(String key) { DATA.setProperty(key, String.valueOf(!on(key))); save(); }

    public static int rgb(int slot) {
        try { return Integer.parseInt(DATA.getProperty("color" + slot, slot == 0 ? "ff5fa8" : "ffffff"), 16); }
        catch (NumberFormatException e) { return 0xFF5FA8; }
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
