package com.grindlesstudio.retrovision.client.render.bridge;

import com.mojang.blaze3d.pipeline.RenderTarget;

/**
 * Java-only bridge shared by the LevelRenderer Mixin and the Kotlin camera renderer.
 * Keeping this state in Java avoids an early Mixin class-link to a Kotlin object during
 * transformed LevelRenderer initialization. All access happens on the render thread.
 */
public final class CameraFeedRenderHooks {
    private static volatile RenderTarget activeRenderTarget;

    private CameraFeedRenderHooks() {
    }

    public static void beginCameraFeed(RenderTarget target) {
        activeRenderTarget = target;
    }

    public static void endCameraFeed() {
        activeRenderTarget = null;
    }

    public static RenderTarget getActiveRenderTarget() {
        return activeRenderTarget;
    }

    public static boolean isRenderingFeed() {
        return activeRenderTarget != null;
    }
}
