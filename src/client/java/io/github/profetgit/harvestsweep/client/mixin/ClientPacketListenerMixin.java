package io.github.profetgit.harvestsweep.client.mixin;

import io.github.profetgit.harvestsweep.client.anim.Sweeper;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSwingAnimationPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    private static final String ENSURE = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V";

    /** The sweeper's own swing was predicted from the click; the server's echo of it must not restart the animation. */
    @Inject(method = "handleSwingAnimation", at = @At(value = "INVOKE", target = ENSURE, shift = At.Shift.AFTER), cancellable = true)
    private void harvestsweep$echo(ClientboundSwingAnimationPacket packet, CallbackInfo ci) {
        if (Sweeper.swallowEcho(packet.entityId())) ci.cancel();
    }
}
