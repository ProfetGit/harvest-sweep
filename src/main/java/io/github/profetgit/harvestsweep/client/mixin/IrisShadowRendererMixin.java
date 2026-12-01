package io.github.profetgit.harvestsweep.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.profetgit.harvestsweep.client.anim.CropDraw;
import io.github.profetgit.harvestsweep.client.anim.Stalks;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//? if >=1.21.9 {
import net.minecraft.client.renderer.SubmitNodeStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
//?}
//? if <26.2
/*import net.minecraft.client.renderer.MultiBufferSource;*/

/**
 * Iris draws entity shadows itself, past the vanilla entity submit: the crop copies are added there too. Its method still takes
 * a buffer source up to 26.1.2; a handler that doesn't match it crashes the game, {@code require = 0} or not.
 */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.shadows.ShadowRenderer", remap = false)
public abstract class IrisShadowRendererMixin {
    //? if >=1.21.9 {
    @Shadow(remap = false)
    @Final
    private SubmitNodeStorage submitNodeStorage;
    //?}

    //? if >=26.2 {
    @Inject(method = "renderEntities", require = 0, remap = false, at = @At("RETURN"))
    private void harvestsweep$stalkShadows(@Coerce Object level, @Coerce Object dispatcher, PoseStack ps, float delta, @Coerce Object frustum,
                                           double x, double y, double z, CallbackInfoReturnable<Integer> cir) {
        Stalks.submitShadow(ps, new Vec3(x, y, z), new CropDraw(submitNodeStorage));
    }
    //?} else if >=1.21.9 {
    /*@Inject(method = "renderEntities", require = 0, remap = false, at = @At("RETURN"))
    private void harvestsweep$stalkShadows(@Coerce Object level, @Coerce Object dispatcher, MultiBufferSource.BufferSource buffers, PoseStack ps, float delta,
                                           @Coerce Object frustum, double x, double y, double z, CallbackInfoReturnable<Integer> cir) {
        Stalks.submitShadow(ps, new Vec3(x, y, z), new CropDraw(submitNodeStorage));
    }
    *///?} else {
    /*@Inject(method = "renderEntities", require = 0, remap = false, at = @At("RETURN"))
    private void harvestsweep$stalkShadows(@Coerce Object level, @Coerce Object dispatcher, MultiBufferSource.BufferSource buffers, PoseStack ps, float delta,
                                           @Coerce Object frustum, double x, double y, double z, CallbackInfoReturnable<Integer> cir) {
        Stalks.submitShadow(ps, new Vec3(x, y, z), new CropDraw(buffers));
    }
    *///?}
}
