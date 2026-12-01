package io.github.profetgit.harvestsweep.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.profetgit.harvestsweep.client.anim.CropDraw;
import io.github.profetgit.harvestsweep.client.anim.Stalks;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if >=26.1 {
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
//?} else if >=1.21.9 {
/*import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.LevelRenderState;
*///?} else {
/*import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderBuffers;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
*///?}
//? if >=1.21 <1.21.9
/*import net.minecraft.client.DeltaTracker;*/

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    // Stalks are drawn with the entities, so they share the entity pass (and its shader-pack program).
    //? if >=1.21.9 {
    @Inject(method = "submitEntities", at = @At("TAIL"))
    private void harvestsweep$submitStalks(PoseStack ps, LevelRenderState state, SubmitNodeCollector collector, CallbackInfo ci) {
        Stalks.submit(ps, state.cameraRenderState.pos, new CropDraw(collector));
    }
    //?} else if >=1.21 {
    /*@Shadow
    @Final
    private RenderBuffers renderBuffers;

    // right after the entity loop, whose positions are relative to the camera like ours
    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;endLastBatch()V", ordinal = 0))
    private void harvestsweep$submitStalks(DeltaTracker delta, boolean outline, Camera camera, GameRenderer game, LightTexture light, Matrix4f view, Matrix4f projection,
                                           CallbackInfo ci) {
        Stalks.submit(new PoseStack(), camera.getPosition(), new CropDraw(renderBuffers.bufferSource()));
    }
    *///?} else {
    /*@Shadow
    @Final
    private RenderBuffers renderBuffers;

    // before 1.21 the pose stack handed in carries the camera's turn
    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;endLastBatch()V", ordinal = 0))
    private void harvestsweep$submitStalks(PoseStack ps, float delta, long time, boolean outline, Camera camera, GameRenderer game, LightTexture light, Matrix4f projection,
                                           CallbackInfo ci) {
        Stalks.submit(ps, camera.getPosition(), new CropDraw(renderBuffers.bufferSource()));
    }
    *///?}
}
