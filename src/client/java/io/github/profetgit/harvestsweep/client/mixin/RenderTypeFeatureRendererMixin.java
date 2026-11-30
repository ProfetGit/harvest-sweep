package io.github.profetgit.harvestsweep.client.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.profetgit.harvestsweep.client.compat.Iris;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Moving-block quads get their buffer here; a crop copy's buffer is given its Iris block id. */
@Mixin(RenderTypeFeatureRenderer.class)
public abstract class RenderTypeFeatureRendererMixin {
    @Inject(method = "getVertexBuilder", require = 0, cancellable = true, at = @At("RETURN"))
    private void harvestsweep$tag(RenderType renderType, CallbackInfoReturnable<VertexConsumer> cir) {
        cir.setReturnValue(Iris.tag(cir.getReturnValue()));
    }
}
