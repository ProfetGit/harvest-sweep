package io.github.profetgit.harvestsweep.client.mixin;

import java.util.List;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(BlockModelRenderState.class)
public interface BlockModelRenderStateAccessor {
    @Accessor("modelParts")
    List<BlockStateModelPart> harvestsweep$parts();

    @Accessor("transformation")
    Matrix4fc harvestsweep$transformation();

    @Accessor("renderType")
    RenderType harvestsweep$renderType();

    @Accessor("specialRenderer")
    SpecialModelRenderer<?> harvestsweep$special();
}
