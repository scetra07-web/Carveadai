package de.snow;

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
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.decoration.ArmorStand;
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

public class SnowVisuals implements ClientModInitializer {
    private record Circle(Vec3 pos, long start, boolean landing) {}

    /** kind: 0 = star, 1 = broken heart */
    private record Bit(Vec3 pos, Vec3 velocity, long start, long life, int kind) {}
    private record Slash(LivingEntity entity, long start, double tilt) {}
    private static final class Flake {
        Vec3 pos;
        final long start = System.currentTimeMillis();
        final double phase = Math.random() * 6.28;
        Flake(Vec3 pos) { this.pos = pos; }
    }

    private record Firefly(Vec3 base, long start, long life, double seed) {
        Vec3 at(double t) {
            return base.add(Math.sin(t * 0.9 + seed) * 1.6 + Math.sin(t * 2.1 + seed * 3) * 0.4,
                    Math.sin(t * 1.3 + seed * 2) * 0.7,
                    Math.cos(t * 0.7 + seed * 5) * 1.6 + Math.cos(t * 1.9 + seed) * 0.4);
        }
    }

    private final List<Firefly> fireflies = new ArrayList<>();
    private LivingEntity lookedAt;
    private final List<Bit> bits = new ArrayList<>();
    private final List<Slash> slashes = new ArrayList<>();
    private final List<Flake> flakes = new ArrayList<>();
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
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("snowvisuals", "main"));
        KeyMapping open = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.snowvisuals.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, category));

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
                if (Settings.on("Hit Slash")) slashes.add(new Slash(living, hitAt, Math.random() * Math.PI));
                if (Settings.on("Hit Stars")) scatter(living, 0, 12);
                if (Settings.on("Hit Sound")) {
                    mc.level.playLocalSound(living.getX(), living.getY(), living.getZ(),
                            SoundEvents.ARROW_HIT_PLAYER, SoundSource.PLAYERS, 0.5f, 1.2f, false);
                }
            }
            return InteractionResult.PASS;
        });

        LevelRenderEvents.BEFORE_GIZMOS.register(context -> render(Minecraft.getInstance()));

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("snowvisuals", "hud"),
                (graphics, delta) -> hud(graphics));
    }

    private void tick(Minecraft mc) {
        if (mc.player == null) {
            circles.clear();
            trail.clear();
            bits.clear();
            slashes.clear();
            flakes.clear();
            fireflies.clear();
            lookedAt = null;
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
        if (target != null && !target.isAlive() && Settings.on("Kill Hearts")) scatter(target, 1, 24);
        if (!Settings.on("Snow Particles")) flakes.clear();
        else if (flakes.size() < 70) {
            flakes.add(new Flake(mc.player.position().add(Math.random() * 20 - 10, Math.random() * 6, Math.random() * 20 - 10)));
        }
        for (Flake f : flakes) f.pos = f.pos.add(Math.sin(f.phase + f.start) * 0.004, -0.008, Math.cos(f.phase) * 0.004);
        flakes.removeIf(f -> System.currentTimeMillis() - f.start > 6000);
        if (target != null && (!target.isAlive() || System.currentTimeMillis() > targetUntil)) target = null;
    }

    private void scatter(LivingEntity e, int kind, int count) {
        Vec3 center = e.position().add(0, e.getBbHeight() / 2, 0);
        for (int i = 0; i < count; i++) {
            Vec3 velocity = new Vec3(Math.random() - 0.5, Math.random() - 0.2, Math.random() - 0.5).scale(2.4);
            bits.add(new Bit(center, velocity, System.currentTimeMillis(), 700 + (long) (Math.random() * 600), kind));
        }
    }

    private static int tint(int rgb, int alpha) { return (alpha << 24) | (rgb & 0xFFFFFF); }

    private static Vec3 point(Vec3 c, Vec3 right, Vec3 up, double x, double y) {
        return c.add(right.scale(x)).add(up.scale(y));
    }

    private static void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {
        Gizmos.rect(a, b, c, d, GizmoStyle.fill(color));
        Gizmos.rect(d, c, b, a, GizmoStyle.fill(color));
    }

    private static void star(Vec3 c, Vec3 right, Vec3 up, double size, int color) {
        for (int i = 0; i < 5; i++) {
            double a = Math.PI / 2 + i * Math.PI * 2 / 5, s = Math.PI / 5;
            quad(c, point(c, right, up, Math.cos(a - s) * size * 0.45, Math.sin(a - s) * size * 0.45),
                    point(c, right, up, Math.cos(a) * size, Math.sin(a) * size),
                    point(c, right, up, Math.cos(a + s) * size * 0.45, Math.sin(a + s) * size * 0.45), color);
        }
    }

    /** Two heart halves with a zigzag crack between them. */
    private static void brokenHeart(Vec3 c, Vec3 right, Vec3 up, double s, int color) {
        double[][] half = {{0.08, 0.45}, {0.45, 0.85}, {0.95, 0.6}, {0.95, 0.1}, {0.08, -0.85}, {0.25, -0.3}, {-0.05, 0.05}};
        for (int dir = -1; dir <= 1; dir += 2) {
            Vec3 middle = point(c, right, up, dir * 0.45 * s, 0.2 * s);
            for (int i = 0; i < half.length; i++) {
                double[] a = half[i], b = half[(i + 1) % half.length];
                Vec3 p = point(c, right, up, dir * (a[0] + 0.06) * s, a[1] * s);
                Vec3 q = point(c, right, up, dir * (b[0] + 0.06) * s, b[1] * s);
                quad(middle, p, q, middle, color);
            }
        }
    }

    /** A glowing sickle: thick in the middle, pointed at both ends. */
    private static void crescent(Vec3 c, Vec3 right, Vec3 up, double radius, double from, double sweep, double width, int alpha) {
        int[] colors = {tint(Settings.rgb(0), alpha / 5), tint(Settings.rgb(0), alpha / 2), tint(0xFFFFFF, alpha)};
        double[] widths = {width * 2.6, width * 1.6, width * 0.8};
        for (int layer = 0; layer < 3; layer++) {
            for (int i = 0; i < 24; i++) {
                double a = from + sweep * i / 24, b = from + sweep * (i + 1) / 24;
                double wa = widths[layer] * Math.sin(Math.PI * i / 24), wb = widths[layer] * Math.sin(Math.PI * (i + 1) / 24);
                quad(point(c, right, up, Math.cos(a) * (radius + wa / 2), Math.sin(a) * (radius + wa / 2)),
                        point(c, right, up, Math.cos(b) * (radius + wb / 2), Math.sin(b) * (radius + wb / 2)),
                        point(c, right, up, Math.cos(b) * (radius - wb / 2), Math.sin(b) * (radius - wb / 2)),
                        point(c, right, up, Math.cos(a) * (radius - wa / 2), Math.sin(a) * (radius - wa / 2)), colors[layer]);
            }
        }
    }

    /** The living entity under the crosshair, never through walls. */
    private static LivingEntity find(Minecraft mc, float partial) {
        Vec3 eye = mc.player.getEyePosition(partial);
        Vec3 end = eye.add(mc.player.getViewVector(partial).scale(32));
        LivingEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (var entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || living == mc.player || living instanceof ArmorStand
                    || !living.isAlive() || living.isInvisible()) continue;
            var hit = living.getBoundingBox().inflate(0.15).clip(eye, end);
            if (hit.isEmpty()) continue;
            double distance = eye.distanceToSqr(hit.get());
            if (distance < bestDistance && mc.player.hasLineOfSight(living)) {
                best = living;
                bestDistance = distance;
            }
        }
        return best;
    }

    /** Four glowing rounded corners that spin around the target. */
    private static void marker(Vec3 c, Vec3 right, Vec3 up, double size, double spin) {
        double r = size * 0.3, len = size * 0.75;
        List<double[]> path = new ArrayList<>();
        path.add(new double[] {size, size - len});
        for (int i = 0; i <= 6; i++) {
            double a = i * Math.PI / 12;
            path.add(new double[] {size - r + Math.cos(a) * r, size - r + Math.sin(a) * r});
        }
        path.add(new double[] {size - len, size});
        int[] colors = {tint(Settings.rgb(0), 45), tint(Settings.rgb(0), 120), 0xF0FFE6F2};
        double[] widths = {size * 0.34, size * 0.2, size * 0.09};
        for (int layer = 0; layer < 3; layer++) {
            for (int k = 0; k < 4; k++) {
                double angle = spin + k * Math.PI / 2, cos = Math.cos(angle), sin = Math.sin(angle);
                for (int i = 0; i + 1 < path.size(); i++) {
                    double[] a = path.get(i), b = path.get(i + 1);
                    double dx = b[0] - a[0], dy = b[1] - a[1], n = Math.hypot(dx, dy);
                    if (n < 1e-6) continue;
                    double ox = -dy / n * widths[layer] / 2, oy = dx / n * widths[layer] / 2;
                    double[][] q = {{a[0] + ox, a[1] + oy}, {b[0] + ox, b[1] + oy}, {b[0] - ox, b[1] - oy}, {a[0] - ox, a[1] - oy}};
                    Vec3[] v = new Vec3[4];
                    for (int j = 0; j < 4; j++) {
                        v[j] = point(c, right, up, q[j][0] * cos - q[j][1] * sin, q[j][0] * sin + q[j][1] * cos);
                    }
                    quad(v[0], v[1], v[2], v[3], colors[layer]);
                }
            }
        }
    }

    private void drawFireflies(Minecraft mc, Vec3 right, Vec3 up, long now) {
        if (!Settings.on("Fireflys")) {
            fireflies.clear();
            return;
        }
        fireflies.removeIf(f -> now - f.start() > f.life() || f.base().distanceTo(mc.player.position()) > 24);
        while (fireflies.size() < 30) {
            Vec3 base = mc.player.position().add(Math.random() * 24 - 12, 0.5 + Math.random() * 4, Math.random() * 24 - 12);
            fireflies.add(new Firefly(base, now, 5000 + (long) (Math.random() * 6000), Math.random() * 100));
        }
        for (Firefly f : fireflies) {
            double age = (now - f.start()) / 1000.0;
            double fade = Math.min(1, Math.min(age, f.life() / 1000.0 - age));
            Vec3 head = f.at(age), last = head;
            for (int i = 1; i <= 14; i++) {
                Vec3 p = f.at(age - i * 0.045);
                double strength = fade * (1 - i / 15.0);
                Gizmos.line(last, p, tint(Settings.rgb(0), (int) (70 * strength)), (float) (9 * strength + 1));
                Gizmos.line(last, p, tint(0xFFE6F2, (int) (230 * strength)), (float) (3 * strength + 0.5));
                last = p;
            }
            star(head, right, up, 0.09, tint(Settings.rgb(0), (int) (90 * fade)));
            star(head, right, up, 0.045, tint(0xFFFFFF, (int) (255 * fade)));
        }
    }

    private void effects(Minecraft mc, float partial, long now) {
        double yaw = Math.toRadians(mc.player.getViewYRot(partial)), pitch = Math.toRadians(mc.player.getViewXRot(partial));
        Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        Vec3 up = new Vec3(-Math.sin(yaw) * Math.sin(pitch), Math.cos(pitch), Math.cos(yaw) * Math.sin(pitch));

        drawFireflies(mc, right, up, now);
        lookedAt = find(mc, partial);
        if (lookedAt != null && Settings.on("Target Marker")) {
            Vec3 center = lookedAt.getPosition(partial).add(0, lookedAt.getBbHeight() * 0.55, 0);
            Vec3 near = center.add(mc.player.getEyePosition(partial).subtract(center).normalize().scale(lookedAt.getBbWidth()));
            marker(near, right, up, lookedAt.getBbHeight() * 0.3, now / 450.0);
        }

        slashes.removeIf(s -> now - s.start() > 350);
        for (Slash s : slashes) {
            // Nothing is drawn through walls
            if (!mc.player.hasLineOfSight(s.entity())) continue;
            double t = (now - s.start()) / 350.0;
            int alpha = (int) (235 * (1 - t));
            Vec3 c = s.entity().getPosition(partial).add(0, s.entity().getBbHeight() * 0.55, 0);
            crescent(c, right, up, 0.6 + t * 0.35, s.tilt() + t * 2.5, Math.PI * 1.1, 0.16, alpha);
            crescent(c, right, up, 0.45 + t * 0.3, s.tilt() + Math.PI + t * 2.5, Math.PI * 0.7, 0.1, alpha);
        }

        bits.removeIf(b -> now - b.start() > b.life());
        for (Bit b : bits) {
            double age = (now - b.start()) / 1000.0, t = (now - b.start()) / (double) b.life();
            double drag = (1 - Math.exp(-3 * age)) / 3;
            Vec3 p = b.pos().add(b.velocity().scale(drag)).add(0, b.kind() == 1 ? -0.4 * age * age : 0, 0);
            int alpha = (int) (255 * (1 - t * t));
            if (b.kind() == 0) {
                star(p, right, up, 0.11, tint(Settings.rgb(0), alpha / 4));
                star(p, right, up, 0.065, tint(0xFFFFFF, alpha));
            } else {
                brokenHeart(p, right, up, 0.12, tint(0x1A0A10, alpha));
            }
        }

        for (Flake f : flakes) {
            double age = (now - f.start) / 6000.0;
            int alpha = (int) (200 * Math.max(0, Math.sin(Math.PI * Math.min(1, age))));
            double size = 0.035 + 0.02 * Math.sin(f.phase);
            for (int i = 0; i < 3; i++) {
                double a = f.phase + i * Math.PI / 3;
                Vec3 arm = right.scale(Math.cos(a) * size).add(up.scale(Math.sin(a) * size));
                Gizmos.line(f.pos.subtract(arm), f.pos.add(arm), tint(0xFFFFFF, alpha), 2.0f);
            }
            star(f.pos, right, up, size * 1.6, tint(Settings.rgb(0), alpha / 5));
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
        effects(mc, partial, now);

        if (visible && Settings.on("China Hat")) {
            Vec3 base = pos.add(0, head, 0), tip = base.add(0, 0.32, 0);
            for (int i = 0; i < 48; i++) {
                Vec3 a = ring(base, 0.65, i, 48), b = ring(base, 0.65, i + 1, 48);
                int fill = Settings.wave(i * Math.PI / 24, 130);
                Gizmos.rect(tip, a, b, tip, GizmoStyle.fill(fill));
                Gizmos.rect(tip, b, a, tip, GizmoStyle.fill(fill));
                Gizmos.line(a, b, Settings.wave(i * Math.PI / 24, 230), 1.5f);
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

    private static final int PANEL = 0xF0060606, MUTED = 0xFF9A9A9A;

    /** Filled rectangle with rounded corners. */
    static void round(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        g.fill(x, y + 3, x + w, y + h - 3, color);
        g.fill(x + 1, y + 1, x + w - 1, y + 3, color);
        g.fill(x + 1, y + h - 3, x + w - 1, y + h - 1, color);
        g.fill(x + 3, y, x + w - 3, y + 1, color);
        g.fill(x + 3, y + h - 1, x + w - 3, y + h, color);
    }

    private static final String[] LOGO = {"...#...", ".#.#.#.", "..###..", "###.###", "..###..", ".#.#.#.", "...#..."};
    private static final String[] SERVER = {"#######", "#.#...#", "#######", ".......", "#######", "#.#...#", "#######"};
    private static final String[] CLOCK = {"..###..", ".##.##.", "###.###", "###..##", "#######", ".#####.", "..###.."};
    private static final String[] SIGNAL = {".....##", ".....##", "..##.##", "..##.##", "##.##.##", "##.##.##", "##.##.##"};
    private static final String[] CHART = {"...####", ".....##", "....#.#", ".#.#..#", "#.#....", ".......", "#######"};
    private static final String[] PIN = {"..###..", ".#####.", ".##.##.", ".#####.", "..###..", "...#...", "..###.."};
    private static final String[] GAUGE = {"..###..", ".#...#.", "#....##", "#...#.#", "#..#..#", ".#...#.", "..###.."};

    private static void icon(GuiGraphicsExtractor g, String[] rows, int x, int y) {
        int color = 0xFF000000 | Settings.rgb(0);
        for (int r = 0; r < rows.length; r++) {
            for (int c = 0; c < rows[r].length(); c++) {
                if (rows[r].charAt(c) == '#') g.fill(x + c, y + r, x + c + 1, y + r + 1, color);
            }
        }
    }

    /** One black bar holding several icon and text pairs, split by small dots. */
    private void bar(GuiGraphicsExtractor g, int x, int y, List<String[]> icons, List<String> texts) {
        Minecraft mc = Minecraft.getInstance();
        int w = 4;
        for (String text : texts) w += mc.font.width(text) + 24;
        round(g, x, y, w, 18, PANEL);
        int at = x + 7;
        for (int i = 0; i < texts.size(); i++) {
            icon(g, icons.get(i), at, y + 5);
            g.text(mc.font, texts.get(i), at + 11, y + 5, 0xFFFFFFFF, false);
            at += mc.font.width(texts.get(i)) + 24;
            if (i + 1 < texts.size()) g.fill(at - 8, y + 8, at - 6, y + 10, 0xFF6A6A6A);
        }
    }

    private void label(GuiGraphicsExtractor g, String text, int x, int y) {
        bar(g, x, y, List.<String[]>of(LOGO), List.of(text));
    }

    private void key(GuiGraphicsExtractor g, String name, int x, int y, int w, boolean down) {
        Minecraft mc = Minecraft.getInstance();
        round(g, x, y, w, 18, down ? Settings.wave(x / 30.0, 220) : PANEL);
        g.text(mc.font, name, x + (w - mc.font.width(name)) / 2, y + 5, down ? 0xFF101010 : 0xFFFFFFFF, false);
    }

    private void potions(GuiGraphicsExtractor g, int y) {
        Minecraft mc = Minecraft.getInstance();
        var active = new ArrayList<>(mc.player.getActiveEffects());
        if (active.isEmpty()) return;
        round(g, 5, y, 130, 18 + active.size() * 11, PANEL);
        g.text(mc.font, "Potions", 11, y + 5, 0xFFFFFFFF, false);
        int ly = y + 17;
        for (var effect : active) {
            String name = effect.getEffect().value().getDisplayName().getString();
            if (effect.getAmplifier() > 0) name += " " + (effect.getAmplifier() + 1);
            int seconds = effect.getDuration() / 20;
            String left = effect.isInfiniteDuration() ? "**:**" : String.format("%d:%02d", seconds / 60, seconds % 60);
            round(g, 11, ly + 1, 5, 5, 0xFF000000 | effect.getEffect().value().getColor());
            g.text(mc.font, mc.font.plainSubstrByWidth(name, 80), 20, ly, 0xFFFFFFFF, false);
            g.text(mc.font, left, 129 - mc.font.width(left), ly, MUTED, false);
            ly += 11;
        }
    }

    private void inventory(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        int x = g.guiWidth() - 157, y = g.guiHeight() - 108;
        round(g, x, y, 152, 68, PANEL);
        g.text(mc.font, "Inventory", x + 6, y + 5, 0xFFFFFFFF, false);
        for (int i = 0; i < 27; i++) {
            var stack = mc.player.getInventory().getItem(i + 9);
            if (stack.isEmpty()) continue;
            int sx = x + 4 + (i % 9) * 16, sy = y + 17 + (i / 9) * 16;
            g.item(stack, sx, sy);
            g.itemDecorations(mc.font, stack, sx, sy);
        }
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
        if (Settings.on("Top Bar")) {
            var server = mc.getCurrentServer();
            var info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
            bar(g, 5, y, List.of(LOGO, SERVER, CLOCK, SIGNAL, CHART), List.of("Snow Visuals",
                    server == null ? "Singleplayer" : server.ip,
                    java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")),
                    (info == null ? 0 : info.getLatency()) + " MS",
                    mc.getFps() + " FPS"));
            y += 23;
        }
        if (Settings.on("Info Bar")) {
            Vec3 v = mc.player.getDeltaMovement();
            bar(g, 5, y, List.of(PIN, GAUGE), List.of(
                    mc.player.getBlockX() + "X " + mc.player.getBlockY() + "Y " + mc.player.getBlockZ() + "Z",
                    String.format(java.util.Locale.ROOT, "%.2f BPS", Math.hypot(v.x, v.z) * 20)));
            y += 23;
        }
        if (Settings.on("CPS")) {
            label(g, clicks.size() + " CPS", 5, y);
            y += 23;
        }
        if (Settings.on("Potions")) potions(g, y + 3);
        if (Settings.on("Inventory")) inventory(g);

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
        LivingEntity shown = lookedAt != null ? lookedAt : target;
        if (Settings.on("Target HUD") && shown != null && mc.player.hasLineOfSight(shown)) {
            String name = shown.getName().getString();
            int w = Math.max(140, mc.font.width(name) + 52);
            int x = cx - w / 2, ty = cy + 40;
            float health = Math.max(0, Math.min(1, shown.getHealth() / shown.getMaxHealth()));
            round(g, x, ty, w, 38, PANEL);
            if (shown instanceof AbstractClientPlayer player) {
                PlayerFaceExtractor.extractRenderState(g, player.getSkin(), x + 7, ty + 7, 24);
            } else {
                icon(g, LOGO, x + 16, ty + 16);
            }
            g.text(mc.font, name, x + 39, ty + 7, 0xFFFFFFFF, false);
            g.text(mc.font, String.format(java.util.Locale.ROOT, "%.1f HP", shown.getHealth()), x + 39, ty + 18, MUTED, false);
            int length = w - 47;
            round(g, x + 39, ty + 29, length, 4, 0xFF2A2A2A);
            if (health > 0) g.fill(x + 39, ty + 29, x + 39 + (int) (length * health), ty + 33, 0xFF000000 | Settings.rgb(0));
        }
    }
}
