package io.github.profetgit.harvestsweep.client.mixin;

//? if >=26.3 {
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.profetgit.harvestsweep.client.anim.SweepPose;
import io.github.profetgit.harvestsweep.client.anim.Sweeper;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Draws the sweep pose for the sweeper's own swing. Priority below the default so it runs before Punchy's injectors on
// the same method: Punchy draws its own first-person arms from the head of submitHandsWithItems, and the cancel here
// stops that for this one swing only (PRD 5.6). Every other frame the method is untouched.
@Mixin(value = FirstPersonHandsAndItemsRenderer.class, priority = 400)
public abstract class FirstPersonHandsMixin {
    @Shadow
    protected abstract void submitArmWithItem(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state, float partialTicks, float xRot, InteractionHand hand,
                                              float attack, ItemStack itemStack, float inverseArmHeight, PoseStack poseStack, SubmitNodeCollector collector, int lightCoords);

    @Shadow
    protected abstract void applyItemArmTransform(PoseStack poseStack, HumanoidArm arm, float inverseArmHeight);

    @Inject(method = "submitHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void harvestsweep$sweep(float partialTicks, PoseStack poseStack, SubmitNodeCollector collector, PlayerRenderState playerState,
                                    FirstPersonHandsAndItemsRenderState state, CallbackInfo ci) {
        AvatarRenderState av = playerState.avatarRenderState;
        if (av == null || state.handRenderSelection == null || state.isScoping || !Sweeper.poseActive()) return;
        ci.cancel();
        poseStack.rotateDegrees(Axis.XP, (state.viewXRot - state.xBob) * 0.1F);
        poseStack.rotateDegrees(Axis.YP, (state.viewYRot - state.yBob) * 0.1F);
        int light = av.lightCoords;
        for (InteractionHand h : InteractionHand.values()) {
            boolean main = h == InteractionHand.MAIN_HAND;
            if (!(main ? state.handRenderSelection.renderMainHand : state.handRenderSelection.renderOffHand)) continue;
            float inv = (main ? state.mainHandSwapScale : state.offHandSwapScale)
                * (1.0F - Mth.lerp(partialTicks, main ? state.oldMainHandHeight : state.oldOffHandHeight, main ? state.mainHandHeight : state.offHandHeight));
            ItemStack item = main ? state.mainHandItem : state.offHandItem;
            if (h != Sweeper.hand()) {
                submitArmWithItem(playerState, state, partialTicks, av.xRot, h, 0.0F, item, inv, poseStack, collector, light);
                continue;
            }
            HumanoidArm arm = main ? av.mainArm : av.mainArm.getOpposite();
            int invert = arm == HumanoidArm.RIGHT ? 1 : -1;
            float[] v = new float[SweepPose.N];
            SweepPose.at(Sweeper.tau(partialTicks), Sweeper.swing(), Sweeper.contact(), v);
            poseStack.pushPose();
            applyItemArmTransform(poseStack, arm, inv);
            SweepPose.apply(poseStack, invert, v);
            (main ? state.mainHandRenderState : state.offHandRenderState).submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();
        }
    }
}
//?} else if >=1.21.9 {
/*import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.profetgit.harvestsweep.client.anim.SweepPose;
import io.github.profetgit.harvestsweep.client.anim.Sweeper;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// The same pose before 26.3, where the first-person hands are drawn from the player itself.
@Mixin(value = ItemInHandRenderer.class, priority = 400)
public abstract class FirstPersonHandsMixin {
    @Shadow
    private ItemStack mainHandItem;
    @Shadow
    private ItemStack offHandItem;
    @Shadow
    private float mainHandHeight;
    @Shadow
    private float oMainHandHeight;
    @Shadow
    private float offHandHeight;
    @Shadow
    private float oOffHandHeight;
    @Shadow
    @Final
    private ItemModelResolver itemModelResolver;

    @Shadow
    private void submitArmWithItem(AbstractClientPlayer player, float partialTicks, float xRot, InteractionHand hand, float attack, ItemStack itemStack,
                                   float inverseArmHeight, PoseStack poseStack, SubmitNodeCollector collector, int lightCoords) {
        throw new AssertionError();
    }

    @Shadow
    private void applyItemArmTransform(PoseStack poseStack, HumanoidArm arm, float inverseArmHeight) {
        throw new AssertionError();
    }

    @Shadow
    public abstract void renderItem(LivingEntity mob, ItemStack itemStack, ItemDisplayContext type, PoseStack poseStack, SubmitNodeCollector collector, int lightCoords);

    @Inject(method = "submitHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void harvestsweep$sweep(float partialTicks, PoseStack poseStack, SubmitNodeCollector collector, LocalPlayer player, int lightCoords, CallbackInfo ci) {
        if (player.isScoping() || !Sweeper.poseActive()) return;
        ci.cancel();
        poseStack.mulPose(Axis.XP.rotationDegrees((player.getViewXRot(partialTicks) - Mth.lerp(partialTicks, player.xBobO, player.xBob)) * 0.1F));
        poseStack.mulPose(Axis.YP.rotationDegrees((player.getViewYRot(partialTicks) - Mth.lerp(partialTicks, player.yBobO, player.yBob)) * 0.1F));
        for (InteractionHand h : InteractionHand.values()) {
            boolean main = h == InteractionHand.MAIN_HAND;
            ItemStack item = main ? mainHandItem : offHandItem;
            float inv = itemModelResolver.swapAnimationScale(item)
                * (1.0F - Mth.lerp(partialTicks, main ? oMainHandHeight : oOffHandHeight, main ? mainHandHeight : offHandHeight));
            if (h != Sweeper.hand()) {
                submitArmWithItem(player, partialTicks, player.getXRot(partialTicks), h, 0.0F, item, inv, poseStack, collector, lightCoords);
                continue;
            }
            HumanoidArm arm = main ? player.getMainArm() : player.getMainArm().getOpposite();
            boolean right = arm == HumanoidArm.RIGHT;
            float[] v = new float[SweepPose.N];
            SweepPose.at(Sweeper.tau(partialTicks), Sweeper.swing(), Sweeper.contact(), v);
            poseStack.pushPose();
            applyItemArmTransform(poseStack, arm, inv);
            SweepPose.apply(poseStack, right ? 1 : -1, v);
            renderItem(player, item, right ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.FIRST_PERSON_LEFT_HAND, poseStack, collector, lightCoords);
            poseStack.popPose();
        }
        SweepPose.flushHands();
    }
}
*///?} else {
/*import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.profetgit.harvestsweep.client.anim.SweepPose;
import io.github.profetgit.harvestsweep.client.anim.Sweeper;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// The same pose in immediate mode: the hands are drawn into the buffers as they come, then flushed.
@Mixin(value = ItemInHandRenderer.class, priority = 400)
public abstract class FirstPersonHandsMixin {
    @Shadow
    private ItemStack mainHandItem;
    @Shadow
    private ItemStack offHandItem;
    @Shadow
    private float mainHandHeight;
    @Shadow
    private float oMainHandHeight;
    @Shadow
    private float offHandHeight;
    @Shadow
    private float oOffHandHeight;

    @Shadow
    private void renderArmWithItem(AbstractClientPlayer player, float partialTicks, float xRot, InteractionHand hand, float attack, ItemStack itemStack,
                                   float inverseArmHeight, PoseStack poseStack, MultiBufferSource buffers, int lightCoords) {
        throw new AssertionError();
    }

    @Shadow
    private void applyItemArmTransform(PoseStack poseStack, HumanoidArm arm, float inverseArmHeight) {
        throw new AssertionError();
    }

    @Shadow
    public abstract void renderItem(LivingEntity mob, ItemStack itemStack, ItemDisplayContext type, boolean leftHand, PoseStack poseStack, MultiBufferSource buffers,
                                    int lightCoords);

    @Inject(method = "renderHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void harvestsweep$sweep(float partialTicks, PoseStack poseStack, MultiBufferSource.BufferSource buffers, LocalPlayer player, int lightCoords, CallbackInfo ci) {
        if (player.isScoping() || !Sweeper.poseActive()) return;
        ci.cancel();
        poseStack.mulPose(Axis.XP.rotationDegrees((player.getViewXRot(partialTicks) - Mth.lerp(partialTicks, player.xBobO, player.xBob)) * 0.1F));
        poseStack.mulPose(Axis.YP.rotationDegrees((player.getViewYRot(partialTicks) - Mth.lerp(partialTicks, player.yBobO, player.yBob)) * 0.1F));
        for (InteractionHand h : InteractionHand.values()) {
            boolean main = h == InteractionHand.MAIN_HAND;
            ItemStack item = main ? mainHandItem : offHandItem;
            float inv = 1.0F - Mth.lerp(partialTicks, main ? oMainHandHeight : oOffHandHeight, main ? mainHandHeight : offHandHeight);
            if (h != Sweeper.hand()) {
                renderArmWithItem(player, partialTicks, player.getViewXRot(partialTicks), h, 0.0F, item, inv, poseStack, buffers, lightCoords);
                continue;
            }
            HumanoidArm arm = main ? player.getMainArm() : player.getMainArm().getOpposite();
            boolean right = arm == HumanoidArm.RIGHT;
            float[] v = new float[SweepPose.N];
            SweepPose.at(Sweeper.tau(partialTicks), Sweeper.swing(), Sweeper.contact(), v);
            poseStack.pushPose();
            applyItemArmTransform(poseStack, arm, inv);
            SweepPose.apply(poseStack, right ? 1 : -1, v);
            renderItem(player, item, right ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.FIRST_PERSON_LEFT_HAND, !right, poseStack, buffers, lightCoords);
            poseStack.popPose();
        }
        buffers.endBatch();
    }
}
*///?}
