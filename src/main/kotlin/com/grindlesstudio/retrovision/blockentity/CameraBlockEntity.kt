package com.grindlesstudio.retrovision.blockentity

import com.grindlesstudio.retrovision.camera.CameraItemData
import com.grindlesstudio.retrovision.camera.CameraRegistry
import com.grindlesstudio.retrovision.network.payload.UpdateMonitorCamerasPayload
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.ChunkPos
import net.neoforged.neoforge.network.PacketDistributor
import com.grindlesstudio.retrovision.registry.ModBlockEntities
import net.minecraft.core.BlockPos
import net.minecraft.core.HolderLookup
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import java.util.UUID

class CameraBlockEntity(
    pos: BlockPos,
    state: BlockState
) : BlockEntity(ModBlockEntities.CAMERA.get(), pos, state) {

    var cameraId: UUID? = null
        private set

    var linkedMonitorPos: BlockPos? = null
        private set

    var linkedMonitorDimension: String? = null
        private set

    var cameraName: String? = null
        private set

    /** Lens yaw relative to the wall mount, in 10-degree steps, clamped to +/-30 degrees. */
    var viewYawSteps: Int = 0
        private set

    /** Lens pitch in 10-degree steps, clamped to +/-30 degrees. */
    var viewPitchSteps: Int = 0
        private set

    fun rotateViewYaw(delta: Int) {
        if (delta == 0) return
        val updated = (viewYawSteps + delta).coerceIn(-3, 3)
        if (updated == viewYawSteps) return
        viewYawSteps = updated
        syncAimChange()
    }

    fun rotateViewPitch(delta: Int) {
        if (delta == 0) return
        val updated = (viewPitchSteps + delta).coerceIn(-3, 3)
        if (updated == viewPitchSteps) return
        viewPitchSteps = updated
        syncAimChange()
    }

    private fun syncAimChange() {
        setChanged()
        val serverLevel = level as? ServerLevel ?: return
        registerIfLoaded()
        serverLevel.sendBlockUpdated(blockPos, blockState, blockState, 3)

        val monitorPos = linkedMonitorPos ?: return
        if (linkedMonitorDimension != serverLevel.dimension().location().toString()) return
        if (!serverLevel.hasChunkAt(monitorPos)) return

        val monitor = serverLevel.getBlockEntity(monitorPos) as? MonitorBlockEntity ?: return
        val payload = UpdateMonitorCamerasPayload(monitorPos.immutable(), monitor.getCameraEntries())
        PacketDistributor.sendToPlayersTrackingChunk(
            serverLevel,
            ChunkPos(monitorPos),
            payload
        )
    }

    fun applyItemBinding(binding: CameraItemData.Binding, customName: String?) {
        cameraId?.let { CameraRegistry.unregister(it, blockPos) }

        cameraId = binding.cameraId
        linkedMonitorPos = binding.monitorPos.immutable()
        linkedMonitorDimension = binding.monitorDimension
        cameraName = customName?.takeIf { it.isNotBlank() }?.take(MAX_CAMERA_NAME_LENGTH)
        setChanged()
        registerIfLoaded()
    }

    private fun registerIfLoaded() {
        val currentLevel = level ?: return
        if (currentLevel.isClientSide) return

        val id = cameraId ?: return
        val facing = blockState.getValue(BlockStateProperties.HORIZONTAL_FACING)
        CameraRegistry.register(
            id,
            blockPos,
            facing,
            currentLevel.dimension().location().toString(),
            viewYawSteps,
            viewPitchSteps
        )
    }

    private fun unregisterIfLoaded() {
        val id = cameraId ?: return
        CameraRegistry.unregister(id, blockPos)
    }

    override fun onLoad() {
        super.onLoad()
        registerIfLoaded()
    }

    override fun onChunkUnloaded() {
        unregisterIfLoaded()
        super.onChunkUnloaded()
    }

    override fun setRemoved() {
        unregisterIfLoaded()
        super.setRemoved()
    }

    override fun getUpdatePacket(): ClientboundBlockEntityDataPacket? =
        ClientboundBlockEntityDataPacket.create(this)

    override fun getUpdateTag(registries: HolderLookup.Provider): CompoundTag =
        saveWithoutMetadata(registries)

    override fun loadAdditional(tag: CompoundTag, registries: HolderLookup.Provider) {
        super.loadAdditional(tag, registries)

        cameraId = if (tag.hasUUID(KEY_CAMERA_ID)) tag.getUUID(KEY_CAMERA_ID) else null
        linkedMonitorPos = if (tag.contains(KEY_MONITOR_POS)) {
            BlockPos.of(tag.getLong(KEY_MONITOR_POS))
        } else {
            null
        }
        linkedMonitorDimension = tag.getString(KEY_MONITOR_DIMENSION)
            .takeIf { it.isNotBlank() }
        cameraName = tag.getString(KEY_CAMERA_NAME).takeIf { it.isNotBlank() }
        // Migrate Stage 6.1 yaw values (0..35) to the bounded signed range (-3..3).
        // Negative values written by this version remain negative after a save/reload.
        val storedYaw = if (tag.contains(KEY_VIEW_YAW_STEPS)) {
            tag.getInt(KEY_VIEW_YAW_STEPS)
        } else {
            Math.floorMod(tag.getInt(KEY_VIEW_YAW_LEGACY), 4) * 9
        }
        viewYawSteps = normalizeStoredYaw(storedYaw)
        viewPitchSteps = tag.getInt(KEY_VIEW_PITCH).coerceIn(-3, 3)
    }

    override fun saveAdditional(tag: CompoundTag, registries: HolderLookup.Provider) {
        super.saveAdditional(tag, registries)

        cameraId?.let { tag.putUUID(KEY_CAMERA_ID, it) }
        linkedMonitorPos?.let { tag.putLong(KEY_MONITOR_POS, it.asLong()) }
        linkedMonitorDimension?.let { tag.putString(KEY_MONITOR_DIMENSION, it) }
        cameraName?.let { tag.putString(KEY_CAMERA_NAME, it) }
        tag.putInt(KEY_VIEW_YAW_STEPS, viewYawSteps.coerceIn(-3, 3))
        tag.putInt(KEY_VIEW_PITCH, viewPitchSteps)
    }

    companion object {
        private fun normalizeStoredYaw(value: Int): Int {
            val wrapped = Math.floorMod(value, 36)
            val signed = if (wrapped > 18) wrapped - 36 else wrapped
            return signed.coerceIn(-3, 3)
        }

        private const val MAX_CAMERA_NAME_LENGTH = 64
        private const val KEY_CAMERA_ID = "retrovision_camera_id"
        private const val KEY_MONITOR_POS = "retrovision_monitor_pos"
        private const val KEY_MONITOR_DIMENSION = "retrovision_monitor_dimension"
        private const val KEY_CAMERA_NAME = "retrovision_camera_name"
        private const val KEY_VIEW_YAW_LEGACY = "retrovision_view_yaw"
        private const val KEY_VIEW_YAW_STEPS = "retrovision_view_yaw_steps_10deg"
        private const val KEY_VIEW_PITCH = "retrovision_view_pitch"
    }
}
