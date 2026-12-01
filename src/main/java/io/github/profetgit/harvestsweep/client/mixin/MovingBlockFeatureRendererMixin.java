package io.github.profetgit.harvestsweep.client.mixin;

//? if >=26.1 {
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.profetgit.harvestsweep.client.anim.CropDraw;
import io.github.profetgit.harvestsweep.client.compat.Iris;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.feature.MovingBlockFeatureRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Marks the tesselation of a crop copy, so its buffer gets the shader pack's block id. */
@Mixin(MovingBlockFeatureRenderer.class)
public abstract class MovingBlockFeatureRendererMixin {
    @WrapOperation(method = "buildGroup", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;tesselateBlock(Lnet/minecraft/client/renderer/block/BlockQuadOutput;FFFLnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;J)V"))
    private void harvestsweep$crop(ModelBlockRenderer renderer, BlockQuadOutput output, float x, float y, float z, BlockAndTintGetter level, BlockPos pos,
                                   BlockState state, BlockStateModel model, long seed, Operation<Void> original) {
        if (level instanceof CropDraw.Moving) Iris.tagging(state, pos);
        try {
            original.call(renderer, output, x, y, z, level, pos, state, model, seed);
        } finally {
            Iris.tagging(null, null);
        }
    }
}
//?} else if >=1.21.9 {
/*import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.profetgit.harvestsweep.client.anim.CropDraw;
import io.github.profetgit.harvestsweep.client.compat.Iris;
import java.util.List;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.feature.BlockFeatureRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// Marks the tesselation of a crop copy, so its buffer gets the shader pack's block id.
@Mixin(BlockFeatureRenderer.class)
public abstract class MovingBlockFeatureRendererMixin {
    @WrapOperation(method = "render", require = 0, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;tesselateBlock(Lnet/minecraft/world/level/BlockAndTintGetter;Ljava/util/List;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;ZI)V"))
    private void harvestsweep$crop(ModelBlockRenderer renderer, BlockAndTintGetter level, List<BlockModelPart> parts, BlockState state, BlockPos pos, PoseStack ps,
                                   VertexConsumer buffer, boolean cull, int overlay, Operation<Void> original) {
        boolean ours = level instanceof CropDraw.Moving;
        if (ours) Iris.tagging(state, pos);
        try {
            original.call(renderer, level, parts, state, pos, ps, ours ? Iris.tag(buffer) : buffer, cull, overlay);
        } finally {
            Iris.tagging(null, null);
        }
    }

    // NeoForge draws through its own overload, which takes the buffer as a function of the render type
    @WrapOperation(method = "render", require = 0, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;tesselateBlock(Lnet/minecraft/world/level/BlockAndTintGetter;Ljava/util/List;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lcom/mojang/blaze3d/vertex/PoseStack;Ljava/util/function/Function;ZI)V"))
    private void harvestsweep$cropFn(ModelBlockRenderer renderer, BlockAndTintGetter level, List<BlockModelPart> parts, BlockState state, BlockPos pos, PoseStack ps,
                                     java.util.function.Function<net.minecraft.client.renderer.rendertype.RenderType, VertexConsumer> buffers, boolean cull, int overlay,
                                     Operation<Void> original) {
        boolean ours = level instanceof CropDraw.Moving;
        if (ours) Iris.tagging(state, pos);
        try {
            original.call(renderer, level, parts, state, pos, ps, ours ? (java.util.function.Function<net.minecraft.client.renderer.rendertype.RenderType, VertexConsumer>) t -> Iris.tag(buffers.apply(t)) : buffers, cull, overlay);
        } finally {
            Iris.tagging(null, null);
        }
    }
}
*///?} else {
/*import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;

// Before 1.21.9 the copies are drawn straight into their buffer (client/anim/CropDraw): nothing to mark here.
@Mixin(Minecraft.class)
public abstract class MovingBlockFeatureRendererMixin {
}
*///?}
