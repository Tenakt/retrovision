package com.grindlesstudio.retrovision.client.render

import com.grindlesstudio.retrovision.blockentity.CameraBlockEntity
import com.grindlesstudio.retrovision.camera.CameraLink
import com.grindlesstudio.retrovision.client.render.bridge.CameraFeedRenderHooks
import com.mojang.blaze3d.pipeline.RenderTarget
import com.mojang.blaze3d.pipeline.TextureTarget
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.BufferUploader
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.Tesselator
import com.mojang.blaze3d.vertex.VertexFormat
import com.mojang.blaze3d.vertex.VertexSorting
import com.mojang.logging.LogUtils
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.ShaderInstance
import net.minecraft.core.Direction
import net.minecraft.world.phys.Vec3
import org.joml.Matrix4f
import org.joml.Quaternionf
import java.util.UUID

/**
 * Renders the loaded client world from a fixed camera pose into a private framebuffer.
 * It never changes Minecraft.cameraEntity and never asks the client to load a chunk.
 */
object CameraFeedRenderer {
    enum class Status(val translationKey: String) {
        ACTIVE("gui.retrovision.status.live"),
        NO_CAMERA("gui.retrovision.status.no_camera"),
        SERVER_CHUNK_UNLOADED("gui.retrovision.status.server_chunk_unloaded"),
        WRONG_DIMENSION("gui.retrovision.status.wrong_dimension"),
        CLIENT_CHUNK_UNLOADED("gui.retrovision.status.client_chunk_unloaded"),
        CAMERA_MISSING("gui.retrovision.status.camera_missing"),
        FABULOUS_UNSUPPORTED("gui.retrovision.status.fabulous_unsupported"),
        RENDER_ERROR("gui.retrovision.status.render_error")
    }

    private const val TARGET_WIDTH = 512
    private const val TARGET_HEIGHT = 208
    private const val CAMERA_FORWARD_OFFSET = 0.24
    private const val CAMERA_LENS_HEIGHT = 0.1875
    private const val CAMERA_FOV_DEGREES = 76.0
    private const val FRAME_INTERVAL_NANOS = 100_000_000L // 10 FPS is sufficient for CCTV and limits client load.

    private val logger = LogUtils.getLogger()
    private var target: TextureTarget? = null
    private var monochromeShader: ShaderInstance? = null
    private var activeTarget: RenderTarget? = null
    private var activeCameraId: UUID? = null
    private var activeViewYawSteps: Int? = null
    private var activeViewPitchSteps: Int? = null
    private var lastRenderNanos: Long = 0L
    private var lastStatus: Status = Status.NO_CAMERA
    private var errorLogged = false

    @JvmStatic
    fun setMonochromeShader(shader: ShaderInstance) {
        monochromeShader = shader
    }

    fun render(link: CameraLink?): Status {
        if (link == null) {
            lastStatus = Status.NO_CAMERA
            return lastStatus
        }

        val cameraPos = link.cameraPos
        val facing = link.cameraFacing
        val dimension = link.cameraDimension
        if (cameraPos == null || facing == null || dimension.isNullOrBlank()) {
            lastStatus = Status.SERVER_CHUNK_UNLOADED
            return lastStatus
        }

        val minecraft = Minecraft.getInstance()
        val level = minecraft.level ?: run {
            lastStatus = Status.CLIENT_CHUNK_UNLOADED
            return lastStatus
        }
        val player = minecraft.player ?: run {
            lastStatus = Status.CLIENT_CHUNK_UNLOADED
            return lastStatus
        }

        if (level.dimension().location().toString() != dimension) {
            lastStatus = Status.WRONG_DIMENSION
            return lastStatus
        }
        if (!level.hasChunkAt(cameraPos)) {
            lastStatus = Status.CLIENT_CHUNK_UNLOADED
            return lastStatus
        }

        val cameraBlockEntity = level.getBlockEntity(cameraPos) as? CameraBlockEntity
        if (cameraBlockEntity?.cameraId != link.cameraId) {
            lastStatus = Status.CAMERA_MISSING
            return lastStatus
        }

        // Fabulous uses a multi-target transparency post chain tied to the main framebuffer.
        // Rendering a second view through that chain would contaminate the player's screen.
        if (Minecraft.useShaderTransparency()) {
            lastStatus = Status.FABULOUS_UNSUPPORTED
            return lastStatus
        }
        if (monochromeShader == null) {
            lastStatus = Status.RENDER_ERROR
            return lastStatus
        }

        if (!RenderSystem.isOnRenderThread()) {
            lastStatus = Status.RENDER_ERROR
            return lastStatus
        }

        val now = System.nanoTime()
        val mustRender = activeCameraId != link.cameraId ||
            activeViewYawSteps != link.viewYawSteps ||
            activeViewPitchSteps != link.viewPitchSteps ||
            lastRenderNanos == 0L ||
            now - lastRenderNanos >= FRAME_INTERVAL_NANOS
        if (mustRender) {
            try {
                // Screen.render's float parameter is deltaTicks, not the interpolated
                // partial tick used by the world renderer. Read the actual game partial tick.
                val renderPartialTick = minecraft.timer.getGameTimeDeltaPartialTick(true)
                renderFrame(
                    minecraft,
                    level,
                    player,
                    cameraPos,
                    facing,
                    link.viewYawSteps,
                    link.viewPitchSteps,
                    renderPartialTick
                )
                activeCameraId = link.cameraId
                activeViewYawSteps = link.viewYawSteps
                activeViewPitchSteps = link.viewPitchSteps
                lastRenderNanos = now
                lastStatus = Status.ACTIVE
                errorLogged = false
            } catch (exception: Throwable) {
                activeCameraId = null
                lastRenderNanos = 0L
                if (!errorLogged) {
                    logger.error("Failed to render RetroVision camera feed", exception)
                    errorLogged = true
                }
                lastStatus = Status.RENDER_ERROR
            }
        } else {
            lastStatus = Status.ACTIVE
        }

        return lastStatus
    }

    private fun renderFrame(
        minecraft: Minecraft,
        level: net.minecraft.client.multiplayer.ClientLevel,
        player: net.minecraft.client.player.LocalPlayer,
        cameraPos: net.minecraft.core.BlockPos,
        facing: Direction,
        viewYawSteps: Int,
        viewPitchSteps: Int,
        partialTick: Float
    ) {
        val feedTarget = getOrCreateTarget()
        val mainTarget = minecraft.mainRenderTarget
        val gameRenderer = minecraft.gameRenderer
        val levelRenderer = minecraft.levelRenderer
        val previousProjection = Matrix4f(RenderSystem.getProjectionMatrix())
        val previousVertexSorting = RenderSystem.getVertexSorting()

        val eyePosition = Vec3(
            cameraPos.x + 0.5 + facing.stepX * CAMERA_FORWARD_OFFSET,
            cameraPos.y + CAMERA_LENS_HEIGHT,
            cameraPos.z + 0.5 + facing.stepZ * CAMERA_FORWARD_OFFSET
        )
        val feedCamera = FeedCamera()
        // Mark this secondary camera as detached. NeoForge 21.1's LevelRenderer has an
        // explicit LocalPlayer visibility condition: it skips a LocalPlayer when the active
        // render Camera is not detached and the player is not the camera entity. A CCTV view
        // must render the local player as an ordinary visible entity, so detached=true is
        // required here. This changes only FeedCamera; Minecraft.cameraEntity remains untouched.
        // setup() applies a vanilla third-person offset, which is immediately overwritten by
        // setFeedPose() below with the exact fixed CCTV position and rotation.
        feedCamera.setup(level, player, true, false, partialTick)
        feedCamera.setFeedPose(eyePosition, yawFor(facing) + viewYawSteps * 10.0f, viewPitchSteps * 10.0f)

        val projection = Matrix4f().perspective(
            Math.toRadians(CAMERA_FOV_DEGREES).toFloat(),
            TARGET_WIDTH.toFloat() / TARGET_HEIGHT.toFloat(),
            0.05f,
            gameRenderer.depthFar.coerceAtLeast(128.0f)
        )
        val frustum = Matrix4f().rotation(feedCamera.rotation().conjugate(Quaternionf()))

        val levelProfiler = level.profiler
        val minecraftProfiler = minecraft.profiler
        val modelViewStack = RenderSystem.getModelViewStack()
        var levelProfilerPushed = false
        var minecraftProfilerPushed = false
        var modelViewPushed = false
        try {
            // GameRenderer invokes the world pass with an identity model-view stack.
            // MonitorScreen is rendered after Minecraft has installed the GUI transform,
            // so temporarily push and reset that stack before entering LevelRenderer.
            modelViewStack.pushMatrix()
            modelViewPushed = true
            modelViewStack.identity()
            RenderSystem.applyModelViewMatrix()

            feedTarget.setClearColor(0.0f, 0.0f, 0.0f, 1.0f)
            feedTarget.clear(Minecraft.ON_OSX)
            feedTarget.bindWrite(true)
            activeTarget = feedTarget
            CameraFeedRenderHooks.beginCameraFeed(feedTarget)

            // Vanilla refreshes the lightmap before its primary world render. Do the same
            // for the CCTV pass so block/entity brightness follows the current world time.
            gameRenderer.lightTexture().updateLightTexture(partialTick)

            levelProfiler.push("retrovision_camera_feed")
            levelProfilerPushed = true

            // Vanilla enters LevelRenderer.renderLevel() from GameRenderer's "camera"
            // profiler section. It popPushes that section to "captureFrustum", so provide
            // the same parent section for this independent render pass.
            minecraftProfiler.push("camera")
            minecraftProfilerPushed = true

            RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN)
            levelRenderer.prepareCullFrustum(feedCamera.position, frustum, projection)
            levelRenderer.renderLevel(
                minecraft.timer,
                false,
                feedCamera,
                gameRenderer,
                gameRenderer.lightTexture(),
                frustum,
                projection
            )
        } finally {
            if (minecraftProfilerPushed) minecraftProfiler.pop()
            if (levelProfilerPushed) levelProfiler.pop()
            activeTarget = null
            CameraFeedRenderHooks.endCameraFeed()
            if (modelViewPushed) {
                modelViewStack.popMatrix()
                RenderSystem.applyModelViewMatrix()
            }
            mainTarget.bindWrite(true)
            RenderSystem.setProjectionMatrix(previousProjection, previousVertexSorting)
            RenderSystem.depthMask(true)
            RenderSystem.enableDepthTest()
            RenderSystem.disableBlend()
            RenderSystem.defaultBlendFunc()
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f)
        }
    }

    private fun getOrCreateTarget(): TextureTarget {
        val existing = target
        if (existing != null) return existing
        return TextureTarget(TARGET_WIDTH, TARGET_HEIGHT, true, Minecraft.ON_OSX).also {
            it.setClearColor(0.0f, 0.0f, 0.0f, 1.0f)
            target = it
        }
    }

    fun blit(guiGraphics: GuiGraphics, x: Int, y: Int, width: Int, height: Int): Boolean {
        val feedTarget = target ?: return false
        val shader = monochromeShader ?: return false

        // BufferUploader applies ShaderInstance default uniforms immediately before drawing.
        // That step fills Sampler0 from RenderSystem's texture slot 0, so bind our framebuffer
        // texture there instead of setting the sampler only on ShaderInstance.
        // Fill operations are buffered by GuiGraphics. Flush them before drawing this
        // immediate fullscreen-quad so the video lands above the bezel and below later text.
        guiGraphics.flush()

        val previousTexture0 = RenderSystem.getShaderTexture(0)
        try {
            RenderSystem.setShaderTexture(0, feedTarget.colorTextureId)
            RenderSystem.setShader { shader }
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f)

            val pose = guiGraphics.pose().last().pose()
            val builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX)

            // Framebuffer textures are vertically inverted relative to GUI coordinates.
            builder.addVertex(pose, x.toFloat(), y.toFloat(), 0.0f).setUv(0.0f, 1.0f)
            builder.addVertex(pose, x.toFloat(), (y + height).toFloat(), 0.0f).setUv(0.0f, 0.0f)
            builder.addVertex(pose, (x + width).toFloat(), (y + height).toFloat(), 0.0f).setUv(1.0f, 0.0f)
            builder.addVertex(pose, (x + width).toFloat(), y.toFloat(), 0.0f).setUv(1.0f, 1.0f)

            BufferUploader.drawWithShader(builder.buildOrThrow())
            return true
        } finally {
            RenderSystem.setShaderTexture(0, previousTexture0)
        }
    }

    fun stop() {
        activeTarget = null
        CameraFeedRenderHooks.endCameraFeed()
        activeCameraId = null
        activeViewYawSteps = null
        activeViewPitchSteps = null
        lastRenderNanos = 0L
        lastStatus = Status.NO_CAMERA

        val oldTarget = target ?: return
        target = null
        if (RenderSystem.isOnRenderThreadOrInit()) {
            oldTarget.destroyBuffers()
        } else {
            RenderSystem.recordRenderCall { oldTarget.destroyBuffers() }
        }
    }

    private fun yawFor(facing: Direction): Float = when (facing) {
        Direction.SOUTH -> 0.0f
        Direction.WEST -> 90.0f
        Direction.NORTH -> 180.0f
        Direction.EAST -> -90.0f
        else -> 0.0f
    }
}
