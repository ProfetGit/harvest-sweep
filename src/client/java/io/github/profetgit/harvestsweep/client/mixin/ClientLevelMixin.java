package io.github.profetgit.harvestsweep.client.mixin;

import io.github.profetgit.harvestsweep.client.anim.Stalks;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
    /** Every server block update passes here before it is applied (single updates and section batches alike). */
    @Inject(method = "setServerVerifiedBlockState", at = @At("HEAD"), cancellable = true)
    private void harvestsweep$blockUpdate(BlockPos pos, BlockState state, int flags, CallbackInfo ci) {
        ClientLevel level = (ClientLevel) (Object) this;
        if (Stalks.intercept(level, pos, level.getBlockState(pos), state, flags)) ci.cancel();
    }
}
