package com.grindlesstudio.retrovision

import com.mojang.logging.LogUtils
import net.neoforged.fml.common.Mod

@Mod(RetroVision.MOD_ID)
class RetroVision {

    init {
        LOGGER.info("RetroVision initialized!")
    }

    companion object {
        const val MOD_ID = "retrovision"

        private val LOGGER = LogUtils.getLogger()
    }
}
