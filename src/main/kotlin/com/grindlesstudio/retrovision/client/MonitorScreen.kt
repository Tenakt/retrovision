package com.grindlesstudio.retrovision.client

import com.grindlesstudio.retrovision.camera.CameraLink
import com.grindlesstudio.retrovision.client.render.CameraFeedRenderer
import com.grindlesstudio.retrovision.network.payload.RemoveCameraPayload
import com.grindlesstudio.retrovision.network.payload.RotateCameraPayload
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.network.chat.Component
import net.neoforged.neoforge.network.PacketDistributor
import org.lwjgl.glfw.GLFW

/** CRT-style monitor UI. The preview is an independent framebuffer, not the player's world view. */
class MonitorScreen(
    val monitorPos: BlockPos,
    initialCameras: List<CameraLink>
) : Screen(Component.translatable("gui.retrovision.title")) {

    private var cameras: List<CameraLink> = initialCameras.toList()
    private var selectedIndex: Int = 0
    private var removalPending: Boolean = false

    private var previousButton: Button? = null
    private var nextButton: Button? = null
    private var rotateLeftButton: Button? = null
    private var rotateRightButton: Button? = null
    private var tiltUpButton: Button? = null
    private var tiltDownButton: Button? = null
    private var removeButton: Button? = null

    override fun init() {
        val left = (width - PANEL_WIDTH) / 2
        val top = (height - PANEL_HEIGHT) / 2
        val buttonY = top + PANEL_HEIGHT - 28

        // Camera selection
        previousButton = addRenderableWidget(
            Button.builder(Component.literal("<")) { _ -> selectRelative(-1) }
                .bounds(left + 22, buttonY, 24, 20)
                .build()
        )
        nextButton = addRenderableWidget(
            Button.builder(Component.literal(">")) { _ -> selectRelative(1) }
                .bounds(left + 48, buttonY, 24, 20)
                .build()
        )

        // Camera aiming: all four directions move the lens in precise 10-degree steps.
        // Arrow keys provide the same controls while the monitor screen is open.
        rotateLeftButton = addRenderableWidget(
            Button.builder(Component.literal("LEFT")) { _ -> rotateSelectedCamera(yawDelta = -1) }
                .bounds(left + 82, buttonY, 44, 20)
                .build()
        )
        rotateRightButton = addRenderableWidget(
            Button.builder(Component.literal("RIGHT")) { _ -> rotateSelectedCamera(yawDelta = 1) }
                .bounds(left + 130, buttonY, 48, 20)
                .build()
        )
        tiltUpButton = addRenderableWidget(
            Button.builder(Component.literal("UP")) { _ -> rotateSelectedCamera(pitchDelta = -1) }
                .bounds(left + 184, buttonY, 34, 20)
                .build()
        )
        tiltDownButton = addRenderableWidget(
            Button.builder(Component.literal("DOWN")) { _ -> rotateSelectedCamera(pitchDelta = 1) }
                .bounds(left + 222, buttonY, 42, 20)
                .build()
        )

        removeButton = addRenderableWidget(
            Button.builder(Component.translatable("gui.retrovision.remove_camera")) { _ -> removeSelectedCamera() }
                .bounds(left + 270, buttonY, 68, 20)
                .build()
        )
        addRenderableWidget(
            Button.builder(Component.translatable("gui.retrovision.close")) { _ -> onClose() }
                .bounds(left + 342, buttonY, 72, 20)
                .build()
        )

        refreshButtons()
    }

    fun updateCameras(updated: List<CameraLink>) {
        cameras = updated.toList()
        selectedIndex = if (cameras.isEmpty()) 0 else selectedIndex.coerceIn(0, cameras.lastIndex)
        removalPending = false
        refreshButtons()
    }

    private fun selectRelative(delta: Int) {
        if (cameras.isEmpty()) return
        selectedIndex = (selectedIndex + delta + cameras.size) % cameras.size
        refreshButtons()
    }

    private fun rotateSelectedCamera(yawDelta: Int = 0, pitchDelta: Int = 0) {
        val selected = cameras.getOrNull(selectedIndex) ?: return
        if (selected.cameraPos == null || selected.cameraFacing == null) return
        if (yawDelta == 0 && pitchDelta == 0) return
        PacketDistributor.sendToServer(
            RotateCameraPayload(monitorPos, selected.cameraId, yawDelta, pitchDelta)
        )
    }

    private fun removeSelectedCamera() {
        val selected = cameras.getOrNull(selectedIndex) ?: return
        if (removalPending) return

        removalPending = true
        refreshButtons()
        PacketDistributor.sendToServer(RemoveCameraPayload(monitorPos, selected.cameraId))
    }

    private fun refreshButtons() {
        val selected = cameras.getOrNull(selectedIndex)
        val hasCameras = selected != null
        val cameraIsPlacedAndLoaded = selected?.cameraPos != null && selected.cameraFacing != null

        previousButton?.active = cameras.isNotEmpty()
        nextButton?.active = cameras.size > 1
        rotateLeftButton?.active = cameraIsPlacedAndLoaded && (selected?.viewYawSteps ?: 0) > -3
        rotateRightButton?.active = cameraIsPlacedAndLoaded && (selected?.viewYawSteps ?: 0) < 3
        tiltUpButton?.active = cameraIsPlacedAndLoaded && (selected?.viewPitchSteps ?: 0) > -3
        tiltDownButton?.active = cameraIsPlacedAndLoaded && (selected?.viewPitchSteps ?: 0) < 3
        removeButton?.active = hasCameras && !removalPending
    }

    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        when (keyCode) {
            GLFW.GLFW_KEY_LEFT -> {
                rotateSelectedCamera(yawDelta = -1)
                return true
            }
            GLFW.GLFW_KEY_RIGHT -> {
                rotateSelectedCamera(yawDelta = 1)
                return true
            }
            GLFW.GLFW_KEY_UP -> {
                rotateSelectedCamera(pitchDelta = -1)
                return true
            }
            GLFW.GLFW_KEY_DOWN -> {
                rotateSelectedCamera(pitchDelta = 1)
                return true
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers)
    }

    override fun render(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        val activeCamera = cameras.getOrNull(selectedIndex)
        val viewStatus = CameraFeedRenderer.render(activeCamera)

        val left = (width - PANEL_WIDTH) / 2
        val top = (height - PANEL_HEIGHT) / 2
        val right = left + PANEL_WIDTH
        val bottom = top + PANEL_HEIGHT
        val previewLeft = left + 14
        val previewTop = top + 42
        val previewRight = right - 14
        val previewBottom = previewTop + PREVIEW_HEIGHT
        val previewWidth = previewRight - previewLeft
        val previewHeight = previewBottom - previewTop
        val centerX = left + PANEL_WIDTH / 2

        // Dim only the game background. The independent camera texture is drawn opaque below.
        guiGraphics.fill(0, 0, width, height, 0x99000000.toInt())

        // Monitor casing and bezel.
        guiGraphics.fill(left, top, right, bottom, 0xFF171B1D.toInt())
        guiGraphics.fill(left + 3, top + 3, right - 3, bottom - 3, 0xFF343A3B.toInt())
        guiGraphics.fill(left + 7, top + 7, right - 7, previewTop - 2, 0xFF111516.toInt())
        guiGraphics.fill(left + 7, previewBottom + 2, right - 7, bottom - 7, 0xFF111516.toInt())
        guiGraphics.fill(left + 7, previewTop - 2, previewLeft - 2, previewBottom + 2, 0xFF111516.toInt())
        guiGraphics.fill(previewRight + 2, previewTop - 2, right - 7, previewBottom + 2, 0xFF111516.toInt())

        guiGraphics.drawString(
            font,
            Component.literal("RETROVISION  /  CCTV CONTROL"),
            left + 14,
            top + 18,
            0xFFB7C7B7.toInt(),
            false
        )

        guiGraphics.fill(previewLeft, previewTop, previewRight, previewBottom, 0xFF050807.toInt())
        if (viewStatus == CameraFeedRenderer.Status.ACTIVE &&
            CameraFeedRenderer.blit(guiGraphics, previewLeft, previewTop, previewWidth, previewHeight)
        ) {
            var scanY = previewTop + 2
            while (scanY < previewBottom - 1) {
                guiGraphics.fill(previewLeft + 1, scanY, previewRight - 1, scanY + 1, 0x30202020)
                scanY += 5
            }
            guiGraphics.drawString(
                font,
                Component.literal("LIVE"),
                previewLeft + 7,
                previewTop + 6,
                0xFFE0E0E0.toInt(),
                false
            )
        } else {
            guiGraphics.fill(previewLeft + 2, previewTop + 2, previewRight - 2, previewBottom - 2, 0xFF101715.toInt())
            guiGraphics.drawCenteredString(
                font,
                Component.translatable(viewStatus.translationKey),
                centerX,
                previewTop + PREVIEW_HEIGHT / 2 - 4,
                0xFFD0D8D0.toInt()
            )
        }

        val cameraLabel = activeCamera?.displayName
            ?.takeIf { it.isNotBlank() }
            ?.let { Component.literal(it) }
            ?: if (activeCamera != null) {
                Component.translatable("gui.retrovision.camera_number", selectedIndex + 1)
            } else {
                Component.translatable("gui.retrovision.no_cameras")
            }

        guiGraphics.drawString(font, cameraLabel, left + 14, top + 218, 0xFFE0E7DF.toInt(), false)
        guiGraphics.drawString(
            font,
            Component.translatable("gui.retrovision.camera_count", cameras.size, MAX_CAMERAS),
            right - 70,
            top + 218,
            0xFF9BA99E.toInt(),
            false
        )

        val aimLabel = activeCamera?.let(::buildAimLabel)
            ?: Component.translatable("gui.retrovision.aim_unavailable")
        guiGraphics.drawString(font, aimLabel, left + 14, top + 234, 0xFFB8C6BA.toInt(), false)

        // Draw widgets manually so no vanilla blur/background is painted over the feed.
        for (renderable in renderables) {
            renderable.render(guiGraphics, mouseX, mouseY, partialTick)
        }
    }

    private fun buildAimLabel(camera: CameraLink): Component {
        val mountFacing = camera.cameraFacing
            ?: return Component.translatable("gui.retrovision.aim_unavailable")
        val baseYaw = when (mountFacing) {
            Direction.SOUTH -> 0
            Direction.WEST -> 90
            Direction.NORTH -> 180
            Direction.EAST -> 270
            else -> 0
        }
        val headingDegrees = Math.floorMod(baseYaw + camera.viewYawSteps * 10, 360)
        return Component.translatable(
            "gui.retrovision.camera_aim",
            headingDegrees,
            camera.viewPitchSteps * 10
        )
    }

    override fun isPauseScreen(): Boolean = false

    override fun onClose() {
        CameraFeedRenderer.stop()
        minecraft?.setScreen(null)
    }

    override fun removed() {
        CameraFeedRenderer.stop()
        super.removed()
    }

    companion object {
        private const val PANEL_WIDTH = 444
        private const val PANEL_HEIGHT = 292
        private const val PREVIEW_HEIGHT = 169
        private const val MAX_CAMERAS = 10
    }
}
