package com.grindlesstudio.retrovision.registry

import com.grindlesstudio.retrovision.RetroVision
import com.grindlesstudio.retrovision.block.CameraBlock
import com.grindlesstudio.retrovision.block.MonitorBlock
import net.minecraft.world.level.block.SoundType
import net.minecraft.world.level.block.state.BlockBehaviour
import net.neoforged.neoforge.registries.DeferredBlock
import net.neoforged.neoforge.registries.DeferredRegister

object ModBlocks {
    val BLOCKS: DeferredRegister.Blocks = DeferredRegister.createBlocks(RetroVision.MOD_ID)

    val CAMERA: DeferredBlock<CameraBlock> = BLOCKS.register("camera") { ->
        CameraBlock(
            BlockBehaviour.Properties.of()
                .strength(1.0f, 3.0f)
                .sound(SoundType.METAL)
                .noOcclusion()
        )
    }

    val MONITOR: DeferredBlock<MonitorBlock> = BLOCKS.register("monitor") { ->
        MonitorBlock(
            BlockBehaviour.Properties.of()
                .strength(1.0f, 3.0f)
                .sound(SoundType.METAL)
                .noOcclusion()
        )
    }
}
