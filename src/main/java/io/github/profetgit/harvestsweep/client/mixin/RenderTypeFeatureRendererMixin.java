package io.github.profetgit.harvestsweep.client.mixin;

//? if >=26.2 {
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.profetgit.harvestsweep.client.compat.Iris;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Moving-block quads get their buffer here; a crop copy's buffer is given its Iris block id.
@Mixin(RenderTypeFeatureRenderer.class)
public abstract class RenderTypeFeatureRendererMixin {
    @Inject(method = "getVertexBuilder", require = 0, cancellable = true, at = @At("RETURN"))
    private void harvestsweep$tag(RenderType renderType, CallbackInfoReturnable<VertexConsumer> cir) {
        cir.setReturnValue(Iris.tag(cir.getReturnValue()));
    }
}
//?} else if >=26.1 {
/*import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.profetgit.harvestsweep.client.compat.Iris;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// Before 26.2 the moving blocks' buffers come from here, whether vanilla, Fabric's renderer API (Sodium) or the loader asks
// (Iris.tag does nothing outside the tesselation of a crop copy).
@Mixin(MultiBufferSource.BufferSource.class)
public abstract class RenderTypeFeatureRendererMixin {
    @ModifyReturnValue(method = "getBuffer", at = @At("RETURN"))
    private VertexConsumer harvestsweep$tag(VertexConsumer buffer) {
        return Iris.tag(buffer);
    }
}
*///?} else {
/*import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;

// Before 26.1 the buffer is marked where the block is tesselated (client/anim/CropDraw).
@Mixin(Minecraft.class)
public abstract class RenderTypeFeatureRendererMixin {
}
*///?}
