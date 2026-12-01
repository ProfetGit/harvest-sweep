package io.github.profetgit.harvestsweep.platform.forge;

import io.github.profetgit.harvestsweep.client.HarvestSweepClient;
import io.github.profetgit.harvestsweep.net.ConfigPayload;
import io.github.profetgit.harvestsweep.net.Hello;
import io.github.profetgit.harvestsweep.net.SweepPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.network.PacketDistributor;

// Forge 52 client events into HarvestSweepClient; ForgeEntry calls register on the client only
final class ForgeClientEntry {
    private ForgeClientEntry() {
    }

    static void register() {
        HarvestSweepClient.init();
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> {
            HarvestSweepClient.join();
            ClientPacketListener c = Minecraft.getInstance().getConnection();
            if (c != null && ForgeEntry.channel.isRemotePresent(c.getConnection())) ForgeEntry.channel.send(new Hello(Hello.VERSION), PacketDistributor.SERVER.noArg());
        });
        bus.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> HarvestSweepClient.disconnect());
        // the prediction only watches the click; it never claims it
        bus.addListener((PlayerInteractEvent.RightClickBlock e) -> {
            if (e.getLevel().isClientSide()) HarvestSweepClient.useBlock(e.getEntity(), e.getLevel(), e.getHand(), e.getHitVec());
        });
        bus.addListener((TickEvent.ClientTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END) HarvestSweepClient.tick(Minecraft.getInstance());
        });
    }

    static void received(SweepPayload p) {
        HarvestSweepClient.received(p);
    }

    static void received(ConfigPayload p) {
        HarvestSweepClient.received(p);
    }
}
