package io.github.profetgit.harvestsweep.client.mixin;

import io.github.profetgit.harvestsweep.client.anim.Stalks;
import io.github.profetgit.harvestsweep.client.anim.Sweeper;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
//? if >=26.3 {
import net.minecraft.network.protocol.game.ClientboundSwingAnimationPacket;
//?} else
/*import net.minecraft.network.protocol.game.ClientboundAnimatePacket;*/
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    //? if >=1.21.9 {
    private static final String ENSURE = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V";
    //?} else
    /*private static final String ENSURE = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/util/thread/BlockableEventLoop;)V";*/

    /** The sweeper's own swing was predicted from the click; the server's echo of it must not restart the animation. */
    //? if >=26.3 {
    @Inject(method = "handleSwingAnimation", at = @At(value = "INVOKE", target = ENSURE, shift = At.Shift.AFTER), cancellable = true)
    private void harvestsweep$echo(ClientboundSwingAnimationPacket packet, CallbackInfo ci) {
        if (Sweeper.swallowEcho(packet.entityId())) ci.cancel();
    }
    //?} else {
    /*@Inject(method = "handleAnimate", at = @At(value = "INVOKE", target = ENSURE, shift = At.Shift.AFTER), cancellable = true)
    private void harvestsweep$echo(ClientboundAnimatePacket packet, CallbackInfo ci) {
        boolean swing = packet.getAction() == ClientboundAnimatePacket.SWING_MAIN_HAND || packet.getAction() == ClientboundAnimatePacket.SWING_OFF_HAND;
        if (swing && Sweeper.swallowEcho(packet.getId())) ci.cancel();
    }
    *///?}

    /** The server's break puff of a crop we animate: the stalk's own chaff replaces it (5 block particles a crop, huge near the camera). */
    @Inject(method = "handleParticleEvent", at = @At(value = "INVOKE", target = ENSURE, shift = At.Shift.AFTER), cancellable = true)
    private void harvestsweep$puff(ClientboundLevelParticlesPacket packet, CallbackInfo ci) {
        if (Stalks.replacesPuff(packet.particle(), packet.x(), packet.y(), packet.z())) ci.cancel();
    }

    /** An item picked off an own-harvest vine hops before its pickup flight. */
    @Inject(method = "handleTakeItemEntity", at = @At(value = "INVOKE", target = ENSURE, shift = At.Shift.AFTER), cancellable = true)
    private void harvestsweep$take(net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket packet, CallbackInfo ci) {
        if (Stalks.holdTake(packet)) ci.cancel();
    }

    @Inject(method = "handleRemoveEntities", at = @At(value = "INVOKE", target = ENSURE, shift = At.Shift.AFTER), cancellable = true)
    private void harvestsweep$remove(net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket packet, CallbackInfo ci) {
        if (Stalks.removeEntities(packet)) ci.cancel();
    }
}
