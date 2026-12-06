package com.grindlesstudio.retrovision.registry

import com.grindlesstudio.retrovision.RetroVision
import net.minecraft.world.item.BlockItem
import net.minecraft.world.item.Item
import net.neoforged.neoforge.registries.DeferredRegister

object ModItems {
    val ITEMS: DeferredRegister.Items = DeferredRegister.createItems(RetroVision.MOD_ID)

    // Camera items have individual IDs after being linked, so they must not stack.
    val CAMERA = ITEMS.register("camera") { ->
        BlockItem(ModBlocks.CAMERA.get(), Item.Properties().stacksTo(1))
    }

    val MONITOR = ITEMS.register("monitor") { ->
        BlockItem(ModBlocks.MONITOR.get(), Item.Properties())
    }
}
