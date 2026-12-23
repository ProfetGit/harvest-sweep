package io.github.profetgit.harvestsweep.mixin;

import io.github.profetgit.harvestsweep.Config;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The noTrample option. Only a trample names an entity; drying out and a block on top pass null and stay vanilla. */
@Mixin(FarmlandBlock.class)
public abstract class FarmlandBlockMixin {
    //? if >=26.3 {
    @Inject(method = "turnToBaseBlock", at = @At("HEAD"), cancellable = true)
    private void harvestsweep$noTrample(Entity entity, BlockState state, Level level, BlockPos pos, CallbackInfo ci) {
        if (entity != null && Config.get().noTrample) ci.cancel();
    }
    //?} else {
    /*@Inject(method = "turnToDirt", at = @At("HEAD"), cancellable = true)
    private static void harvestsweep$noTrample(Entity entity, BlockState state, Level level, BlockPos pos, CallbackInfo ci) {
        if (entity != null && Config.get().noTrample) ci.cancel();
    }
    *///?}
}
