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
/*import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.profetgit.harvestsweep.client.compat.Iris;
import net.minecraft.client.renderer.feature.BlockFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// Before 26.2 one renderer draws the moving blocks and takes each quad's buffer here.
@Mixin(BlockFeatureRenderer.class)
public abstract class RenderTypeFeatureRendererMixin {
    @ModifyExpressionValue(method = "putBakedQuad", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;getBuffer(Lnet/minecraft/client/renderer/rendertype/RenderType;)Lcom/mojang/blaze3d/vertex/VertexConsumer;"))
    private static VertexConsumer harvestsweep$tag(VertexConsumer buffer) {
        return Iris.tag(buffer);
    }
}
*///?} else {
/*import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;

// Before 26.1 the buffer is marked where the block is tesselated (MovingBlockFeatureRendererMixin, client/anim/CropDraw).
@Mixin(Minecraft.class)
public abstract class RenderTypeFeatureRendererMixin {
}
*///?}
