package com.grindlesstudio.retrovision.camera

import net.minecraft.core.BlockPos
import net.minecraft.core.component.DataComponents
import net.minecraft.nbt.CompoundTag
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.component.CustomData
import java.util.UUID

/**
 * Data carried by a camera item between linking it to a monitor and placing it.
 * BLOCK_ENTITY_DATA is intentionally used so Minecraft transfers this data to
 * CameraBlockEntity when the BlockItem is placed.
 */
object CameraItemData {
    private const val BLOCK_ENTITY_ID = "retrovision:camera"
    private const val CAMERA_ID = "retrovision_camera_id"
    private const val MONITOR_POS = "retrovision_monitor_pos"
    private const val MONITOR_DIMENSION = "retrovision_monitor_dimension"

    data class Binding(
        val cameraId: UUID,
        val monitorPos: BlockPos,
        val monitorDimension: String
    )

    fun readCameraId(stack: ItemStack): UUID? {
        val tag = readTag(stack)
        return if (tag.hasUUID(CAMERA_ID)) tag.getUUID(CAMERA_ID) else null
    }

    fun readBinding(stack: ItemStack): Binding? {
        val tag = readTag(stack)
        if (!tag.hasUUID(CAMERA_ID)) return null
        if (!tag.contains(MONITOR_POS) || !tag.contains(MONITOR_DIMENSION)) return null

        return Binding(
            cameraId = tag.getUUID(CAMERA_ID),
            monitorPos = BlockPos.of(tag.getLong(MONITOR_POS)),
            monitorDimension = tag.getString(MONITOR_DIMENSION)
        )
    }

    fun bindToMonitor(
        stack: ItemStack,
        cameraId: UUID,
        monitorPos: BlockPos,
        monitorDimension: String
    ) {
        val tag = readTag(stack)
        tag.putString("id", BLOCK_ENTITY_ID)
        tag.putUUID(CAMERA_ID, cameraId)
        tag.putLong(MONITOR_POS, monitorPos.asLong())
        tag.putString(MONITOR_DIMENSION, monitorDimension)
        stack.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(tag))
    }

    private fun readTag(stack: ItemStack): CompoundTag {
        return stack.get(DataComponents.BLOCK_ENTITY_DATA)?.copyTag() ?: CompoundTag()
    }
}
