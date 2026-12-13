package com.grindlesstudio.retrovision.network.payload

import com.grindlesstudio.retrovision.RetroVision
import com.grindlesstudio.retrovision.camera.CameraLink
import io.netty.buffer.ByteBuf
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.resources.ResourceLocation
import java.util.UUID

data class OpenMonitorScreenPayload(
    val monitorPos: BlockPos,
    val cameras: List<CameraLink>
) : CustomPacketPayload {

    override fun type(): CustomPacketPayload.Type<out CustomPacketPayload> = TYPE

    companion object {
        val TYPE = CustomPacketPayload.Type<OpenMonitorScreenPayload>(
            ResourceLocation.fromNamespaceAndPath(RetroVision.MOD_ID, "open_monitor_screen")
        )

        val STREAM_CODEC: StreamCodec<ByteBuf, OpenMonitorScreenPayload> = StreamCodec.of(
            { buffer, payload ->
                buffer.writeLong(payload.monitorPos.asLong())
                val safeCameras = payload.cameras.take(10)
                ByteBufCodecs.VAR_INT.encode(buffer, safeCameras.size)
                safeCameras.forEach { camera ->
                    buffer.writeLong(camera.cameraId.mostSignificantBits)
                    buffer.writeLong(camera.cameraId.leastSignificantBits)
                    ByteBufCodecs.STRING_UTF8.encode(buffer, camera.displayName.take(64))

                    val hasLocation = camera.cameraPos != null &&
                        camera.cameraFacing != null &&
                        !camera.cameraDimension.isNullOrBlank()
                    buffer.writeBoolean(hasLocation)
                    if (hasLocation) {
                        buffer.writeLong(camera.cameraPos!!.asLong())
                        buffer.writeByte(camera.cameraFacing!!.ordinal)
                        ByteBufCodecs.STRING_UTF8.encode(buffer, camera.cameraDimension!!.take(128))
                        buffer.writeByte(camera.viewYawSteps.coerceIn(-3, 3))
                        buffer.writeByte(camera.viewPitchSteps.coerceIn(-3, 3))
                    }
                }
            },
            { buffer ->
                val pos = BlockPos.of(buffer.readLong())
                val count = ByteBufCodecs.VAR_INT.decode(buffer).coerceIn(0, 10)
                val cameras = ArrayList<CameraLink>(count)
                repeat(count) {
                    val id = UUID(buffer.readLong(), buffer.readLong())
                    val name = ByteBufCodecs.STRING_UTF8.decode(buffer).take(64)
                    val hasLocation = buffer.readBoolean()

                    val cameraPos: BlockPos?
                    val cameraFacing: Direction?
                    val cameraDimension: String?
                    val viewYawSteps: Int
                    val viewPitchSteps: Int
                    if (hasLocation) {
                        cameraPos = BlockPos.of(buffer.readLong())
                        cameraFacing = Direction.values().getOrNull(buffer.readUnsignedByte().toInt())
                        cameraDimension = ByteBufCodecs.STRING_UTF8.decode(buffer).take(128)
                        viewYawSteps = buffer.readByte().toInt().coerceIn(-3, 3)
                        viewPitchSteps = buffer.readByte().toInt().coerceIn(-3, 3)
                    } else {
                        cameraPos = null
                        cameraFacing = null
                        cameraDimension = null
                        viewYawSteps = 0
                        viewPitchSteps = 0
                    }

                    cameras.add(
                        CameraLink(
                            cameraId = id,
                            displayName = name,
                            cameraPos = cameraPos,
                            cameraFacing = cameraFacing,
                            cameraDimension = cameraDimension,
                            viewYawSteps = viewYawSteps,
                            viewPitchSteps = viewPitchSteps
                        )
                    )
                }
                OpenMonitorScreenPayload(pos, cameras)
            }
        )
    }
}


/** Updates an already-open monitor without opening a GUI for nearby players. */
data class UpdateMonitorCamerasPayload(
    val monitorPos: BlockPos,
    val cameras: List<CameraLink>
) : CustomPacketPayload {

    override fun type(): CustomPacketPayload.Type<out CustomPacketPayload> = TYPE

    companion object {
        val TYPE = CustomPacketPayload.Type<UpdateMonitorCamerasPayload>(
            ResourceLocation.fromNamespaceAndPath(RetroVision.MOD_ID, "update_monitor_cameras")
        )

        val STREAM_CODEC: StreamCodec<ByteBuf, UpdateMonitorCamerasPayload> = StreamCodec.of(
            { buffer, payload ->
                OpenMonitorScreenPayload.STREAM_CODEC.encode(
                    buffer,
                    OpenMonitorScreenPayload(payload.monitorPos, payload.cameras)
                )
            },
            { buffer ->
                val decoded = OpenMonitorScreenPayload.STREAM_CODEC.decode(buffer)
                UpdateMonitorCamerasPayload(decoded.monitorPos, decoded.cameras)
            }
        )
    }
}

data class RemoveCameraPayload(
    val monitorPos: BlockPos,
    val cameraId: UUID
) : CustomPacketPayload {

    override fun type(): CustomPacketPayload.Type<out CustomPacketPayload> = TYPE

    companion object {
        val TYPE = CustomPacketPayload.Type<RemoveCameraPayload>(
            ResourceLocation.fromNamespaceAndPath(RetroVision.MOD_ID, "remove_camera")
        )

        val STREAM_CODEC: StreamCodec<ByteBuf, RemoveCameraPayload> = StreamCodec.of(
            { buffer, payload ->
                buffer.writeLong(payload.monitorPos.asLong())
                buffer.writeLong(payload.cameraId.mostSignificantBits)
                buffer.writeLong(payload.cameraId.leastSignificantBits)
            },
            { buffer ->
                RemoveCameraPayload(
                    BlockPos.of(buffer.readLong()),
                    UUID(buffer.readLong(), buffer.readLong())
                )
            }
        )
    }
}


/** Request to rotate one linked camera. Only a single axis may be changed per request. */
data class RotateCameraPayload(
    val monitorPos: BlockPos,
    val cameraId: UUID,
    val yawDelta: Int,
    val pitchDelta: Int
) : CustomPacketPayload {

    override fun type(): CustomPacketPayload.Type<out CustomPacketPayload> = TYPE

    companion object {
        val TYPE = CustomPacketPayload.Type<RotateCameraPayload>(
            ResourceLocation.fromNamespaceAndPath(RetroVision.MOD_ID, "rotate_camera")
        )

        val STREAM_CODEC: StreamCodec<ByteBuf, RotateCameraPayload> = StreamCodec.of(
            { buffer, payload ->
                buffer.writeLong(payload.monitorPos.asLong())
                buffer.writeLong(payload.cameraId.mostSignificantBits)
                buffer.writeLong(payload.cameraId.leastSignificantBits)
                buffer.writeByte(payload.yawDelta)
                buffer.writeByte(payload.pitchDelta)
            },
            { buffer ->
                RotateCameraPayload(
                    BlockPos.of(buffer.readLong()),
                    UUID(buffer.readLong(), buffer.readLong()),
                    buffer.readByte().toInt(),
                    buffer.readByte().toInt()
                )
            }
        )
    }
}
