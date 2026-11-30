package io.github.profetgit.harvestsweep.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.profetgit.harvestsweep.client.anim.Stalks;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Iris draws entity shadows itself, past the vanilla entity submit: the crop copies are added there too. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.shadows.ShadowRenderer", remap = false)
public abstract class IrisShadowRendererMixin {
    @Shadow(remap = false)
    @Final
    private SubmitNodeStorage submitNodeStorage;

    @Inject(method = "renderEntities", require = 0, remap = false, at = @At("RETURN"))
    private void harvestsweep$stalkShadows(@Coerce Object level, @Coerce Object dispatcher, PoseStack ps, float delta, @Coerce Object frustum,
                                           double x, double y, double z, CallbackInfoReturnable<Integer> cir) {
        Stalks.submitShadow(ps, new Vec3(x, y, z), submitNodeStorage);
    }
}
