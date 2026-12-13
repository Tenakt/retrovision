package com.grindlesstudio.retrovision.network

import com.grindlesstudio.retrovision.RetroVision
import com.grindlesstudio.retrovision.blockentity.CameraBlockEntity
import com.grindlesstudio.retrovision.blockentity.MonitorBlockEntity
import com.grindlesstudio.retrovision.camera.CameraRegistry
import com.grindlesstudio.retrovision.client.ClientMonitorScreenHandler
import com.grindlesstudio.retrovision.network.payload.OpenMonitorScreenPayload
import com.grindlesstudio.retrovision.network.payload.RemoveCameraPayload
import com.grindlesstudio.retrovision.network.payload.RotateCameraPayload
import com.grindlesstudio.retrovision.network.payload.UpdateMonitorCamerasPayload
import net.minecraft.server.level.ServerPlayer
import net.neoforged.api.distmarker.Dist
import net.neoforged.bus.api.SubscribeEvent
import net.neoforged.fml.common.EventBusSubscriber
import net.neoforged.fml.loading.FMLEnvironment
import net.neoforged.neoforge.network.PacketDistributor
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent

@EventBusSubscriber(modid = RetroVision.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
object MonitorNetwork {

    @JvmStatic
    @SubscribeEvent
    fun registerPayloads(event: RegisterPayloadHandlersEvent) {
        val registrar = event.registrar("2")

        registrar.playToClient(
            OpenMonitorScreenPayload.TYPE,
            OpenMonitorScreenPayload.STREAM_CODEC
        ) { payload, _ ->
            // Client GUI classes must only be touched on the physical client.
            // The payload is registered as play-to-client, so a dedicated server
            // never needs to execute this branch.
            if (FMLEnvironment.dist == Dist.CLIENT) {
                ClientMonitorScreenHandler.open(payload)
            }
        }

        registrar.playToClient(
            UpdateMonitorCamerasPayload.TYPE,
            UpdateMonitorCamerasPayload.STREAM_CODEC
        ) { payload, _ ->
            if (FMLEnvironment.dist == Dist.CLIENT) {
                ClientMonitorScreenHandler.update(payload)
            }
        }

        registrar.playToServer(
            RemoveCameraPayload.TYPE,
            RemoveCameraPayload.STREAM_CODEC
        ) { payload, context ->
            handleRemoveCamera(payload, context.player())
        }

        registrar.playToServer(
            RotateCameraPayload.TYPE,
            RotateCameraPayload.STREAM_CODEC
        ) { payload, context ->
            handleRotateCamera(payload, context.player())
        }
    }

    private fun handleRemoveCamera(payload: RemoveCameraPayload, sender: net.minecraft.world.entity.player.Player) {
        val player = sender as? ServerPlayer ?: return
        val level = player.serverLevel()
        val pos = payload.monitorPos

        // Do not allow arbitrary remote edits to monitors. The player must still be
        // standing within eight blocks, and the monitor's chunk must already be loaded.
        if (player.distanceToSqr(pos.x + 0.5, pos.y + 0.5, pos.z + 0.5) > MAX_INTERACTION_DISTANCE_SQUARED) {
            return
        }
        if (!level.hasChunkAt(pos)) return

        val monitor = level.getBlockEntity(pos) as? MonitorBlockEntity ?: return
        monitor.removeCamera(payload.cameraId)

        // Send the authoritative list back to the player so the open screen refreshes.
        PacketDistributor.sendToPlayer(
            player,
            OpenMonitorScreenPayload(pos.immutable(), monitor.getCameraEntries())
        )
    }

    private fun handleRotateCamera(
        payload: RotateCameraPayload,
        sender: net.minecraft.world.entity.player.Player
    ) {
        val player = sender as? ServerPlayer ?: return

        // Accept exactly one small step on one axis. This prevents malformed or abusive packets.
        val validYaw = payload.yawDelta in -1..1 && payload.yawDelta != 0 && payload.pitchDelta == 0
        val validPitch = payload.pitchDelta in -1..1 && payload.pitchDelta != 0 && payload.yawDelta == 0
        if (!validYaw && !validPitch) return

        val level = player.serverLevel()
        val monitorPos = payload.monitorPos
        if (player.distanceToSqr(
                monitorPos.x + 0.5,
                monitorPos.y + 0.5,
                monitorPos.z + 0.5
            ) > MAX_INTERACTION_DISTANCE_SQUARED
        ) return
        if (!level.hasChunkAt(monitorPos)) return

        val monitor = level.getBlockEntity(monitorPos) as? MonitorBlockEntity ?: return
        if (!monitor.hasCamera(payload.cameraId)) return

        val location = CameraRegistry.get(payload.cameraId) ?: return
        val currentDimension = level.dimension().location().toString()
        if (location.dimension != currentDimension) return
        if (!level.hasChunkAt(location.pos)) return

        val camera = level.getBlockEntity(location.pos) as? CameraBlockEntity ?: return
        if (camera.cameraId != payload.cameraId) return
        if (camera.linkedMonitorPos != monitorPos) return
        if (camera.linkedMonitorDimension != currentDimension) return

        if (validYaw) {
            camera.rotateViewYaw(payload.yawDelta)
        } else {
            camera.rotateViewPitch(payload.pitchDelta)
        }
    }

    private const val MAX_INTERACTION_DISTANCE_SQUARED = 64.0
}
