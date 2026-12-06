package com.grindlesstudio.retrovision

import com.grindlesstudio.retrovision.registry.ModBlockEntities
import com.grindlesstudio.retrovision.registry.ModBlocks
import com.grindlesstudio.retrovision.registry.ModItems
import com.mojang.logging.LogUtils
import net.neoforged.bus.api.IEventBus
import net.neoforged.fml.common.Mod

@Mod(RetroVision.MOD_ID)
class RetroVision(modEventBus: IEventBus) {

    init {
        ModBlocks.BLOCKS.register(modEventBus)
        ModBlockEntities.BLOCK_ENTITY_TYPES.register(modEventBus)
        ModItems.ITEMS.register(modEventBus)

        LOGGER.info("RetroVision initialized!")
    }

    companion object {
        const val MOD_ID = "retrovision"
        private val LOGGER = LogUtils.getLogger()
    }
}
