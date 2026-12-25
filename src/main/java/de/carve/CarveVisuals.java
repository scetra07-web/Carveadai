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
    private record Circle(Vec3 pos, long start) {}

    private final List<Circle> circles = new ArrayList<>();
    private final Deque<Vec3> trail = new ArrayDeque<>();
    private boolean wasOnGround = true;
    private LivingEntity target;
    private long targetUntil;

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
                if (Settings.on(Settings.PARTICLES)) {
                    for (int i = 0; i < 15; i++) {
                        mc.level.addParticle(ParticleTypes.END_ROD,
                                living.getX(), living.getY() + living.getBbHeight() / 2, living.getZ(),
                                (Math.random() - 0.5) * 0.3, (Math.random() - 0.5) * 0.3, (Math.random() - 0.5) * 0.3);
                    }
                }
                if (Settings.on(Settings.SOUND)) {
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
            circles.add(new Circle(mc.player.position(), System.currentTimeMillis()));
        }
        wasOnGround = onGround;
        trail.addFirst(mc.player.position());
        while (trail.size() > 20) trail.removeLast();
        if (target != null && (!target.isAlive() || System.currentTimeMillis() > targetUntil)) target = null;
    }

    private static Vec3 ring(Vec3 center, double radius, int i, int parts) {
        double a = Math.PI * 2 * i / parts;
        return center.add(Math.cos(a) * radius, 0, Math.sin(a) * radius);
    }

    private void render(Minecraft mc) {
        if (mc.player == null) return;
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 pos = mc.player.getPosition(partial);
        long now = System.currentTimeMillis();

        // Hut nur in der 3rd-Person, damit er nicht die Sicht verdeckt
        if (Settings.on(Settings.HAT) && !mc.options.getCameraType().isFirstPerson() && !mc.player.isInvisible()) {
            double s = Settings.on(Settings.BABY) ? 0.5 : 1;
            double head = (mc.player.isCrouching() ? 1.5 : 1.85) * s;
            Vec3 base = pos.add(0, head, 0);
            Vec3 tip = base.add(0, 0.3 * s, 0);
            for (int i = 0; i < 32; i++) {
                Vec3 a = ring(base, 0.6 * s, i, 32);
                Vec3 b = ring(base, 0.6 * s, i + 1, 32);
                Gizmos.rect(tip, a, b, tip, GizmoStyle.fill(Settings.color(110)));
                Gizmos.rect(tip, b, a, tip, GizmoStyle.fill(Settings.color(110)));
                Gizmos.line(a, b, Settings.color(255), 2.0f);
            }
        }

        circles.removeIf(c -> now - c.start() > 800);
        if (Settings.on(Settings.CIRCLES)) {
            for (Circle c : circles) {
                float t = Math.min(1f, (now - c.start()) / 800f);
                Gizmos.circle(c.pos().add(0, 0.02, 0), 0.3f + t * 1.2f,
                        GizmoStyle.stroke(Settings.color((int) (255 * (1 - t))), 4.0f));
            }
        }

        if (Settings.on(Settings.TRAIL)) {
            Vec3 last = pos;
            int i = 0;
            for (Vec3 p : trail) {
                if (i > 0) Gizmos.line(last.add(0, 0.1, 0), p.add(0, 0.1, 0), Settings.color(255 - i * 12), 3.0f);
                if (i > 0) last = p;
                i++;
            }
        }

        // Nur bei Sichtkontakt, also kein Sehen durch Wände
        if (Settings.on(Settings.RING) && target != null && mc.player.hasLineOfSight(target)) {
            double y = (Math.sin(now / 300.0) + 1) / 2 * target.getBbHeight();
            Gizmos.circle(target.getPosition(partial).add(0, y, 0), target.getBbWidth(),
                    GizmoStyle.stroke(Settings.color(255), 3.0f));
        }
    }

    private void hud(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (Settings.on(Settings.INFO)) {
            g.text(mc.font, "Carve Visuals | " + mc.getFps() + " FPS", 5, 5, Settings.color(255), true);
            g.text(mc.font, "XYZ " + mc.player.getBlockX() + " " + mc.player.getBlockY() + " " + mc.player.getBlockZ(),
                    5, 16, 0xFFFFFFFF, true);
        }
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
        if (Settings.on(Settings.CROSSHAIR) && mc.options.getCameraType().isFirstPerson()) {
            for (int i = 0; i < 24; i++) {
                int x = cx + (int) Math.round(Math.cos(i * Math.PI / 12) * 7);
                int y = cy + (int) Math.round(Math.sin(i * Math.PI / 12) * 7);
                g.fill(x, y, x + 1, y + 1, Settings.color(255));
            }
        }
        if (Settings.on(Settings.TARGET_HUD) && target != null) {
            int x = cx + 20, y = cy + 20;
            float health = Math.max(0, Math.min(1, target.getHealth() / target.getMaxHealth()));
            g.fill(x, y, x + 120, y + 34, 0x90000000);
            g.text(mc.font, target.getName().getString(), x + 5, y + 5, 0xFFFFFFFF, true);
            g.text(mc.font, String.format("%.1f HP", target.getHealth()), x + 5, y + 16, 0xFFCCCCCC, true);
            g.fill(x + 5, y + 28, x + 5 + (int) (110 * health), y + 31, Settings.color(255));
        }
    }
}
