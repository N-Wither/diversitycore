package net.aquiferic.diversitycore.mixin.client;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.List;
import java.util.Map;
import net.aquiferic.diversitycore.client.HallucinationVision;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.client.renderer.UniformValue;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PostPass.class)
abstract class PostPassMixin {
    @Unique private static final String DIVERSITYCORE_UNIFORM = "DiversityHallucination";
    @Unique private static final int DIVERSITYCORE_HUE_TICKS = 12 * 20;
    @Shadow @Final private Map<String, GpuBuffer> customUniforms;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void diversitycore$createHallucinationBuffer(RenderPipeline pipeline, Identifier output,
            Map<String, List<UniformValue>> groups, List<PostPass.Input> inputs, CallbackInfo callback) {
        // An empty uniform group declares the binding without allocating a static buffer.
        // PostPass binds and closes this buffer with its other uniforms on resource reload.
        if (groups.containsKey(DIVERSITYCORE_UNIFORM) && groups.get(DIVERSITYCORE_UNIFORM).isEmpty()) {
            customUniforms.put(DIVERSITYCORE_UNIFORM, RenderSystem.getDevice().createBuffer(
                () -> DIVERSITYCORE_UNIFORM, GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 16));
        }
    }

    @Inject(method = "addToFrame", at = @At("HEAD"))
    private void diversitycore$updateHallucination(CallbackInfo callback) {
        GpuBuffer buffer = customUniforms.get(DIVERSITYCORE_UNIFORM);
        if (buffer == null || (buffer.usage() & GpuBuffer.USAGE_COPY_DST) == 0) return;

        Minecraft client = Minecraft.getInstance();
        float strength = 0.0F;
        float separation = 0.0F;
        float hue = 0.0F;
        if (client.player instanceof HallucinationVision vision) {
            float partialTick = client.gameRenderer.gameRenderState().levelRenderState.worldPartialTicks;
            strength = vision.diversitycore$hallucinationStrength(partialTick);
            separation = strength * vision.diversitycore$channelOffset(partialTick);
            // Use the player clock so refreshing the effect or changing levels never resets its color.
            hue = (client.player.tickCount % DIVERSITYCORE_HUE_TICKS + partialTick) / DIVERSITYCORE_HUE_TICKS;
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var data = Std140Builder.onStack(stack, 16).putVec4(strength, separation, hue, 0.0F).get();
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(buffer.slice(), data);
        }
    }
}
