package io.github.profetgit.harvestsweep.client.anim;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** A crop copy drawn the way a piston draws the block it moves (used under shader packs, see {@code compat.Iris}). */
public final class CropDraw extends MovingBlockRenderState {
    CropDraw(ClientLevel level, BlockState state, BlockPos at) {
        blockPos = at;
        randomSeedPos = at;
        blockState = state;
        biome = level.getBiome(at);
        cardinalLighting = level.cardinalLighting();
        lightEngine = level.getLightEngine();
    }
}
