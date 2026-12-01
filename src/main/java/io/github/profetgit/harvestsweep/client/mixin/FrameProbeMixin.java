package io.github.profetgit.harvestsweep.client.mixin;

import io.github.profetgit.harvestsweep.client.anim.FrameProbe;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class FrameProbeMixin {
    @Inject(method = "runTick", at = @At("HEAD"))
    private void harvestsweep$frameStart(boolean advance, CallbackInfo ci) {
        FrameProbe.start();
    }

    @Inject(method = "runTick", at = @At("TAIL"))
    private void harvestsweep$frameEnd(boolean advance, CallbackInfo ci) {
        FrameProbe.end();
    }
}
