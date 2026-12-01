package io.github.profetgit.harvestsweep.client.mixin;

//? if >=1.21.9 <26.1 {
/*import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import io.github.profetgit.harvestsweep.client.compat.Iris;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// Iris's block id element is handed to the shader as a float, which is what its programs declare here (Iris.feedsBlockIdAsFloat).
@Mixin(targets = "com.mojang.blaze3d.opengl.VertexArrayCache$Emulated")
public abstract class VertexArrayEmulatedMixin {
    @WrapOperation(method = "setupCombinedAttributes", require = 0, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/opengl/GlStateManager;_vertexAttribIPointer(IIIIJ)V"))
    private static void harvestsweep$blockId(int index, int count, int type, int stride, long offset, Operation<Void> original,
                                         @Local(argsOnly = true) VertexFormat format, @Local VertexFormatElement element) {
        if ("mc_Entity".equals(format.getElementName(element)) && Iris.feedsBlockIdAsFloat()) GlStateManager._vertexAttribPointer(index, count, type, false, stride, offset);
        else original.call(index, count, type, stride, offset);
    }
}
*///?} else {
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;

// Only 1.21.9-1.21.11 needs this (see Iris.feedsBlockIdAsFloat).
@Mixin(Minecraft.class)
public abstract class VertexArrayEmulatedMixin {
}
//?}
