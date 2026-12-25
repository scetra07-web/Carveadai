package de.carve;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public class CarveVisuals implements ClientModInitializer {
    private record Circle(Vec3 pos, long start, boolean landing) {}

    private final List<Circle> circles = new ArrayList<>();
    private final Deque<Vec3> trail = new ArrayDeque<>();
    private boolean wasOnGround = true;
    private LivingEntity target;
    private long targetUntil, hitAt;
    private final List<Long> clicks = new ArrayList<>();
    private boolean wasAttacking;

    @Override
    public void onInitializeClient() {
        Settings.load();
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("carvevisuals", "main"));
        KeyMapping open = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.carvevisuals.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, category));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (open.consumeClick()) mc.gui.setScreen(new MenuScreen());
            tick(mc);
        });

        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            Minecraft mc = Minecraft.getInstance();
            if (level.isClientSide() && player == mc.player && entity instanceof LivingEntity living) {
                target = living;
                targetUntil = System.currentTimeMillis() + 5000;
                hitAt = System.currentTimeMillis();
                if (Settings.on("Hit Particles")) {
                    burst(mc, living, ParticleTypes.END_ROD, 20);
                    burst(mc, living, ParticleTypes.CRIT, 20);
                }
                if (Settings.on("Hit Sound")) {
                    mc.level.playLocalSound(living.getX(), living.getY(), living.getZ(),
                            SoundEvents.ARROW_HIT_PLAYER, SoundSource.PLAYERS, 0.5f, 1.2f, false);
                }
            }
            return InteractionResult.PASS;
        });

        LevelRenderEvents.BEFORE_GIZMOS.register(context -> render(Minecraft.getInstance()));

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("carvevisuals", "hud"),
                (graphics, delta) -> hud(graphics));
    }

    private void tick(Minecraft mc) {
        if (mc.player == null) {
            circles.clear();
            trail.clear();
            target = null;
            return;
        }
        boolean onGround = mc.player.onGround();
        if (wasOnGround && !onGround && mc.player.getDeltaMovement().y > 0) {
            circles.add(new Circle(mc.player.position(), System.currentTimeMillis(), false));
        } else if (!wasOnGround && onGround) {
            circles.add(new Circle(mc.player.position(), System.currentTimeMillis(), true));
        }
        wasOnGround = onGround;
        trail.addFirst(mc.player.position());
        while (trail.size() > 30) trail.removeLast();
        if (target != null && !target.isAlive() && Settings.on("Kill Effect")) {
            burst(mc, target, ParticleTypes.TOTEM_OF_UNDYING, 60);
        }
        if (Settings.on("Ambient Sparkles") && Math.random() < 0.6) {
            mc.level.addParticle(ParticleTypes.END_ROD, mc.player.getX() + Math.random() * 16 - 8,
                    mc.player.getY() + Math.random() * 5, mc.player.getZ() + Math.random() * 16 - 8, 0, 0.01, 0);
        }
        if (target != null && (!target.isAlive() || System.currentTimeMillis() > targetUntil)) target = null;
    }

    private static void burst(Minecraft mc, LivingEntity e, SimpleParticleType type, int count) {
        for (int i = 0; i < count; i++) {
            mc.level.addParticle(type, e.getX(), e.getY() + e.getBbHeight() / 2, e.getZ(),
                    (Math.random() - 0.5) * 0.5, (Math.random() - 0.3) * 0.5, (Math.random() - 0.5) * 0.5);
        }
    }

    private static Vec3 ring(Vec3 center, double radius, int i, int parts) {
        double a = Math.PI * 2 * i / parts;
        return center.add(Math.cos(a) * radius, 0, Math.sin(a) * radius);
    }

    /** A line with a soft glow around it. */
    private static void glow(Vec3 a, Vec3 b, double offset, int alpha) {
        Gizmos.line(a, b, Settings.wave(offset, alpha / 6), 9.0f);
        Gizmos.line(a, b, Settings.wave(offset, alpha / 3), 5.0f);
        Gizmos.line(a, b, Settings.wave(offset, alpha), 2.0f);
    }

    private static void glowRing(Vec3 center, double radius, double offset, int alpha) {
        for (int i = 0; i < 48; i++) {
            glow(ring(center, radius, i, 48), ring(center, radius, i + 1, 48), offset + i * Math.PI / 24, alpha);
        }
    }

    private static void orb(Vec3 p, double offset, int alpha) {
        for (int i = 0; i < 3; i++) {
            double s = 0.03 + i * 0.015;
            glow(p.add(-s, 0, 0), p.add(s, 0, 0), offset, alpha / (i + 1));
            glow(p.add(0, -s, 0), p.add(0, s, 0), offset, alpha / (i + 1));
            glow(p.add(0, 0, -s), p.add(0, 0, s), offset, alpha / (i + 1));
        }
    }

    private void render(Minecraft mc) {
        if (mc.player == null) return;
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 pos = mc.player.getPosition(partial);
        long now = System.currentTimeMillis();
        double time = now / 1000.0;
        boolean visible = !mc.options.getCameraType().isFirstPerson() && !mc.player.isInvisible();
        double head = mc.player.isCrouching() ? 1.5 : 1.85;

        if (visible && Settings.on("China Hat")) {
            Vec3 base = pos.add(0, head, 0), tip = base.add(0, 0.32, 0);
            for (int i = 0; i < 48; i++) {
                Vec3 a = ring(base, 0.65, i, 48), b = ring(base, 0.65, i + 1, 48);
                int fill = Settings.wave(i * Math.PI / 24, 130);
                Gizmos.rect(tip, a, b, tip, GizmoStyle.fill(fill));
                Gizmos.rect(tip, b, a, tip, GizmoStyle.fill(fill));
                glow(a, b, i * Math.PI / 24, 255);
            }
        }
        if (visible && Settings.on("Halo")) {
            glowRing(pos.add(0, head + 0.5 + Math.sin(time * 2) * 0.04, 0), 0.3, 2, 255);
        }
        if (visible && Settings.on("Wings")) {
            double yaw = Math.toRadians(mc.player.getPreciseBodyRotation(partial));
            Vec3 back = new Vec3(Math.sin(yaw), 0, -Math.cos(yaw));
            Vec3 side = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
            Vec3 root = pos.add(back.scale(0.25)).add(0, head - 0.6, 0);
            double flap = 0.3 + Math.sin(time * 4) * 0.2;
            for (int dir = -1; dir <= 1; dir += 2) {
                Vec3 last = root;
                for (int i = 1; i <= 6; i++) {
                    Vec3 p = root.add(side.scale(dir * i * 0.17)).add(back.scale(i * 0.17 * flap))
                            .add(0, Math.sin(i / 6.0 * Math.PI) * 0.55, 0);
                    glow(last, p, i, 255);
                    glow(p, root.add(side.scale(dir * i * 0.1)).add(back.scale(i * 0.1 * flap)).add(0, -0.45, 0), i, 190);
                    last = p;
                }
            }
        }
        if (visible && Settings.on("Orbit Orbs")) {
            for (int i = 0; i < 4; i++) {
                double a = time * 2 + i * Math.PI / 2;
                orb(pos.add(Math.cos(a) * 0.9, 1 + Math.sin(a * 2) * 0.3, Math.sin(a) * 0.9), i, 255);
            }
        }
        if (Settings.on("Foot Aura")) glowRing(pos.add(0, 0.03, 0), 0.5 + Math.sin(time * 3) * 0.05, 1, 160);

        circles.removeIf(c -> now - c.start() > 900);
        for (Circle c : circles) {
            if (!Settings.on(c.landing() ? "Landing Ripple" : "Jump Circles")) continue;
            double t = Math.min(1, (now - c.start()) / 900.0), grow = 1 - Math.pow(1 - t, 3);
            int alpha = (int) (255 * (1 - t));
            Vec3 at = c.pos().add(0, 0.04, 0);
            glowRing(at, 0.3 + grow * (c.landing() ? 2.0 : 1.3), 0, alpha);
            glowRing(at, 0.15 + grow * (c.landing() ? 1.3 : 0.8), 3, alpha / 2);
        }

        if (Settings.on("Trail")) {
            Vec3 last = pos;
            int i = 0;
            for (Vec3 p : trail) {
                if (i > 0) {
                    int alpha = Math.max(0, 255 - i * 8);
                    for (double h = 0.2; h <= 1.0; h += 0.4) glow(last.add(0, h, 0), p.add(0, h, 0), i * 0.3, alpha);
                    last = p;
                }
                i++;
            }
        }

        // Line of sight only, so nothing shows through walls
        if (Settings.on("Target ESP") && target != null && mc.player.hasLineOfSight(target)) {
            Vec3 base = target.getPosition(partial);
            for (int k = 0; k < 3; k++) {
                for (int i = 0; i < 14; i++) {
                    double a = time * 4 - i * 0.12 + k * Math.PI * 2 / 3, b = a - 0.12;
                    double y = target.getBbHeight() * (Math.sin(time * 2 + k) + 1) / 2;
                    glow(base.add(Math.cos(a) * 0.7, y, Math.sin(a) * 0.7),
                            base.add(Math.cos(b) * 0.7, y, Math.sin(b) * 0.7), k * 2, 255 - i * 17);
                }
            }
        }
    }

    private void box(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xB0101018);
        g.fill(x, y, x + 2, y + h, Settings.wave(y / 40.0, 255));
    }

    private void label(GuiGraphicsExtractor g, String text, int x, int y) {
        Minecraft mc = Minecraft.getInstance();
        box(g, x, y, mc.font.width(text) + 12, 14);
        g.text(mc.font, text, x + 7, y + 3, 0xFFFFFFFF, true);
    }

    private void key(GuiGraphicsExtractor g, String name, int x, int y, int w, boolean down) {
        Minecraft mc = Minecraft.getInstance();
        g.fill(x, y, x + w, y + 18, down ? Settings.wave(x / 30.0, 220) : 0xB0101018);
        g.text(mc.font, name, x + (w - mc.font.width(name)) / 2, y + 5, 0xFFFFFFFF, true);
    }

    private void hud(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        long now = System.currentTimeMillis();
        boolean attacking = mc.options.keyAttack.isDown();
        if (attacking && !wasAttacking) clicks.add(now);
        wasAttacking = attacking;
        clicks.removeIf(t -> now - t > 1000);

        int y = 5;
        if (Settings.on("Watermark")) { label(g, "Carve Visuals | " + mc.getFps() + " FPS", 5, y); y += 17; }
        if (Settings.on("Coordinates")) {
            label(g, "XYZ " + mc.player.getBlockX() + " " + mc.player.getBlockY() + " " + mc.player.getBlockZ(), 5, y);
            y += 17;
        }
        if (Settings.on("Speed")) {
            Vec3 v = mc.player.getDeltaMovement();
            label(g, String.format("%.1f blocks/s", Math.hypot(v.x, v.z) * 20), 5, y);
            y += 17;
        }
        if (Settings.on("Direction")) {
            String[] names = {"South", "West", "North", "East"};
            label(g, "Facing " + names[Math.floorMod(Math.round(mc.player.getYRot() / 90), 4)], 5, y);
            y += 17;
        }
        if (Settings.on("Clock")) {
            label(g, java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")), 5, y);
            y += 17;
        }
        if (Settings.on("CPS")) label(g, clicks.size() + " CPS", 5, y);

        if (Settings.on("Keystrokes")) {
            int x = 5, k = g.guiHeight() - 90;
            key(g, "W", x + 20, k, 18, mc.options.keyUp.isDown());
            key(g, "A", x, k + 20, 18, mc.options.keyLeft.isDown());
            key(g, "S", x + 20, k + 20, 18, mc.options.keyDown.isDown());
            key(g, "D", x + 40, k + 20, 18, mc.options.keyRight.isDown());
            key(g, "SPACE", x, k + 40, 58, mc.options.keyJump.isDown());
        }
        if (Settings.on("Module List")) {
            int ly = 5;
            for (int c = 0; c < 3; c++) {
                for (String name : Settings.MODULES[c]) {
                    if (!Settings.on(name)) continue;
                    g.text(mc.font, name, g.guiWidth() - mc.font.width(name) - 5, ly, Settings.wave(ly / 30.0, 255), true);
                    ly += 10;
                }
            }
        }
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
        if (Settings.on("Crosshair") && mc.options.getCameraType().isFirstPerson()) {
            for (int i = 0; i < 32; i++) {
                int x = cx + (int) Math.round(Math.cos(i * Math.PI / 16) * 8);
                int py = cy + (int) Math.round(Math.sin(i * Math.PI / 16) * 8);
                g.fill(x, py, x + 1, py + 1, Settings.wave(i * Math.PI / 16, 255));
            }
        }
        if (Settings.on("Hit Marker") && now - hitAt < 250) {
            for (int i = 4; i < 9; i++) {
                for (int dx = -1; dx <= 1; dx += 2) {
                    for (int dy = -1; dy <= 1; dy += 2) g.fill(cx + dx * i, cy + dy * i, cx + dx * i + 1, cy + dy * i + 1, 0xFFFFFFFF);
                }
            }
        }
        if (Settings.on("Target HUD") && target != null) {
            int x = cx + 20, ty = cy + 20;
            float health = Math.max(0, Math.min(1, target.getHealth() / target.getMaxHealth()));
            box(g, x, ty, 130, 36);
            g.text(mc.font, target.getName().getString(), x + 8, ty + 5, 0xFFFFFFFF, true);
            g.text(mc.font, String.format("%.1f HP  %.1f m", target.getHealth(), mc.player.distanceTo(target)), x + 8, ty + 17, 0xFFCCCCCC, true);
            g.fill(x + 8, ty + 29, x + 122, ty + 33, 0xFF303040);
            for (int i = 0; i < (int) (114 * health); i++) g.fill(x + 8 + i, ty + 29, x + 9 + i, ty + 33, Settings.wave(i / 30.0, 255));
        }
    }
}
