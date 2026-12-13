package com.grindlesstudio.retrovision.client.event

import com.grindlesstudio.retrovision.RetroVision
import com.grindlesstudio.retrovision.client.render.CameraFeedRenderer
import net.minecraft.client.renderer.ShaderInstance
import net.minecraft.resources.ResourceLocation
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import net.neoforged.api.distmarker.Dist
import net.neoforged.bus.api.SubscribeEvent
import net.neoforged.fml.common.EventBusSubscriber
import net.neoforged.neoforge.client.event.RegisterShadersEvent
import java.io.IOException

@EventBusSubscriber(modid = RetroVision.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = [Dist.CLIENT])
object CameraShaderRegistration {
    @JvmStatic
    @SubscribeEvent
    @Throws(IOException::class)
    fun registerShaders(event: RegisterShadersEvent) {
        event.registerShader(
            ShaderInstance(
                event.resourceProvider,
                ResourceLocation.fromNamespaceAndPath(RetroVision.MOD_ID, "monochrome"),
                DefaultVertexFormat.POSITION_TEX
            )
        ) { shader -> CameraFeedRenderer.setMonochromeShader(shader) }
    }
}
