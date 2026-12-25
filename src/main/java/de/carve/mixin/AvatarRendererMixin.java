package de.carve.mixin;

import de.carve.Settings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Macht nur das Modell des eigenen Spielers klein. Hitbox und Server bleiben unverändert. */
@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("RETURN"))
    private void carve$baby(Avatar entity, AvatarRenderState state, float partialTick, CallbackInfo ci) {
        if (Settings.on(Settings.BABY) && entity == Minecraft.getInstance().player) {
            state.scale *= 0.5f;
        }
    }
}
