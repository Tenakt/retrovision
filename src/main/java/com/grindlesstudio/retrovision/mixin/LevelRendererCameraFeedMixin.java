package com.grindlesstudio.retrovision.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.grindlesstudio.retrovision.client.render.bridge.CameraFeedRenderHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps LevelRenderer's internal main-target binds inside the secondary camera framebuffer. */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererCameraFeedMixin {

    @Redirect(
        method = "renderLevel",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/Minecraft;getMainRenderTarget()Lcom/mojang/blaze3d/pipeline/RenderTarget;"
        ),
        require = 1
    )
    private RenderTarget retrovision$redirectMainTarget(Minecraft minecraft) {
        RenderTarget feedTarget = CameraFeedRenderHooks.getActiveRenderTarget();
        return feedTarget != null ? feedTarget : minecraft.getMainRenderTarget();
    }

    @Inject(method = "shouldShowEntityOutlines", at = @At("HEAD"), cancellable = true, require = 1)
    private void retrovision$suppressEntityOutlines(CallbackInfoReturnable<Boolean> callback) {
        if (CameraFeedRenderHooks.isRenderingFeed()) {
            callback.setReturnValue(false);
        }
    }
}
