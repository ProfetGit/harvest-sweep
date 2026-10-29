package io.github.profetgit.harvestsweep.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.profetgit.harvestsweep.client.anim.Stalks;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    /** Stalks are submitted with the entities, so they share the entity pass (and its shader-pack program). */
    @Inject(method = "submitEntities", at = @At("TAIL"))
    private void harvestsweep$submitStalks(PoseStack ps, LevelRenderState state, SubmitNodeCollector collector, CallbackInfo ci) {
        Stalks.submit(ps, state, collector);
    }
}
