package com.grindlesstudio.retrovision.registry

import com.grindlesstudio.retrovision.RetroVision
import com.grindlesstudio.retrovision.blockentity.CameraBlockEntity
import com.grindlesstudio.retrovision.blockentity.MonitorBlockEntity
import net.minecraft.core.registries.Registries
import net.minecraft.world.level.block.entity.BlockEntityType
import net.neoforged.neoforge.registries.DeferredRegister

object ModBlockEntities {
    val BLOCK_ENTITY_TYPES: DeferredRegister<BlockEntityType<*>> =
        DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, RetroVision.MOD_ID)

    val CAMERA = BLOCK_ENTITY_TYPES.register("camera") { ->
        BlockEntityType.Builder.of(
            ::CameraBlockEntity,
            ModBlocks.CAMERA.get()
        ).build(null)
    }

    val MONITOR = BLOCK_ENTITY_TYPES.register("monitor") { ->
        BlockEntityType.Builder.of(
            ::MonitorBlockEntity,
            ModBlocks.MONITOR.get()
        ).build(null)
    }
}
